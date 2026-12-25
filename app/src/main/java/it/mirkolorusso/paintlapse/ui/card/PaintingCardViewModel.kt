package it.mirkolorusso.paintlapse.ui.card

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.mirkolorusso.paintlapse.PaintLapseApp
import it.mirkolorusso.paintlapse.card.ColorShare
import it.mirkolorusso.paintlapse.card.Postcard
import it.mirkolorusso.paintlapse.card.PostcardMaker
import it.mirkolorusso.paintlapse.card.paletteOf
import it.mirkolorusso.paintlapse.data.PaintingRepository
import it.mirkolorusso.paintlapse.data.PaintingStatus
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PaintingCardUiState(
    /** False finché il database non risponde. */
    val loaded: Boolean = false,
    val title: String = "",
    val startedAt: Instant? = null,
    val finishedAt: Instant? = null,
    val purchasedOn: LocalDate? = null,
    /** Pagina del kit, solo se è un indirizzo web valido. */
    val link: String? = null,
    val sessions: Int = 0,
    /** Prima foto raddrizzata; null se ce n'è una sola: non c'è niente da confrontare. */
    val before: File? = null,
    val after: File? = null,
    /** Gradi di cui girare le foto per vederle dritte. */
    val rotation: Int = 0,
    /** Vuota mentre si calcola e finché la tela è quasi tutta bianca. */
    val colors: List<ColorShare> = emptyList(),
    val makingPostcard: Boolean = false,
    val postcardFailed: Boolean = false,
    /** Pronta: la schermata apre la condivisione e poi avvisa con `onPostcardShared`. */
    val postcard: File? = null,
)

/** Raccoglie in un posto solo la storia di un quadro. Colori e cartolina si calcolano sul telefono, al momento. */
@OptIn(ExperimentalCoroutinesApi::class) // mapLatest
class PaintingCardViewModel(
    private val paintingId: Long,
    private val repository: PaintingRepository,
    private val postcards: PostcardMaker,
    filesDir: File,
) : ViewModel() {
    private val _uiState = MutableStateFlow(PaintingCardUiState())
    val uiState: StateFlow<PaintingCardUiState> = _uiState.asStateFlow()

    /** Quello da cui dipendono i colori: si ricalcolano solo se cambia. */
    private data class PaletteSource(val now: File, val blank: File?)

    init {
        viewModelScope.launch {
            combine(repository.observePainting(paintingId), repository.observeSessions(paintingId)) { painting, sessions ->
                val frames = sessions.mapNotNull { s -> s.alignedPath?.let { File(filesDir, it) } }
                _uiState.update {
                    it.copy(
                        loaded = painting != null,
                        title = painting?.title.orEmpty(),
                        startedAt = painting?.startedAt,
                        finishedAt = painting?.finishedAt,
                        purchasedOn = painting?.purchasedOn,
                        link = painting?.link?.let(::findLink),
                        sessions = sessions.size,
                        before = frames.firstOrNull()?.takeIf { frames.size > 1 },
                        after = frames.lastOrNull(),
                        rotation = painting?.rotation ?: 0,
                    )
                }
                val inProgress = painting?.status == PaintingStatus.IN_PROGRESS
                frames.lastOrNull()?.let { PaletteSource(it, blank = frames.first().takeIf { inProgress && frames.size > 1 }) }
            }.distinctUntilChanged().mapLatest { it?.let { source -> colorsOf(source) }.orEmpty() }
                .collect { colors -> _uiState.update { it.copy(colors = colors) } }
        }
    }

    private suspend fun colorsOf(source: PaletteSource): List<ColorShare> = withContext(Dispatchers.Default) {
        try {
            paletteOf(source.now, source.blank)
        } catch (e: IOException) {
            Log.w(TAG, "colori non calcolati", e)
            emptyList()
        }
    }

    /** [dates]: già scritte come vanno lette, ci pensa la schermata. */
    fun makePostcard(dates: String) {
        val state = _uiState.value
        val photo = state.after ?: return
        if (state.makingPostcard) return
        _uiState.update { it.copy(makingPostcard = true, postcardFailed = false) }
        viewModelScope.launch {
            val file = try {
                postcards.make(Postcard(state.title, dates, photo, state.colors, state.rotation))
            } catch (e: IOException) {
                Log.w(TAG, "cartolina non riuscita", e)
                null
            }
            _uiState.update { it.copy(makingPostcard = false, postcard = file, postcardFailed = file == null) }
        }
    }

    fun saveDetails(details: PaintingDetails, zone: ZoneId) {
        val state = _uiState.value
        val startedAt = state.startedAt ?: return
        viewModelScope.launch {
            repository.updateDetails(
                paintingId,
                startedAt = startedAt.moveTo(details.started, zone),
                finishedAt = details.finished?.let { state.finishedAt?.moveTo(it, zone) },
                purchasedOn = details.purchased,
                link = details.link,
            )
        }
    }

    fun onPostcardShared() = _uiState.update { it.copy(postcard = null) }

    private companion object {
        const val TAG = "PaintingCard"
    }
}

@Composable
fun rememberPaintingCardViewModel(paintingId: Long): PaintingCardViewModel {
    val app = LocalContext.current.applicationContext as PaintLapseApp
    return viewModel(
        factory = viewModelFactory {
            initializer { PaintingCardViewModel(paintingId, app.container.paintingRepository, app.container.postcardMaker, app.filesDir) }
        },
    )
}
