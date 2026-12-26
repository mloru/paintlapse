package it.mirkolorusso.paintlapse.ui.update

import android.content.Intent
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import it.mirkolorusso.paintlapse.R
import it.mirkolorusso.paintlapse.camera.CameraDiagnostics
import it.mirkolorusso.paintlapse.news.News
import it.mirkolorusso.paintlapse.news.Release
import it.mirkolorusso.paintlapse.news.readableReleases
import it.mirkolorusso.paintlapse.news.unseenReleases
import it.mirkolorusso.paintlapse.update.InstalledVersion
import it.mirkolorusso.paintlapse.update.UpdateCoordinator
import it.mirkolorusso.paintlapse.update.UpdateRecord
import it.mirkolorusso.paintlapse.update.UpdateState
import it.mirkolorusso.paintlapse.update.isBusy
import it.mirkolorusso.paintlapse.update.isDismissed
import it.mirkolorusso.paintlapse.update.offeredVersion
import it.mirkolorusso.paintlapse.update.updatedNotice
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class UpdateUiState(
    /** `false` = release senza repository dei rilasci: la schermata lo dice e non offre «Controlla ora». */
    val enabled: Boolean,
    val installed: InstalledVersion,
    /** Istante dell'ultimo esito registrato (0 = mai). */
    val lastCheckAt: Long,
    /** Testo dell'ultimo esito (sempre presente: la schermata lo mostra anche se il banner è chiuso). */
    val message: UpdateMessage,
    /** Banner da mostrare in lista, o `null`. */
    val banner: UpdateMessage?,
    /** Il banner è l'avviso «aggiornata alla versione X» e non un esito. */
    val bannerIsUpdatedNotice: Boolean,
    /** Con l'avviso «aggiornata alla versione X»: che cosa è cambiato dall'ultima versione che ha visto. */
    val news: List<Release>,
    /** Che cosa cambierà con l'aggiornamento da installare; vuoto se non ce n'è uno o se non si sa. */
    val upcoming: List<Release>,
    /** Giro in corso: `Checking`, `Downloading`, `Installing`. */
    val busyState: UpdateState?,
    /** Conferma di sistema da lanciare ora (solo dopo «Installa ora»). */
    val confirmIntent: Intent?,
    /** Riga sulla fotocamera (blocco AE/AWB dichiarato e ultimo ramo usato), in fondo alla schermata. */
    val cameraLine: UpdateMessage,
)

/**
 * Ponte tra [UpdateCoordinator] e la UI: unisce esito persistito e stato del giro in un unico `UpdateUiState`.
 * Paragone PHP: un controller con stato che prepara la «view model» per la Blade.
 */
class UpdateViewModel(
    private val coordinator: UpdateCoordinator,
    private val enabled: Boolean,
    cameraDiagnostics: StateFlow<CameraDiagnostics>,
    private val news: News,
    private val installed: InstalledVersion = coordinator.installedVersion(),
) : ViewModel() {
    private val isSamsung = Build.MANUFACTURER.equals("samsung", ignoreCase = true)

    /** Lei ha toccato «Installa ora»: solo allora una conferma di sistema può essere lanciata (una volta). */
    private val awaitingConfirm = MutableStateFlow(false)

    val uiState: StateFlow<UpdateUiState> =
        combine(coordinator.record, coordinator.state, awaitingConfirm, cameraDiagnostics, ::build)
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                build(coordinator.record.value, coordinator.state.value, false, cameraDiagnostics.value),
            )

    init {
        // L'attesa della conferma finisce con qualunque esito che non sia la conferma stessa.
        viewModelScope.launch {
            coordinator.state.collect { s ->
                if (s !is UpdateState.NeedsUserAction && !isBusy(s)) awaitingConfirm.value = false
            }
        }
    }

    private fun build(record: UpdateRecord, state: UpdateState, awaiting: Boolean, camera: CameraDiagnostics): UpdateUiState {
        val message = updateMessage(record, installed.code, isSamsung)
        val notice = updatedNotice(record, installed.code)
        val banner = when {
            notice -> UpdateMessage(R.string.update_aggiornata_versione, listOf(installed.name))
            message.showInBanner && !isDismissed(record) -> message
            else -> null
        }
        val offered = offeredVersion(record, installed.code).takeIf { message.action != null }
        return UpdateUiState(
            enabled = enabled,
            installed = installed,
            lastCheckAt = record.at,
            message = message,
            banner = banner.takeIf { notice || !isBusy(state) },
            bannerIsUpdatedNotice = notice,
            news = if (notice) unseenReleases(news.all, record.lastLaunchedVersion, installed.code) else emptyList(),
            upcoming = offered?.let { unseenReleases(readableReleases(it.changelog), installed.code, it.code) }.orEmpty(),
            busyState = state.takeIf { isBusy(it) },
            confirmIntent = (state as? UpdateState.NeedsUserAction)?.intent.takeIf { awaiting },
            cameraLine = cameraDiagnosticsLine(camera) { at ->
                DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(at))
            },
        )
    }

    fun checkNow() = coordinator.checkNow()

    fun installNow() {
        awaitingConfirm.value = true
        coordinator.installNow()
    }

    /** L'intent di conferma è stato lanciato: non va rilanciato (rotazione, ricomposizione). */
    fun onConfirmLaunched() {
        awaitingConfirm.value = false
    }

    fun dismissBanner() {
        if (uiState.value.bannerIsUpdatedNotice) coordinator.acknowledgeUpdated(installed.code) else coordinator.dismissBanner()
    }
}
