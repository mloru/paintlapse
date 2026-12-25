package it.mirkolorusso.paintlapse.video

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/** Ricorda l'aspetto della data per i video successivi. */
class DateStampStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): DateStamp {
        val default = DateStamp()
        return DateStamp(
            enabled = prefs.getBoolean(ENABLED, default.enabled),
            format = prefs.choice(FORMAT, default.format),
            font = prefs.choice(FONT, default.font),
            style = prefs.choice(STYLE, default.style),
            color = prefs.choice(COLOR, default.color),
            position = prefs.choice(POSITION, default.position),
        )
    }

    fun save(stamp: DateStamp) = prefs.edit {
        putBoolean(ENABLED, stamp.enabled)
        putString(FORMAT, stamp.format.name)
        putString(FONT, stamp.font.name)
        putString(STYLE, stamp.style.name)
        putString(COLOR, stamp.color.name)
        putString(POSITION, stamp.position.name)
    }

    /** Una scelta che non esiste più (tolta in una versione successiva) torna a quella iniziale. */
    private inline fun <reified T : Enum<T>> SharedPreferences.choice(key: String, default: T): T =
        getString(key, null)?.let { saved -> enumValues<T>().find { it.name == saved } } ?: default

    companion object {
        const val PREFS_NAME = "data-video"
        private const val ENABLED = "attiva"
        private const val FORMAT = "formato"
        private const val FONT = "carattere"
        private const val STYLE = "stile"
        private const val COLOR = "colore"
        private const val POSITION = "posizione"
    }
}
