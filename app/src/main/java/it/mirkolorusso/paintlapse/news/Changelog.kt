package it.mirkolorusso.paintlapse.news

import java.time.LocalDate

/** Un gruppo di voci: «Novità», «Miglioramenti», «Correzioni». */
data class ReleaseSection(val title: String, val items: List<String>)

data class Release(val name: String, val code: Long, val date: LocalDate, val sections: List<ReleaseSection>)

private val HEADING = Regex("""## (\S+) \(versionCode (\d+)\) — (\d{2})/(\d{2})/(\d{4})""")

/**
 * Legge le versioni pubblicate da `CHANGELOG.md`, nell'ordine del file. L'introduzione e «In preparazione» si saltano:
 * il loro titolo non è quello di una versione.
 */
fun parseChangelog(text: String): List<Release> {
    val releases = mutableListOf<Release>()
    var current: Release? = null
    for (line in text.lines().map { it.trim() }) {
        when {
            line.startsWith("## ") -> {
                current?.let { releases += it }
                current = HEADING.matchEntire(line)?.destructured?.let { (name, code, day, month, year) ->
                    Release(name, code.toLong(), LocalDate.of(year.toInt(), month.toInt(), day.toInt()), emptyList())
                }
            }
            line.startsWith("### ") -> current = current?.let { it.copy(sections = it.sections + ReleaseSection(line.drop(4), emptyList())) }
            line.startsWith("- ") -> current = current?.let { release ->
                val section = release.sections.lastOrNull() ?: return@let release
                release.copy(sections = release.sections.dropLast(1) + section.copy(items = section.items + line.drop(2)))
            }
        }
    }
    return releases + listOfNotNull(current)
}

/**
 * Le versioni da annunciare. [lastSeen] è null se l'app non se l'è mai segnato: in una prima installazione non si annuncia
 * nulla; altrimenti si arriva da una versione che non aveva ancora le novità, e si mostra solo quella installata.
 */
fun unseenReleases(all: List<Release>, lastSeen: Long?, installed: Long, freshInstall: Boolean): List<Release> {
    val from = lastSeen ?: if (freshInstall) installed else installed - 1
    return all.filter { it.code > from && it.code <= installed }
}
