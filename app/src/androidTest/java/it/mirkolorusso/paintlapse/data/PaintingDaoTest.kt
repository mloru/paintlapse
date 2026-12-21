package it.mirkolorusso.paintlapse.data

import java.time.Instant
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
    fun finishNonRifinisceUnQuadroGiaFinito() = runBlocking {
        val id = dao.insert(Painting(title = "A", startedAt = t(1)))
        dao.finish(id, t(5000))
        dao.finish(id, t(9000))
        assertEquals(t(5000), dao.getById(id)!!.finishedAt)
    }

    @Test
    fun flowRiemetteDopoInsertEUpdate() = runBlocking {
        val emissioni = Channel<List<Painting>>(Channel.UNLIMITED)
        val raccolta = launch { dao.observeAll().collect { emissioni.send(it) } }
        try {
            withTimeout(5000) {
                // Aspetto ogni emissione prima della modifica successiva: niente delay a tempo.
                assertEquals(0, emissioni.receive().size)
                val id = dao.insert(Painting(title = "A", startedAt = t(1)))
                assertEquals(PaintingStatus.IN_PROGRESS, emissioni.receive().single().status)
                dao.finish(id, t(9))
                assertEquals(PaintingStatus.FINISHED, emissioni.receive().single().status)
            }
        } finally {
            raccolta.cancel()
        }
    }

    private fun sessione(paintingId: Long, ms: Long) = Session(
        paintingId = paintingId, takenAt = t(ms), originalPath = "p/$ms.jpg", aeLocked = true, awbLocked = true,
    )

    @Test
    fun overviewConta0ENSessioni() = runBlocking {
        val vuoto = dao.insert(Painting(title = "vuoto", startedAt = t(1)))
        val pieno = dao.insert(Painting(title = "pieno", startedAt = t(2)))
        repeat(3) { db.sessionDao().insert(sessione(pieno, 10L + it)) }
        val per = dao.observeOverviews().first().associateBy { it.id }
        assertEquals(0, per.getValue(vuoto).sessionCount)
        assertEquals(3, per.getValue(pieno).sessionCount)
        assertEquals("pieno", per.getValue(pieno).title)
        assertEquals(t(2), per.getValue(pieno).startedAt)
        assertEquals(PaintingStatus.IN_PROGRESS, per.getValue(pieno).status)
    }

    @Test
    fun overviewStessoOrdinamentoDiObserveAll() = runBlocking {
        val vecchioFinito = dao.insert(Painting(title = "finito vecchio", startedAt = t(1)))
        val corsoVecchio = dao.insert(Painting(title = "corso vecchio", startedAt = t(2)))
        val corsoNuovo = dao.insert(Painting(title = "corso nuovo", startedAt = t(3)))
        dao.finish(vecchioFinito, t(10))
        val overviews = dao.observeOverviews().first()
        assertEquals(listOf(corsoNuovo, corsoVecchio, vecchioFinito), overviews.map { it.id })
        assertEquals(PaintingStatus.FINISHED, overviews.last().status)
        assertEquals(dao.observeAll().first().map { it.id }, overviews.map { it.id })
    }

    @Test
    fun overviewRiemetteDopoAddSession() = runBlocking {
        val id = dao.insert(Painting(title = "A", startedAt = t(1)))
        val emissioni = Channel<List<PaintingOverview>>(Channel.UNLIMITED)
        val raccolta = launch { dao.observeOverviews().collect { emissioni.send(it) } }
        try {
            withTimeout(5000) {
                assertEquals(0, emissioni.receive().single().sessionCount)
                db.sessionDao().insert(sessione(id, 5))
                assertEquals(1, emissioni.receive().single().sessionCount)
            }
        } finally {
            raccolta.cancel()
        }
    }
}
