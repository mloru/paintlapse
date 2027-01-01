package it.mirkolorusso.paintlapse.ui.camera

import android.content.Context
import android.util.Log
import android.view.Surface
import androidx.camera.camera2.interop.camera2Interop
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.Camera
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.mirkolorusso.paintlapse.PaintLapseApp
import it.mirkolorusso.paintlapse.camera.CAMERA_LOG_TAG
import it.mirkolorusso.paintlapse.camera.CameraDiagnosticsStore
import it.mirkolorusso.paintlapse.camera.ExposureLocker
import it.mirkolorusso.paintlapse.data.AlignmentStatus
import it.mirkolorusso.paintlapse.data.PaintingRepository
import it.mirkolorusso.paintlapse.data.Session
import it.mirkolorusso.paintlapse.data.alignmentStatus
import it.mirkolorusso.paintlapse.data.canKeepCut
import it.mirkolorusso.paintlapse.data.isPending
import it.mirkolorusso.paintlapse.photo.PhotoProblem
import it.mirkolorusso.paintlapse.photo.PixelSize
import it.mirkolorusso.paintlapse.photo.ShotError
import it.mirkolorusso.paintlapse.photo.ShotException
import it.mirkolorusso.paintlapse.photo.ShotSaver
import it.mirkolorusso.paintlapse.photo.decodePhoto
import it.mirkolorusso.paintlapse.photo.rotationForDevice
import it.mirkolorusso.paintlapse.snap.CanvasWatcher
import it.mirkolorusso.paintlapse.snap.SnapState
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "CameraViewModel"

/** 4:3 (il formato pieno del sensore), lo stesso per anteprima e scatto: ciò che si vede è ciò che si salva. */
val CAMERA_RESOLUTION: ResolutionSelector = ResolutionSelector.Builder()
    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
    .build()

/** Come è andata la foto appena salvata, dal punto di vista del timelapse. */
enum class ShotCheck {
    /** Allineamento in corso. */
    CHECKING,

    /** A posto, oppure ha scelto lei di non aspettare: finirà in background. */
    DONE,

    /** La tela non si sovrappone alle foto precedenti: conviene rifarla. */
    RETAKE,

    /** Manca un pezzetto di tela: rifarla, o tenerla completata con la foto precedente. */
    CUT,

    /** Allineata, ma mossa o sfocata. */
    BLURRED,

    /** Allineata, ma con una parte della tela molto più scura dell'altra. */
    UNEVEN,

    /** Bordi della tela non riconosciuti: vanno indicati a mano (o si rifà la foto). */
    CANVAS_NOT_FOUND,
}

/** Dopo questo tempo si può smettere di aspettare l'esito. Non succede da solo: lei crederebbe che la foto sia a posto. */
private const val SKIP_AFTER_MILLIS = 8_000L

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
    /** Null = nessuna foto appena salvata. Con [ShotCheck.DONE] la UI conferma e torna alla lista. */
    val check: ShotCheck? = null,
    /** Il controllo va per le lunghe (telefono lento, molte foto in coda): compare «Non aspettare». */
    val canSkipCheck: Boolean = false,
    /** Motivo dell'ultimo scatto non riuscito, finché la UI non lo ha mostrato. */
    val error: ShotError? = null,
    /** Foto dell'ultima sessione, decodificata alla dimensione dello schermo; null se non c'è o non si legge. */
    val overlay: ImageBitmap? = null,
    /** null finché il database non risponde; false = primo scatto (tela vuota, niente overlay). */
    val hasPreviousShot: Boolean? = null,
    /** Opacità dell'overlay, 0..1. Cambia durante il trascinamento; si salva solo a gesto finito. */
    val opacity: Float = DEFAULT_OVERLAY_OPACITY,
    /** «Nascondi foto»: non è persistito, a ogni apertura l'overlay riparte visibile. */
    val overlayVisible: Boolean = true,
    /** Contorno della tela e colpetto. Si ricorda; spento, la tela non si cerca proprio. */
    val snapEnabled: Boolean = true,
    /** Consigli per una buona foto, prima di scattare. Si ricorda. */
    val tips: Boolean = true,
)

