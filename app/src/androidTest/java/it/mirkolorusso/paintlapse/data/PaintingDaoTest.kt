package it.mirkolorusso.paintlapse.data

import java.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// runBlocking e non runTest: Room lavora su thread veri e il tempo virtuale di runTest farebbe scadere i timeout.
class PaintingDaoTest : DbTestBase() {
    private val dao get() = db.paintingDao()
    private fun t(ms: Long) = Instant.ofEpochMilli(ms)

    @Test
    fun roundTripConCampiNullable() = runBlocking {
        val id = dao.insert(Painting(title = "Fiori", startedAt = t(1000)))
        val p = dao.getById(id)!!
        assertEquals("Fiori", p.title)
        assertEquals(t(1000), p.startedAt)
        assertNull(p.finishedAt)
        assertNull(p.referencePhotoPath)
        assertNull(p.corners)
        assertEquals(PaintingStatus.IN_PROGRESS, p.status)
    }

    @Test
    fun roundTripAngoli() = runBlocking {
        val c = CanvasCorners(0.1, 0.2, 0.9, 0.15, 0.95, 0.85, 0.05, 0.9)
        val id = dao.insert(Painting(title = "A", startedAt = t(1), corners = c))
        assertEquals(c, dao.getById(id)!!.corners)
    }

    @Test
    fun idInesistenteDaNull() = runBlocking { assertNull(dao.getById(999)) }

    @Test
    fun finishImpostaStatoEData() = runBlocking {
        val id = dao.insert(Painting(title = "A", startedAt = t(1)))
        dao.finish(id, t(5000))
        val p = dao.getById(id)!!
        assertEquals(PaintingStatus.FINISHED, p.status)
        assertEquals(t(5000), p.finishedAt)
    }

    @Test
    fun ordinamentoInCorsoPrimaPoiPiuRecenti() = runBlocking {
        val vecchioFinito = dao.insert(Painting(title = "finito vecchio", startedAt = t(1)))
        val corsoVecchio = dao.insert(Painting(title = "corso vecchio", startedAt = t(2)))
        val corsoNuovo = dao.insert(Painting(title = "corso nuovo", startedAt = t(3)))
        val nuovoFinito = dao.insert(Painting(title = "finito nuovo", startedAt = t(4)))
        dao.finish(vecchioFinito, t(10))
        dao.finish(nuovoFinito, t(10))
        val ids = dao.observeAll().first().map { it.id }
        assertEquals(listOf(corsoNuovo, corsoVecchio, nuovoFinito, vecchioFinito), ids)
    }

    @Test
    fun flowRiemetteDopoInsertEUpdate() = runBlocking {
        val emissioni = async { dao.observeAll().take(3).toList() }
        // La prima emissione (lista vuota) arriva prima delle modifiche: aspetto che sia partita.
        kotlinx.coroutines.delay(300)
        val id = dao.insert(Painting(title = "A", startedAt = t(1)))
        kotlinx.coroutines.delay(300)
        dao.finish(id, t(9))
        val r = withTimeout(5000) { emissioni.await() }
        assertEquals(0, r[0].size)
        assertEquals(PaintingStatus.IN_PROGRESS, r[1].single().status)
        assertEquals(PaintingStatus.FINISHED, r[2].single().status)
    }
}
