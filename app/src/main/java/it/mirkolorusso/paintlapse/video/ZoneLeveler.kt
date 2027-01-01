package it.mirkolorusso.paintlapse.video

import android.util.Log
import it.mirkolorusso.paintlapse.align.LightNormalizer
import it.mirkolorusso.paintlapse.align.withMats
import java.io.File
import java.io.IOException
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc

private const val TAG = "ZoneLeveler"

/** Cambia quando cambia il calcolo: le misure salvate con quello vecchio non valgono più. */
private const val VERSION = 1

/** Salto di colore da un punto al vicino oltre il quale c'è un confine. Uno schiarimento di luce è graduale e resta sotto. */
private const val BORDER = 2.2f

/** Quota della tela occupata da una zona: più piccola non si misura, più grande sono probabilmente più colori simili (il cielo). */
private val ZONE_SHARE = 0.0008..0.05

/** Luminosità mediana fino a cui una zona è scura. Sul chiaro un riflesso non si nota, e zone vicine si distinguono male. */
private const val DARK = 110.0

/** Quanto è morbido lo schiarimento, in pixel: la trama della pittura resta com'è. */
private const val SOFT = 14.0

/** Di quanti livelli si corregge al massimo, in su e in giù. */
private const val MAX_LIGHTEN = 15f
private const val MAX_DARKEN = 40f

/** Differenza dall'ultima foto fino a cui la pittura è la stessa, e quella oltre cui non lo è di certo (tela ancora bianca). */
private const val SAME = 25.0
private const val OTHER = 50.0

/** Lo zero nel file delle misure, che tiene solo numeri positivi. */
private const val ZERO = 128.0

/**
 * In un paint by numbers ogni zona ha una tinta sola: se una parte è più chiara del resto è luce. Serve per i riflessi presenti in **tutte** le
 * foto, dove manca una versione pulita da copiare. Le zone si cercano nell'ultima foto, la correzione è la stessa per tutte: niente sbalzi.
 */
class ZoneLeveler(private val dir: File) {
    /** Quanto togliere a ogni punto, per canale, prima della luce finale [gain]. Va rilasciato. [last]: l'ultima foto, già corretta. */
    fun measure(last: File, gain: Mat?): Mat = withMats {
        val saved = File(dir, "v$VERSION-${last.nameWithoutExtension}.png")
        val stored = mat()
        if (!saved.isFile) {
            val image = own(Imgcodecs.imread(last.path, Imgcodecs.IMREAD_COLOR))
            if (image.empty()) throw IOException("fotogramma illeggibile: $last")
            val excess = excess(if (gain == null) image else own(LightNormalizer.apply(image, gain)))
            own(excess)
            if (gain != null) {
                // Misurato con la luce finale, si applica prima: così vale anche se quella luce è attenuata.
                val full = mat()
                Imgproc.resize(gain, full, image.size(), 0.0, 0.0, Imgproc.INTER_CUBIC)
                Core.divide(excess, full, excess)
            }
            excess.convertTo(stored, CvType.CV_8U, 1.0, ZERO)
            dir.mkdirs()
            val staging = File(dir, "tmp-${saved.name}")
            if (!Imgcodecs.imwrite(staging.path, stored) || !staging.renameTo(saved)) {
                staging.delete()
                throw IOException("misura non scritta: $saved")
            }
        }
        Mat().also { own(Imgcodecs.imread(saved.path, Imgcodecs.IMREAD_COLOR)).convertTo(it, CvType.CV_32F, 1.0, -ZERO) }
    }

    /** [image] corretta in parte ([level] da 0 a [Corrections.FULL]), dove la pittura è quella di [last]. Restituisce un nuovo `Mat`. */
    fun apply(image: Mat, last: Mat, excess: Mat, level: Int): Mat = withMats {
        val far = mat()
        Core.absdiff(image, last, far)
        far.convertTo(far, CvType.CV_32F)
        Imgproc.GaussianBlur(far, far, Size(), 2.0)
        val weight = mat()
        Core.transform(far, weight, own(Mat(1, 3, CvType.CV_32F, Scalar.all(1.0 / 3))))
        // 1 dove la pittura è la stessa, 0 dove è un'altra, in mezzo sfuma.
        weight.convertTo(weight, CvType.CV_32F, -1 / (OTHER - SAME), OTHER / (OTHER - SAME))
        Core.min(weight, Scalar.all(1.0), weight)
        Core.max(weight, Scalar.all(0.0), weight)
        val weights = mat()
        Core.merge(listOf(weight, weight, weight), weights)
        Core.multiply(weights, excess, weights, level / Corrections.FULL.toDouble())
        val result = mat()
        image.convertTo(result, CvType.CV_32F)
        Core.subtract(result, weights, result)
        Mat().also { result.convertTo(it, CvType.CV_8U) }
    }

