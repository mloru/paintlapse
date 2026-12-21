package it.mirkolorusso.paintlapse.data

import android.content.Context
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/**
 * Garantisce che un database già sul telefono (schema 1.json) si apra con il codice attuale senza perdere dati.
 * Fallisce se qualcuno cambia un'entità senza alzare la versione e scrivere la migrazione.
 *
 * Modello per la v2 (quando servirà):
 *   helper.createDatabase(NAME, 1).use { /* righe di prova con execSQL */ }
 *   helper.runMigrationsAndValidate(NAME, 2, true, /* Migration, se non è AutoMigration */)
 */
class MigrationTest {
    private val NAME = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @After
    fun pulisci() {
        ApplicationProvider.getApplicationContext<Context>().deleteDatabase(NAME)
    }

    @Test
    fun databaseV1ConDatiSiApreEConservaTutto() = runBlocking {
        helper.createDatabase(NAME, 1).use { d ->
            d.execSQL(
                "INSERT INTO painting (id, title, started_at, finished_at, status, reference_photo_path, " +
                    "corner_tl_x, corner_tl_y, corner_tr_x, corner_tr_y, corner_br_x, corner_br_y, corner_bl_x, corner_bl_y) " +
                    "VALUES (7, 'Vecchio quadro', 1000, 2000, 'FINITO', 'paintings/7/1.jpg', 0.1, 0.2, 0.9, 0.2, 0.9, 0.8, 0.1, 0.8)",
            )
            d.execSQL(
                "INSERT INTO session (id, painting_id, taken_at, original_path, aligned_path, alignment_score, note, ae_locked, awb_locked) " +
                    "VALUES (3, 7, 1500, 'paintings/7/1.jpg', NULL, 0.93, 'prima', 1, 0)",
            )
        }
        // Riapertura con la configurazione di produzione (stesso AppDatabase.build dell'app).
        val db = AppDatabase.build(ApplicationProvider.getApplicationContext(), NAME)
        try {
            val p = db.paintingDao().getById(7)!!
            assertEquals("Vecchio quadro", p.title)
            assertEquals(PaintingStatus.FINISHED, p.status)
            assertEquals(Instant.ofEpochMilli(2000), p.finishedAt)
            assertEquals(CanvasCorners(0.1, 0.2, 0.9, 0.2, 0.9, 0.8, 0.1, 0.8), p.corners)
            val s = db.sessionDao().observeByPainting(7).first().single()
            assertEquals(0.93, s.alignmentScore!!, 0.0)
            assertEquals(true, s.aeLocked)
            assertEquals(false, s.awbLocked)
        } finally {
            db.close()
        }
    }
}
