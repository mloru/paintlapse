package it.mirkolorusso.paintlapse.video

import android.util.Log
import it.mirkolorusso.paintlapse.align.withMats
import java.io.File
import java.io.IOException
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc

private const val TAG = "GlareRemover"

/** Da cambiare quando cambia il calcolo (vedi [FrameCache]). */
private const val VERSION = 1

/** Foto successive in cui cercare la stessa zona senza riflesso. */
private const val AFTER = 4

/** Differenze in Lab a 8 bit (la luminosità va da 0 a 255): entro queste un punto è uguale prima e dopo. */
private val SAME = Scalar(10.0, 6.0, 6.0)

/** Di quanto dev'essere più chiaro che prima e dopo, perché sia un riflesso. */
private const val LIGHTER = 8.0

/** Parte della tela sotto la quale non vale la pena di ritoccare la foto. */
private const val MIN_AREA = 0.002

/**
 * Toglie il velo chiaro della lampada sulla pittura lucida: cambia con la posizione del telefono, e fa sembrare che il colore vada e venga.
 * Solita regola: la luce va e torna, la pittura resta. Dove una zona è uguale prima e dopo ma in mezzo è più chiara, si rimette quello che
 * c'era. La prima e l'ultima foto non si toccano: senza un prima e un dopo, un velo e una mano di pittura più chiara sono indistinguibili.
 */
class GlareRemover(dir: File) {
    private val cache = FrameCache(dir, VERSION, "riflessi")

    /** Come [ShadowRemover.clean]. */
    fun clean(frames: List<File>, onStep: (Float) -> Unit = {}): List<File> = cache.retouch(frames) { target ->
        val result = frames.toMutableList()
        (1 until frames.lastIndex).filter { t ->
            val changed = clean(result[t - 1], frames[t], frames.subList(t + 1, minOf(t + 1 + AFTER, frames.size)), target(t))
            if (changed) result[t] = target(t) // pulita: fa da confronto per la prossima
            onStep(t.toFloat() / frames.lastIndex)
            changed
        }
    }

    fun forget(before: Long) = cache.forget(before)

    private fun clean(earlier: File, file: File, later: List<File>, target: File): Boolean = withMats {
        val before = own(read(earlier))
        val now = own(read(file))
        val size = now.size()
        if (before.size() != size) return false
        val beforeLab = own(lab(before))
        val nowLab = own(lab(now))
        val fill = own(now.clone())
        val known = own(Mat.zeros(size, CvType.CV_8U))
        val glare = own(Mat.zeros(size, CvType.CV_8U))
        for (next in later) withMats {
            val after = own(read(next))
            if (after.size() != size) return@withMats
            val afterLab = own(lab(after))
            val same = own(same(beforeLab, afterLab))
            same.setTo(Scalar.all(0.0), known) // vince la foto più vicina
            val middle = mat()
            Core.addWeighted(before, 0.5, after, 0.5, 0.0, middle)
            middle.copyTo(fill, same)
            val veil = own(lighter(nowLab, beforeLab, afterLab))
            Core.bitwise_and(veil, same, veil)
            Core.bitwise_or(glare, veil, glare)
            Core.bitwise_or(known, same, known)
        }
        // Via i puntini (rumore e contorni appena spostati), poi un bordo morbido.
        val grain = own(Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(5.0, 5.0)))
        val around = own(Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(13.0, 13.0)))
        Imgproc.morphologyEx(glare, glare, Imgproc.MORPH_OPEN, grain)
        val area = Core.countNonZero(glare) / size.area()
        if (area < MIN_AREA) return false
        Imgproc.dilate(glare, glare, around)
        Imgproc.GaussianBlur(glare, glare, Size(0.0, 0.0), 3.0)
        val outside = mat()
        Core.bitwise_not(known, outside)
        glare.setTo(Scalar.all(0.0), outside)
        Log.d(TAG, "${file.name}: riflesso sul %.1f%% della tela".format(area * 100))
        cache.write(own(blend(now, fill, glare)), target)
        true
    }

    private fun read(file: File): Mat = Imgcodecs.imread(file.path, Imgcodecs.IMREAD_COLOR).also {
        if (it.empty()) throw IOException("fotogramma illeggibile: $file")
    }

    /** Colori Lab, appena sfocati: la trama della tela e il rumore non contano. */
    private fun lab(image: Mat): Mat = Mat().also {
        Imgproc.GaussianBlur(image, it, Size(0.0, 0.0), 2.0)
        Imgproc.cvtColor(it, it, Imgproc.COLOR_BGR2Lab)
    }

    private fun same(a: Mat, b: Mat): Mat = withMats {
        val d = mat()
        Core.absdiff(a, b, d)
        Mat().also { Core.inRange(d, Scalar.all(0.0), SAME, it) }
    }

    /** Dove [now] è più chiara sia di [before] sia di [after]. */
    private fun lighter(now: Mat, before: Mat, after: Mat): Mat = withMats {
        val highest = mat()
        Core.max(before, after, highest)
        val d = mat()
        Core.subtract(now, highest, d)
        Core.extractChannel(d, d, 0)
        Mat().also { Core.compare(d, Scalar.all(LIGHTER), it, Core.CMP_GT) }
    }

    /** [fill] dove [alpha] è 255, [image] dove è 0. */
    private fun blend(image: Mat, fill: Mat, alpha: Mat): Mat = withMats {
        val a = mat()
        Imgproc.cvtColor(alpha, a, Imgproc.COLOR_GRAY2BGR)
        a.convertTo(a, CvType.CV_32F, 1 / 255.0)
        val base = mat()
        image.convertTo(base, CvType.CV_32F)
        val d = mat()
        fill.convertTo(d, CvType.CV_32F)
        Core.subtract(d, base, d)
        Core.multiply(d, a, d)
        Core.add(base, d, base)
        Mat().also { base.convertTo(it, CvType.CV_8U) }
    }
}
