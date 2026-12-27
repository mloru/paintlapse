package it.mirkolorusso.paintlapse.data

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PaintingRepositoryTest : DbTestBase() {
    private val clock = Clock.fixed(Instant.ofEpochMilli(42_000), ZoneOffset.UTC)
    private val repo get() = PaintingRepository(db, clock)

    @Test
    fun creaQuadroInCorsoConDataDelClock() = runBlocking {
        val id = repo.createPainting("Girasoli")
        val p = repo.getPainting(id)!!
        assertEquals(PaintingStatus.IN_PROGRESS, p.status)
        assertEquals(Instant.ofEpochMilli(42_000), p.startedAt)
        assertNull(p.referencePhotoPath)
    }

    @Test
    fun primoScattoDiventaRiferimentoIlSecondoNo() = runBlocking {
        val id = repo.createPainting("A")
        repo.addSession(id, "paintings/$id/1.jpg", aeLocked = true, awbLocked = true)
        assertEquals("paintings/$id/1.jpg", repo.getPainting(id)!!.referencePhotoPath)
        repo.addSession(id, "paintings/$id/2.jpg", aeLocked = true, awbLocked = false)
        assertEquals("paintings/$id/1.jpg", repo.getPainting(id)!!.referencePhotoPath)
        assertEquals(2, repo.observeSessions(id).first().size)
        assertEquals("paintings/$id/2.jpg", repo.lastSession(id)!!.originalPath)
    }

    @Test
    fun finishImpostaStatoEData() = runBlocking {
        val id = repo.createPainting("A")
        repo.finishPainting(id)
        val p = repo.getPainting(id)!!
        assertEquals(PaintingStatus.FINISHED, p.status)
        assertEquals(Instant.ofEpochMilli(42_000), p.finishedAt)
    }

    @Test
    fun dettagliModificabiliELaFineSoloSeFinito() = runBlocking {
        val id = repo.createPainting("A")
        val start = Instant.ofEpochMilli(10_000)
        val end = Instant.ofEpochMilli(30_000)
        val bought = LocalDate.of(2026, 11, 20)
        repo.updateDetails(id, start, end, bought, "https://kit.it/1")
        val inProgress = repo.getPainting(id)!!
        assertEquals(start, inProgress.startedAt)
        assertEquals(bought, inProgress.purchasedOn)
        assertEquals("https://kit.it/1", inProgress.link)
        assertNull("un quadro in corso non ha una fine", inProgress.finishedAt)

        repo.finishPainting(id)
        repo.updateDetails(id, start, end, null, null)
        val finished = repo.getPainting(id)!!
        assertEquals(end, finished.finishedAt)
        assertEquals(PaintingStatus.FINISHED, finished.status)
        assertNull(finished.purchasedOn)
        assertNull(finished.link)
    }

    /** Il telefono decide solo per la prima foto; dopo cambia solo con «Ruota», e torna dritta dopo quattro volte. */
    @Test
    fun rotazione() = runBlocking {
        val repo = PaintingRepository(db)
        val id = repo.createPainting("x")
        suspend fun rotation() = repo.getPainting(id)!!.rotation
        repo.setInitialRotation(id, 270)
        assertEquals(270, rotation())
        repo.addSession(id, "a.jpg", aeLocked = true, awbLocked = true)
        repo.setInitialRotation(id, 90)
        assertEquals(270, rotation())
        repo.rotatePainting(id)
        assertEquals(0, rotation())
        repo.rotatePainting(id)
        assertEquals(90, rotation())
    }
}
