package it.mirkolorusso.paintlapse.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.opencv.core.Size

class VideoTimelineTest {
    @Test
    fun stopMotionSenzaDissolvenze() = assertEquals(
        listOf(Step(0, 0, 36), Step(1, 0, 12), Step(2, 0, 75)),
        timeline(3, Transition.STOP_MOTION),
    )

    @Test
    fun dissolvenzaConITempiPrevisti() {
        val steps = timeline(3, Transition.DISSOLVE)
        assertEquals(listOf(Step(0, 0, 36), Step(1, 12, 14), Step(2, 12, 75)), steps)
        assertEquals(149, steps.totalFrames())
    }

    @Test
    fun suMisuraUsaITempiScelti() {
        val timing = Timing(Pace.CUSTOM, photo = 10, fade = 5)
        assertEquals(listOf(Step(0, 0, 36), Step(1, 15, 30), Step(2, 15, 75)), timeline(3, Transition.DISSOLVE, timing))
        assertEquals("in stop-motion la dissolvenza non conta", listOf(Step(0, 0, 36), Step(1, 0, 30), Step(2, 0, 75)), timeline(3, Transition.STOP_MOTION, timing))
    }

    /** La prima e l'ultima foto non devono durare meno di quelle in mezzo. */
    @Test
    fun conFotoLungheAncheGliEstremiSiAllungano() =
        assertEquals(listOf(Step(0, 0, 90), Step(1, 0, 90), Step(2, 0, 90)), timeline(3, Transition.STOP_MOTION, Timing(Pace.CUSTOM, photo = 30)))

    /** Con un ritmo già pronto i valori di «Su misura» non contano. */
    @Test
    fun leDurateMostrate() {
        fun secondi(transition: Transition) = listOf(Pace.SLOW, Pace.NORMAL, Pace.FAST).map { videoSeconds(30, transition, Timing(it, photo = 30, fade = 20)) }
        assertEquals(listOf(26, 15, 9), secondi(Transition.STOP_MOTION))
        assertEquals(listOf(52, 28, 17), secondi(Transition.DISSOLVE))
    }

    @Test
    fun conUnaFotoNonSiPuo() {
        assertThrows(IllegalArgumentException::class.java) { timeline(1, Transition.DISSOLVE) }
    }

    @Test
    fun smoothstepMorbidoAgliEstremi() {
        assertEquals(0.0, smoothstep(0.0), 0.0)
        assertEquals(0.5, smoothstep(0.5), 1e-9)
        assertEquals(1.0, smoothstep(2.0), 0.0)
        assertTrue(smoothstep(0.1) < 0.1)
    }

    @Test
    fun larghezzaMultiplaDi16() = assertEquals(Size(1360.0, 1080.0), videoSize(Size(1354.0, 1080.0)))

    @Test
    fun nomeDelFile() {
        assertEquals("L-estate-di-Zoë", videoName("L'estate di Zoë!"))
        assertEquals("quadro", videoName("../"))
    }
}