/**
 * La foto da sovrapporre: un'inquadratura da ripetere. Mai una esclusa dal video: chi la ricalca rifà lo stesso errore. Una tagliata che
 * lei ha voluto tenere, o una ancora da controllare, solo se non c'è di meglio.
 */
fun overlaySession(sessions: List<Session>): Session? {
    val aligned = sessions.filter { it.alignmentStatus == AlignmentStatus.ALIGNED }
    return aligned.lastOrNull { !it.keepCut } ?: aligned.lastOrNull() ?: sessions.lastOrNull { it.isPending }
}

class CameraViewModel(
    private val paintingId: Long,
    private val repository: PaintingRepository,
    private val shotSaver: ShotSaver,
    diagnostics: CameraDiagnosticsStore,
    private val overlaySettings: OverlaySettingsStore,
    private val filesDir: File,
    /** Lo schermo: l'overlay non serve più grande, quindi si decodifica a questa misura. */
    private val overlayLimit: PixelSize,
    /** Fuori dal ViewModel: la schermata si chiude subito dopo la scelta. */
    private val keepCutShot: (Long) -> Unit,
    private val inspect: suspend (paintingId: Long, sessionId: Long) -> PhotoProblem?,
    private val replacePhoto: (oldId: Long, newId: Long) -> Job,
) : ViewModel() {
    private var lastSessionId: Long? = null

    /** La foto venuta male che lei sta rifacendo: sparisce quando la nuova è a posto. */
    private var toReplace: Long? = null
    private var checkJob: Job? = null
    private val _uiState = MutableStateFlow(CameraUiState(opacity = overlaySettings.opacity, snapEnabled = overlaySettings.snap, tips = overlaySettings.tips))
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    private val _snap = MutableStateFlow(SnapState())

    /** Contorno della tela inquadrata. A parte da [uiState]: cambia più volte al secondo e non deve ridisegnare tutta la schermata. */
    val snap: StateFlow<SnapState> = _snap.asStateFlow()
    private val watcher = CanvasWatcher { _snap.value = it }

    /** Blocco di AE/AWB attorno allo scatto. Nasce qui perché il suo callback va dato a `ImageCapture.Builder` prima del bind. */
    private val exposureLocker = ExposureLocker(diagnostics)

    init {
        viewModelScope.launch {
            repository.observePainting(paintingId).collect { painting ->
                _uiState.update { it.copy(title = painting?.title) }
            }
        }
        viewModelScope.launch { loadOverlay(repository) }
        viewModelScope.launch { watchCanvas() }
    }

    /**
     * Segue l'ultima sessione del quadro (stesso ordine di `getLast`): se arriva un nuovo scatto l'overlay si aggiorna.
     * `mapLatest` annulla la decodifica in corso se nel frattempo il path cambia. Paragone PHP: una query osservata
     * che rilancia un job, scartando il vecchio se ne arriva uno nuovo.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun loadOverlay(repository: PaintingRepository) {
        repository.observeSessions(paintingId)
            .onEach { sessions -> _uiState.update { it.copy(hasPreviousShot = sessions.isNotEmpty()) } }
            .map { sessions -> overlaySession(sessions)?.originalPath }
            .distinctUntilChanged()
            .mapLatest { path -> path?.let { decodePhoto(File(filesDir, it), overlayLimit) } }
            .collect { bitmap -> _uiState.update { it.copy(overlay = bitmap) } }
    }

    /**
     * Quando cercare la tela, e con che cosa confrontarla. Ferma durante scatto e controllo: il colpetto di vibrazione muoverebbe la foto.
     * Al primo scatto di un quadro, o se nella foto da ripetere la tela non si riconosce, niente contorno: tutto come senza calamita.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun watchCanvas() {
        val target = repository.observeSessions(paintingId)
            .map { sessions -> overlaySession(sessions)?.originalPath }
            .distinctUntilChanged()
            .mapLatest { path -> withContext(Dispatchers.Default) { path?.let { CanvasWatcher.canvasIn(File(filesDir, it)) } } }
        val aiming = _uiState.map { it.snapEnabled && it.cameraReady && !it.saving && it.check == null }.distinctUntilChanged()
        combine(target, aiming) { quad, active -> if (active && quad != null) ({ watcher.start(quad) }) else watcher::stop }
            .collect { it() }
    }

    override fun onCleared() = watcher.close()

    /** Durante il trascinamento: aggiorna solo lo stato. */
    fun onOpacityChange(value: Float) {
        _uiState.update { it.copy(opacity = value.coerceIn(0f, 1f)) }
    }

    /** A gesto finito: una sola scrittura. */
    fun onOpacityChangeFinished() {
        overlaySettings.opacity = _uiState.value.opacity
    }

    fun toggleOverlay() {
        _uiState.update { it.copy(overlayVisible = !it.overlayVisible) }
    }

    fun onSnapChange(enabled: Boolean) {
        overlaySettings.snap = enabled
        _uiState.update { it.copy(snapEnabled = enabled) }
    }

    fun onTipsChange(enabled: Boolean) {
        overlaySettings.tips = enabled
        _uiState.update { it.copy(tips = enabled) }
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
     * L'overlay combacia con l'anteprima solo se anteprima e foto inquadrano la stessa porzione di scena: lo si verifica
     * confrontando le proporzioni dei `cropRect`. Se differiscono, `Log.w` (da guardare sul Pixel e sull'A25).
     */
    private fun logFieldOfView() {
        val previewInfo = preview.resolutionInfo
        val captureInfo = imageCapture.resolutionInfo
        if (previewInfo == null || captureInfo == null) {
            Log.w(CAMERA_LOG_TAG, "resolutionInfo non disponibile: campo visivo non verificabile")
            return
        }
        val p = previewInfo.cropRect
        val c = captureInfo.cropRect
        // Lato lungo / lato corto: indipendente dalla rotazione del buffer.
        fun aspect(w: Int, h: Int) = maxOf(w, h).toDouble() / minOf(w, h)
        val pa = aspect(p.width(), p.height())
        val ca = aspect(c.width(), c.height())
        val message = "cropRect Preview ${p.toShortString()} (buffer ${previewInfo.resolution}, aspetto %.3f), ".format(pa) +
            "ImageCapture ${c.toShortString()} (buffer ${captureInfo.resolution}, aspetto %.3f)".format(ca)
        if (kotlin.math.abs(pa - ca) > 0.01) Log.w(CAMERA_LOG_TAG, "campo visivo diverso, overlay disallineato: $message")
        else Log.i(CAMERA_LOG_TAG, message)
    }

    /** Ultima posizione certa del telefono: tenuto piatto sopra il tavolo il sensore non sa dirla, e vale quella di poco prima. */
    private var rotation: Int? = null

    fun onDeviceTurned(degrees: Int) {
        rotationForDevice(degrees)?.let { rotation = it }
    }

    /**
     * Scatta e salva. Il lavoro gira nello scope applicativo ([ShotSaver]): se lei esce subito, la foto viene salvata lo stesso
     * e questo ViewModel smette solo di aspettare.
     */
    fun capture() {
        val state = _uiState.value
        if (!state.cameraReady || state.saving || state.check != null) return
        _uiState.update { it.copy(saving = true, error = null) }
        val job = shotSaver.captureAndSave(imageCapture, paintingId, exposureLocker, rotation)
        viewModelScope.launch {
            try {
                val sessionId = job.await()
                lastSessionId = sessionId
                val replacing = toReplace?.let { replacePhoto(it, sessionId) }
                _uiState.update { it.copy(saving = false, check = ShotCheck.CHECKING, canSkipCheck = false) }
                checkJob = viewModelScope.launch {
                    val patience = launch {
                        delay(SKIP_AFTER_MILLIS)
                        _uiState.update { it.copy(canSkipCheck = true) }
                    }
                    val check = awaitCheck(sessionId, replacing)
                    patience.cancel()
                    Log.i(TAG, "esito dello scatto $sessionId: $check")
                    _uiState.update { it.copy(check = check) }
                }
            } catch (e: CancellationException) {
                throw e // schermata chiusa: il salvataggio continua nello scope applicativo
            } catch (e: Exception) {
                val error = (e as? ShotException)?.error ?: ShotError.SaveFailed
                Log.w(TAG, "scatto non salvato", e)
                _uiState.update { it.copy(saving = false, error = error) }
            }
        }
    }

    private suspend fun awaitCheck(sessionId: Long, replacing: Job?): ShotCheck {
        // Se la foto sostituita era la prima del quadro, questa prende il suo posto e si rielabora: l'esito che conta è quello dopo.
        replacing?.join()
        val session = repository.observeSession(sessionId).filterNotNull().first { !it.isPending }
        return when {
            session.alignmentStatus != AlignmentStatus.FAILED -> {
                toReplace = null
                when (inspect(paintingId, sessionId)) {
                    PhotoProblem.BLURRED -> ShotCheck.BLURRED
                    PhotoProblem.UNEVEN -> ShotCheck.UNEVEN
                    null -> ShotCheck.DONE
                }
            }
            session.canKeepCut -> ShotCheck.CUT
            repository.getPainting(paintingId)?.corners == null -> ShotCheck.CANVAS_NOT_FOUND
            else -> ShotCheck.RETAKE
        }
    }

    /** «Non aspettare»: l'esito si vedrà in «Foto». */
    fun skipCheck() {
        checkJob?.cancel()
        _uiState.update { it.copy(check = ShotCheck.DONE) }
    }

    /** «Rifai la foto»: si torna a inquadrare. Quella di prima resta salvata, solo fuori dal video. */
    fun retake() = _uiState.update { it.copy(check = null) }

    /** «Rifai la foto» per una foto venuta male ma allineata: nel video ci entrerebbe, quindi la nuova prende il suo posto. */
    fun retakeReplacing() {
        toReplace = lastSessionId
        retake()
    }

    /** «Tienila così»: si rielabora in background, qui non c'è altro da aspettare. */
    fun keepCut() {
        val sessionId = lastSessionId ?: return
        _uiState.update { it.copy(check = ShotCheck.DONE) }
        keepCutShot(sessionId)
        toReplace = null
    }

    /** «Va bene così». */
    fun acceptShot() = _uiState.update { it.copy(check = ShotCheck.DONE) }

    /** La UI ha mostrato l'errore. */
    fun onErrorShown() {
        _uiState.update { it.copy(error = null) }
    }

    /** Con la ricerca della tela, se il telefono regge tre usi insieme; altrimenti senza. La foto viene prima di tutto. */
    private fun bind(provider: ProcessCameraProvider, owner: LifecycleOwner): Camera = try {
        provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture, watcher.analysis)
    } catch (e: IllegalArgumentException) {
        Log.w(TAG, "niente contorno della tela: anteprima, foto e analisi insieme non sono possibili", e)
        provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
    }

    /**
     * Collega l'anteprima alla fotocamera posteriore e resta sospesa finché la coroutine non viene
     * cancellata (la UI esce dalla composizione): allora, nel `finally`, la fotocamera si libera.
     * In background CameraX la chiude da solo, seguendo il ciclo di vita di [lifecycleOwner].
     */
    suspend fun bindToCamera(appContext: Context, lifecycleOwner: LifecycleOwner) {
        val provider = ProcessCameraProvider.awaitInstance(appContext)
        val camera = try {
            bind(provider, lifecycleOwner)
        } catch (e: IllegalArgumentException) {
            // Nessuna fotocamera posteriore, ma anche combinazioni di use case non supportate: il log è l'unica traccia.
            Log.w(TAG, "bind fallito", e)
            _uiState.update { it.copy(unavailable = true) }
            return
        }
        // Risoluzione scelta da CameraX per lo scatto: serve a sapere cosa danno Pixel e A25 (50 MP?).
        Log.i(CAMERA_LOG_TAG, "ImageCapture ${imageCapture.resolutionInfo?.resolution}, Preview ${preview.resolutionInfo?.resolution}")
        logFieldOfView()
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
                provider.unbind(preview, imageCapture, watcher.analysis) // non unbindAll: gli use case futuri restano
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
            initializer {
                val metrics = app.resources.displayMetrics
                CameraViewModel(
                    paintingId,
                    app.container.paintingRepository,
                    app.container.shotSaver,
                    app.container.cameraDiagnosticsStore,
                    app.container.overlaySettingsStore,
                    app.filesDir,
                    PixelSize(minOf(metrics.widthPixels, metrics.heightPixels), maxOf(metrics.widthPixels, metrics.heightPixels)),
                    app.container::keepCutShot,
                    app.container.photoInspector::inspect,
                    app.container::replacePhoto,
                )
            }
        },
    )
}
