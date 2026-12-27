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
