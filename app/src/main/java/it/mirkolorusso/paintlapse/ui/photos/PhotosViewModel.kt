package it.mirkolorusso.paintlapse.ui.photos

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.mirkolorusso.paintlapse.PaintLapseApp
import it.mirkolorusso.paintlapse.data.AlignmentStatus
import it.mirkolorusso.paintlapse.data.PaintingRepository
import it.mirkolorusso.paintlapse.data.alignmentStatus
import it.mirkolorusso.paintlapse.data.canKeepCut
import java.io.File
import java.time.Instant
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Una foto da mostrare: l'originale, il fotogramma raddrizzato se c'è, e quando è stata scattata. */
data class PhotoItem(
    val sessionId: Long,
    val original: File,
    val aligned: File?,
    val status: AlignmentStatus,
    val takenAt: Instant,
    /** Fuori dal video solo perché manca un pezzo di tela. */
    val canKeepCut: Boolean,
    /** La foto a cui si allineano tutte le altre. */
    val isReference: Boolean,
)

data class PhotosUiState(
    val title: String = "",
    /** Dalla più vecchia alla più recente; null finché il database non risponde. */
    val photos: List<PhotoItem>? = null,
    /** La tela non è stata riconosciuta: senza bordi non si raddrizza nulla, vanno indicati a mano. */
    val canvasMissing: Boolean = false,
    /** Gradi di cui girare le foto per vederle dritte. */
    val rotation: Int = 0,
)

/** Foto di un quadro in ordine di scatto. Unisce due query osservate in un unico stato per la UI. */
class PhotosViewModel(
    private val paintingId: Long,
    private val repository: PaintingRepository,
    filesDir: File,
    val keepCutShot: (Long) -> Unit,
    val deletePhoto: (Long) -> Unit,
) : ViewModel() {
    val uiState: StateFlow<PhotosUiState> =
        combine(repository.observePainting(paintingId), repository.observeSessions(paintingId)) { painting, sessions ->
            PhotosUiState(
                title = painting?.title.orEmpty(),
                photos = sessions.map { 
                    PhotoItem(it.id, File(filesDir, it.originalPath), it.alignedPath?.let { p -> File(filesDir, p) }, it.alignmentStatus, it.takenAt, it.canKeepCut, it.originalPath == painting?.referencePhotoPath)
                 },
                canvasMissing = painting != null && painting.corners == null && sessions.any { it.alignmentStatus == AlignmentStatus.FAILED },
                rotation = painting?.rotation ?: 0,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PhotosUiState())

    fun rotate() {
        viewModelScope.launch { repository.rotatePainting(paintingId) }
    }
}

@Composable
fun rememberPhotosViewModel(paintingId: Long): PhotosViewModel {
    val app = LocalContext.current.applicationContext as PaintLapseApp
    return viewModel(
        factory = viewModelFactory {
            initializer { PhotosViewModel(paintingId, app.container.paintingRepository, app.filesDir, app.container::keepCutShot, app.container::deletePhoto) }
        },
    )
}
