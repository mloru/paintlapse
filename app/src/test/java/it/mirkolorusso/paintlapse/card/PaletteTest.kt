package it.mirkolorusso.paintlapse.card

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaletteTest {
    private val red = rgb(200, 40, 40)
    private val blue = rgb(40, 70, 180)
    private val yellow = rgb(240, 210, 60)
    private val white = rgb(232, 230, 224)

    private fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    /** Aree piene, una dopo l'altra. */
    private fun areas(vararg parts: Pair<Int, Int>) = parts.flatMap { (color, n) -> List(n) { color } }.toIntArray()

    private fun near(a: Int, b: Int, tolerance: Int = 6) =
        listOf(16, 8, 0).all { abs((a shr it and 0xFF) - (b shr it and 0xFF)) <= tolerance }

    private fun List<ColorShare>.shareOf(color: Int) = filter { near(it.argb, color) }.sumOf { it.share }

    @Test
    fun `quote in proporzione all'area, dal piu presente`() {
        val palette = extractPalette(areas(blue to 2_500, red to 7_000, yellow to 500))
        assertEquals(3, palette.size)
        listOf(red to 0.70, blue to 0.25, yellow to 0.05).forEachIndexed { i, (color, share) ->
            assertTrue("colore $i", near(palette[i].argb, color, 2))
            assertEquals(share, palette[i].share, 0.001)
        }
    }

    /** Un cielo pieno di sfumature non deve prendersi tutti i posti. */
    @Test
    fun `un colore raro ma diverso resta`() {
        val sky = IntArray(9_900) { rgb(60 + it % 120, 120 + it % 90, 200 + it % 50) }
        val palette = extractPalette(sky + areas(red to 100))
        assertTrue("troppi: ${palette.size}", palette.size in 2..12)
        assertEquals(0.01, palette.shareOf(red), 0.002)
        assertEquals(1.0, palette.sumOf { it.share }, 1e-6)
    }

    @Test
    fun `in corso la tela non dipinta non conta`() {
        val blank = areas(white to 10_000)
        val now = areas(white to 6_000, red to 3_000, blue to 1_000)
        val palette = extractPalette(now, blank)
        assertEquals(2, palette.size)
        assertEquals(0.75, palette.shareOf(red), 0.001)
        assertEquals("a quadro finito il bianco è un colore", 0.6, extractPalette(now).shareOf(white), 0.001)
    }

    /** Prima foto fatta a quadro già iniziato: i colori che c'erano già contano. */
    @Test
    fun `quello che era gia dipinto conta`() {
        val before = areas(white to 5_000, blue to 5_000)
        val palette = extractPalette(areas(white to 2_000, red to 3_000, blue to 5_000), before)
        assertEquals(0.625, palette.shareOf(blue), 0.001)
        assertEquals(0.375, palette.shareOf(red), 0.001)
    }

    @Test
    fun `tela quasi tutta bianca, nessun colore`() {
        val blank = areas(white to 10_000)
        assertEquals(emptyList<ColorShare>(), extractPalette(blank, blank))
        assertEquals(emptyList<ColorShare>(), extractPalette(areas(white to 9_950, red to 50), blank))
        assertEquals(emptyList<ColorShare>(), extractPalette(IntArray(0)))
    }

    @Test
    fun `larghezze in proporzione, con un minimo per i rari`() {
        assertEquals(listOf(60f, 40f), pillWidths(listOf(0.6, 0.4), 100f, 10f))
        val widths = pillWidths(listOf(0.90, 0.09, 0.01), 100f, 10f)
        assertEquals(100f, widths.sum(), 0.01f)
        assertEquals(80f, widths[0], 0.01f)
        assertEquals(10f, widths[1], 0.01f)
        assertEquals(10f, widths[2], 0.01f)
        assertEquals("spazio insufficiente: parti uguali", listOf(5f, 5f), pillWidths(listOf(0.9, 0.1), 10f, 8f))
    }
}
