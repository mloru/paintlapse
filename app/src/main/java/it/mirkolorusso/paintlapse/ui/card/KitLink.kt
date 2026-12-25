package it.mirkolorusso.paintlapse.ui.card

import java.net.URI
import java.net.URISyntaxException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

private const val MAX_LINK_LENGTH = 2_000

/**
 * L'indirizzo web scritto o incollato da lei, anche in mezzo a una frase; null se non ce n'è uno. Solo `http` e `https`:
 * il link si apre con un tocco, e altri schemi potrebbero avviare altre app.
 */
fun findLink(input: String): String? {
    val text = input.trim()
    val found = Regex("""https?://\S+""", RegexOption.IGNORE_CASE).find(text)?.value?.trimEnd('.', ',', ';', ')', '!', '»', '"')
    // Senza «https://» si accetta solo se è tutto lì: in una frase non si può indovinare.
    val link = found ?: "https://$text".takeIf { text.none(Char::isWhitespace) && ':' !in text && '@' !in text } ?: return null
    val host = try {
        URI(link).host
    } catch (_: URISyntaxException) {
        null
    }
    return link.takeIf { host != null && '.' in host.trim('.') && it.length <= MAX_LINK_LENGTH }
}

/** Sposta il momento a un altro giorno. Se il giorno è lo stesso non cambia nulla, nemmeno l'ora. */
fun Instant.moveTo(day: LocalDate, zone: ZoneId): Instant =
    if (atZone(zone).toLocalDate() == day) this else day.atTime(LocalTime.NOON).atZone(zone).toInstant()
