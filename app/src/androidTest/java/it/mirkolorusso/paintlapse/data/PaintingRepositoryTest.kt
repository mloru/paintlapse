package it.mirkolorusso.paintlapse.data

import java.time.Clock
import java.time.Instant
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
}
