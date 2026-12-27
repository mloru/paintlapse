package it.mirkolorusso.paintlapse.align

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeometryTest {
    private val quad = Quad(Point2(10.0, 10.0), Point2(110.0, 10.0), Point2(110.0, 60.0), Point2(10.0, 60.0))

    @Test
    fun rettangolo() {
        assertEquals(5000.0, quad.area(), 1e-9)
        assertTrue(quad.isConvex())
        assertTrue(quad.contains(Point2(50.0, 30.0)))
        assertFalse(quad.contains(Point2(5.0, 30.0)))
        assertEquals(2160, quad.frameWidth())
    }

    @Test
    fun angoliScambiatiORovesciatiNonValgono() {
        assertFalse(quad.copy(tl = quad.tr, tr = quad.tl).isConvex())
        assertFalse(Quad(quad.tl, quad.bl, quad.br, quad.tr).isConvex())
        assertFalse(quad.copy(br = Point2(20.0, 20.0)).isConvex())
    }

    @Test
    fun larghezzaSemprePari() {
        for (w in 50..150) assertEquals(0, Quad(Point2(0.0, 0.0), Point2(w * 1.3, 0.0), Point2(w * 1.3, 97.0), Point2(0.0, 97.0)).frameWidth() % 2)
    }

    @Test
    fun angoliNormalizzatiAndataERitorno() {
        val back = quad.toCorners(200.0, 100.0).toQuad(200.0, 100.0)
        quad.points.zip(back.points).forEach { (a, b) -> assertEquals(0.0, a.distanceTo(b), 1e-9) }
    }
}
