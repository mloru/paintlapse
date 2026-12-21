package it.mirkolorusso.paintlapse.update

import android.content.Intent

/** Motivo per cui un aggiornamento non è andato a buon fine. La 05 ci mappa i testi in italiano. */
enum class UpdateError(val retryable: Boolean) {
    /** Rete assente, timeout, risposta HTTP non 2xx. Unico caso in cui ha senso riprovare più tardi. */
    NETWORK(retryable = true),
    MANIFEST_INVALID(retryable = false),
    TOO_LARGE(retryable = false),
    HASH_MISMATCH(retryable = false),
    /** L'APK scaricato non è quello atteso: pacchetto, versione o firma diversi. */
    APK_INVALID(retryable = false),
    STORAGE(retryable = false),
    /** L'utente ha annullato la conferma di installazione. */
    ABORTED(retryable = false),
    /** Il sistema (o Auto Blocker di Samsung) ha bloccato l'installazione. */
    BLOCKED(retryable = false),
    INCOMPATIBLE(retryable = false),
    CONFLICT(retryable = false),
    INSTALL_FAILED(retryable = false),
}

/** Stato del motore di aggiornamento, osservabile dalla UI (05). Paragone PHP: un enum con payload. */
sealed interface UpdateState {
    /** Nessun URL del manifest configurato (build senza repository dei rilasci). */
    data object Disabled : UpdateState
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Downloading(val percent: Int) : UpdateState
    data object Installing : UpdateState
    /** L'app non ha ancora il permesso «installa app sconosciute»: l'utente va mandato nelle impostazioni. */
    data object NeedsPermission : UpdateState
    /** Il sistema chiede una conferma all'utente: l'intent va lanciato da un'attività in primo piano. */
    data class NeedsUserAction(val intent: Intent) : UpdateState
    data class Failed(val error: UpdateError, val versionCode: Long?) : UpdateState
    /** Raramente osservabile: l'aggiornamento uccide il processo che lo ha avviato. */
    data object Installed : UpdateState
}
