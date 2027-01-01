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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Garantisce che un database già sul telefono (schema 1.json) si apra con il codice attuale senza perdere dati.
 *
 * Il guardiano contro "entità cambiata senza alzare la versione" è [identityHashCongelatoPerVersione]: l'identity hash
 * di ogni versione è scritto qui a mano, e va confrontato con quello che Room salva in `room_master_table`. NON basta
 * `createDatabase(NAME, 1)`: legge `1.json`, che la build rigenera da solo a partire dalle entità.
 *
 * Modello per la v2 (quando servirà):
 *   1. aggiungi a [IDENTITY_HASH] la riga `2 to "<identityHash di 2.json>"` (la 1 non si tocca mai);
 *   2. se l'AutoMigration ha una `spec`, l'helper va creato così:
 *      MigrationTestHelper(instr, AppDatabase::class.java, listOf(MiaSpec()))
 *   3. helper.createDatabase(NAME, 1).use { /* righe di prova con execSQL */ }
 *      helper.runMigrationsAndValidate(NAME, 2, true, /* Migration, se non è AutoMigration */)
 *   4. riapri con AppDatabase.build(...) e leggi i dati tramite i DAO, come fa il test sotto.
 */
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    private companion object {
        const val NAME = "migration-test.db"

        /** Identity hash congelato per versione (da `app/schemas/.../N.json`). Una versione già rilasciata non cambia mai. */
        val IDENTITY_HASH = mapOf(
            1 to "c5b04a363813708a11a77c55bd5618d2",
            2 to "0338ab02a63cc28f2ec72b8ad37c70b9",
            3 to "7e35724f2f0153f519c27c2732e1af87",
            4 to "da89f4e16f2149ebb433cd4abb02ef3a",
            5 to "7a174e1a17ecef1bdef5b99affbfc6ba",
        )
    }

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
            assertTrue(s.aeLocked)
            assertFalse(s.awbLocked)
            assertFalse(s.keepCut)
            assertEquals(null, s.visibleShare)
        } finally {
            db.close()
        }
    }

    /** Lo schema ottenuto migrando deve essere identico a quello creato da zero. */
    @Test
    fun migrazioniValideDallaPrimaVersione() {
        helper.createDatabase(NAME, 1).close()
        helper.runMigrationsAndValidate(NAME, 2, true).close()
        helper.runMigrationsAndValidate(NAME, 3, true).close()
        helper.runMigrationsAndValidate(NAME, 4, true).close()
        helper.runMigrationsAndValidate(NAME, 5, true).close()
    }

    /** Dalla versione che lei ha sul telefono (1.3.1): quadro e foto restano, le colonne nuove sono vuote. */
    @Test
    fun databaseV2ConDatiConservaTutto() = runBlocking {
        helper.createDatabase(NAME, 2).use { d ->
            d.execSQL("INSERT INTO painting (id, title, started_at, status, reference_photo_path) VALUES (7, 'Il suo quadro', 1000, 'IN_CORSO', 'a.jpg')")
            d.execSQL("INSERT INTO session (id, painting_id, taken_at, original_path, ae_locked, awb_locked, keep_cut) VALUES (3, 7, 1500, 'a.jpg', 1, 1, 1)")
        }
        helper.runMigrationsAndValidate(NAME, 3, true).close()
        val db = AppDatabase.build(ApplicationProvider.getApplicationContext(), NAME)
        try {
            assertEquals(Painting(7, "Il suo quadro", Instant.ofEpochMilli(1000), referencePhotoPath = "a.jpg"), db.paintingDao().getById(7))
            assertTrue(db.sessionDao().observeByPainting(7).first().single().keepCut)
        } finally {
            db.close()
        }
    }

    /** Dalla 1.4.0: date e link restano, le foto già fatte partono non girate. */
    @Test
    fun databaseV3ConDatiConservaTutto() = runBlocking {
        helper.createDatabase(NAME, 3).use { d ->
            d.execSQL("INSERT INTO painting (id, title, started_at, status, reference_photo_path, purchased_on, link) VALUES (7, 'Il suo quadro', 1000, 'IN_CORSO', 'a.jpg', 20780, 'https://kit.example')")
        }
        helper.runMigrationsAndValidate(NAME, 4, true).close()
        val db = AppDatabase.build(ApplicationProvider.getApplicationContext(), NAME)
        try {
            val expected = Painting(
                7, "Il suo quadro", Instant.ofEpochMilli(1000), referencePhotoPath = "a.jpg",
                purchasedOn = java.time.LocalDate.ofEpochDay(20_780), link = "https://kit.example", rotation = 0,
            )
            assertEquals(expected, db.paintingDao().getById(7))
        } finally {
            db.close()
        }
    }

    /** Dalla 1.7.0, quella che lei ha adesso: quadro e foto restano identici, e le foto partono «come le altre». */
    @Test
    fun databaseV4ConDatiConservaTutto() = runBlocking {
        helper.createDatabase(NAME, 4).use { d ->
            d.execSQL("INSERT INTO painting (id, title, started_at, status, reference_photo_path, rotation) VALUES (7, 'Il suo quadro', 1000, 'IN_CORSO', 'a.jpg', 270)")
            d.execSQL(
                "INSERT INTO session (id, painting_id, taken_at, original_path, aligned_path, alignment_score, note, ae_locked, awb_locked, keep_cut) " +
                    "VALUES (3, 7, 1500, 'a.jpg', 'b.jpg', 0.9, 'nota', 1, 0, 1)",
            )
        }
        helper.runMigrationsAndValidate(NAME, 5, true).close()
        val db = AppDatabase.build(ApplicationProvider.getApplicationContext(), NAME)
        try {
            assertEquals(Painting(7, "Il suo quadro", Instant.ofEpochMilli(1000), referencePhotoPath = "a.jpg", rotation = 270), db.paintingDao().getById(7))
            val expected = Session(3, 7, Instant.ofEpochMilli(1500), "a.jpg", "b.jpg", 0.9, "nota", aeLocked = true, awbLocked = false, keepCut = true, corrections = null)
            assertEquals(expected, db.sessionDao().getById(3))
            db.sessionDao().setCorrections(3, 0, 2, 4)
            assertEquals(expected.copy(corrections = PhotoCorrections(0, 2, 4)), db.sessionDao().getById(3))
            db.sessionDao().resetCorrections(7)
            assertEquals(expected, db.sessionDao().getById(3))
        } finally {
            db.close()
        }
    }

    @Test
    fun identityHashCongelatoPerVersione() {
        val db = AppDatabase.build(ApplicationProvider.getApplicationContext(), NAME)
        try {
            val sqlite = db.openHelper.writableDatabase // forza la creazione/apertura
            val versione = sqlite.version
            val atteso = IDENTITY_HASH[versione]
            assertTrue("manca l'identity hash congelato per la versione $versione: aggiungilo a IDENTITY_HASH", atteso != null)
            val reale = sqlite.query("SELECT identity_hash FROM room_master_table").use { c ->
                c.moveToFirst()
                c.getString(0)
            }
            assertEquals(
                "lo schema è cambiato senza alzare la versione ($versione): alza version e scrivi la migrazione",
                atteso,
                reale,
            )
        } finally {
            db.close()
        }
    }
}
