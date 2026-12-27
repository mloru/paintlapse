package it.mirkolorusso.paintlapse.snap

import it.mirkolorusso.paintlapse.align.Point2
import it.mirkolorusso.paintlapse.align.Quad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SnapTrackerTest {
    private val target = quad(0.0)
    private var now = 0L

    private fun quad(shift: Double) =
        Quad(Point2(0.1 + shift, 0.2), Point2(0.6 + shift, 0.2), Point2(0.6 + shift, 0.8), Point2(0.1 + shift, 0.8))

    /** Tre fotogrammi uguali: quanto basta perché lo smorzamento non c'entri più. */
    private fun SnapTracker.hold(shift: Double): List<SnapState> = List(3) { see(quad(shift)) }
    private fun SnapTracker.see(q: Quad?): SnapState { now += 100; return update(q, now) }

    @Test fun lontanoSegueLaTelaVicinoSiAggancia() {
        val t = SnapTracker(target)
        val far = t.hold(0.08).last()
        assertFalse(far.snapped)
        assertEquals(quad(0.08), far.outline)
        assertEquals("si vede dove arrivare", target, far.target)
        val near = t.hold(0.025).last()
        assertTrue(near.snapped)
        assertEquals("agganciato, il contorno sta fermo sul bersaglio", target, near.outline)
    }

    @Test fun nellaZonaIntermediaRestaComEra() {
        val t = SnapTracker(target)
        assertFalse("arrivando da fuori", t.hold(0.04).last().snapped)
        t.hold(0.0)
        assertTrue("arrivando da dentro", t.hold(0.04).last().snapped)
        assertFalse("oltre la soglia larga", t.hold(0.07).last().snapped)
    }

    @Test fun unColpettoSoloPerAggancio() {
        val t = SnapTracker(target)
        val states = t.hold(0.08) + t.hold(0.0) + t.hold(0.04) + t.hold(0.0)
        assertEquals(1, states.count { it.justSnapped })
        assertEquals("riagganciando, di nuovo", 1, (t.hold(0.08) + t.hold(0.0)).count { it.justSnapped })
    }

    @Test fun unFotogrammaSbagliatoNonSgancia() {
        val t = SnapTracker(target)
        t.hold(0.0)
        assertTrue(t.see(quad(0.2)).snapped)
        assertTrue(t.see(quad(0.0)).snapped)
    }

    @Test fun telaPersaPerUnAttimoNonFaSparireNiente() {
        val t = SnapTracker(target)
        t.hold(0.0)
        val brief = t.see(null)
        assertTrue(brief.snapped)
        assertFalse(brief.justSnapped)
        now += 1_000
        val gone = t.see(null)
        assertFalse(gone.snapped)
        assertNull(gone.outline)
    }

    @Test fun primoScattoSoloContorno() {
        val t = SnapTracker(target = null)
        val s = t.hold(0.0).last()
        assertEquals(quad(0.0), s.outline)
        assertFalse(s.snapped)
    }

    @Test fun senzaTelaSiVedeSoloDoveArrivare() = assertEquals(SnapState(target = target), SnapTracker(target).see(null))

    @Test fun alPrimoScattoSenzaTelaNonCompareNulla() = assertEquals(SnapState(), SnapTracker(null).see(null))
}
