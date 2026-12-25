package it.mirkolorusso.paintlapse.card

import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Un colore del quadro e quanto ne occupa (0..1). */
data class ColorShare(val argb: Int, val share: Double)

/** Lato dei cubetti in cui si raggruppano i colori prima del calcolo: da decine di migliaia di punti a poche centinaia. */
private const val BIN = 3.0

/** Due colori più vicini di così (distanza Lab) per l'occhio sono quasi lo stesso: si uniscono. */
private const val SAME_COLOR = 8.0

/** Sotto questa quota sono le sfumature ai confini tra due zone, non un colore del quadro. */
private const val MIN_SHARE = 0.004

/** Sotto questa parte di tela dipinta non c'è ancora una tavolozza da mostrare. */
private const val MIN_PAINTED = 0.01

/** Tela non dipinta: chiara, quasi grigia, e rimasta uguale alla prima foto. */
private const val BLANK_MIN_LIGHTNESS = 60.0
private const val BLANK_MAX_CHROMA = 20.0
private const val BLANK_MAX_CHANGE = 9.0

private const val ROUNDS = 15

/** Colore nello spazio Lab, dove la distanza tra due colori somiglia a quella che vede l'occhio. */
private class Lab(val l: Double, val a: Double, val b: Double) {
    val chroma get() = sqrt(a * a + b * b)

    fun distance(o: Lab) = sqrt((l - o.l) * (l - o.l) + (a - o.a) * (a - o.a) + (b - o.b) * (b - o.b))
}

/** Colori simili sommati insieme: conserva le somme, così la media è sempre esatta. */
private class Group {
    var n = 0.0
    var l = 0.0
    var a = 0.0
    var b = 0.0
    var red = 0.0
    var green = 0.0
    var blue = 0.0

    val lab get() = Lab(l / n, a / n, b / n)
    val argb get() = (0xFF shl 24) or ((red / n).roundToInt() shl 16) or ((green / n).roundToInt() shl 8) or (blue / n).roundToInt()

    fun add(argb: Int, lab: Lab) {
        n++
        l += lab.l
        a += lab.a
        b += lab.b
        red += argb shr 16 and 0xFF
        green += argb shr 8 and 0xFF
        blue += argb and 0xFF
    }

    fun add(o: Group) {
        n += o.n
        l += o.l
        a += o.a
        b += o.b
        red += o.red
        green += o.green
        blue += o.blue
    }
}

/**
 * I colori principali, dal più presente: k-means nello spazio Lab, senza numeri casuali (stessa foto, stesso risultato).
 * [blank]: la prima foto, punto per punto come [pixels]. Se c'è, la tela ancora da dipingere non si conta. A quadro finito
 * non si passa: il bianco rimasto è un colore del quadro.
 */
fun extractPalette(pixels: IntArray, blank: IntArray? = null, count: Int = 12): List<ColorShare> {
    require(blank == null || blank.size == pixels.size) { "le due foto devono avere le stesse dimensioni" }
    val bins = LinkedHashMap<Triple<Int, Int, Int>, Group>()
    for (i in pixels.indices) {
        val lab = labOf(pixels[i])
        if (blank != null && isUnpainted(lab, labOf(blank[i]))) continue
        val key = Triple((lab.l / BIN).roundToInt(), (lab.a / BIN).roundToInt(), (lab.b / BIN).roundToInt())
        bins.getOrPut(key) { Group() }.add(pixels[i], lab)
    }
    val total = bins.values.sumOf { it.n }
    if (total == 0.0 || total < MIN_PAINTED * pixels.size) return emptyList()

    val groups = merge(kMeans(bins.values.toList(), count)).filter { it.n / total >= MIN_SHARE }.sortedByDescending { it.n }
    val kept = groups.sumOf { it.n }
    return groups.map { ColorShare(it.argb, it.n / kept) }
}

private fun isUnpainted(now: Lab, before: Lab) =
    before.l > BLANK_MIN_LIGHTNESS && before.chroma < BLANK_MAX_CHROMA && now.distance(before) < BLANK_MAX_CHANGE

private fun kMeans(bins: List<Group>, count: Int): List<Group> {
    val labs = bins.map { it.lab }
    // Punti di partenza: il colore più presente, poi ogni volta quello più lontano dai già scelti. La radice frena le aree
    // grandi: un cielo sfumato non deve prendersi tutti i posti.
    val centers = mutableListOf(labs[bins.indices.maxBy { bins[it].n }])
    val nearest = DoubleArray(bins.size) { labs[it].distance(centers[0]) }
    while (centers.size < minOf(count, bins.size)) {
        val next = bins.indices.maxBy { sqrt(bins[it].n) * nearest[it] * nearest[it] }
        if (nearest[next] == 0.0) break
        centers += labs[next]
        for (i in bins.indices) nearest[i] = minOf(nearest[i], labs[i].distance(labs[next]))
    }
    var groups = emptyList<Group>()
    repeat(ROUNDS) {
        val next = List(centers.size) { Group() }
        for (i in bins.indices) next[centers.indices.minBy { labs[i].distance(centers[it]) }].add(bins[i])
        groups = next.filter { it.n > 0 }
        centers.clear()
        groups.mapTo(centers) { it.lab }
    }
    return groups
}

private fun merge(groups: List<Group>): List<Group> {
    val left = groups.toMutableList()
    while (true) {
        val pair = left.indices.flatMap { i -> (i + 1 until left.size).map { i to it } }
            .minByOrNull { (i, j) -> left[i].lab.distance(left[j].lab) } ?: return left
        if (left[pair.first].lab.distance(left[pair.second].lab) >= SAME_COLOR) return left
        left[pair.first].add(left.removeAt(pair.second))
    }
}

/** Da sRGB a Lab (bianco D65), con le formule standard CIE. */
private fun labOf(argb: Int): Lab {
    val r = LINEAR[argb shr 16 and 0xFF]
    val g = LINEAR[argb shr 8 and 0xFF]
    val b = LINEAR[argb and 0xFF]
    val x = labCurve((0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.9505)
    val y = labCurve(0.2126 * r + 0.7152 * g + 0.0722 * b)
    val z = labCurve((0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.089)
    return Lab(116 * y - 16, 500 * (x - y), 200 * (y - z))
}

private fun labCurve(t: Double) = if (t > 0.008856) cbrt(t) else 7.787 * t + 16.0 / 116

private val LINEAR = DoubleArray(256) {
    val v = it / 255.0
    if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
}

/** Larghezze delle pastiglie: in proporzione alle quote, ma mai sotto [min], così anche i colori rari si vedono. */
fun pillWidths(shares: List<Double>, total: Float, min: Float): List<Float> {
    if (min * shares.size >= total) return shares.map { total / shares.size }
    var small = emptySet<Int>()
    while (true) {
        val room = total - min * small.size
        val sum = shares.filterIndexed { i, _ -> i !in small }.sum()
        val widths = shares.mapIndexed { i, share -> if (i in small) min else (room * share / sum).toFloat() }
        val more = widths.indices.filter { it !in small && widths[it] < min }
        if (more.isEmpty()) return widths
        small = small + more
    }
}
