package it.mirkolorusso.paintlapse.ui.paintings

import org.junit.Assert.assertEquals
import org.junit.Test

class NormalizeTitleTest {
    private val predefinito = "Quadro del 21 dicembre"

    @Test
    fun titoloNormaleResta() = assertEquals("Girasoli", normalizeTitle("Girasoli", predefinito))

    @Test
    fun vuotoOSoloSpaziDaIlPredefinito() {
        assertEquals(predefinito, normalizeTitle("", predefinito))
        assertEquals(predefinito, normalizeTitle("  \t \n ", predefinito))
    }

    @Test
    fun togliSpaziAiBordiERiduceQuelliMultipli() =
        assertEquals("Faro al tramonto", normalizeTitle("  Faro   al \t tramonto  ", predefinito))

    @Test
    fun accentiEApostrofiRestano() =
        assertEquals("L'albero è così", normalizeTitle("L'albero è così", predefinito))

    @Test
    fun tagliaA60Caratteri() {
        assertEquals(60, normalizeTitle("a".repeat(100), predefinito).length)
    }

    @Test
    fun dopoIlTaglioNonResta_unoSpazioFinale() {
        val input = "a".repeat(59) + " b"
        assertEquals("a".repeat(59), normalizeTitle(input, predefinito))
    }
}
