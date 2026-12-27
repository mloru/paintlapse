package it.mirkolorusso.paintlapse.align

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

/** Porta la luce di un fotogramma a quella dei fotogrammi di confronto (pipeline, punto 4). */
object LightNormalizer {
    /**
     * [frame] e [targets] sono fotogrammi BGR allineati e grandi uguali; [visible] dice dove [frame] è valido.
     * Restituisce un nuovo `Mat`.
     */
    fun normalize(frame: Mat, visible: Mat, targets: List<Mat>): Mat = withMats {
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
        if (delta.isEmpty()) return frame.clone()
        val fit = fitLight(terms.toDoubleArray(), delta.toDoubleArray())

        val gains = FloatArray(rows * cols * 3)
        for (i in 0 until rows * cols) {
            termsAt(i % cols, i / cols, cols, rows, t)
            for (ch in 0 until 3) gains[i * 3 + ch] = lightGain(fit, t, ch).toFloat()
        }
        val gain = own(Mat(rows, cols, CvType.CV_32FC3)).apply { put(0, 0, gains) }
        Imgproc.resize(gain, gain, frame.size(), 0.0, 0.0, Imgproc.INTER_LINEAR)
        val offset = Scalar.all(BLACK_OFFSET)
        val work = mat()
        frame.convertTo(work, CvType.CV_32F)
        Core.add(work, offset, work)
        Core.multiply(work, gain, work)
        Core.subtract(work, offset, work)
        Mat().also { work.convertTo(it, CvType.CV_8U) } // satura a 0..255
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
