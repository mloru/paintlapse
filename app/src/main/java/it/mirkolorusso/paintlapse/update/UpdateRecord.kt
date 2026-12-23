package it.mirkolorusso.paintlapse.update

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Ultimo esito **definitivo** di un giro di aggiornamento (gli stati transitori non si registrano). */
enum class UpdateOutcome { NONE, UP_TO_DATE, NEEDS_PERMISSION, NEEDS_USER_ACTION, READY_TO_INSTALL, SCHEDULED, INSTALLED, FAILED }

/**
 * Ciò che si ricorda tra un avvio e l'altro, anche se il processo muore. Paragone PHP: la riga di una tabella
 * `settings` con le chiavi dell'aggiornamento (qui sono `SharedPreferences`).
 */
data class UpdateRecord(
    val outcome: UpdateOutcome = UpdateOutcome.NONE,
    val error: UpdateError? = null,
    /** Versione a cui si riferisce l'esito (quella del manifest), se nota. */
    val versionCode: Long? = null,
    /** Istante (ms dal 1970) dell'ultimo esito registrato. 0 = mai. */
    val at: Long = 0,
    /** Chiave ([dismissKey]) dell'esito di cui lei ha chiuso il banner. */
    val dismissedKey: String? = null,
    /** Ultimo versionCode che l'app ha visto avviarsi: serve a dire «aggiornata alla versione X» una volta. */
    val lastLaunchedVersion: Long = 0,
)

/** Persistenza di [UpdateRecord] in `SharedPreferences`; scrive con `commit()` perché il processo può morire subito dopo. */
class UpdateStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("update_state", Context.MODE_PRIVATE)
    private val _record = MutableStateFlow(read())
    val record: StateFlow<UpdateRecord> = _record.asStateFlow()

    /** Applica [transform] al record corrente e lo salva. Chiamabile da qualunque thread (receiver incluso). */
    @Synchronized
    fun update(transform: (UpdateRecord) -> UpdateRecord) {
        val new = transform(_record.value)
        if (new == _record.value) return
        prefs.edit()
            .putString("outcome", new.outcome.name)
            .putString("error", new.error?.name)
            .putLong("versionCode", new.versionCode ?: -1)
            .putLong("at", new.at)
            .putString("dismissedKey", new.dismissedKey)
            .putLong("lastLaunchedVersion", new.lastLaunchedVersion)
            .commit()
        _record.value = new
    }

    private fun read() = UpdateRecord(
        outcome = prefs.getString("outcome", null)?.let { runCatching { UpdateOutcome.valueOf(it) }.getOrNull() }
            ?: UpdateOutcome.NONE,
        error = prefs.getString("error", null)?.let { runCatching { UpdateError.valueOf(it) }.getOrNull() },
        versionCode = prefs.getLong("versionCode", -1).takeIf { it >= 0 },
        at = prefs.getLong("at", 0),
        dismissedKey = prefs.getString("dismissedKey", null),
        lastLaunchedVersion = prefs.getLong("lastLaunchedVersion", 0),
    )
}
