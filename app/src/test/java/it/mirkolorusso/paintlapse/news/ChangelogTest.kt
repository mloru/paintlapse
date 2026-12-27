package it.mirkolorusso.paintlapse.news

import java.io.File
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChangelogTest {
    /** Quello vero, che finisce dentro l'app: se il formato si rompe, si ferma qui e non sul suo telefono. */
    private val real = File("../CHANGELOG.md").readText()
    private val preparing = "## In preparazione (non pubblicato)"

    @Test
    fun `legge versioni, date e voci`() {
        val text = """
            # Titolo
            Testo per chi programma.
            - una riga dell'introduzione
            $preparing
            ### Novità
            - Non ancora uscita
            ## 1.1.0 (versionCode 2) — 23/12/2026, 09:05
            ### Novità
            - Prima voce
            - Seconda voce
            ### Correzioni
            - Terza voce
            ## 1.0 (versionCode 1) — 01/12/2026, 10:00
            ### Novità
            - Inizio
        """.trimIndent()
        val releases = parseChangelog(text)
        assertEquals(listOf("1.1.0", "1.0"), releases.map { it.name })
        assertEquals(LocalDateTime.of(2026, 12, 23, 9, 5), releases[0].publishedAt)
        assertEquals(2L, releases[0].code)
        assertEquals(
            listOf(ReleaseSection("Novità", listOf("Prima voce", "Seconda voce")), ReleaseSection("Correzioni", listOf("Terza voce"))),
            releases[0].sections,
        )
        assertEquals(listOf(ReleaseSection("Novità", listOf("Inizio"))), releases[1].sections)
    }

    @Test
    fun `il changelog vero si legge tutto`() {
        check(real)
        assertFalse(parseChangelog(real).any { it.name.contains("preparazione") })
    }

    /** La versione in arrivo, come sarà al rilascio: errori di formato si vedono subito, non quel giorno. */
    @Test
    fun `anche la versione in preparazione si leggera`() {
        if (preparing !in real) return
        val released = real.replace(preparing, "## 99.0 (versionCode 99) — 31/12/2026, 12:00")
        check(released)
        assertEquals("99.0", parseChangelog(released).first().name)
    }

    private fun check(text: String) {
        val releases = parseChangelog(text)
        val titles = text.lines().filter { it.startsWith("## ") && !it.startsWith("## In preparazione") }
        assertTrue("nessuna versione", titles.isNotEmpty())
        assertEquals("titoli scritti male: $titles", titles.size, releases.size)
        assertEquals("dalla più recente, senza doppioni", releases.map { it.code }.distinct().sortedDescending(), releases.map { it.code })
        val items = releases.flatMap { release ->
            assertTrue("${release.name} senza voci", release.sections.isNotEmpty() && release.sections.all { it.items.isNotEmpty() })
            release.sections.flatMap { it.items }
        }
        val body = text.lines().dropWhile { !it.startsWith("## ") }.let { lines ->
            if (preparing in lines) lines.drop(1).dropWhile { !it.startsWith("## ") } else lines
        }
        assertTrue(
            "righe che nell'app andrebbero perse",
            body.all { it.isBlank() || it.startsWith("## ") || it.startsWith("### ") || it.removePrefix("- ") in items },
        )
        assertTrue("simboli che lei vedrebbe", items.none { "`" in it || "**" in it || "](" in it })
    }

    private fun release(code: Long) = Release("v$code", code, LocalDateTime.of(2026, 12, 25, 12, 0), emptyList())

    @Test
    fun `mostra solo le versioni non ancora viste`() {
        val all = listOf(release(7), release(6), release(5))
        fun codes(lastSeen: Long, installed: Long = 7) = unseenReleases(all, lastSeen, installed).map { it.code }
        assertEquals(listOf(7L), codes(lastSeen = 6))
        assertEquals("aggiornamenti saltati", listOf(7L, 6L), codes(lastSeen = 5))
        assertEquals(emptyList<Long>(), codes(lastSeen = 7))
        assertEquals("mai una versione non installata", listOf(6L), codes(lastSeen = 5, installed = 6))
    }

    @Test
    fun `l'ora serve solo se la data si ripete`() {
        val base = release(1)
        val morning = base.copy(name = "a", publishedAt = base.publishedAt.withHour(8))
        val otherDay = base.copy(name = "b", publishedAt = base.publishedAt.minusDays(1))
        assertEquals(setOf(base, morning), sameDayReleases(listOf(base, morning, otherDay)))
        assertEquals(emptySet<Release>(), sameDayReleases(listOf(base, otherDay)))
    }

    @Test fun unTestoIllegibileValeComeNessunaNovita() {
        assertEquals(emptyList<Release>(), readableReleases("## 1.6.0 (versionCode 9) — 45/13/2026, 10:00\n### Novità\n- a"))
        assertEquals(emptyList<Release>(), readableReleases("<html>404</html>"))
    }
}
