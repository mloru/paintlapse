package it.mirkolorusso.paintlapse.align

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/** La luce varia lentamente: si stima su celle di 8×8 pixel. */
private const val CELL = 8

/** Evita il logaritmo di zero e smorza il rumore dei neri. */
private const val BLACK_OFFSET = 4.0

/** Fuori da questo intervallo il pixel è bruciato o nero: non dice nulla sulla luce. */
private const val DARKEST = 10.0
private const val BRIGHTEST = 248.0

/** Fin dove arriva, in quadretti, la luce misurata lungo il confine del pezzo mancante. */
private const val SEAM_REACH = 5.0

/** Differenza di luce (in logaritmo) oltre la quale lungo il confine è cambiata la pittura. */
private const val MAX_SEAM_LIGHT = 0.4f

/** Porta la luce di un fotogramma a quella dei fotogrammi di confronto (pipeline, punto 4). */
object LightNormalizer {
    /**
     * [frame] e [targets] sono fotogrammi BGR allineati e grandi uguali; [visible] dice dove [frame] è valido.
     * Restituisce un nuovo `Mat`.
     */
    fun normalize(frame: Mat, visible: Mat, targets: List<Mat>): Mat = withMats {
        val gain = own(gain(frame, visible, targets) ?: return frame.clone())
        apply(frame, gain)
    }

    /** La sfumatura che porta la luce di [frame] a quella di [target], da usare con [apply]; null se non si può misurare. */
    fun gain(frame: Mat, target: Mat): Mat? = withMats {
        gain(frame, own(Mat(frame.size(), CvType.CV_8U, Scalar.all(255.0))), listOf(target))
    }

    /** [image] con la luce moltiplicata per [gain], trovato da un'altra immagine della stessa tela. Restituisce un nuovo `Mat`. */
    fun apply(image: Mat, gain: Mat): Mat = withMats { Mat().also { applyGain(image, gain, it) } }

    private fun gain(frame: Mat, visible: Mat, targets: List<Mat>): Mat? = withMats {
        val cols = frame.cols() / CELL
        val rows = frame.rows() / CELL
        val source = cells(frame, cols, rows)
        val valid = cells(visible, cols, rows)
        val terms = ArrayList<Double>()
        val delta = ArrayList<Double>()
        val t = DoubleArray(LIGHT_TERMS)
        for (target in targets) {
            val wanted = cells(target, cols, rows)
            for (i in 0 until rows * cols) {
                if (valid[i] < 254 || !usable(source, i) || !usable(wanted, i)) continue
                termsAt(i % cols, i / cols, cols, rows, t)
                t.forEach(terms::add)
                for (ch in 0 until 3) delta += ln(wanted[i * 3 + ch] + BLACK_OFFSET) - ln(source[i * 3 + ch] + BLACK_OFFSET)
            }
        }
        if (delta.isEmpty()) return null
        val fit = fitLight(terms.toDoubleArray(), delta.toDoubleArray())

        val gains = FloatArray(rows * cols * 3)
        for (i in 0 until rows * cols) {
            termsAt(i % cols, i / cols, cols, rows, t)
            for (ch in 0 until 3) gains[i * 3 + ch] = lightGain(fit, t, ch).toFloat()
        }
        Mat(rows, cols, CvType.CV_32FC3).apply { put(0, 0, gains) }
    }

    /**
     * [patch] (il fotogramma da cui si prende il pezzo mancante) con la luce che [frame] ha lungo il confine di [visible]: senza, se nel
     * frattempo la lampada si è spostata, si vede un gradino. Restituisce un nuovo `Mat`.
     */
    fun matchAtSeam(patch: Mat, frame: Mat, visible: Mat): Mat = withMats {
        val cols = frame.cols() / CELL
        val rows = frame.rows() / CELL
        val from = cells(patch, cols, rows)
        val to = cells(frame, cols, rows)
        val valid = cells(visible, cols, rows)
        val sum = FloatArray(rows * cols * 3)
        val weight = FloatArray(rows * cols)
        for (i in weight.indices) {
            if (valid[i] < 254 || !usable(from, i) || !usable(to, i)) continue
            val d = FloatArray(3) { ln(to[i * 3 + it] + BLACK_OFFSET.toFloat()) - ln(from[i * 3 + it] + BLACK_OFFSET.toFloat()) }
            if (d.any { abs(it) > MAX_SEAM_LIGHT }) continue // qui è cambiata la pittura, non la luce
            d.copyInto(sum, i * 3)
            weight[i] = 1f
        }
        val sums = own(Mat(rows, cols, CvType.CV_32FC3)).apply { put(0, 0, sum) }
        val weights = own(Mat(rows, cols, CvType.CV_32F)).apply { put(0, 0, weight) }
        // Media dei quadretti vicini: nel pezzo mancante contano quelli lungo il confine, e lontano da tutti si torna a non correggere.
        for (m in listOf(sums, weights)) Imgproc.GaussianBlur(m, m, Size(0.0, 0.0), SEAM_REACH, SEAM_REACH, Core.BORDER_REPLICATE)
        sums.get(0, 0, sum)
        weights.get(0, 0, weight)
        for (i in sum.indices) sum[i] = exp(sum[i] / (weight[i / 3] + 1e-3f))
        sums.put(0, 0, sum)
        Mat().also { applyGain(patch, sums, it) }
    }

    /** Moltiplica la luce di [image] per [gain] (piccolo, tre colori), e mette il risultato in [target]. */
    private fun MatScope.applyGain(image: Mat, gain: Mat, target: Mat) {
        val full = mat()
        Imgproc.resize(gain, full, image.size(), 0.0, 0.0, Imgproc.INTER_LINEAR)
        val offset = Scalar.all(BLACK_OFFSET)
        val work = mat()
        image.convertTo(work, CvType.CV_32F)
        Core.add(work, offset, work)
        Core.multiply(work, full, work)
        Core.subtract(work, offset, work)
        work.convertTo(target, CvType.CV_8U) // satura a 0..255
    }

    private fun usable(cells: FloatArray, i: Int): Boolean {
        val a = cells[i * 3]
        val b = cells[i * 3 + 1]
        val c = cells[i * 3 + 2]
        return maxOf(a, b, c) < BRIGHTEST && minOf(a, b, c) > DARKEST
    }

    private fun termsAt(col: Int, row: Int, cols: Int, rows: Int, out: DoubleArray) =
        lightTerms((col + 0.5) / cols * 2 - 1, (row + 0.5) / rows * 2 - 1, out)

    private fun MatScope.cells(image: Mat, cols: Int, rows: Int): FloatArray {
        val small = mat()
        Imgproc.resize(image, small, Size(cols.toDouble(), rows.toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
        small.convertTo(small, CvType.CV_32F)
        return FloatArray(rows * cols * image.channels()).also { small.get(0, 0, it) }
    }
}
