package it.mirkolorusso.paintlapse.photo

import it.mirkolorusso.paintlapse.align.Point2
import it.mirkolorusso.paintlapse.align.Quad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RotationTest {
    @Test
    fun `dal sensore al quarto di giro piu vicino`() {
        assertEquals(listOf(0, 0, 90, 90, 180, 270, 0), listOf(0, 44, 45, 100, 200, 270, 330).map(::rotationForDevice))
        assertEquals("telefono piatto", null, rotationForDevice(-1))
    }

    @Test
    fun `valori fuori posto valgono dritta`() = assertEquals(listOf(0, 270, 0, 0), listOf(0, 270, 45, -90).map(::validRotation))

    @Test
    fun `gli angoli girano con la foto e tornano al loro posto`() {
        val quad = Quad(Point2(0.1, 0.2), Point2(0.9, 0.2), Point2(0.9, 0.7), Point2(0.1, 0.7))
        // In senso orario: l'angolo in alto a sinistra finisce in alto a destra.
        assertEquals(Point2(0.8, 0.1), quad.turned(90).tl)
        for (degrees in listOf(0, 90, 180, 270)) {
            assertTrue(quad.turned(degrees).isConvex())
            quad.turned(degrees).turned(360 - degrees).points.zip(quad.points).forEach { (a, b) -> assertEquals(0.0, a.distanceTo(b), 1e-9) }
        }
    }
}