    /** Lo schiarimento dentro ogni zona scura e chiusa, rispetto alla sua parte più scura. */
    private fun excess(image: Mat): Mat = withMats {
        val result = Mat.zeros(image.size(), CvType.CV_32FC3)
        val labels = mat()
        val stats = mat()
        val count = Imgproc.connectedComponentsWithStats(own(insides(image)), labels, stats, mat(), 4, CvType.CV_32S)
        val total = image.total().toDouble()
        var zones = 0
        for (zone in 1 until count) {
            fun stat(column: Int) = stats.get(zone, column)[0].toInt()
            if (stat(Imgproc.CC_STAT_AREA) / total !in ZONE_SHARE) continue
            val margin = (SOFT * 3).toInt()
            val x = (stat(Imgproc.CC_STAT_LEFT) - margin).coerceAtLeast(0)
            val y = (stat(Imgproc.CC_STAT_TOP) - margin).coerceAtLeast(0)
            val right = (stat(Imgproc.CC_STAT_LEFT) + stat(Imgproc.CC_STAT_WIDTH) + margin).coerceAtMost(image.cols())
            val bottom = (stat(Imgproc.CC_STAT_TOP) + stat(Imgproc.CC_STAT_HEIGHT) + margin).coerceAtMost(image.rows())
            val box = Rect(x, y, right - x, bottom - y)
            if (level(own(image.submat(box)), own(labels.submat(box)), zone, own(result.submat(box)))) zones++
        }
        Imgproc.GaussianBlur(result, result, Size(), 1.5)
        Log.i(TAG, "$zones zone scure livellate")
        result
    }

    /** Bianco dentro le zone, nero sui confini. */
    private fun insides(image: Mat): Mat = withMats {
        val flat = mat()
        Imgproc.pyrMeanShiftFiltering(image, flat, 6.0, 14.0)
        Imgproc.medianBlur(flat, flat, 7)
        Imgproc.cvtColor(flat, flat, Imgproc.COLOR_BGR2Lab)
        val jump = mat()
        val dx = mat()
        val dy = mat()
        Imgproc.Sobel(flat, dx, CvType.CV_32F, 1, 0, 3, 0.25)
        Imgproc.Sobel(flat, dy, CvType.CV_32F, 0, 1, 3, 0.25)
        Core.max(own(abs(dx)), own(abs(dy)), jump)
        val channels = ArrayList<Mat>()
        Core.split(jump, channels)
        channels.forEach(::own)
        // La luce cambia soprattutto la luminosità: lì serve un salto più netto.
        channels[0].convertTo(channels[0], CvType.CV_32F, 1 / 1.6)
        Core.max(channels[0], channels[1], channels[0])
        Core.max(channels[0], channels[2], channels[0])
        val inside = Mat()
        Core.compare(channels[0], Scalar.all(BORDER.toDouble()), inside, Core.CMP_LT)
        Imgproc.erode(inside, inside, own(Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(3.0, 3.0))))
        inside
    }

    private fun abs(image: Mat): Mat = withMats { Mat().also { Core.absdiff(image, Scalar.all(0.0), it) } }

    /** Scrive in [out] lo schiarimento della [zone]; false se non è scura. */
    private fun level(image: Mat, labels: Mat, zone: Int, out: Mat): Boolean = withMats {
        val mask = mat()
        Core.compare(labels, Scalar.all(zone.toDouble()), mask, Core.CMP_EQ)
        val size = (image.total()).toInt()
        val inside = ByteArray(size).also { mask.get(0, 0, it) }
        // Media sfumata dei soli punti della zona: quelli fuori non contano.
        val part = mat()
        mask.convertTo(part, CvType.CV_32F, 1 / 255.0)
        val parts = mat()
        Core.merge(listOf(part, part, part), parts)
        val smooth = mat()
        image.convertTo(smooth, CvType.CV_32F)
        Core.multiply(smooth, parts, smooth)
        Imgproc.GaussianBlur(smooth, smooth, Size(), SOFT)
        Imgproc.GaussianBlur(parts, parts, Size(), SOFT)
        Core.max(parts, Scalar.all(1e-3), parts)
        Core.divide(smooth, parts, smooth)
        val s = FloatArray(size * 3).also { smooth.get(0, 0, it) }
        fun light(i: Int) = 0.11f * s[i * 3] + 0.59f * s[i * 3 + 1] + 0.30f * s[i * 3 + 2]
        val lights = (0 until size).filter { inside[it] != 0.toByte() }.sortedBy(::light)
        if (light(lights[lights.size / 2]) >= DARK) return false

        // Il colore vero è quello del quarto più scuro: un riflesso schiarisce soltanto.
        val clean = lights.subList(0, lights.size / 4 + 1)
        val wanted = FloatArray(3) { ch -> clean.sumOf { s[it * 3 + ch].toDouble() }.toFloat() / clean.size }
        val darkest = 0.11f * wanted[0] + 0.59f * wanted[1] + 0.30f * wanted[2]
        // Fino al confine, che dalle zone era rimasto fuori.
        Imgproc.dilate(mask, mask, own(Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(7.0, 7.0))))
        mask.get(0, 0, inside)
        val d = FloatArray(size * 3).also { out.get(0, 0, it) }
        for (i in 0 until size) {
            if (inside[i] == 0.toByte()) continue
            val part4 = ((light(i) - darkest) / 4).coerceIn(0f, 1f)
            for (ch in 0 until 3) d[i * 3 + ch] = ((s[i * 3 + ch] - wanted[ch]) * part4).coerceIn(-MAX_LIGHTEN, MAX_DARKEN)
        }
        out.put(0, 0, d)
        true
    }

    /** Via le misure più vecchie di [before] (ms dal 1970). */
    fun forget(before: Long) {
        dir.listFiles { f -> f.lastModified() < before }?.forEach { it.delete() }
    }
}
