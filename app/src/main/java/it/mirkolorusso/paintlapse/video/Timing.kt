package it.mirkolorusso.paintlapse.video

import android.content.Context
import androidx.core.content.edit

/** Quanto scorre in fretta il video. */
enum class Pace { SLOW, NORMAL, FAST, CUSTOM }

/** [photo] e [fade], in decimi di secondo, valgono solo con [Pace.CUSTOM]: quanto resta ferma una foto e quanto dura una dissolvenza. */
data class Timing(val pace: Pace = Pace.NORMAL, val photo: Int = 4, val fade: Int = 4) {
    companion object {
        /** Sotto i due decimi, foto con luci diverse farebbero lampeggiare lo schermo. */
        val PHOTO_RANGE = 2..30
        val FADE_RANGE = 2..20
    }
}

/** Ricorda il ritmo per i video successivi. */
class TimingStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): Timing {
        val default = Timing()
        return Timing(
            pace = prefs.getString(PACE, null)?.let { saved -> Pace.entries.find { it.name == saved } } ?: default.pace,
            photo = prefs.getInt(PHOTO, default.photo).coerceIn(Timing.PHOTO_RANGE),
            fade = prefs.getInt(FADE, default.fade).coerceIn(Timing.FADE_RANGE),
        )
    }

    fun save(timing: Timing) = prefs.edit {
        putString(PACE, timing.pace.name)
        putInt(PHOTO, timing.photo)
        putInt(FADE, timing.fade)
    }

    companion object {
        const val PREFS_NAME = "ritmo-video"
        private const val PACE = "ritmo"
        private const val PHOTO = "foto"
        private const val FADE = "dissolvenza"
    }
}
