package it.mirkolorusso.paintlapse.video

import android.util.Log
import it.mirkolorusso.paintlapse.align.MatScope
import it.mirkolorusso.paintlapse.align.withMats
import java.io.File
import java.io.IOException
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc

private const val TAG = "GlareRemover"

/** Da cambiare quando cambia il calcolo (vedi [FrameCache]). */
private const val VERSION = 2

/** Foto prima e dopo in cui cercare la stessa pittura senza riflesso. Ognuna occupa circa 1,5 MB finché serve. */
private const val AROUND = 8

/** Quanto bianco aggiunge un riflesso: sotto non si vede, sopra è più probabile che la pittura sia un'altra. */
private const val MIN_VEIL = 0.05f
private const val MAX_VEIL = 0.38f

/** Nei punti dove la lampada si specchia in pieno il velo è più forte: vale solo se attorno è già riflesso. */
private const val MAX_SPARK = 0.85f

/** Dove una foto precedente mostra già la stessa pittura, e quindi tela non può essere, si accetta un velo più forte. */
private const val MAX_KNOWN_VEIL = 0.6f

/** Distanza dalla retta «stesso colore più bianco», in livelli e in parte della differenza: oltre, il colore è un altro. */
private const val MAX_OFF = 8f
private const val MAX_OFF_PART = 0.3f

/** Numeri e contorni stampati: più scuri di così rispetto a ciò che hanno attorno. */
private const val PRINTED = 14

/** Di quanto un'altra foto dev'essere più scura della migliore trovata finora, sommando i tre colori. */
private const val DARKER = 9

/** Contorno fra due colori nell'altra foto: lì un pixel di spostamento sembrerebbe un velo, e il bordo verrebbe seghettato: lì non si cercano le scintille. */
private const val EDGE_STEP = 40

/** Di quanto la tela bianca lì accanto dev'essere più chiara dell'altra foto perché il punto sia un misto di tela e pittura, non un riflesso. */
private const val CANVAS_STEP = 60

/** Una riga chiara e stretta in mezzo allo scuro, più forte di così, è un filetto di tela non dipinto. */
private const val THREAD = 35

/** La grana che luccica sulla pittura scura: fin dove è «scura», quanto può sporgere un granello, quanto ne resta. */
private const val DARK_PAINT = 0.45
private const val GRAIN = 0.16
private const val GRAIN_LEFT = 0.3

/** Parte della tela sotto la quale non vale la pena di ritoccare la foto. */
private const val MIN_AREA = 0.002

/**
 * Toglie il velo chiaro della lampada sulla pittura lucida: cambia con la posizione del telefono, e fa sembrare che il colore vada e venga.
 *
 * In un paint by numbers una zona dipinta non sbiadisce verso il bianco. Se in una foto vicina la stessa pittura è più scura e più piena,
 * quella è la versione vera e prende il posto di questa, anche nella prima e nell'ultima foto. «Stessa pittura» vuol dire che il colore di
 * adesso è quello dell'altra foto più un po' di bianco: un colore diverso non sta su quella retta. La tela non dipinta non si tocca.
 * Le decisioni si prendono su immagini dimezzate; i punti si copiano a piena risoluzione.
 */
class GlareRemover(dir: File) {
    private val cache = FrameCache(dir, VERSION, "riflessi")

    /** Come [ShadowRemover.clean]. */
    fun clean(frames: List<File>, onStep: (Float) -> Unit = {}): List<File> = cache.retouch(frames) { target ->
        val near = HashMap<Int, Half>() // solo le foto che servono adesso
        frames.indices.filter { t ->
            near.keys.removeAll { it < t - AROUND }
            val others = (maxOf(0, t - AROUND)..minOf(frames.lastIndex, t + AROUND)).sortedBy { abs(it - t) }
            for (i in others) near.getOrPut(i) { half(frames[i]) }
            val changed = clean(t, others.drop(1), near, frames, target(t))
            onStep((t + 1f) / frames.size)
            changed
        }
    }

    fun forget(before: Long) = cache.forget(before)

    /** Una foto dimezzata: colori appena sfocati, quanto ogni punto è più scuro dei dintorni, e il suo bianco. */
    private class Half(val cols: Int, val rows: Int, val color: ByteArray, val print: ByteArray, val step: ByteArray, val canvas: ByteArray, val thread: ByteArray, val white: Float)

