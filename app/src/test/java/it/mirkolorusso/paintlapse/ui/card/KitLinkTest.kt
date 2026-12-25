package it.mirkolorusso.paintlapse.ui.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class KitLinkTest {
    @Test
    fun `accetta un indirizzo web e lo completa`() {
        assertEquals("https://www.kit.it/maiale?id=3&c=a", findLink("  https://www.kit.it/maiale?id=3&c=a \n"))
        assertEquals("http://kit.it", findLink("http://kit.it"))
        assertEquals("https://www.kit.it/maiale", findLink("www.kit.it/maiale"))
        assertEquals("https://kit.it", findLink("kit.it"))
        assertEquals("HTTPS://Kit.it/A", findLink("HTTPS://Kit.it/A"))
    }

    /** Condividendo dal negozio si copia spesso anche una frase. */
    @Test
    fun `trova il link dentro un testo`() {
        assertEquals("https://kit.it/p/12", findLink("Guarda che bello: https://kit.it/p/12, lo voglio!"))
    }

    @Test
    fun `rifiuta quello che non e un indirizzo web`() {
        for (wrong in listOf("", "maiale", "il mio quadro", "javascript:alert(1)", "file:///sdcard/a.jpg", "intent://x.it#Intent;end", "https://", "https://maiale", "a@b.it")) {
            assertNull(wrong, findLink(wrong))
        }
    }
}
