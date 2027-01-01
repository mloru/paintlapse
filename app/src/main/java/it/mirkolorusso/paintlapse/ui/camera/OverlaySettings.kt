package it.mirkolorusso.paintlapse.ui.camera

import android.content.Context

/** Opacità iniziale dell'overlay (pipeline: feature 1, 40%). */
const val DEFAULT_OVERLAY_OPACITY = 0.4f

/**
 * Opacità dell'overlay, contorno della tela e consigli accesi o spenti, ricordati tra le sessioni in `SharedPreferences`. Uguali per tutta l'app: è
 * un'abitudine di chi scatta, non una proprietà del quadro. Paragone PHP: una riga in una tabella `settings`.
 * Usa `apply()` (asincrono): se il processo muore subito si perde al più l'ultimo ritocco, e va bene.
 */
class OverlaySettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var opacity: Float
        get() = prefs.getFloat(KEY_OPACITY, DEFAULT_OVERLAY_OPACITY).coerceIn(0f, 1f)
        set(value) {
            prefs.edit().putFloat(KEY_OPACITY, value.coerceIn(0f, 1f)).apply()
        }

    /** Il contorno della tela che si aggancia alla foto precedente, con il colpetto. */
    var snap: Boolean
        get() = prefs.getBoolean(KEY_SNAP, true)
        set(value) {
            prefs.edit().putBoolean(KEY_SNAP, value).apply()
        }

    /** I consigli su luce, ombre e riflessi sopra l'anteprima. */
    var tips: Boolean
        get() = prefs.getBoolean(KEY_TIPS, true)
        set(value) {
            prefs.edit().putBoolean(KEY_TIPS, value).apply()
        }

    companion object {
        const val PREFS_NAME = "overlay"
        private const val KEY_OPACITY = "opacity"
        private const val KEY_SNAP = "snap"
        private const val KEY_TIPS = "tips"
    }
}
