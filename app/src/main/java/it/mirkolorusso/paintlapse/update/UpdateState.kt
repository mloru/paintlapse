package it.mirkolorusso.paintlapse.update

import android.content.Intent

/** Motivo per cui un aggiornamento non è andato a buon fine. La 05 ci mappa i testi in italiano. */
enum class UpdateError(val retryable: Boolean) {
    /** Rete assente o lenta: nessuna risposta. Con [UNAVAILABLE] e [TIMEOUT] sono i soli casi in cui ha senso riprovare più tardi. */
    NETWORK(retryable = true),
    /** Il server risponde ma non dà il file (HTTP non 2xx, es. 404: versione pubblicata senza file). La rete funziona. */
    UNAVAILABLE(retryable = true),
    /** Il sistema non ha completato l'installazione in tempo (`STATUS_FAILURE_TIMEOUT`, o nessun esito). Riprovabile. */
    TIMEOUT(retryable = true),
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
    data class NeedsUserAction(val intent: Intent, val versionCode: Long? = null) : UpdateState
    /** Installazione programmata per quando l'app non è in primo piano: l'esito arriverà più tardi, anche in un altro processo. */
    data class Scheduled(val versionCode: Long) : UpdateState
    /** L'APK è valido ma non si può programmare l'installazione (primo aggiornamento dopo `adb install`): serve «Installa ora». */
    data class ReadyToInstall(val versionCode: Long) : UpdateState
    data class Failed(val error: UpdateError, val versionCode: Long?) : UpdateState
    /** Raramente osservabile: l'aggiornamento uccide il processo che lo ha avviato. */
    data object Installed : UpdateState
}
