package it.mirkolorusso.paintlapse.news

import java.time.LocalDateTime

/** Un gruppo di voci: «Novità», «Miglioramenti», «Correzioni». */
data class ReleaseSection(val title: String, val items: List<String>)

data class Release(val name: String, val code: Long, val publishedAt: LocalDateTime, val sections: List<ReleaseSection>)

private val HEADING = Regex("""## (\S+) \(versionCode (\d+)\) — (\d{2})/(\d{2})/(\d{4}), (\d{2}):(\d{2})""")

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
                current = HEADING.matchEntire(line)?.destructured?.let { (name, code, day, month, year, hour, minute) ->
                    Release(name, code.toLong(), LocalDateTime.of(year.toInt(), month.toInt(), day.toInt(), hour.toInt(), minute.toInt()), emptyList())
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

/** Le versioni da raccontare a chi l'ultima volta usava [lastSeen]: anche quelle saltate, mai una non ancora installata. */
fun unseenReleases(all: List<Release>, lastSeen: Long, installed: Long): List<Release> =
    all.filter { it.code > lastSeen && it.code <= installed }

/** Le versioni uscite lo stesso giorno di un'altra: solo per queste si mostra anche l'ora. */
fun sameDayReleases(all: List<Release>): Set<Release> =
    all.groupBy { it.publishedAt.toLocalDate() }.values.filter { it.size > 1 }.flatten().toSet()
