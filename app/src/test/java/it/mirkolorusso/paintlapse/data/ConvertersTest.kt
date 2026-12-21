package it.mirkolorusso.paintlapse.data

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class ConvertersTest {
    private val c = Converters()

    @Test
    fun instantRoundTripEMillisecondiUtc() {
        assertEquals(1_700_000_000_123L, c.instantToMillis(Instant.ofEpochMilli(1_700_000_000_123L)))
        assertEquals(Instant.ofEpochMilli(5), c.millisToInstant(5))
        assertNull(c.instantToMillis(null))
        assertNull(c.millisToInstant(null))
    }

    // Le stringhe sono scritte a mano: se qualcuno le cambia, i dati già salvati diventano illeggibili.
    @Test
    fun codiciStabiliDegliStati() {
        assertEquals("IN_CORSO", c.statusToCode(PaintingStatus.IN_PROGRESS))
        assertEquals("FINITO", c.statusToCode(PaintingStatus.FINISHED))
        assertEquals(PaintingStatus.IN_PROGRESS, c.codeToStatus("IN_CORSO"))
        assertEquals(PaintingStatus.FINISHED, c.codeToStatus("FINITO"))
    }

    @Test
    fun codiceSconosciutoLanciaEccezione() {
        assertThrows(IllegalArgumentException::class.java) { c.codeToStatus("INVENTATO") }
    }

    @Test
    fun normalizzazioneLuceSoloSeNonBloccatiEntrambi() {
        fun s(ae: Boolean, awb: Boolean) = Session(paintingId = 1, takenAt = Instant.EPOCH, originalPath = "x", aeLocked = ae, awbLocked = awb)
        assertEquals(false, s(true, true).needsLightNormalization)
        assertEquals(true, s(true, false).needsLightNormalization)
        assertEquals(true, s(false, true).needsLightNormalization)
        assertEquals(true, s(false, false).needsLightNormalization)
    }
}
