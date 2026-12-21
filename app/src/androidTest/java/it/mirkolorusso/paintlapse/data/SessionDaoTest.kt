package it.mirkolorusso.paintlapse.data

import android.database.sqlite.SQLiteConstraintException
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class SessionDaoTest : DbTestBase() {
    private fun t(ms: Long) = Instant.ofEpochMilli(ms)
    private fun sessione(paintingId: Long, ms: Long, ae: Boolean = true, awb: Boolean = true) =
        Session(paintingId = paintingId, takenAt = t(ms), originalPath = "p/$ms.jpg", aeLocked = ae, awbLocked = awb)

    private suspend fun nuovoQuadro() = db.paintingDao().insert(Painting(title = "Q", startedAt = t(1)))

    @Test
    fun roundTripCampiENullable() = runBlocking {
        val pid = nuovoQuadro()
        val id = db.sessionDao().insert(sessione(pid, 100, ae = true, awb = false))
        val s = db.sessionDao().observeByPainting(pid).first().single()
        assertEquals(id, s.id)
        assertEquals(true, s.aeLocked)
        assertEquals(false, s.awbLocked)
        assertNull(s.alignedPath)
        assertNull(s.alignmentScore)
        assertNull(s.note)
    }

    @Test
    fun ordinatePerDataELaUltimaERiconosciuta() = runBlocking {
        val pid = nuovoQuadro()
        db.sessionDao().insert(sessione(pid, 300))
        db.sessionDao().insert(sessione(pid, 100))
        db.sessionDao().insert(sessione(pid, 200))
        assertEquals(listOf(100L, 200L, 300L), db.sessionDao().observeByPainting(pid).first().map { it.takenAt.toEpochMilli() })
        assertEquals(t(300), db.sessionDao().getLast(pid)!!.takenAt)
    }

    @Test
    fun ultimaSessioneDiQuadroSenzaSessioniENull() = runBlocking {
        assertNull(db.sessionDao().getLast(nuovoQuadro()))
    }

    @Test
    fun chiaveEsternaViolata() {
        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking { db.sessionDao().insert(sessione(paintingId = 12345, ms = 1)) }
        }
    }

    @Test
    fun cancellareIlQuadroCancellaLeSessioni() = runBlocking {
        val pid = nuovoQuadro()
        db.sessionDao().insert(sessione(pid, 1))
        db.openHelper.writableDatabase.execSQL("DELETE FROM painting WHERE id = $pid")
        assertEquals(0, db.sessionDao().observeByPainting(pid).first().size)
    }
}
