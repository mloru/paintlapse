package it.mirkolorusso.paintlapse.video

import java.time.Instant
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/** La data è sempre quella dell'orologio italiano, ovunque si trovi il telefono. */
class DateStampTest {
    private val zone = TimeZone.getDefault()

    @After
    fun ripristina() = TimeZone.setDefault(zone)

    private fun check(utc: String, date: String, dateTime: String) {
        for (phone in listOf("Europe/Rome", "America/New_York", "Asia/Tokyo")) {
            TimeZone.setDefault(TimeZone.getTimeZone(phone))
            assertEquals(date, DateFormat.DATE.text(Instant.parse(utc)))
            assertEquals(dateTime, DateFormat.DATE_TIME.text(Instant.parse(utc)))
        }
    }

    @Test
    fun oraSolareDopoMezzanotte() = check("2026-12-24T23:30:00Z", "25/12/2026", "25/12/2026 00:30")

    @Test
    fun oraLegaleDopoMezzanotte() = check("2027-07-01T22:05:00Z", "02/07/2027", "02/07/2027 00:05")

    /** Intorno a Capodanno un formato sbagliato (`YYYY`) darebbe l'anno dopo. */
    @Test
    fun ultimoGiornoDellAnno() = check("2026-12-31T13:07:00Z", "31/12/2026", "31/12/2026 14:07")
}
