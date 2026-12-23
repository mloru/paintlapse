package it.mirkolorusso.paintlapse.ui.camera

import it.mirkolorusso.paintlapse.data.Session
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OverlaySessionTest {
    private fun session(id: Long, aligned: String? = null, score: Double? = null) = Session(
        id = id, paintingId = 1, takenAt = Instant.ofEpochSecond(id), originalPath = "$id.jpg", alignedPath = aligned,
        alignmentScore = score, aeLocked = true, awbLocked = true,
    )

    @Test
    fun saltaLeFotoRifiutate() = assertEquals(1L, overlaySession(listOf(session(1, "a", 0.9), session(2, score = 0.0)))?.id)

    @Test
    fun usaAncheQuellaInAttesa() = assertEquals(2L, overlaySession(listOf(session(1, "a", 0.9), session(2)))?.id)

    @Test
    fun seSonoTutteRifiutateUsaLUltima() = assertEquals(2L, overlaySession(listOf(session(1, score = 0.0), session(2, score = 0.0)))?.id)

    @Test
    fun nessunoScatto() = assertNull(overlaySession(emptyList()))
}
