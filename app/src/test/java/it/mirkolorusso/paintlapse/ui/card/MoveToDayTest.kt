package it.mirkolorusso.paintlapse.ui.card

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class MoveToDayTest {
    private val rome = ZoneId.of("Europe/Rome")

    @Test
    fun `stesso giorno italiano, l'ora resta`() {
        val night = Instant.parse("2026-12-02T23:30:00Z") // in Italia è già il 3
        assertEquals(night, night.moveTo(LocalDate.of(2026, 12, 3), rome))
    }

    /** Mezzogiorno: anche cambiando fuso il giorno resta quello scelto. */
    @Test
    fun `altro giorno, a mezzogiorno`() {
        val moved = Instant.parse("2026-12-02T23:30:00Z").moveTo(LocalDate.of(2026, 7, 1), rome)
        assertEquals(Instant.parse("2026-07-01T10:00:00Z"), moved)
    }
}
