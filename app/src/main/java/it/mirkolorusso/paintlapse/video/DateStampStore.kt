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
            bold = prefs.getBoolean(BOLD, default.bold),
            italic = prefs.getBoolean(ITALIC, default.italic),
            underline = prefs.getBoolean(UNDERLINE, default.underline),
            fill = prefs.getInt(FILL, default.fill),
            outline = prefs.getBoolean(OUTLINE, default.outline),
            outlineColor = prefs.getInt(OUTLINE_COLOR, default.outlineColor),
            position = prefs.choice(POSITION, default.position),
        )
    }

    fun save(stamp: DateStamp) = prefs.edit {
        putBoolean(ENABLED, stamp.enabled)
        putString(FORMAT, stamp.format.name)
        putString(FONT, stamp.font.name)
        putBoolean(BOLD, stamp.bold)
        putBoolean(ITALIC, stamp.italic)
        putBoolean(UNDERLINE, stamp.underline)
        putInt(FILL, stamp.fill)
        putBoolean(OUTLINE, stamp.outline)
        putInt(OUTLINE_COLOR, stamp.outlineColor)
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
        private const val BOLD = "grassetto"
        private const val ITALIC = "corsivo"
        private const val UNDERLINE = "sottolineato"
        private const val FILL = "riempimento"
        private const val OUTLINE = "bordo"
        private const val OUTLINE_COLOR = "colore-bordo"
        private const val POSITION = "posizione"
    }
}
