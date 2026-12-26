package it.mirkolorusso.paintlapse.ui.update

import androidx.annotation.StringRes
import it.mirkolorusso.paintlapse.R
import it.mirkolorusso.paintlapse.update.UpdateError
import it.mirkolorusso.paintlapse.update.UpdateOutcome
import it.mirkolorusso.paintlapse.update.UpdateRecord
import it.mirkolorusso.paintlapse.update.isStale

/** Cosa può fare lei davanti a un esito. */
enum class UpdateAction(@param:StringRes val label: Int) {
    OPEN_SETTINGS(R.string.update_azione_impostazioni),
    INSTALL_NOW(R.string.update_azione_installa_ora),
    RETRY(R.string.update_azione_riprova),
}

/**
 * Testo (risorsa + argomenti), azione e visibilità nel banner di un esito. Funzione pura: la UI si limita a mostrarlo.
 * Paragone PHP: un array di traduzione `['key' => 'update.pronta', 'params' => [...]]`.
 */
data class UpdateMessage(
    @param:StringRes val text: Int,
    val args: List<Any> = emptyList(),
    val action: UpdateAction? = null,
    /** `false` per gli esiti che si vedono solo nella schermata «Aggiornamenti» (nessuna insistenza). */
    val showInBanner: Boolean = false,
)

/** Il messaggio per l'ultimo esito registrato. [installedVersionCode] serve a scartare esiti già superati. */
fun updateMessage(record: UpdateRecord, installedVersionCode: Long, isSamsung: Boolean): UpdateMessage {
    val stale = record.outcome in PENDING_OR_FAILED && isStale(record, installedVersionCode)
    return when (if (stale) UpdateOutcome.UP_TO_DATE else record.outcome) {
        UpdateOutcome.NONE -> UpdateMessage(R.string.update_mai_controllato)
        UpdateOutcome.UP_TO_DATE -> UpdateMessage(R.string.update_aggiornata)
        UpdateOutcome.INSTALLED -> UpdateMessage(R.string.update_installata)
        UpdateOutcome.NEEDS_PERMISSION ->
            UpdateMessage(R.string.update_serve_permesso, action = UpdateAction.OPEN_SETTINGS, showInBanner = true)
        UpdateOutcome.NEEDS_USER_ACTION, UpdateOutcome.READY_TO_INSTALL ->
            UpdateMessage(R.string.update_pronta, action = UpdateAction.INSTALL_NOW, showInBanner = true)
        UpdateOutcome.SCHEDULED -> 
            UpdateMessage(R.string.update_programmata, action = UpdateAction.INSTALL_NOW, showInBanner = true)
        UpdateOutcome.FAILED -> failureMessage(record.error, isSamsung)
    }
}

private val PENDING_OR_FAILED = setOf(
    UpdateOutcome.NEEDS_USER_ACTION, UpdateOutcome.READY_TO_INSTALL, UpdateOutcome.SCHEDULED, UpdateOutcome.FAILED,
)

private fun failureMessage(error: UpdateError?, isSamsung: Boolean): UpdateMessage = when (error) {
    // Conferma annullata: niente rimprovero, è di nuovo «pronta».
    UpdateError.ABORTED -> UpdateMessage(R.string.update_pronta, action = UpdateAction.INSTALL_NOW, showInBanner = true)
    UpdateError.BLOCKED -> UpdateMessage(
        if (isSamsung) R.string.update_bloccata_samsung else R.string.update_bloccata,
        action = UpdateAction.RETRY, showInBanner = true,
    )
    UpdateError.STORAGE -> UpdateMessage(R.string.update_spazio, action = UpdateAction.RETRY, showInBanner = true)
    // Riprovabili: il worker ci pensa da solo, niente banner.
    UpdateError.NETWORK, UpdateError.TIMEOUT -> UpdateMessage(R.string.update_riprovera)
    UpdateError.UNAVAILABLE -> UpdateMessage(R.string.update_non_disponibile)
    // Il resto non lo può sistemare lei: si dice a chi rivolgersi, col codice.
    UpdateError.MANIFEST_INVALID, UpdateError.TOO_LARGE, UpdateError.HASH_MISMATCH, UpdateError.APK_INVALID,
    UpdateError.INCOMPATIBLE, UpdateError.CONFLICT, UpdateError.INSTALL_FAILED, null ->
        UpdateMessage(R.string.update_errore_generico, args = listOf(ResArg(R.string.update_contatto), error?.name ?: "?"), showInBanner = true)
}

/** Argomento che è a sua volta una risorsa di testo (la UI la risolve: le risorse non si leggono in un test JVM). */
data class ResArg(@param:StringRes val id: Int)
