package it.mirkolorusso.paintlapse.align

import kotlin.math.abs
import kotlin.math.exp

/** Termini del polinomio di 2° grado: 1, y, y², x, xy, x². */
const val LIGHT_TERMS = 6

/** Coordinate della cella normalizzate in −1..1 → termini del polinomio. */
fun lightTerms(x: Double, y: Double, out: DoubleArray) {
    out[0] = 1.0
    out[1] = y
    out[2] = y * y
    out[3] = x
    out[4] = x * y
    out[5] = x * x
}

/** Soglie decrescenti: si parte tolleranti (la luce può essere molto diversa), poi contano solo i punti davvero concordi. */
private val TOLERANCES = doubleArrayOf(0.4, 0.3, 0.2, 0.14, 0.1, 0.07, 0.05, 0.05, 0.05, 0.05)

/**
 * Stima quanto è cambiata la luce tra due immagini della stessa tela, ignorando le zone dipinte nel frattempo.
 *
 * Minimi quadrati con pesi ricalcolati a ogni giro: un punto lontano dalla stima (cioè dipinto di fresco) pesa quasi zero.
 * [terms]: [LIGHT_TERMS] valori per punto; [delta]: 3 valori per punto, differenza dei logaritmi per canale.
 * Risultato: coefficienti `[termine][canale]`. Funzione pura, provata senza Android.
 */
fun fitLight(terms: DoubleArray, delta: DoubleArray): Array<DoubleArray> {
    val n = delta.size / 3
    require(n > 0 && terms.size == n * LIGHT_TERMS) { "dati incoerenti: ${terms.size} termini, ${delta.size} differenze" }
    val c = Array(LIGHT_TERMS) { DoubleArray(3) }
    for (ch in 0 until 3) c[0][ch] = DoubleArray(n) { delta[it * 3 + ch] }.also { it.sort() }[n / 2]
    for (tolerance in TOLERANCES) {
        val a = Array(LIGHT_TERMS) { i -> DoubleArray(LIGHT_TERMS).also { it[i] = 1e-3 } }
        val b = Array(LIGHT_TERMS) { DoubleArray(3) }
        for (p in 0 until n) {
            val t = p * LIGHT_TERMS
            var squared = 0.0
            for (ch in 0 until 3) {
                var estimate = 0.0
                for (i in 0 until LIGHT_TERMS) estimate += terms[t + i] * c[i][ch]
                val r = delta[p * 3 + ch] - estimate
                squared += r * r
            }
            val q = 1 + squared / (tolerance * tolerance)
            val weight = 1 / (q * q)
            for (i in 0 until LIGHT_TERMS) {
                val wi = weight * terms[t + i]
                for (j in 0 until LIGHT_TERMS) a[i][j] += wi * terms[t + j]
                for (ch in 0 until 3) b[i][ch] += wi * delta[p * 3 + ch]
            }
        }
        solveInPlace(a, b)
        for (i in 0 until LIGHT_TERMS) b[i].copyInto(c[i])
    }
    return c
}

/** Guadagno del canale [ch] nel punto con i [terms] dati, limitato: oltre, il risultato sarebbe solo rumore. */
fun lightGain(c: Array<DoubleArray>, terms: DoubleArray, ch: Int): Double {
    var sum = 0.0
    for (i in 0 until LIGHT_TERMS) sum += terms[i] * c[i][ch]
    return exp(sum).coerceIn(0.3, 3.5)
}

/** Eliminazione di Gauss con pivot: risolve a·x = b e lascia x in [b]. */
private fun solveInPlace(a: Array<DoubleArray>, b: Array<DoubleArray>) {
    val n = a.size
    for (col in 0 until n) {
        val pivot = (col until n).maxBy { abs(a[it][col]) }
        a[col] = a[pivot].also { a[pivot] = a[col] }
        b[col] = b[pivot].also { b[pivot] = b[col] }
        for (row in 0 until n) {
            if (row == col) continue
            val f = a[row][col] / a[col][col]
            for (k in col until n) a[row][k] -= f * a[col][k]
            for (k in b[row].indices) b[row][k] -= f * b[col][k]
        }
    }
    for (i in 0 until n) for (k in b[i].indices) b[i][k] /= a[i][i]
}
