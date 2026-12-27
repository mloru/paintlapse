package it.mirkolorusso.paintlapse.align

import kotlin.math.ln
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Test

class LightFitTest {
    /** Luce più calda, che cala verso destra. */
    private val truth = Array(LIGHT_TERMS) { i -> DoubleArray(3) { ch -> doubleArrayOf(0.2, -0.05, 0.03, 0.15, 0.02, -0.04)[i] * (1 + 0.3 * ch) } }

    private fun fit(paintedShare: Double): Double {
        val random = Random(7)
        val terms = ArrayList<Double>()
        val delta = ArrayList<Double>()
        val t = DoubleArray(LIGHT_TERMS)
        for (row in 0 until 60) for (col in 0 until 80) {
            lightTerms(col / 40.0 - 1, row / 30.0 - 1, t)
            t.forEach(terms::add)
            // Pezzi dipinti: il colore cambia per davvero e non deve essere scambiato per luce.
            val painted = random.nextDouble() < paintedShare
            for (ch in 0 until 3) {
                val light = t.indices.sumOf { t[it] * truth[it][ch] }
                delta += light + random.nextDouble(-0.01, 0.01) + if (painted) doubleArrayOf(0.7, 0.4, 0.2)[ch] else 0.0
            }
        }
        val c = fitLight(terms.toDoubleArray(), delta.toDoubleArray())
        lightTerms(0.5, -0.5, t)
        return (0 until 3).maxOf { ch -> kotlin.math.abs(ln(lightGain(c, t, ch)) - t.indices.sumOf { t[it] * truth[it][ch] }) }
    }

    @Test
    fun trovaLaLuceSenzaCambiDiColore() = assertEquals(0.0, fit(0.0), 0.005)

    @Test
    fun ignoraLeZoneDipinte() = assertEquals(0.0, fit(0.3), 0.01)
}
