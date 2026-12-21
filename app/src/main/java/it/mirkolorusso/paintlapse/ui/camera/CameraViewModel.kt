package it.mirkolorusso.paintlapse.ui.camera

import android.content.Context
import android.util.Log
import android.view.Surface
import androidx.camera.camera2.interop.camera2Interop
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.lifecycle.LifecycleOwner
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.mirkolorusso.paintlapse.PaintLapseApp
import it.mirkolorusso.paintlapse.camera.CAMERA_LOG_TAG
import it.mirkolorusso.paintlapse.camera.CameraDiagnosticsStore
import it.mirkolorusso.paintlapse.camera.ExposureLocker
import it.mirkolorusso.paintlapse.data.PaintingRepository
import it.mirkolorusso.paintlapse.photo.ShotError
import it.mirkolorusso.paintlapse.photo.ShotException
import it.mirkolorusso.paintlapse.photo.ShotSaver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "CameraViewModel"

/** 4:3 (il formato pieno del sensore), lo stesso per anteprima e scatto: ciò che si vede è ciò che si salva. */
val CAMERA_RESOLUTION: ResolutionSelector = ResolutionSelector.Builder()
    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
    .build()

data class CameraUiState(
    /** Richiesta di superficie di CameraX: la vista la mostra con `CameraXViewfinder`. */
    val surfaceRequest: SurfaceRequest? = null,
    /** Nessuna fotocamera posteriore utilizzabile. */
    val unavailable: Boolean = false,
    /** Titolo del quadro; null finché il database non risponde (o se il quadro non esiste più). */
    val title: String? = null,
    /** Anteprima e scatto sono collegati alla fotocamera: solo allora «Scatta» è attivo. */
    val cameraReady: Boolean = false,
    /** Scatto e salvataggio in corso: «Scatta» è disattivato (niente doppio scatto). */
    val saving: Boolean = false,
    /** Foto salvata: la UI mostra la conferma e poi torna alla lista. Resta vero finché il ViewModel vive. */
    val saved: Boolean = false,
    /** Motivo dell'ultimo scatto non riuscito, finché la UI non lo ha mostrato. */
    val error: ShotError? = null,
)

class CameraViewModel(
    private val paintingId: Long,
    repository: PaintingRepository,
    private val shotSaver: ShotSaver,
    diagnostics: CameraDiagnosticsStore,
) : ViewModel() {
    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    /** Blocco di AE/AWB attorno allo scatto. Nasce qui perché il suo callback va dato a `ImageCapture.Builder` prima del bind. */
    private val exposureLocker = ExposureLocker(diagnostics)

    init {
        viewModelScope.launch {
            repository.observePainting(paintingId).collect { painting ->
                _uiState.update { it.copy(title = painting?.title) }
            }
        }
    }

    // Rotazione sempre ROTATION_0: la schermata di scatto è bloccata in verticale (vedi CameraScreen), quindi ogni foto ha
    // lo stesso orientamento rispetto al telefono e l'overlay dell'ultimo scatto combacia con l'anteprima.
    private val preview: Preview = Preview.Builder()
        .setResolutionSelector(CAMERA_RESOLUTION)
        .setTargetRotation(Surface.ROTATION_0)
        .build()
        .apply { setSurfaceProvider { request -> _uiState.update { it.copy(surfaceRequest = request) } } }

    private val imageCapture: ImageCapture = ImageCapture.Builder()
        .setResolutionSelector(CAMERA_RESOLUTION)
        .setTargetRotation(Surface.ROTATION_0)
        // Soggetto fermo, uno scatto per sessione: contano rumore e dettaglio, non qualche centinaio di ms.
        .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
        // Il flash darebbe riflessi sulla tela.
        .setFlashMode(ImageCapture.FLASH_MODE_OFF)
        // Il risultato dello scatto vero dice se AE/AWB erano davvero bloccati (vedi ExposureLocker).
        .camera2Interop { stillCaptureCallback = exposureLocker.stillCallback }
        .build()

    /**
     * Scatta e salva. Il lavoro gira nello scope applicativo ([ShotSaver]): se lei esce subito, la foto viene salvata lo stesso
     * e questo ViewModel smette solo di aspettare.
     */
    fun capture() {
        val state = _uiState.value
        if (!state.cameraReady || state.saving || state.saved) return
        _uiState.update { it.copy(saving = true, error = null) }
        val job = shotSaver.captureAndSave(imageCapture, paintingId, exposureLocker)
        viewModelScope.launch {
            try {
                job.await()
                _uiState.update { it.copy(saving = false, saved = true) }
            } catch (e: CancellationException) {
                throw e // schermata chiusa: il salvataggio continua nello scope applicativo
            } catch (e: Exception) {
                val error = (e as? ShotException)?.error ?: ShotError.SaveFailed
                Log.w(TAG, "scatto non salvato", e)
                _uiState.update { it.copy(saving = false, error = error) }
            }
        }
    }

    /** La UI ha mostrato l'errore. */
    fun onErrorShown() {
        _uiState.update { it.copy(error = null) }
    }

    /**
     * Collega l'anteprima alla fotocamera posteriore e resta sospesa finché la coroutine non viene
     * cancellata (la UI esce dalla composizione): allora, nel `finally`, la fotocamera si libera.
     * In background CameraX la chiude da solo, seguendo il ciclo di vita di [lifecycleOwner].
     */
    suspend fun bindToCamera(appContext: Context, lifecycleOwner: LifecycleOwner) {
        val provider = ProcessCameraProvider.awaitInstance(appContext)
        val camera = try {
            provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
        } catch (e: IllegalArgumentException) {
            // Nessuna fotocamera posteriore, ma anche combinazioni di use case non supportate: il log è l'unica traccia.
            Log.w(TAG, "bind fallito", e)
            _uiState.update { it.copy(unavailable = true) }
            return
        }
        // Risoluzione scelta da CameraX per lo scatto: serve a sapere cosa danno Pixel e A25 (50 MP?).
        Log.i(CAMERA_LOG_TAG, "ImageCapture ${imageCapture.resolutionInfo?.resolution}, Preview ${preview.resolutionInfo?.resolution}")
        // Prima di abilitare «Scatta»: legge le caratteristiche e azzera blocchi rimasti da uno scatto interrotto.
        exposureLocker.attach(camera)
        _uiState.update { it.copy(cameraReady = true) }
        try {
            awaitCancellation()
        } finally {
            // Nel finally la coroutine è già cancellata: NonCancellable la lascia finire, e unbind
            // vuole il main thread qualunque sia il dispatcher da cui arriva la cancellazione.
            withContext(NonCancellable + Dispatchers.Main.immediate) {
                exposureLocker.detach()
                provider.unbind(preview, imageCapture) // non unbindAll: gli use case futuri restano
                _uiState.update { it.copy(surfaceRequest = null, cameraReady = false) }
            }
        }
    }
}

/** Crea il ViewModel con le dipendenze del container (DI manuale: niente Hilt, vedi `application-e-di-manuale.md`). */
@Composable
fun rememberCameraViewModel(paintingId: Long): CameraViewModel {
    val app = LocalContext.current.applicationContext as PaintLapseApp
    return viewModel(
        factory = viewModelFactory {
            initializer { CameraViewModel(paintingId, app.container.paintingRepository, app.container.shotSaver, app.container.cameraDiagnosticsStore) }
        },
    )
}
