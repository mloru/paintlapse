package it.mirkolorusso.paintlapse.video

import kotlin.random.Random
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.imgproc.Imgproc

internal const val WIDTH = 1000
internal const val HEIGHT = 800
internal const val CELL = 100
internal const val SHOTS = 8

/** La tela alla foto [shot]: ogni casella si dipinge a una foto precisa, qualcuna mai. */
internal fun drawnCanvas(shot: Int, seed: Int = 7): Mat {
    val random = Random(seed)
    val image = Mat(HEIGHT, WIDTH, CvType.CV_8UC3, Scalar(228.0, 236.0, 238.0))
    for (y in 0 until HEIGHT step CELL) for (x in 0 until WIDTH step CELL) {
        val color = Scalar(List(3) { random.nextInt(40, 225).toDouble() }.toDoubleArray())
        val cell = Rect(x, y, CELL, CELL)
        if (random.nextInt(1, SHOTS + 3) <= shot) Imgproc.rectangle(image, cell, color, -1)
        else Imgproc.putText(image, "${x / CELL}", Point(x + 40.0, y + 60.0), Imgproc.FONT_HERSHEY_SIMPLEX, 0.6, Scalar(150.0, 130.0, 120.0), 1)
        Imgproc.rectangle(image, cell, Scalar(150.0, 130.0, 120.0), 1)
    }
    return image
}
