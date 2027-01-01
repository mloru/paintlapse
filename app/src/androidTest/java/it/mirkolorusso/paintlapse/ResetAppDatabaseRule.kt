package it.mirkolorusso.paintlapse

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.test.core.app.ApplicationProvider
import it.mirkolorusso.paintlapse.photo.ShotFiles
import it.mirkolorusso.paintlapse.ui.camera.OverlaySettingsStore
import it.mirkolorusso.paintlapse.video.CorrectionsStore
import it.mirkolorusso.paintlapse.video.DateStamp
import it.mirkolorusso.paintlapse.video.Timing
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/**
 * ATTENZIONE: svuota il database REALE dell'app (`clearAllTables`) e le sue foto (`filesDir/paintings/`, `cacheDir/scatti/`), le preferenze dell'overlay e dell'aspetto dei video
 * prima del test, e opzionalmente vi crea un quadro. Cancella i dati veri di chi usa quell'installazione. Per questo:
 * - i test strumentati girano solo su emulatore o dispositivi di sviluppo (`verifica.sh` rifiuta gli altri);
 * - la regola fallisce se l'app non è una build debuggable (release e staging non hanno test strumentati, ma
 *   se qualcuno ne lanciasse uno a mano su quelle build, nessun dato viene toccato).
 * Va messa per prima nella catena di regole (prima dell'avvio dell'Activity).
 */
class ResetAppDatabaseRule(private val seedTitle: String? = null) : TestRule {
    /** Id del quadro creato da [seedTitle], se richiesto. */
    var seededId: Long = 0
        private set

    override fun apply(base: Statement, description: Description) = object : Statement() {
        override fun evaluate() {
            val app = ApplicationProvider.getApplicationContext<Context>() as PaintLapseApp
            check(app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
                "Il test svuota il database dell'app: rifiutato su una build non debuggable"
            }
            app.container.database.clearAllTables()
            File(app.filesDir, ShotFiles.ROOT_DIR).deleteRecursively()
            File(app.cacheDir, ShotFiles.CACHE_DIR).deleteRecursively()
            app.getSharedPreferences(OverlaySettingsStore.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
            app.getSharedPreferences(CorrectionsStore.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
            app.container.dateStampStore.save(DateStamp())
            app.container.timingStore.save(Timing())
            // Niente avviso «aggiornata alla versione X»: come un primo avvio.
            app.container.updateStore.update { it.copy(lastLaunchedVersion = 0) }
            seedTitle?.let { seededId = runBlocking { app.container.paintingRepository.createPainting(it) } }
            base.evaluate()
        }
    }
}
