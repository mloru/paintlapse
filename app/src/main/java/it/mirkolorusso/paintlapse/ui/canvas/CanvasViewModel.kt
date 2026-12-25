package it.mirkolorusso.paintlapse.ui.canvas

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.mirkolorusso.paintlapse.PaintLapseApp
import it.mirkolorusso.paintlapse.align.Point2
import it.mirkolorusso.paintlapse.align.Quad
import it.mirkolorusso.paintlapse.align.toQuad
import it.mirkolorusso.paintlapse.data.PaintingRepository
import it.mirkolorusso.paintlapse.photo.PixelSize
import it.mirkolorusso.paintlapse.photo.SAVED_LONG_SIDE
import it.mirkolorusso.paintlapse.photo.decodePhoto
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Se la tela non è stata riconosciuta si parte da un rettangolo centrale. */
private val DEFAULT_QUAD = Quad(Point2(0.15, 0.2), Point2(0.85, 0.2), Point2(0.85, 0.7), Point2(0.15, 0.7))

data class CanvasUiState(
    val photo: ImageBitmap? = null,
    val unreadable: Boolean = false,
    /** Angoli in coordinate 0..1 della foto come si vede, cioè già girata. L'ordine resta quello della foto salvata. */
    val quad: Quad = DEFAULT_QUAD,
    val saving: Boolean = false,
    val saved: Boolean = false,
) {
    /** Lati incrociati o angoli scambiati: non si può raddrizzare. */
    val valid: Boolean get() = quad.isConvex() && quad.area() > 0.02
}

/** Correzione a mano dei quattro angoli della tela sulla foto di riferimento (pipeline, punto 2). */
class CanvasViewModel(
    private val paintingId: Long,
    private val repository: PaintingRepository,
    private val filesDir: File,
    private val requestAlignment: () -> Unit,
) : ViewModel() {
    private val _uiState = MutableStateFlow(CanvasUiState())
    val uiState: StateFlow<CanvasUiState> = _uiState.asStateFlow()
    private var referencePath: String? = null
    private var rotation = 0

    init {
        viewModelScope.launch {
            val painting = repository.getPainting(paintingId)
            val path = painting?.referencePhotoPath
            rotation = painting?.rotation ?: 0
            // Risoluzione piena: la lente d'ingrandimento deve mostrare dettagli veri.
            val photo = path?.let { decodePhoto(File(filesDir, it), PixelSize(SAVED_LONG_SIDE, SAVED_LONG_SIDE), rotation) }
            referencePath = path
            _uiState.update {
                it.copy(photo = photo, unreadable = photo == null, quad = (painting?.corners?.toQuad(1.0, 1.0) ?: DEFAULT_QUAD).turned(rotation))
            }
        }
    }

    /** Sposta l'angolo [index] (0 = alto a sinistra, poi in senso orario). */
    fun moveCorner(index: Int, dx: Double, dy: Double) = _uiState.update { state ->
        val moved = state.quad.points.mapIndexed { i, p ->
            if (i == index) Point2((p.x + dx).coerceIn(0.0, 1.0), (p.y + dy).coerceIn(0.0, 1.0)) else p
        }
        state.copy(quad = Quad(moved[0], moved[1], moved[2], moved[3]))
    }

    fun save() {
        val path = referencePath ?: return
        val state = _uiState.value
        if (!state.valid || state.saving) return
        _uiState.update { it.copy(saving = true) }
        viewModelScope.launch {
            repository.setCanvas(paintingId, path, state.quad.turned(360 - rotation).toCorners(1.0, 1.0))
            Log.i("CanvasViewModel", "bordi corretti a mano, quadro $paintingId")
            requestAlignment()
            _uiState.update { it.copy(saved = true) }
        }
    }
}

@Composable
fun rememberCanvasViewModel(paintingId: Long): CanvasViewModel {
    val app = LocalContext.current.applicationContext as PaintLapseApp
    return viewModel(
        factory = viewModelFactory {
            initializer {
                CanvasViewModel(paintingId, app.container.paintingRepository, app.filesDir, app.container::requestAlignment)
            }
        },
    )
}
