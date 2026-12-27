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

    /** Finché il controllo non è finito non si sa se la foto appena fatta va bene. */
    @Test
    fun quellaInAttesaNonGuidaSeCeNeUnaBuona() = assertEquals(1L, overlaySession(listOf(session(1, "a", 0.9), session(2)))?.id)

    /** Per esempio dopo un ripristino: nessuna è ancora stata controllata. */
    @Test
    fun seSonoTutteInAttesaUsaLUltima() = assertEquals(2L, overlaySession(listOf(session(1), session(2)))?.id)

    @Test
    fun unaFotoEsclusaDalVideoNonGuidaMai() = assertNull(overlaySession(listOf(session(1, score = 0.0), session(2, score = 0.0))))

    /** È nel video perché l'ha voluta lei, ma la tela è tagliata: l'inquadratura non è da ripetere. */
    @Test
    fun quellaTagliataTenutaNonGuidaSeCeNeUnaIntera() =
        assertEquals(1L, overlaySession(listOf(session(1, "a", 0.9), session(2, "b", 0.9).copy(keepCut = true)))?.id)

    @Test
    fun meglioTagliataCheNiente() = assertEquals(2L, overlaySession(listOf(session(1, score = 0.0), session(2, "b", 0.9).copy(keepCut = true)))?.id)

    @Test
    fun nessunoScatto() = assertNull(overlaySession(emptyList()))
}
