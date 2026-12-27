package it.mirkolorusso.paintlapse.video

import android.graphics.Bitmap
import android.graphics.Canvas
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc

/** Solo la striscia in alto o in basso in cui sta la data: sommarla a ogni fotogramma costa poco. */
private const val STRIP = 6

/**
 * La data di una foto, già disegnata e pronta da sovrapporre ai fotogrammi. OpenCV sa scrivere solo con caratteri molto poveri, quindi
 * la scritta la fa Android su una bitmap trasparente. [ink] e [keep] li libera chi li ha creati.
 */
internal class DateLayer(private val ink: Mat, private val keep: Mat) {
    private var firstRow = 0

    fun draw(width: Int, height: Int, text: String, stamp: DateStamp) {
        val rows = height / STRIP
        firstRow = if (stamp.position.isTop) 0 else height - rows
        val bitmap = Bitmap.createBitmap(width, rows, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap).apply { translate(0f, -firstRow.toFloat()) }
        drawDate(canvas, width.toFloat(), height.toFloat(), text, stamp)
        Utils.bitmapToMat(bitmap, ink) // RGBA, colori già moltiplicati per la trasparenza
        bitmap.recycle()
        Core.extractChannel(ink, keep, 3)
        Core.bitwise_not(keep, keep)
        Imgproc.cvtColor(keep, keep, Imgproc.COLOR_GRAY2BGR)
        Imgproc.cvtColor(ink, ink, Imgproc.COLOR_RGBA2BGR)
    }

    /** Dove la scritta è piena resta solo lei, dove è trasparente resta la foto. */
    fun applyTo(frame: Mat) {
        val strip = frame.rowRange(firstRow, firstRow + ink.rows())
        Core.multiply(strip, keep, strip, 1 / 255.0)
        Core.add(strip, ink, strip)
        strip.release()
    }
}
