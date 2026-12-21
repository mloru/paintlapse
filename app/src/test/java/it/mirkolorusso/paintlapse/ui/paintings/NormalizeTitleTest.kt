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

    @Test
    fun emojiAlConfineNonVieneSpezzato() {
        // 59 caratteri + emoji (2 unità UTF-16, 1 code point): con 60 code point ci sta intero.
        val intero = normalizeTitle("a".repeat(59) + "\uD83C\uDFA8" + "b", predefinito)
        assertEquals("a".repeat(59) + "\uD83C\uDFA8", intero)
        // Nessun surrogato isolato, comunque si tagli.
        val tagliato = normalizeTitle("\uD83C\uDFA8".repeat(80), predefinito)
        assertEquals(60, tagliato.codePointCount(0, tagliato.length))
        assertEquals(120, tagliato.length)
    }

    @Test
    fun takeCodePointsNonSpezzaLeCoppie() {
        val s = "ab\uD83C\uDFA8cd"
        assertEquals("ab\uD83C\uDFA8", s.takeCodePoints(3))
        assertEquals("ab", s.takeCodePoints(2))
        assertEquals(s, s.takeCodePoints(10))
    }
}