    private fun half(file: File): Half = withMats {
        val small = mat()
        val image = own(read(file))
        Imgproc.resize(image, small, Size(image.cols() / 2.0, image.rows() / 2.0), 0.0, 0.0, Imgproc.INTER_AREA)
        val gray = mat()
        Imgproc.cvtColor(small, gray, Imgproc.COLOR_BGR2GRAY)
        val threads = mat()
        Imgproc.medianBlur(gray, threads, 3) // senza i granelli isolati: le righe restano
        Imgproc.morphologyEx(threads, threads, Imgproc.MORPH_TOPHAT, square(9))
        Imgproc.dilate(threads, threads, square(5))
        val steps = mat()
        Imgproc.medianBlur(gray, steps, 5) // senza i granelli, che non sono contorni
        Imgproc.morphologyEx(steps, steps, Imgproc.MORPH_GRADIENT, square(3))
        Imgproc.morphologyEx(gray, gray, Imgproc.MORPH_BLACKHAT, square(9))
        Imgproc.dilate(gray, gray, square(3))
        Imgproc.GaussianBlur(small, small, Size(0.0, 0.0), 1.0)
        val color = ByteArray(small.rows() * small.cols() * 3).also { small.get(0, 0, it) }
        val print = ByteArray(small.rows() * small.cols()).also { gray.get(0, 0, it) }
        val step = ByteArray(print.size).also { steps.get(0, 0, it) }
        val thread = ByteArray(print.size).also { threads.get(0, 0, it) }
        val counts = IntArray(256)
        for (i in print.indices) counts[max(color.at(i * 3), max(color.at(i * 3 + 1), color.at(i * 3 + 2)))]++
        var left = print.size / 200
        var white = 255
        while (white > 1 && left >= counts[white]) left -= counts[white--]
        // La luminosità della tela (o di ciò che le somiglia) più vicina a ogni punto; zero se non ce n'è.
        val canvas = ByteArray(print.size) { i ->
            val b = color.at(i * 3)
            val g = color.at(i * 3 + 1)
            val r = color.at(i * 3 + 2)
            val low = minOf(b, g, r)
            if (low > 0.55f * white && maxOf(b, g, r) - low < 0.2f * white) low.toByte() else 0
        }
        val around = own(Mat(small.rows(), small.cols(), CvType.CV_8U)).apply { put(0, 0, canvas) }
        Imgproc.dilate(around, around, square(5))
        around.get(0, 0, canvas)
        Half(small.cols(), small.rows(), color, print, step, canvas, thread, white.toFloat())
    }

    private fun clean(t: Int, others: List<Int>, near: Map<Int, Half>, frames: List<File>, target: File): Boolean = withMats {
        val now = near.getValue(t)
        val n = now.print.size
        val darkest = IntArray(n) { Int.MAX_VALUE }
        val source = IntArray(n) { -1 } // da quale foto prendere ogni punto
        val veiled = ByteArray(n)
        val painted = BooleanArray(n) // dove una foto precedente mostra già questa pittura
        for (s in others.sortedBy { it > t }) { // prima le precedenti, dalla più vicina; poi le successive
            val other = near.getValue(s)
            if (other.cols != now.cols || other.rows != now.rows) continue
            val sure = ByteArray(n)
            val spark = ByteArray(n)
            compare(now, other, earlier = s < t, painted, sure, spark)
            // Le scintille contano solo in mezzo ai punti sicuri.
            val closed = own(Mat(now.rows, now.cols, CvType.CV_8U)).apply { put(0, 0, sure) }
            Imgproc.morphologyEx(closed, closed, Imgproc.MORPH_CLOSE, square(9))
            val inside = ByteArray(n).also { closed.get(0, 0, it) }
            for (i in 0 until n) {
                if (sure[i] == NO && (spark[i] == NO || inside[i] == NO)) continue
                val light = other.color.at(i * 3) + other.color.at(i * 3 + 1) + other.color.at(i * 3 + 2)
                if (sure[i] != MAYBE) veiled[i] = YES
                if (light < darkest[i] - DARKER) {
                    darkest[i] = light
                    source[i] = s
                }
            }
        }
        val mask = own(Mat(now.rows, now.cols, CvType.CV_8U)).apply { put(0, 0, veiled) }
        // Via le strisce sottili: sono contorni appena spostati fra una foto e l'altra.
        Imgproc.morphologyEx(mask, mask, Imgproc.MORPH_CLOSE, square(3))
        Imgproc.morphologyEx(mask, mask, Imgproc.MORPH_OPEN, square(7))
        val area = Core.countNonZero(mask) / n.toDouble()
        if (area < MIN_AREA) return false
        // Più larga, perché la sfumatura non lasci un filo di velo lungo i bordi: dove non c'è niente da copiare resta la foto com'è.
        Imgproc.dilate(mask, mask, square(9))
        Log.d(TAG, "${frames[t].name}: riflesso sul %.1f%% della tela".format(area * 100))

        val image = own(read(frames[t]))
        val fill = own(image.clone())
        for (s in others) {
            val from = ByteArray(n) { if (source[it] == s) YES else NO }
            if (from.none { it == YES }) continue
            val where = own(Mat(now.rows, now.cols, CvType.CV_8U)).apply { put(0, 0, from) }
            Imgproc.resize(where, where, image.size(), 0.0, 0.0, Imgproc.INTER_LINEAR)
            Imgproc.GaussianBlur(where, where, Size(0.0, 0.0), 1.0) // passaggio morbido fra una foto e l'altra
            own(blend(fill, own(read(frames[s])), where)).copyTo(fill)
        }
        Imgproc.resize(mask, mask, image.size(), 0.0, 0.0, Imgproc.INTER_LINEAR)
        Imgproc.GaussianBlur(mask, mask, Size(0.0, 0.0), 3.0)
        cache.write(own(calmGrain(own(blend(image, fill, mask)), now.white.toDouble())), target)
        true
    }

