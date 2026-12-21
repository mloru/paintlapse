package it.mirkolorusso.paintlapse.photo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PhotoSizingTest {
    @Test
    fun riduceUnaFotoOrizzontaleDa50Megapixel() {
        assertEquals(PixelSize(2000, 1500), scaledToLongSide(PixelSize(8160, 6120)))
    }

    @Test
    fun riduceUnaFotoVerticale() {
        assertEquals(PixelSize(1500, 2000), scaledToLongSide(PixelSize(3060, 4080)))
    }

    @Test
    fun nonIngrandisceMai() {
        assertEquals(PixelSize(800, 600), scaledToLongSide(PixelSize(800, 600)))
        assertEquals(PixelSize(2000, 1000), scaledToLongSide(PixelSize(2000, 1000)))
    }

    @Test
    fun arrotondaAlPixelPiuVicino() {
        // 1999 * 2000/4000 = 999,5 -> 1000
        assertEquals(PixelSize(2000, 1000), scaledToLongSide(PixelSize(4000, 1999)))
        // 1001 * 2000/4000 = 500,5 -> 501
        assertEquals(PixelSize(2000, 501), scaledToLongSide(PixelSize(4000, 1001)))
    }

    @Test
    fun ilLatoCortoNonScendeSottoUnPixel() {
        assertEquals(PixelSize(2000, 1), scaledToLongSide(PixelSize(40_000, 1)))
    }

    @Test
    fun usaIlLatoLungoRichiesto() {
        assertEquals(PixelSize(100, 50), scaledToLongSide(PixelSize(1000, 500), longSide = 100))
    }

    @Test
    fun dimensioniNonValideSonoRifiutate() {
        assertThrows(IllegalArgumentException::class.java) { PixelSize(0, 10) }
        assertThrows(IllegalArgumentException::class.java) { PixelSize(10, -1) }
        assertThrows(IllegalArgumentException::class.java) { scaledToLongSide(PixelSize(10, 10), longSide = 0) }
    }

    @Test
    fun fitWithinRiduceFinoAStareNelLimite() {
        // 1500x2000 in uno schermo 1080x2400: limita la larghezza
        assertEquals(PixelSize(1080, 1440), fitWithin(PixelSize(1500, 2000), PixelSize(1080, 2400)))
        // limita l'altezza
        assertEquals(PixelSize(900, 1200), fitWithin(PixelSize(1500, 2000), PixelSize(2000, 1200)))
    }

    @Test
    fun fitWithinNonIngrandisceMai() {
        assertEquals(PixelSize(300, 400), fitWithin(PixelSize(300, 400), PixelSize(1080, 2400)))
        assertEquals(PixelSize(1080, 2400), fitWithin(PixelSize(1080, 2400), PixelSize(1080, 2400)))
    }
}
