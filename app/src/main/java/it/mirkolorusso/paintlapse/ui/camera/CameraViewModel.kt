package it.mirkolorusso.paintlapse.ui.camera

import android.content.Context
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

private const val TAG = "CameraViewModel"

/** 4:3 (il formato pieno del sensore); `ImageCapture` riuserà lo stesso selettore nell'unità 08. */
val CAMERA_RESOLUTION: ResolutionSelector = ResolutionSelector.Builder()
    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
    .build()

data class CameraUiState(
    /** Richiesta di superficie di CameraX: la vista la mostra con `CameraXViewfinder`. */
    val surfaceRequest: SurfaceRequest? = null,
    /** Nessuna fotocamera posteriore utilizzabile. */
    val unavailable: Boolean = false,
)

class CameraViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private val preview: Preview = Preview.Builder()
        .setResolutionSelector(CAMERA_RESOLUTION)
        .build()
        .apply { setSurfaceProvider { request -> _uiState.update { it.copy(surfaceRequest = request) } } }

    /**
     * Collega l'anteprima alla fotocamera posteriore e resta sospesa finché la coroutine non viene
     * cancellata (la UI esce dalla composizione): allora, nel `finally`, la fotocamera si libera.
     * In background CameraX la chiude da solo, seguendo il ciclo di vita di [lifecycleOwner].
     */
    suspend fun bindToCamera(appContext: Context, lifecycleOwner: LifecycleOwner) {
        val provider = ProcessCameraProvider.awaitInstance(appContext)
        try {
            provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview)
        } catch (e: IllegalArgumentException) {
            // Nessuna fotocamera posteriore, ma anche combinazioni di use case non supportate: il log è l'unica traccia.
            Log.w(TAG, "bind fallito", e)
            _uiState.update { it.copy(unavailable = true) }
            return
        }
        try {
            awaitCancellation()
        } finally {
            // Nel finally la coroutine è già cancellata: NonCancellable la lascia finire, e unbind
            // vuole il main thread qualunque sia il dispatcher da cui arriva la cancellazione.
            withContext(NonCancellable + Dispatchers.Main.immediate) {
                provider.unbind(preview) // solo l'anteprima, non unbindAll: gli use case futuri restano
                _uiState.update { it.copy(surfaceRequest = null) }
            }
        }
    }
}