    /**
     * Per ogni punto: in [sure] [YES] se in [now] c'è la pittura di [other] sotto un velo, [MAYBE] se è la stessa senza velo; in [spark] [YES] se il
     * velo sarebbe molto forte.
     */
    private fun compare(now: Half, other: Half, earlier: Boolean, painted: BooleanArray, sure: ByteArray, spark: ByteArray) {
        val lamp = now.white * 1.08f
        for (i in sure.indices) {
            val b = now.color.at(i * 3)
            val g = now.color.at(i * 3 + 1)
            val r = now.color.at(i * 3 + 2)
            // Tela, o pittura quasi bianca. Se però prima lì c'era già del colore, tela non è: è un riflesso forte.
            val known = earlier || painted[i]
            if (pale(now, i) && (!known || pale(other, i))) continue
            // Il numero stampato che nel frattempo è stato coperto non deve tornare.
            val print = other.print.at(i)
            if (print > PRINTED && now.print.at(i) < 0.6f * print) continue
            val pb = other.color.at(i * 3)
            val pg = other.color.at(i * 3 + 1)
            val pr = other.color.at(i * 3 + 2)
            // Da una foto successiva non si prende la pittura accanto alla tela: un filetto non ancora dipinto sembrerebbe un riflesso.
            if (!known && (now.thread.at(i) > THREAD || now.canvas.at(i) - maxOf(pb, pg, pr) > CANVAS_STEP)) continue
            val db = (b - pb).toFloat()
            val dg = (g - pg).toFloat()
            val dr = (r - pr).toFloat()
            val wb = lamp - pb
            val wg = lamp - pg
            val wr = lamp - pr
            val veil = (db * wb + dg * wg + dr * wr) / max(wb * wb + wg * wg + wr * wr, 1f)
            if (veil < -0.03f || veil > (if (!known || other.step.at(i) > EDGE_STEP) MAX_VEIL else MAX_SPARK)) continue
            val off = length(db - veil * wb, dg - veil * wg, dr - veil * wr)
            if (off > max(MAX_OFF, MAX_OFF_PART * length(db, dg, dr))) continue
            if (earlier && other.canvas.at(i) == 0 && other.thread.at(i) <= THREAD) painted[i] = true
            if (veil > (if (painted[i]) MAX_KNOWN_VEIL else MAX_VEIL)) spark[i] = YES else sure[i] = if (veil > MIN_VEIL) YES else MAYBE
        }
    }

    private fun pale(photo: Half, i: Int): Boolean {
        val b = photo.color.at(i * 3)
        val g = photo.color.at(i * 3 + 1)
        val r = photo.color.at(i * 3 + 2)
        val low = minOf(b, g, r)
        return low > 0.70f * photo.white && maxOf(b, g, r) - low < 0.2f * photo.white
    }

    private fun length(a: Float, b: Float, c: Float) = sqrt(a * a + b * b + c * c)

    private fun ByteArray.at(i: Int) = this[i].toInt() and 0xFF

    private fun MatScope.square(side: Int) = own(Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(side.toDouble(), side.toDouble())))

    private fun read(file: File): Mat = Imgcodecs.imread(file.path, Imgcodecs.IMREAD_COLOR).also {
        if (it.empty()) throw IOException("fotogramma illeggibile: $file")
    }

    /** Spegne i granelli di luce sulla trama della tela, solo in mezzo alla pittura scura: contorni e segni più forti restano. */
    private fun calmGrain(image: Mat, white: Double): Mat = withMats {
        val calm = mat()
        Imgproc.medianBlur(image, calm, 9)
        Imgproc.GaussianBlur(calm, calm, Size(0.0, 0.0), 1.5)
        val base = mat()
        Imgproc.cvtColor(calm, base, Imgproc.COLOR_BGR2GRAY)
        val grain = mat()
        Imgproc.cvtColor(image, grain, Imgproc.COLOR_BGR2GRAY)
        Core.subtract(grain, base, grain) // sotto zero diventa zero: si guardano solo i punti più chiari
        val edges = mat()
        Imgproc.morphologyEx(base, edges, Imgproc.MORPH_GRADIENT, square(7))
        val where = mat()
        Core.inRange(grain, Scalar(1.0), Scalar(GRAIN * white), where)
        val dark = mat()
        Core.inRange(base, Scalar(0.0), Scalar(DARK_PAINT * white), dark)
        Core.bitwise_and(where, dark, where)
        val flat = mat()
        Core.inRange(edges, Scalar(0.0), Scalar(0.10 * white), flat)
        Core.bitwise_and(where, flat, where)
        Core.multiply(where, Scalar(1 - GRAIN_LEFT), where)
        blend(image, calm, where)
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

    private companion object {
        const val NO: Byte = 0
        const val MAYBE: Byte = 127
        const val YES: Byte = -1 // 255 senza segno
    }
}
