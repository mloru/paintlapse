package it.mirkolorusso.paintlapse.ui.video

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.mirkolorusso.paintlapse.PaintLapseApp
import it.mirkolorusso.paintlapse.align.alignmentRunning
import it.mirkolorusso.paintlapse.data.PaintingRepository
import it.mirkolorusso.paintlapse.data.PhotoCorrections
import it.mirkolorusso.paintlapse.data.isPending
import it.mirkolorusso.paintlapse.video.Corrections
import it.mirkolorusso.paintlapse.video.CorrectionsStore
import it.mirkolorusso.paintlapse.video.DateStamp
import it.mirkolorusso.paintlapse.video.DateStampStore
import it.mirkolorusso.paintlapse.video.Stages
import it.mirkolorusso.paintlapse.video.Timing
import it.mirkolorusso.paintlapse.video.TimingStore
import it.mirkolorusso.paintlapse.video.Transition
import it.mirkolorusso.paintlapse.video.TrueLight
import it.mirkolorusso.paintlapse.video.VideoGallery
import it.mirkolorusso.paintlapse.video.VideoMaker
import it.mirkolorusso.paintlapse.video.VideoPhoto
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Copia del video pronto nella galleria. */
enum class GallerySave { IDLE, SAVING, SAVED, FAILED }

/** Le correzioni che si scelgono foto per foto, nell'ordine dei passaggi di [Stages]. */
enum class Correction { SHADOWS, COLORS, GLARE }

/** La foto [index] come uscirà nel video. [progress] 0..1 finché si calcolano le correzioni; [idle]: quelle che qui non trovano niente. */
data class PhotoPreview(
    val index: Int,
    val progress: Float? = null,
    val image: ImageBitmap? = null,
    val idle: Set<Correction> = emptySet(),
    val failed: Boolean = false,
)

data class VideoUiState(
    val title: String = "",
    /** Foto raddrizzate disponibili; null finché il database non risponde. */
    val photos: Int? = null,
    /** Foto ancora in lavorazione: finché ce ne sono il video non si crea, perché resterebbero fuori senza che lei lo sappia. */
    val waiting: Int = 0,
    val transition: Transition = Transition.STOP_MOTION,
    val timing: Timing = Timing(),
    val stamp: DateStamp = DateStamp(),
    /** Luce uniformata tra le foto, come si è sempre fatto. Non si ricorda: riparte accesa, e va tolta ogni volta di proposito. */
    val evenLight: Boolean = true,
    /** Quanto uniformare, con [evenLight]. Si ricorda. */
    val corrections: Corrections = Corrections(),
    /** Le foto del video, ognuna con i suoi livelli se ne ha. */
    val shots: List<VideoPhoto> = emptyList(),
    /** Solo mentre si scelgono le correzioni foto per foto. */
    val preview: PhotoPreview? = null,
    /** L'ultima foto, per l'anteprima: con la luce scelta. */
    val sample: VideoPhoto? = null,
    /** Gradi di cui girare le foto per vederle dritte. */
    val rotation: Int = 0,
    /** 0..1 durante il montaggio, altrimenti null. */
    val progress: Float? = null,
    val video: File? = null,
    val failed: Boolean = false,
    val gallery: GallerySave = GallerySave.IDLE,
)

