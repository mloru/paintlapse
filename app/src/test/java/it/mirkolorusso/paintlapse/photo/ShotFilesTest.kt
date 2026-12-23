package it.mirkolorusso.paintlapse.photo

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShotFilesTest {
    private val t = Instant.parse("2026-12-21T14:30:05.123Z")

    @Test
    fun nomeInUtcConMillisecondi() {
        assertEquals("20261221-143005-123.jpg", ShotFiles.fileName(t))
    }

    @Test
    fun millisecondiConZeriInTesta() {
        assertEquals("20261221-143005-007.jpg", ShotFiles.fileName(Instant.parse("2026-12-21T14:30:05.007Z")))
    }

    @Test
    fun pathRelativoAFilesDir() {
        assertEquals("paintings/7/20261221-143005-123.jpg", ShotFiles.relativePath(7, t))
    }

    @Test
    fun ordineAlfabeticoUgualeOrdineCronologico() {
        val a = ShotFiles.fileName(Instant.parse("2026-12-21T09:59:59.999Z"))
        val b = ShotFiles.fileName(Instant.parse("2026-12-21T10:00:00.000Z"))
        assertTrue(a < b)
    }

    @Test
    fun fotogrammaAllineatoInSottocartella() = assertEquals(
        "paintings/7/allineate/20261221-143005-123-42.jpg",
        ShotFiles.alignedPath("paintings/7/20261221-143005-123.jpg", 42),
    )
}
