package it.mirkolorusso.paintlapse.video

import android.media.Image
import it.mirkolorusso.paintlapse.align.withMats
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/**
 * Fotogramma in YUV 4:2:0, il formato degli encoder video: luminosità (Y) a piena risoluzione, colore (U e V) a metà.
 * Conversione BT.709 a intervallo limitato, quella attesa per un video HD: OpenCV offre solo BT.601, che darebbe colori spostati.
 */
class YuvFrame(private val width: Int, private val height: Int) {
    private val y = ByteArray(width * height)
    private val u = ByteArray(width * height / 4)
    private val v = ByteArray(width * height / 4)

    fun load(bgr: Mat) = withMats {
        val matrix = own(Mat(3, 4, CvType.CV_32F)).apply {
            put(
                0, 0,
                0.0620, 0.6142, 0.1826, 16.0,
                0.4392, -0.3386, -0.1006, 128.0,
                -0.0403, -0.3989, 0.4392, 128.0,
            )
        }
        val yuv = mat()
        Core.transform(bgr, yuv, matrix)
        val plane = mat()
        Core.extractChannel(yuv, plane, 0)
        plane.get(0, 0, y)
        val half = Size(width / 2.0, height / 2.0)
        for ((channel, out) in listOf(1 to u, 2 to v)) {
            Core.extractChannel(yuv, plane, channel)
            val small = mat()
            Imgproc.resize(plane, small, half, 0.0, 0.0, Imgproc.INTER_AREA)
            small.get(0, 0, out)
        }
    }

    /** Ogni telefono dispone i piani a modo suo: [Image] dice distanza tra righe e tra pixel, e la si rispetta. */
    fun writeTo(image: Image) {
        writePlane(image.planes[0], y, width, height)
        writePlane(image.planes[1], u, width / 2, height / 2)
        writePlane(image.planes[2], v, width / 2, height / 2)
    }

    private fun writePlane(plane: Image.Plane, data: ByteArray, w: Int, h: Int) {
        val buffer = plane.buffer
        val base = buffer.position()
        for (row in 0 until h) {
            var at = base + row * plane.rowStride
            if (plane.pixelStride == 1) {
                buffer.position(at)
                buffer.put(data, row * w, w)
            } else {
                for (col in 0 until w) {
                    buffer.put(at, data[row * w + col])
                    at += plane.pixelStride
                }
            }
        }
    }
}