/** Montaggio del video. Gira finché la schermata è aperta: dura pochi secondi, e uscendo si annulla. */
class VideoViewModel(
    private val paintingId: Long,
    private val repository: PaintingRepository,
    private val maker: VideoMaker,
    private val gallery: VideoGallery,
    private val stampStore: DateStampStore,
    private val timingStore: TimingStore,
    private val correctionsStore: CorrectionsStore,
    private val trueLight: TrueLight,
    private val filesDir: File,
    private val aligning: Flow<Boolean>,
) : ViewModel() {
    private val _uiState = MutableStateFlow(VideoUiState(stamp = stampStore.load(), timing = timingStore.load(), corrections = correctionsStore.load()))
    val uiState: StateFlow<VideoUiState> = _uiState.asStateFlow()
    private var frames: List<VideoPhoto> = emptyList()
    /** I passaggi di queste foto: un lavoro a parte, così cambiare foto o livello mentre si calcolano non li fa ripartire. */
    private var stages: Pair<List<File>, Deferred<List<Stages>>>? = null
    private var previewJob: Job? = null
    private var job: Job? = null
    private var sampleJob: Job? = null

    init {
        viewModelScope.launch {
            repository.observePainting(paintingId).collect { p ->
                val rotation = p?.rotation ?: 0
                _uiState.update { state ->
                    val named = state.copy(title = p?.title.orEmpty())
                    if (rotation == state.rotation) named else named.copy(rotation = rotation, video = null, failed = false, gallery = GallerySave.IDLE)
                }
            }
        }
        viewModelScope.launch {
            // Si aspetta solo se la lavorazione è davvero in corso: una foto rimasta indietro per un guasto non deve bloccare il video.
            combine(repository.observeSessions(paintingId), aligning) { sessions, running ->
                sessions to if (running) sessions.count { it.isPending } else 0
            }.collect { (sessions, waiting) ->
                frames = sessions.mapNotNull { s -> s.alignedPath?.let { VideoPhoto(File(filesDir, it), s.takenAt, File(filesDir, s.originalPath), s.id, s.corrections) } }
                _uiState.update {
                    val next = it.copy(photos = frames.size, shots = frames, waiting = waiting)
                    val sameLevels = it.shots.isEmpty() || it.shots.map { s -> s.corrections } == frames.map { s -> s.corrections }
                    // Livelli diversi: il video pronto non vale più.
                    if (sameLevels) next else next.copy(video = null, failed = false, gallery = GallerySave.IDLE)
                }
                showSample()
                _uiState.value.preview?.let { showPhoto(it.index) }
            }
        }
    }

    /** Il video già pronto non corrisponde più alla scelta: si toglie. */
    fun choose(transition: Transition) {
        if (_uiState.value.progress != null || transition == _uiState.value.transition) return
        _uiState.update { it.copy(transition = transition, video = null, failed = false, gallery = GallerySave.IDLE) }
    }

    /** Le modifiche all'aspetto valgono da subito e per i prossimi video. */
    fun changeStamp(stamp: DateStamp) {
        if (_uiState.value.progress != null || stamp == _uiState.value.stamp) return
        stampStore.save(stamp)
        _uiState.update { it.copy(stamp = stamp, video = null, failed = false, gallery = GallerySave.IDLE) }
    }

    fun changeTiming(timing: Timing) {
        if (_uiState.value.progress != null || timing == _uiState.value.timing) return
        timingStore.save(timing)
        _uiState.update { it.copy(timing = timing, video = null, failed = false, gallery = GallerySave.IDLE) }
    }

    fun changeLight(even: Boolean) {
        if (_uiState.value.progress != null || even == _uiState.value.evenLight) return
        _uiState.update { it.copy(evenLight = even, video = null, failed = false, gallery = GallerySave.IDLE) }
        showSample()
    }

    fun changeCorrections(corrections: Corrections) {
        if (_uiState.value.progress != null || corrections == _uiState.value.corrections) return
        correctionsStore.save(corrections)
        _uiState.update { it.copy(corrections = corrections, video = null, failed = false, gallery = GallerySave.IDLE) }
    }

    /** [corrections] null = come le altre. Si salva con il quadro: la prossima volta si riparte da qui. */
    fun changePhotoCorrections(id: Long, corrections: PhotoCorrections?) {
        if (_uiState.value.progress != null) return
        viewModelScope.launch { repository.setCorrections(id, corrections) }
    }

    fun resetPhotoCorrections() {
        if (_uiState.value.progress != null) return
        viewModelScope.launch { repository.resetCorrections(paintingId) }
    }

    /** Prepara l'anteprima della foto [index]; null quando si esce dalla pagina. */
    fun showPhoto(index: Int?) {
        previewJob?.cancel()
        if (index == null || index !in frames.indices) {
            // Uscendo ci si ferma; se erano già pronti si tengono.
            stages?.second?.takeIf { it.isActive }?.let { it.cancel(); stages = null }
            _uiState.update { it.copy(preview = null) }
            return
        }
        // Stessa foto con altri livelli: quella di prima resta finché non è pronta la nuova.
        _uiState.update { it.copy(preview = it.preview?.takeIf { p -> p.index == index && !p.failed } ?: PhotoPreview(index, progress = it.preview?.progress)) }
        val photos = frames
        val files = photos.map { it.file }
        previewJob = viewModelScope.launch {
            fun show(change: (PhotoPreview) -> PhotoPreview) = _uiState.update { s -> if (isActive) s.copy(preview = s.preview?.let(change)) else s }
            try {
                val ready = stagesOf(photos, files).await()
                val state = _uiState.value
                val image = maker.preview(photos, ready, index, state.corrections, state.rotation).asImageBitmap()
                val idle = Correction.entries.filterNot { ready[index].changes(it.ordinal) }.toSet()
                show { it.copy(progress = null, image = image, idle = idle) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { // IOException, e CvException che è una RuntimeException
                Log.w("VideoViewModel", "anteprima delle correzioni non riuscita", e)
                stages = null
                show { it.copy(progress = null, image = null, failed = true) }
            }
        }
    }

    private fun stagesOf(photos: List<VideoPhoto>, files: List<File>): Deferred<List<Stages>> {
        stages?.let { (of, work) -> if (of == files) return work else work.cancel() }
        val work = viewModelScope.async { maker.prepare(photos) { p -> _uiState.update { it.copy(preview = it.preview?.copy(progress = p)) } } }
        stages = files to work
        return work
    }

    private fun showSample() {
        sampleJob?.cancel()
        val last = frames.lastOrNull()
        if (last == null || _uiState.value.evenLight) {
            _uiState.update { it.copy(sample = last) }
            return
        }
        sampleJob = viewModelScope.launch {
            val shown = withContext(Dispatchers.Default) {
                try {
                    last.copy(file = trueLight.frame(last))
                } catch (e: IOException) {
                    Log.w("VideoViewModel", "anteprima senza luce vera", e)
                    last
                }
            }
            _uiState.update { it.copy(sample = shown) }
        }
    }

    /** Vale per tutto il quadro, anche nelle schermate «Foto» e «Scheda». */
    fun rotate() {
        if (_uiState.value.progress != null) return
        viewModelScope.launch { repository.rotatePainting(paintingId) }
    }

    fun create() {
        val state = _uiState.value
        if (job?.isActive == true || frames.size < 2 || state.waiting > 0) return
        _uiState.update { it.copy(progress = 0f, video = null, failed = false, gallery = GallerySave.IDLE) }
        job = viewModelScope.launch {
            try {
                val video = maker.make(frames, state.title, state.transition, state.stamp, state.rotation, state.evenLight, state.timing, state.corrections) { p ->
                    _uiState.update { it.copy(progress = p) }
                }
                _uiState.update { it.copy(progress = null, video = video) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { // MediaCodec lancia IllegalStateException e CodecException, oltre a IOException
                Log.w("VideoViewModel", "video non riuscito", e)
                _uiState.update { it.copy(progress = null, failed = true) }
            }
        }
    }

    fun saveToGallery() {
        val state = _uiState.value
        val video = state.video ?: return
        if (state.gallery == GallerySave.SAVING || state.gallery == GallerySave.SAVED) return
        _uiState.update { it.copy(gallery = GallerySave.SAVING) }
        viewModelScope.launch {
            val result = try {
                gallery.save(video)
                GallerySave.SAVED
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { // MediaStore lancia IOException, ma anche IllegalState/IllegalArgumentException
                Log.w("VideoViewModel", "salvataggio nella galleria non riuscito", e)
                GallerySave.FAILED
            }
            // Nel frattempo può aver cambiato transizione: l'esito vale solo per quel video.
            _uiState.update { if (it.video == video) it.copy(gallery = result) else it }
        }
    }
}

@Composable
fun rememberVideoViewModel(paintingId: Long): VideoViewModel {
    val app = LocalContext.current.applicationContext as PaintLapseApp
    return viewModel(
        factory = viewModelFactory {
            initializer {
                VideoViewModel(
                    paintingId, app.container.paintingRepository, app.container.videoMaker, app.container.videoGallery,
                    app.container.dateStampStore, app.container.timingStore, app.container.correctionsStore, app.container.trueLight, app.filesDir, alignmentRunning(app),
                )
            }
        },
    )
}
