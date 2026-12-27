package it.mirkolorusso.paintlapse.backup

import android.content.Context
import androidx.core.content.edit
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Impostazioni ed esito della copia. [folder] null = mai configurata. */
data class BackupSettings(val folder: String? = null, val lastAt: Long = 0, val failed: Boolean = false)

class BackupStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(BackupSettings(prefs.getString(FOLDER, null), prefs.getLong(LAST_AT, 0), prefs.getBoolean(FAILED, false)))
    val settings: StateFlow<BackupSettings> = _settings

    /** Identificativo di questa installazione. Disinstallando si perde, ed è voluto: la copia di prima risulterà «di un'altra». */
    val ownId: String
        get() = prefs.getString(OWN_ID, null) ?: UUID.randomUUID().toString().also { prefs.edit(commit = true) { putString(OWN_ID, it) } }

    /** Usa [folder]; con [backupId] si prosegue la copia appena ripristinata. */
    fun adopt(folder: String, backupId: String = ownId) {
        prefs.edit(commit = true) { putString(OWN_ID, backupId) }
        save(BackupSettings(folder))
    }

    fun onResult(succeededAt: Long?) {
        val current = _settings.value
        save(if (succeededAt != null) current.copy(lastAt = succeededAt, failed = false) else current.copy(failed = true))
    }

    private fun save(new: BackupSettings) {
        prefs.edit(commit = true) { putString(FOLDER, new.folder).putLong(LAST_AT, new.lastAt).putBoolean(FAILED, new.failed) }
        _settings.value = new
    }

    companion object {
        const val PREFS_NAME = "copia"
        private const val OWN_ID = "id"
        private const val FOLDER = "cartella"
        private const val LAST_AT = "ultima"
        private const val FAILED = "fallita"
    }
}
