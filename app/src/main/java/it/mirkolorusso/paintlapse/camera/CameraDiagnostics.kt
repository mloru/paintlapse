package it.mirkolorusso.paintlapse.camera

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Ciò che serve a capire, anche sull'A25 in release e senza cavo, quale ramo usa la fotocamera: cosa dichiara
 * e cosa è successo all'ultimo scatto. `null` = mai osservato.
 */
data class CameraDiagnostics(
    /** `LIMITED`, `FULL`, `LEVEL_3`, `LEGACY`, `EXTERNAL`. */
    val hardwareLevel: String? = null,
    val aeLockAvailable: Boolean? = null,
    val awbLockAvailable: Boolean? = null,
    /** Istante (ms dal 1970) dell'ultimo scatto; 0 = mai. */
    val lastShotAt: Long = 0,
    /** Blocchi **confermati** all'ultimo scatto. */
    val lastAeLocked: Boolean = false,
    val lastAwbLocked: Boolean = false,
)

/** Persistenza di [CameraDiagnostics] in `SharedPreferences` (scrive con `commit()`: il processo può morire subito). */
class CameraDiagnosticsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("camera_diagnostica", Context.MODE_PRIVATE)
    private val _record = MutableStateFlow(read())
    val record: StateFlow<CameraDiagnostics> = _record.asStateFlow()

    @Synchronized
    fun update(transform: (CameraDiagnostics) -> CameraDiagnostics) {
        val new = transform(_record.value)
        if (new == _record.value) return
        prefs.edit()
            .putString("hardwareLevel", new.hardwareLevel)
            .putInt("aeLockAvailable", new.aeLockAvailable.toTriState())
            .putInt("awbLockAvailable", new.awbLockAvailable.toTriState())
            .putLong("lastShotAt", new.lastShotAt)
            .putBoolean("lastAeLocked", new.lastAeLocked)
            .putBoolean("lastAwbLocked", new.lastAwbLocked)
            .commit()
        _record.value = new
    }

    private fun read() = CameraDiagnostics(
        hardwareLevel = prefs.getString("hardwareLevel", null),
        aeLockAvailable = prefs.getInt("aeLockAvailable", -1).fromTriState(),
        awbLockAvailable = prefs.getInt("awbLockAvailable", -1).fromTriState(),
        lastShotAt = prefs.getLong("lastShotAt", 0),
        lastAeLocked = prefs.getBoolean("lastAeLocked", false),
        lastAwbLocked = prefs.getBoolean("lastAwbLocked", false),
    )
}

/** SharedPreferences non ha i booleani nullable: -1 = mai osservato. */
private fun Boolean?.toTriState(): Int = when (this) { null -> -1; false -> 0; true -> 1 }
private fun Int.fromTriState(): Boolean? = when (this) { 0 -> false; 1 -> true; else -> null }
