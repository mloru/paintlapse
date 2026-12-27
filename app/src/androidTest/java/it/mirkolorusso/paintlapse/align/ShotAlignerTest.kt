package it.mirkolorusso.paintlapse.align

import android.util.Log
import java.util.Random
import kotlin.math.hypot
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

private const val W = 1300.0
private const val H = 1080.0

/**
 * Tela disegnata dal test (contorni e numeri, come un kit appena aperto) e fotografata da una posizione nota: si misura l'errore vero.
 * Un'ombra netta e la pittura nuova non devono spostare il fotogramma.
 */
class ShotAlignerTest {
    @Before
    fun carica() = assertTrue(OpenCv.available)

    /** [painted]: quante zone sono già dipinte, su 40. */
    private fun canvas(painted: Int): Mat {
        val random = Random(4)
        val image = Mat(Size(W, H), CvType.CV_8UC3, Scalar(230.0, 236.0, 238.0))
        repeat(40) { i ->
            val center = Point(random.nextDouble() * W, random.nextDouble() * H)
            val outline = MatOfPoint(
                *Array(9) { k ->
                    val radius = 60 + random.nextInt(110)
                    Point(center.x + radius * Math.cos(k * 0.7), center.y + radius * Math.sin(k * 0.7))
                },
            )
            val color = Scalar(random.nextInt(200).toDouble(), random.nextInt(200).toDouble(), random.nextInt(200).toDouble())
            if (i < painted) Imgproc.fillPoly(image, listOf(outline), color) else Imgproc.polylines(image, listOf(outline), true, Scalar(150.0, 130.0, 115.0), 1, Imgproc.LINE_AA)
        }
        repeat(500) {
            val at = Point(random.nextDouble() * W, random.nextDouble() * H)
            val number = (1 + random.nextInt(36)).toString()
            val onPaint = image.get(at.y.toInt(), at.x.toInt())[0] != 230.0
            if (!onPaint) Imgproc.putText(image, number, at, Imgproc.FONT_HERSHEY_SIMPLEX, 0.4, Scalar(150.0, 130.0, 115.0), 1, Imgproc.LINE_AA)
        }
        return image
    }

    private val seen by lazy { MatOfPoint2f(Point(120.0, 340.0), Point(1370.0, 390.0), Point(1395.0, 1375.0), Point(85.0, 1400.0)) }
    private val frame by lazy { MatOfPoint2f(Point(0.0, 0.0), Point(W, 0.0), Point(W, H), Point(0.0, H)) }

    private fun photo(canvas: Mat, shadow: Double): Mat {
        val image = Mat(Size(1500.0, 2000.0), CvType.CV_8UC3, Scalar(40.0, 45.0, 60.0))
        Imgproc.warpPerspective(canvas, image, Imgproc.getPerspectiveTransform(frame, seen), image.size(), Imgproc.INTER_LINEAR, Core.BORDER_TRANSPARENT)
        val light = Mat(image.size(), CvType.CV_8UC3, Scalar(255.0, 255.0, 255.0))
        if (shadow > 0) {
            val dark = 255 * (1 - shadow)
            Imgproc.fillPoly(light, listOf(MatOfPoint(Point(330.0, 200.0), Point(540.0, 200.0), Point(660.0, 1600.0), Point(450.0, 1600.0))), Scalar(dark, dark, dark))
            Imgproc.GaussianBlur(light, light, Size(0.0, 0.0), 5.0)
        }
        Core.multiply(image, light, image, 1 / 255.0)
        val noise = Mat(image.size(), CvType.CV_16SC3)
        Core.setRNGSeed(1)
        Core.randn(noise, 0.0, 2.5)
        Core.add(image, noise, image, Mat(), CvType.CV_8U)
        return image
    }

    private fun check(name: String, painted: Int, shadow: Double) {
        val reference = toComparableGray(canvas(0))
        val previous = toComparableGray(canvas(painted / 2))
        val result = ShotAligner.align(toComparableGray(photo(canvas(painted), shadow)), reference, previous)
        assertTrue("$name: $result", result is AlignResult.Aligned)
        val corners = MatOfPoint2f()
        Core.perspectiveTransform(seen, corners, (result as AlignResult.Aligned).homography)
        val error = corners.toArray().zip(frame.toArray()).maxOf { (a, b) -> hypot(a.x - b.x, a.y - b.y) }
        Log.i("Residuo", "$name: errore %.2f px, score %.2f".format(error, result.score))
        assertTrue("$name: errore %.2f px, score %.2f".format(error, result.score), error < 1.0)
    }

    @Test fun telaBianca() = check("bianca", painted = 0, shadow = 0.0)

    @Test fun telaBiancaConOmbraNetta() = check("bianca con ombra", painted = 0, shadow = 0.5)

    @Test fun moltaPitturaNuova() = check("pittura nuova", painted = 20, shadow = 0.0)

    @Test fun pitturaNuovaEOmbraNetta() = check("pittura e ombra", painted = 12, shadow = 0.5)
}
