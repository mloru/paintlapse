package it.mirkolorusso.paintlapse.ui.paintings

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import it.mirkolorusso.paintlapse.PaintLapseApp
import it.mirkolorusso.paintlapse.backup.BackupSettings
import it.mirkolorusso.paintlapse.data.PaintingOverview
import it.mirkolorusso.paintlapse.data.PaintingRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Lunghezza massima del titolo di un quadro. */
const val MAX_TITLE_LENGTH = 60

sealed interface PaintingListUiState {
    /** Prima emissione del database non ancora arrivata: evita il lampo dello stato vuoto all'avvio. */
    data object Loading : PaintingListUiState

    data class Loaded(val paintings: List<PaintingOverview>) : PaintingListUiState
}

/**
 * Primi [max] code point della stringa. A differenza di `take` (che conta unità UTF-16) non spezza mai una coppia
 * di surrogati: un emoji al confine resta intero o viene tolto del tutto.
 */
fun String.takeCodePoints(max: Int): String =
    if (codePointCount(0, length) <= max) this else substring(0, offsetByCodePoints(0, max))

/**
 * Titolo da salvare: spazi ai bordi tolti, spazi multipli ridotti a uno, al massimo [MAX_TITLE_LENGTH] caratteri
 * (code point, non unità UTF-16).
 * Se non resta nulla si usa [fallback] (il titolo predefinito «Quadro del …»).
 */
fun normalizeTitle(input: String, fallback: String): String =
    input.trim().replace(Regex("\\s+"), " ").takeCodePoints(MAX_TITLE_LENGTH).trimEnd().ifEmpty { fallback }

/**
 * Stato della lista e creazione di un quadro. Paragone PHP: un controller con stato che interroga il repository
 * (come Eloquent), ma il risultato è «vivo»: ogni modifica al database rimanda alla UI la lista aggiornata.
 */
class PaintingListViewModel(
    private val repository: PaintingRepository,
    val deletePainting: (Long) -> Unit,
    val backupSettings: StateFlow<BackupSettings> = MutableStateFlow(BackupSettings()),
) : ViewModel() {
    val uiState: StateFlow<PaintingListUiState> = repository.observeOverviews()
        .map<List<PaintingOverview>, PaintingListUiState> { PaintingListUiState.Loaded(it) }
        // WhileSubscribed(5 s): la query si ferma quando la lista non è visibile (camera aperta), ma non in una rotazione.
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PaintingListUiState.Loading)

    private val _openCamera = MutableStateFlow<Long?>(null)

    /** Evento «apri la camera di questo quadro», modellato come stato: resta finché la UI non lo consuma. */
    val openCamera: StateFlow<Long?> = _openCamera

    private val _createFailed = MutableStateFlow(false)

    /** Ultima creazione fallita (disco pieno, database in errore…): la UI mostra un messaggio e poi lo consuma. */
    val createFailed: StateFlow<Boolean> = _createFailed

    private var creating = false

    /** Crea il quadro e chiede alla UI di aprirne la camera. Un secondo tocco durante la creazione è ignorato. */
    fun create(input: String, fallbackTitle: String) {
        if (creating) return
        creating = true
        // viewModelScope e non lo scope della composizione: la creazione finisce anche se si ruota lo schermo.
        viewModelScope.launch {
            try {
                _openCamera.value = repository.createPainting(normalizeTitle(input, fallbackTitle))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("PaintingList", "creazione del quadro fallita", e)
                _createFailed.value = true
            } finally {
                creating = false
            }
        }
    }

    /** Un titolo vuoto lascia quello di prima. */
    fun rename(painting: PaintingOverview, input: String) {
        viewModelScope.launch { repository.renamePainting(painting.id, normalizeTitle(input, painting.title)) }
    }

    fun setFinished(id: Long, finished: Boolean) {
        viewModelScope.launch { if (finished) repository.finishPainting(id) else repository.reopenPainting(id) }
    }

    /** La UI ha mostrato il messaggio di errore. */
    fun onCreateFailedShown() {
        _createFailed.value = false
    }

    /** La UI ha navigato: l'evento è consumato (altrimenti una rotazione lo ripeterebbe). */
    fun onCameraOpened() {
        _openCamera.value = null
    }
}

@Composable
fun rememberPaintingListViewModel(): PaintingListViewModel {
    val app = LocalContext.current.applicationContext as PaintLapseApp
    return viewModel(
        factory = viewModelFactory {
            initializer { PaintingListViewModel(app.container.paintingRepository, app.container::deletePainting, app.container.backupStore.settings) }
        },
    )
}
