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
private const val VERSION = 5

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

/**
 * Dove la pittura c'era già, [MAX_OFF] non è fisso: si misura quanto si discosta di solito la stessa pittura fra quelle due foto, e oltre
 * [UNUSUAL] volte lo scarto tipico il colore è un altro. Così il limite segue la luce, la fotocamera e il quadro. Gli estremi evitano assurdità.
 */
private const val UNUSUAL = 4.5f
private const val LEAST_OFF = 6f
private const val MOST_OFF = 20f

/** Parte della tela che dev'essere dipinta in tutte e due le foto perché la misura valga. */
private const val MIN_SAMPLE = 0.02

/** Per quella misura basta un punto ogni tanti. */
private const val SAMPLE = 7

/** Un colore che cambia e resta cambiato è pittura nuova, non luce: quante foto prima e dopo servono per dirlo, e quanto devono somigliarsi. */
private const val STEADY_BEFORE = 2
private const val STEADY_AFTER = 3
private const val STEADY = 14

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

/** Quanto può essere colorata la tela sotto una lampada: il canale più debole contro il più forte. Con una lampada calda vera è circa 0,7. */
private const val MIN_CANVAS = 0.5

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
        val neutral = neutral(frames[0])
        frames.indices.filter { t ->
            near.keys.removeAll { it < t - AROUND }
            val others = (maxOf(0, t - AROUND)..minOf(frames.lastIndex, t + AROUND)).sortedBy { abs(it - t) }
            for (i in others) near.getOrPut(i) { half(frames[i], neutral) }
            val changed = clean(t, others.drop(1), near, frames, target(t))
            onStep((t + 1f) / frames.size)
            changed
        }
    }

    fun forget(before: Long) = cache.forget(before)

    /** Una foto dimezzata: colori appena sfocati, quanto ogni punto è più scuro dei dintorni, e il suo bianco. */
    private class Half(val cols: Int, val rows: Int, val color: ByteArray, val print: ByteArray, val step: ByteArray, val canvas: ByteArray, val thread: ByteArray, val white: Float)

    /**
     * Quanto moltiplicare blu, verde e rosso perché la tela sia bianca. Sotto una lampada calda è beige, e senza questo sembrerebbe pittura. Si misura
     * sulla prima foto, dove di tela se ne vede di più: le altre hanno già la sua luce. Serve solo per decidere: le foto si copiano come sono.
     */
    private fun neutral(file: File): Scalar = withMats {
        val small = mat()
        val image = own(read(file))
        Imgproc.resize(image, small, Size(image.cols() / 4.0, image.rows() / 4.0), 0.0, 0.0, Imgproc.INTER_AREA)
        val color = ByteArray(small.rows() * small.cols() * 3).also { small.get(0, 0, it) }
        val white = DoubleArray(3) { ch ->
            val counts = IntArray(256)
            for (i in ch until color.size step 3) counts[color.at(i)]++
            brightest(counts, color.size / 3).toDouble()
        }
        // Un quadro fotografato quando era già tutto dipinto: il punto più chiaro è pittura, e non dice niente sulla tela.
        if (white.min() < MIN_CANVAS * white.max()) return Scalar.all(1.0)
        Scalar(DoubleArray(3) { white.max() / white[it] })
    }

    /** Il livello superato solo dallo 0,5% dei punti. */
    private fun brightest(counts: IntArray, n: Int): Int {
        var left = n / 200
        var level = 255
        while (level > 1 && left >= counts[level]) left -= counts[level--]
        return level
    }

    private fun half(file: File, neutral: Scalar): Half = withMats {
        val small = mat()
        val image = own(read(file))
        Imgproc.resize(image, small, Size(image.cols() / 2.0, image.rows() / 2.0), 0.0, 0.0, Imgproc.INTER_AREA)
        Core.multiply(small, neutral, small)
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
        val white = brightest(counts, print.size)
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
        val same = HashMap<Int, ByteArray>() // per ogni altra foto, dove mostra la stessa pittura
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
            for (i in 0 until n) if (sure[i] == NO && spark[i] == YES && inside[i] != NO) sure[i] = YES
            same[s] = sure
        }
        val veiled = ByteArray(n)
        val source = pickSource(t, same, near, veiled)
        val mask = own(Mat(now.rows, now.cols, CvType.CV_8U)).apply { put(0, 0, veiled) }
        // Via le strisce sottili: sono contorni appena spostati fra una foto e l'altra.
        Imgproc.morphologyEx(mask, mask, Imgproc.MORPH_CLOSE, square(3))
        Imgproc.morphologyEx(mask, mask, Imgproc.MORPH_OPEN, square(7))
        val area = Core.countNonZero(mask) / n.toDouble()
        if (area < MIN_AREA) return false
        // Dove la pittura è la stessa si usa dappertutto la foto scelta: se no, dove il riflesso finisce, la trama cambierebbe a ogni foto.
        val shared = own(Mat(now.rows, now.cols, CvType.CV_8U)).apply { put(0, 0, ByteArray(n) { if (source[it] != t) YES else NO }) }
        // Lungo la trama la scelta può alternarsi a righe: prima si uniscono, o il filtro delle strisce sottili le toglierebbe solo in questa foto.
        Imgproc.morphologyEx(shared, shared, Imgproc.MORPH_CLOSE, square(9))
        Imgproc.morphologyEx(shared, shared, Imgproc.MORPH_OPEN, square(7))
        Core.bitwise_or(mask, shared, mask)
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
     * Per ogni punto la foto da cui prenderlo, [t] compresa: la prima della fila fra le più scure, cioè senza riflesso.
     * L'ordine non dipende da [t]: la stessa pittura viene dalla stessa foto in tutto il video, e non si muove. In [veiled] dove [t] è più chiara.
     */
    private fun pickSource(t: Int, same: Map<Int, ByteArray>, near: Map<Int, Half>, veiled: ByteArray): IntArray {
        val order = (same.keys + t).sorted()
        val at = order.indexOf(t)
        // Vettori e non mappe, e sempre gli stessi: qui si passa una volta per ogni punto della foto.
        val photos = Array(order.size) { near.getValue(order[it]) }
        val matches = Array(order.size) { same[order[it]] }
        val light = IntArray(order.size)
        return IntArray(veiled.size) { i ->
            for (k in light.indices) light[k] = photos[k].light(i)
            val coat = sameCoat(light, at)
            var darkest = light[at]
            var shiny = false
            for (k in coat) {
                val match = matches[k]?.get(i) ?: continue
                if (match != NO) darkest = minOf(darkest, light[k])
                if (match == YES) shiny = true
            }
            if (shiny || light[at] > darkest + DARKER) veiled[i] = YES
            order[coat.first { k -> (k == at || matches[k]!![i] != NO) && light[k] <= darkest + DARKER }]
        }
    }

    /**
     * Le foto della fila con la stessa mano di colore di [at], dalle loro luminosità in un punto: se cambia una volta sola, e prima e dopo sta ferma, è stato
     * ridipinto, e non si copia da una parte all'altra. Un riflesso invece va e viene, o cambia forza a ogni foto.
     */
    private fun sameCoat(light: IntArray, at: Int): IntRange {
        for (first in STEADY_BEFORE..light.size - STEADY_AFTER) {
            if (abs(light[first] - light[first - 1]) <= STEADY || spread(light, 0, first) > STEADY || spread(light, first, light.size) > STEADY) continue
            return if (at < first) 0 until first else first..light.lastIndex
        }
        return light.indices
    }

    private fun spread(values: IntArray, from: Int, to: Int): Int {
        var low = Int.MAX_VALUE
        var high = Int.MIN_VALUE
        for (k in from until to) {
            low = minOf(low, values[k])
            high = max(high, values[k])
        }
        return high - low
    }

    /** Quanto si può discostare dalla retta la stessa pittura fra queste due foto: lo scarto tipico più [UNUSUAL] volte la sua variazione. */
    private fun usualOff(now: Half, other: Half, lamp: Float): Float {
        val counts = IntArray(256) // in quarti di livello
        var n = 0
        val line = Line()
        for (i in now.print.indices step SAMPLE) {
            if (whitish(now, i) || whitish(other, i)) continue
            val off = line.apply { measure(now, other, i, lamp) }.off
            counts[(off * 4).toInt().coerceAtMost(255)]++
            n++
        }
        if (n < MIN_SAMPLE * now.print.size / SAMPLE) return MAX_OFF
        val typical = middle(counts, n)
        val around = IntArray(256)
        for (v in counts.indices) around[abs(v - typical)] += counts[v]
        return ((typical + UNUSUAL * middle(around, n)) / 4).coerceIn(LEAST_OFF, MOST_OFF)
    }

    /** La mediana di valori già contati. */
    private fun middle(counts: IntArray, n: Int): Int {
        var left = n / 2
        var v = 0
        while (v < counts.lastIndex && left >= counts[v]) left -= counts[v++]
        return v
    }

    private fun Half.light(i: Int) = color.at(i * 3) + color.at(i * 3 + 1) + color.at(i * 3 + 2)

    /**
     * Per ogni punto: in [sure] [YES] se in [now] c'è la pittura di [other] sotto un velo, [MAYBE] se è la stessa senza velo; in [spark] [YES] se il
     * velo sarebbe molto forte.
     */
    private fun compare(now: Half, other: Half, earlier: Boolean, painted: BooleanArray, sure: ByteArray, spark: ByteArray) {
        val lamp = now.white * 1.08f
        val usual = usualOff(now, other, lamp)
        val line = Line()
        for (i in sure.indices) {
            // Tela, o pittura quasi bianca. Se però prima lì c'era già del colore, tela non è: è un riflesso forte.
            val known = earlier || painted[i]
            if (pale(now, i) && (!known || pale(other, i))) continue
            // Il numero stampato che nel frattempo è stato coperto non deve tornare.
            val print = other.print.at(i)
            if (print > PRINTED && now.print.at(i) < 0.6f * print) continue
            // Da una foto successiva non si prende la pittura accanto alla tela: un filetto non ancora dipinto sembrerebbe un riflesso.
            if (!known && (now.thread.at(i) > THREAD || now.canvas.at(i) - other.top(i) > CANVAS_STEP)) continue
            line.measure(now, other, i, lamp)
            val veil = line.veil
            if ((veil < -0.03f && other.light(i) - now.light(i) > DARKER) || veil > (if (!known || other.step.at(i) > EDGE_STEP) MAX_VEIL else MAX_SPARK)) continue
            val paintedThere = earlier && other.canvas.at(i) == 0 && other.thread.at(i) <= THREAD
            if (line.off > max(if (paintedThere || painted[i]) usual else MAX_OFF, MAX_OFF_PART * line.length)) continue
            if (paintedThere) painted[i] = true
            if (veil > (if (painted[i]) MAX_KNOWN_VEIL else MAX_VEIL)) spark[i] = YES else sure[i] = if (veil > MIN_VEIL) YES else MAYBE
        }
    }

    /** Un punto di una foto rispetto alla retta che va dal suo colore in un'altra foto al bianco della lampada. Si riusa per tutti i punti. */
    private class Line {
        /** Quanto bianco è stato aggiunto: 0 niente, 1 tutto. */
        var veil = 0f
            private set

        /** Quanto il colore è lontano dalla retta, e quanto dall'altra foto. */
        var off = 0f
            private set
        var length = 0f
            private set

        fun measure(now: Half, other: Half, i: Int, lamp: Float) {
            val pb = other.color.at(i * 3)
            val pg = other.color.at(i * 3 + 1)
            val pr = other.color.at(i * 3 + 2)
            val db = (now.color.at(i * 3) - pb).toFloat()
            val dg = (now.color.at(i * 3 + 1) - pg).toFloat()
            val dr = (now.color.at(i * 3 + 2) - pr).toFloat()
            val wb = lamp - pb
            val wg = lamp - pg
            val wr = lamp - pr
            veil = (db * wb + dg * wg + dr * wr) / max(wb * wb + wg * wg + wr * wr, 1f)
            off = length(db - veil * wb, dg - veil * wg, dr - veil * wr)
            length = length(db, dg, dr)
        }
    }

    private fun Half.top(i: Int) = maxOf(color.at(i * 3), color.at(i * 3 + 1), color.at(i * 3 + 2))

    private fun Half.low(i: Int) = minOf(color.at(i * 3), color.at(i * 3 + 1), color.at(i * 3 + 2))

    private fun pale(photo: Half, i: Int) = photo.low(i) > 0.70f * photo.white && photo.top(i) - photo.low(i) < 0.2f * photo.white

    /** Come [pale], ma più largo: comprende la tela in penombra. */
    private fun whitish(photo: Half, i: Int) = photo.low(i) > 0.55f * photo.white && photo.top(i) - photo.low(i) < 0.2f * photo.white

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

private fun length(a: Float, b: Float, c: Float) = sqrt(a * a + b * b + c * c)

private fun ByteArray.at(i: Int) = this[i].toInt() and 0xFF
