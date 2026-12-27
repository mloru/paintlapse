package it.mirkolorusso.paintlapse.align

import kotlin.math.hypot
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.MatOfDouble
import org.opencv.core.Rect
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/**
 * Spostamento tra due fotogrammi, misurato in modo indipendente dall'allineamento: ogni riquadro di 96 px del primo si cerca nel
 * secondo entro ±14 px, con precisione inferiore al pixel. In pixel a [FRAME_HEIGHT] di altezza.
 */
data class Residual(val median: Double, val p95: Double, val samples: Int)

fun residual(first: Mat, second: Mat): Residual = withMats {
    val a = own(toComparableGray(first))
    val b = own(toComparableGray(second))
    Imgproc.GaussianBlur(a, a, Size(0.0, 0.0), 1.2)
    Imgproc.GaussianBlur(b, b, Size(0.0, 0.0), 1.2)
    val window = 96
    val reach = 14
    val shifts = mutableListOf<Double>()
    val r = mat()
    for (y in reach + 10 until a.rows() - window - reach - 10 step 80) for (x in reach + 10 until a.cols() - window - reach - 10 step 80) {
        val template = own(a.submat(Rect(x, y, window, window)))
        val mean = own(MatOfDouble())
        val deviation = own(MatOfDouble())
        Core.meanStdDev(template, mean, deviation)
        if (deviation.get(0, 0)[0] < 12) continue // riquadro uniforme: nessun appiglio
        Imgproc.matchTemplate(own(b.submat(Rect(x - reach, y - reach, window + 2 * reach, window + 2 * reach))), template, r, Imgproc.TM_CCOEFF_NORMED)
        val peak = Core.minMaxLoc(r)
        val px = peak.maxLoc.x.toInt()
        val py = peak.maxLoc.y.toInt()
        if (peak.maxVal < 0.6 || px !in 1 until 2 * reach || py !in 1 until 2 * reach) continue
        fun v(row: Int, col: Int) = r.get(row, col)[0]
        fun subpixel(before: Double, center: Double, after: Double) = (before - after) / (2 * (before - 2 * center + after))
        val dx = px - reach + subpixel(v(py, px - 1), v(py, px), v(py, px + 1))
        val dy = py - reach + subpixel(v(py - 1, px), v(py, px), v(py + 1, px))
        shifts += hypot(dx, dy)
    }
    shifts.sort()
    check(shifts.isNotEmpty()) { "nessun riquadro confrontabile" }
    Residual(shifts[shifts.size / 2], shifts[(shifts.size * 0.95).toInt()], shifts.size)
}
