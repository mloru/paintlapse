package it.mirkolorusso.paintlapse.video

import android.util.Log
import it.mirkolorusso.paintlapse.align.MatScope
import it.mirkolorusso.paintlapse.align.OpenCv
import it.mirkolorusso.paintlapse.align.withMats
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import org.opencv.core.Core
import org.opencv.core.CvException
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfInt
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc

private const val TAG = "ShadowRemover"

/** Da cambiare quando cambia il calcolo: i fotogrammi in cache fatti con quello vecchio non valgono più. */
private const val VERSION = 3

/** Si lavora sui logaritmi (un'ombra moltiplica la luce, e nel logaritmo diventa una somma); questo evita il logaritmo di zero. */
private const val OFFSET = 4f

/** Altezza a cui si cercano le ombre, e doppio per rifinirne i bordi. */
private const val SMALL = 270

/** Quanto una misura può scostarsi da un'altra (in logaritmo: 0,1 = 10% di luce) per dire che concordano. */
private const val AGREE = 0.10f

/** Sotto questo scarto un punto è rimasto uguale: è pittura, non ombra. */
private const val SAME = 0.08f

/** Differenza di luce da cui si comincia a parlare di ombra, e quella che ne segna il cuore. */
private const val FAINT = 0.05f
private const val STRONG = 0.15f

/** Sotto questo livello (su 255) il rapporto fra due foto è solo rumore e riflessi. */
private const val DARK = 35f

/** Superficie minima, in parte della tela: le macchie più piccole sono riflessi o pittura. */
private const val MIN_AREA = 0.02

/** Un'ombra che arriva dal bordo della tela è quasi sempre del cavalletto (il morsetto, l'appoggio): vale anche se è piccola. */
private const val MIN_AREA_AT_EDGE = 0.004
private const val EDGE = 4

/** Da quanto un contorno conta come disegno, e quanta parte del bordo di un'ombra può caderci: nelle foto vere 0,2 le ombre, da 0,6 i riflessi. */
private const val DRAWN = 0.08f
private const val MAX_DRAWN_BORDER = 0.4f

/** Foto con cui confrontarsi nella rifinitura: quelle prima e quelle dopo. */
private const val BEFORE = 4
private const val AFTER = 12

/** Foto elaborate insieme nei due passi. Il secondo tiene circa 50 MB a foto, e un'app ne ha in tutto 192 o 256: più di due non ci stanno. */
private const val FIND_THREADS = 3
private const val REFINE_THREADS = 2

/**
 * Toglie dai fotogrammi del video le ombre di passaggio (la mano, un pennello, un'altra lampada), guardando tutte le foto insieme:
 * la pittura resta, l'ombra passa. Un punto che nelle foto dopo è più chiaro, con lo stesso colore, era in ombra e si schiarisce di quel
 * tanto; uno che resta uguale è pittura e non si tocca. Nessun dettaglio viene inventato: cambia solo la quantità di luce, punto per punto.
 *
 * Un'ombra che resta fino all'ultima foto si confronta con quelle prima, e si toglie solo se è evidente ([LastShadows]). Non si può togliere
 * un'ombra che c'è in tutte le foto. Foto e fotogrammi salvati non cambiano: il risultato sta in [dir],
 * nella cache.
 */
class ShadowRemover(private val dir: File) {
    /**
     * [frames] in ordine di scatto; ne torna altrettanti, e quelli senza ombre sono gli stessi file. [onStep] riceve 0..1 e può lanciare
     * un'eccezione per fermare il lavoro.
     */
    fun clean(frames: List<File>, onStep: (Float) -> Unit = {}): List<File> {
        if (frames.size < 3 || !OpenCv.available) return frames
        val key = key(frames)
        val done = File(dir, "$key.txt") // quali foto avevano ombre: c'è solo se il lavoro era finito
        fun target(i: Int) = File(dir, "$key-$i.jpg")
        if (done.isFile) {
            val changed = done.readText().split(' ').mapNotNull { it.toIntOrNull() }
            if (changed.all { target(it).isFile }) return frames.mapIndexed { i, f -> if (i in changed) target(i) else f }
        }
        return try {
            dir.mkdirs()
            val changed = remove(frames, ::target, onStep)
            done.writeText(changed.joinToString(" "))
            frames.mapIndexed { i, f -> if (i in changed) target(i) else f }
        } catch (e: CvException) {
            Log.w(TAG, "ombre non tolte", e)
            frames
        } catch (e: OutOfMemoryError) { // meglio un video con le ombre che nessun video
            Log.w(TAG, "ombre non tolte: memoria finita", e)
            frames
        }
    }

    /** Il nome di un fotogramma cambia ogni volta che lo si rifà: gli stessi nomi sono le stesse immagini. */
    private fun key(frames: List<File>): String =
        MessageDigest.getInstance("SHA-256").digest((listOf("v$VERSION") + frames.map { it.path }).joinToString("\n").toByteArray())
            .take(8).joinToString("") { "%02x".format(it) }

    private fun remove(frames: List<File>, target: (Int) -> File, onStep: (Float) -> Unit): List<Int> = withMats {
        val scope = this
        val steps = frames.size * 3f
        val small = ArrayList<Mat>(frames.size)
        val medium = ArrayList<Mat>(frames.size)
        frames.forEachIndexed { i, file ->
            withMats {
                val image = own(Imgcodecs.imread(file.path, Imgcodecs.IMREAD_COLOR))
                if (image.empty()) throw IOException("fotogramma illeggibile: $file")
                val size = if (i == 0) Size((image.cols() * SMALL / image.rows().toDouble()).roundToInt().toDouble(), SMALL.toDouble()) else small[0].size()
                small += scope.scaled(image, size)
                medium += scope.scaled(image, Size(size.width * 2, size.height * 2))
            }
            onStep((i + 1) / steps)
        }
        val gains = parallel(FIND_THREADS, frames.indices, { onStep((frames.size + it + 1) / steps) }) { t -> ShadowFinder.find(small, t) }.map { own(it) }
        val last = LastShadows.find(small)
        for ((t, gain) in last) own(gain).let { Core.max(gains[t], it, gains[t]) }
        val edges = ShadowEdges(medium, gains, last.keys)
        try {
            parallel(REFINE_THREADS, frames.indices, { onStep((2 * frames.size + it + 1) / steps) }) { t ->
                edges.refine(t)?.let { gain ->
                    try {
                        write(frames[t], gain, target(t))
                    } finally {
                        gain.release()
                    }
                    t
                }
            }.filterNotNull()
        } finally {
            edges.release()
        }
    }

    /** [work] su più foto insieme, [onDone] in ordine e nel thread di chi chiama. Se qualcosa va storto esce solo quando tutti i thread sono fermi. */
    private fun <T> parallel(threads: Int, range: IntRange, onDone: (Int) -> Unit, work: (Int) -> T): List<T> {
        val pool = Executors.newFixedThreadPool(threads)
        try {
            val jobs = range.map { t -> pool.submit(Callable { work(t) }) }
            return jobs.mapIndexed { t, job -> job.get().also { onDone(t) } }
        } catch (e: ExecutionException) {
            throw e.cause ?: e
        } finally {
            pool.shutdownNow()
            // Le immagini su cui lavorano si liberano subito dopo: nessuno deve starle ancora leggendo.
            while (!pool.awaitTermination(1, TimeUnit.SECONDS)) Log.d(TAG, "aspetto la fine dei calcoli")
        }
    }

    private fun MatScope.scaled(image: Mat, size: Size): Mat = mat().also { Imgproc.resize(image, it, size, 0.0, 0.0, Imgproc.INTER_AREA) }

    /** Applica la luce mancante al fotogramma a piena misura. */
    private fun write(frame: File, gain: Mat, target: File) = withMats {
        val image = own(Imgcodecs.imread(frame.path, Imgcodecs.IMREAD_COLOR))
        val factor = mat()
        Imgproc.resize(gain, factor, image.size(), 0.0, 0.0, Imgproc.INTER_CUBIC)
        Core.exp(factor, factor)
        val light = mat()
        image.convertTo(light, CvType.CV_32FC3)
        Core.add(light, Scalar.all(OFFSET.toDouble()), light)
        Core.multiply(light, factor, light)
        Core.subtract(light, Scalar.all(OFFSET.toDouble()), light)
        light.convertTo(image, CvType.CV_8UC3)
        val staging = File(dir, "tmp-${target.name}")
        if (!Imgcodecs.imwrite(staging.path, image, own(MatOfInt(Imgcodecs.IMWRITE_JPEG_QUALITY, 95))) || !staging.renameTo(target)) {
            staging.delete()
            throw IOException("fotogramma non scritto: $target")
        }
    }

    /** Via quelli più vecchi di [before] (ms dal 1970). */
    fun forget(before: Long) {
        dir.listFiles { f -> f.lastModified() < before }?.forEach { it.delete() }
    }
}

// --- Attrezzi comuni. Le immagini passano da `Mat` (filtri di OpenCV) a FloatArray (conti punto per punto): tre valori a punto, uno per colore.

private val LOG = FloatArray(256) { ln(it + OFFSET) }

private fun Mat.floats() = FloatArray(rows() * cols() * channels()).also { get(0, 0, it) }

private fun FloatArray.toMat(rows: Int, channels: Int = 3) = Mat(rows, size / rows / channels, CvType.CV_32FC(channels)).also { it.put(0, 0, this) }

private fun BooleanArray.toMask(rows: Int) =
    Mat(rows, size / rows, CvType.CV_8U).also { m -> m.put(0, 0, ByteArray(size) { if (this[it]) -1 else 0 }) }

private fun Mat.booleans(): BooleanArray = ByteArray(rows() * cols()).also { get(0, 0, it) }.let { b -> BooleanArray(b.size) { b[it] != 0.toByte() } }

private fun Mat.bytes() = ByteArray(rows() * cols() * channels()).also { get(0, 0, it) }

private fun ByteArray.log(i: Int) = LOG[this[i].toInt() and 0xFF]

private fun logOf(image: Mat): FloatArray = image.bytes().let { b -> FloatArray(b.size) { b.log(it) } }

/** Differenza di luce fra due foto, ripulita dal disegno: le righe sottili non combaciano mai al pixel. */
private fun difference(other: Mat, base: Mat): Mat = withMats {
    val table = own(Mat(1, 256, CvType.CV_32F)).also { it.put(0, 0, LOG) }
    val a = mat()
    val b = mat()
    Core.LUT(other, table, a)
    Core.LUT(base, table, b)
    Core.subtract(a, b, a)
    Mat().also { Imgproc.medianBlur(a, it, 5) }
}

/**
 * Le differenze fra una foto e tante altre. Tutte insieme non starebbero nella memoria di un'app: restano in quella nativa, e [forEachPoint]
 * ne legge una riga alla volta.
 */
private class Differences(images: List<Mat>, which: List<Int>, base: Mat) {
    val all = which.map { difference(images[it], base) }
    val size = all.size

    /** [visit] riceve il punto, le righe (una per foto) e la posizione del punto nella riga. */
    inline fun forEachPoint(visit: (Int, Array<FloatArray>, Int) -> Unit) {
        val cols = all[0].cols()
        val line = Array(size) { FloatArray(cols * 3) }
        for (y in 0 until all[0].rows()) {
            for (s in line.indices) all[s].get(y, 0, line[s])
            for (x in 0 until cols) visit(y * cols + x, line, 3 * x)
        }
    }

    fun release() = all.forEach { it.release() }

    inline fun <T> use(block: (Differences) -> T): T = try { block(this) } finally { release() }
}

private fun blur(values: FloatArray, rows: Int, channels: Int, sigma: Double): FloatArray = withMats {
    val m = own(values.toMat(rows, channels))
    Imgproc.GaussianBlur(m, m, Size(0.0, 0.0), sigma, sigma, Core.BORDER_REFLECT)
    m.floats()
}

/** Media locale di [values] pesata con [weight], e il peso raccolto attorno a ogni punto. */
private class Local(values: FloatArray, weight: FloatArray, rows: Int, sigma: Double, floor: Float) {
    val weight = blur(weight, rows, 1, sigma)
    val mean = blur(FloatArray(values.size) { values[it] * weight[it / 3] }, rows, 3, sigma).also { m -> for (i in m.indices) m[i] /= this.weight[i / 3] + floor }
}

/** Contorni che contano come disegno sul bordo di ogni pezzo di [label], in parte del bordo: vicino a 1 per la pittura, basso per le ombre. */
private fun drawnBorder(label: IntArray, count: Int, edge: FloatArray, rows: Int): FloatArray {
    val cols = label.size / rows
    val border = IntArray(count)
    val drawn = IntArray(count)
    for (y in EDGE + 1 until rows - EDGE - 1) for (x in EDGE + 1 until cols - EDGE - 1) {
        val p = y * cols + x
        val k = label[p]
        if (k == 0 || label[p - 1] == k && label[p + 1] == k && label[p - cols] == k && label[p + cols] == k) continue
        border[k]++
        if (edge[p] > DRAWN) drawn[k]++
    }
    return FloatArray(count) { if (border[it] == 0) 0f else drawn[it] / border[it].toFloat() }
}

/** I pezzi separati di [area]: un numero per punto (0 = fuori) e quanti sono, contando lo zero. */
private fun pieces(area: BooleanArray, rows: Int): Pair<IntArray, Int> = withMats {
    val labels = mat()
    val count = Imgproc.connectedComponents(own(area.toMask(rows)), labels, 4, CvType.CV_32S)
    IntArray(area.size).also { labels.get(0, 0, it) } to count
}

/** Come cambia la luce, in media e con dolcezza, nei punti fuori da [zone] che non sono stati dipinti: lì [change] è piccolo. */
private fun lightAround(change: FloatArray, zone: BooleanArray, rows: Int, sigma: Double): FloatArray =
    Local(change, FloatArray(zone.size) { if (!zone[it] && max(abs(change[3 * it]), max(abs(change[3 * it + 1]), abs(change[3 * it + 2]))) < 0.3f) 1f else 0f }, rows, sigma, 1e-3f).mean

private fun mean3(a: FloatArray, p: Int) = (a[3 * p] + a[3 * p + 1] + a[3 * p + 2]) / 3

private fun max3(a: FloatArray, p: Int) = max(a[3 * p], max(a[3 * p + 1], a[3 * p + 2]))

/** Lo scarto più grande fra i tre colori. */
private fun distance(a: FloatArray, b: FloatArray, p: Int) =
    max(abs(a[3 * p] - b[3 * p]), max(abs(a[3 * p + 1] - b[3 * p + 1]), abs(a[3 * p + 2] - b[3 * p + 2])))

/** Quanto è forte il contorno più vicino a ogni punto. */
private fun edges(log: FloatArray, rows: Int): FloatArray = withMats {
    val gray = own(FloatArray(log.size / 3) { mean3(log, it) }.toMat(rows, 1))
    val x = mat()
    val y = mat()
    Imgproc.Sobel(gray, x, CvType.CV_32F, 1, 0, 3, 1 / 8.0)
    Imgproc.Sobel(gray, y, CvType.CV_32F, 0, 1, 3, 1 / 8.0)
    Core.magnitude(x, y, x)
    Imgproc.dilate(x, x, own(Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(3.0, 3.0))))
    x.floats()
}

private fun BooleanArray.morph(rows: Int, vararg steps: Pair<Int, Int>): BooleanArray = withMats {
    val m = own(toMask(rows))
    val cross = own(Imgproc.getStructuringElement(Imgproc.MORPH_CROSS, Size(3.0, 3.0)))
    val anchor = Point(-1.0, -1.0)
    for ((operation, times) in steps) {
        if (operation == Imgproc.MORPH_ERODE) Imgproc.erode(m, m, cross, anchor, times) else Imgproc.dilate(m, m, cross, anchor, times)
    }
    m.booleans()
}

private fun BooleanArray.grown(rows: Int, by: Int) = morph(rows, Imgproc.MORPH_DILATE to by)

private fun BooleanArray.shrunk(rows: Int, by: Int) = morph(rows, Imgproc.MORPH_ERODE to by)

/** Senza i pezzi più sottili di circa due volte [by]. */
private fun BooleanArray.opened(rows: Int, by: Int) = morph(rows, Imgproc.MORPH_ERODE to by, Imgproc.MORPH_DILATE to by)

/** Primo passo, in piccolo: dove sono le ombre e quanta luce manca. */
private object ShadowFinder {
    /** Quanta luce manca alla foto [t], punto per punto (logaritmo, tre colori); zero dove non c'è ombra. */
    fun find(images: List<Mat>, t: Int): Mat {
        val rows = images[t].rows()
        val base = logOf(images[t])
        val n = base.size / 3
        if (t == images.lastIndex) return FloatArray(base.size).toMat(rows)
        val (after, painted) = Differences(images, (t + 1..images.lastIndex).toList(), images[t]).use { later ->
            brightest(later, n, min(2, later.size)) to painted(later, n)
        }
        val before = if (t == 0) FloatArray(base.size) else Differences(images, (max(0, t - 3) until t).toList(), images[t]).use { brightest(it, n, 1) }

        // Se prima e dopo mancava la stessa luce, l'ombra è certa. Da lì ci si allarga ai vicini, per le zone dipinte la volta dopo.
        val sure = BooleanArray(n) { p -> mean3(after, p) > FAINT && mean3(before, p) > FAINT && distance(after, before, p) < AGREE }.opened(rows, 2)
        val gain = after.copyOf()
        if (sure.count { it } > 60) spread(gain, sure, after, before, painted, rows)

        val level = FloatArray(n) { p -> (exp(base[3 * p]) + exp(base[3 * p + 1]) + exp(base[3 * p + 2])) / 3 - OFFSET }
        val lit = extended(BooleanArray(n) { p -> max3(gain, p) > STRONG && level[p] > DARK }.opened(rows, 2), rows)
        val inside = acrossTheDrawing(lit, listOf(images[t + 1], images.last()).map { edges(logOf(it), rows) }, rows)
        if (inside.none { it }) return FloatArray(base.size).toMat(rows)
        val ramp = blur(inside.grown(rows, 7).let { m -> FloatArray(n) { if (m[it]) 1f else 0f } }, rows, 1, 1.5)
        for (i in gain.indices) gain[i] *= ramp[i / 3]
        return smooth(gain, edges(base, rows), level, rows)
    }

    /** Per ogni punto la foto in cui è più pulito, fra quelle in cui è più chiaro con lo stesso colore. Non proprio la più chiara: può essere un riflesso. */
    private fun brightest(differences: Differences, n: Int, atLeast: Int): FloatArray {
        val result = FloatArray(3 * n)
        val light = FloatArray(differences.size)
        val which = IntArray(differences.size)
        val sorted = FloatArray(differences.size)
        differences.forEachPoint { p, line, i ->
            var found = 0
            for (s in line.indices) {
                val d = line[s]
                val lum = (d[i] + d[i + 1] + d[i + 2]) / 3
                val tint = max(abs(d[i] - lum), max(abs(d[i + 1] - lum), abs(d[i + 2] - lum)))
                if (lum > 0.02f && tint < 0.16f * max(1f, lum / 0.35f)) {
                    light[found] = lum
                    which[found++] = s
                }
            }
            if (found >= atLeast) {
                light.copyInto(sorted, 0, 0, found)
                sorted.sort(0, found)
                val at = 0.85f * (found - 1)
                val low = at.toInt()
                val wanted = sorted[low] + (sorted[min(low + 1, found - 1)] - sorted[low]) * (at - low)
                var best = 0
                for (k in 1 until found) if (abs(light[k] - wanted) < abs(light[best] - wanted)) best = k
                line[which[best]].copyInto(result, 3 * p, i, i + 3)
            }
        }
        return result
    }

    /** I punti che restano uguali nella foto dopo, o in almeno metà delle successive. */
    private fun painted(later: Differences, n: Int): BooleanArray {
        val result = BooleanArray(n)
        later.forEachPoint { p, line, i ->
            var same = 0
            for (s in line.indices) {
                val d = line[s]
                if (max(abs(d[i]), max(abs(d[i + 1]), abs(d[i + 2]))) < SAME) {
                    same++
                    if (s == 0) result[p] = true
                }
            }
            if (2 * same >= line.size) result[p] = true
        }
        return result
    }

    /** Parte da dove la misura è [sure] e cresce a piccoli passi: ogni punto si confronta solo con i vicini già certi, così segue anche le ombre sfumate. */
    private fun spread(gain: FloatArray, sure: BooleanArray, after: FloatArray, before: FloatArray, painted: BooleanArray, rows: Int) {
        val known = sure.copyOf()
        for (p in known.indices) if (known[p]) for (i in 3 * p until 3 * p + 3) gain[i] = max(after[i], before[i])
        repeat(20) {
            val near = Local(gain, FloatArray(known.size) { if (known[it]) 1f else 0f }, rows, 3.0, 1e-6f)
            var changed = false
            for (p in known.indices) {
                if (known[p] || near.weight[p] <= 0.02f) continue
                val a = mean3(after, p)
                val b = mean3(before, p)
                val fromAfter = distance(after, near.mean, p)
                val fromBefore = distance(before, near.mean, p)
                val useBefore = b > 0 && fromBefore < AGREE && !(painted[p] && b > 2 * FAINT) && (a == 0f || (fromBefore <= fromAfter && b > a))
                if (useBefore) before.copyInto(gain, 3 * p, 3 * p, 3 * p + 3) else if (!(a > 0 && fromAfter < AGREE)) continue
                known[p] = true
                changed = true
            }
            if (!changed) return
        }
    }

    /** Solo le ombre estese, dopo aver staccato quello che vi è unito da strisce sottili. */
    fun extended(whole: BooleanArray, rows: Int): BooleanArray = withMats {
        val labels = mat()
        val stats = mat()
        val count = Imgproc.connectedComponentsWithStats(own(whole.opened(rows, 4).toMask(rows)), labels, stats, mat(), 4, CvType.CV_32S)
        val cols = whole.size / rows
        val large = BooleanArray(count) {
            fun stat(which: Int) = stats.get(it, which)[0].toInt()
            val left = stat(Imgproc.CC_STAT_LEFT)
            val top = stat(Imgproc.CC_STAT_TOP)
            val atEdge = left <= EDGE || top <= EDGE ||
                left + stat(Imgproc.CC_STAT_WIDTH) >= cols - EDGE || top + stat(Imgproc.CC_STAT_HEIGHT) >= rows - EDGE
            it > 0 && stat(Imgproc.CC_STAT_AREA) > (if (atEdge) MIN_AREA_AT_EDGE else MIN_AREA) * whole.size
        }
        val label = IntArray(whole.size).also { labels.get(0, 0, it) }
        var result = BooleanArray(whole.size) { large[label[it]] }
        repeat(4) { result = result.grown(rows, 1).also { g -> for (p in g.indices) g[p] = g[p] && (whole[p] || result[p]) } }
        result
    }

    /**
     * Solo le zone che attraversano il disegno. Un'ombra cade dove capita; una zona che finisce proprio sui contorni dipinti è invece pittura,
     * di solito scura e lucida, che nelle foto dopo riflette una lampada: schiarirla sarebbe sbagliato. I contorni ([drawings]) si guardano in
     * due foto dopo, perché nella prima può esserci ancora la stessa ombra, con il suo bordo.
     */
    private fun acrossTheDrawing(area: BooleanArray, drawings: List<FloatArray>, rows: Int): BooleanArray {
        if (area.none { it }) return area
        val (label, count) = pieces(area, rows)
        val drawn = drawings.map { drawnBorder(label, count, it, rows) }
        return BooleanArray(area.size) { p -> label[p] > 0 && drawn.minOf { it[label[p]] } <= MAX_DRAWN_BORDER }
    }

    /** Sui contorni forti e nelle zone molto scure la misura non è affidabile: lì la luce si prende dai vicini. */
    fun smooth(gain: FloatArray, edge: FloatArray, level: FloatArray, rows: Int): Mat = withMats {
        val m = own(gain.toMat(rows))
        Imgproc.medianBlur(m, m, 3)
        val clean = m.floats()
        val bright = FloatArray(level.size) { ((level[it] - DARK) / 40).coerceIn(0f, 1f) }
        val near = Local(clean, FloatArray(level.size) { (1 / (1 + sq(edge[it] / 0.10f)) + 1e-3f) * max(bright[it], 0.01f) }, rows, 2.2, 0.01f)
        val soft = blur(clean, rows, 3, 0.6)
        FloatArray(clean.size) { i ->
            val k = max((edge[i / 3] / 0.15f).coerceIn(0f, 1f), 1 - bright[i / 3])
            near.mean[i] * k + soft[i] * (1 - k)
        }.toMat(rows)
    }
}

private fun sq(x: Float) = x * x

/**
 * Le ombre che restano fino all'ultima foto: nessuna foto dopo le smentisce, quindi si confronta con quelle prima. Ma anche la pittura nuova
 * scurisce, e nel dubbio non si tocca. Una zona è ombra solo se:
 * - è più scura di tutte le ultime [REFERENCES] foto pulite in quel punto (in una sola potrebbe esserci stato un riflesso);
 * - il suo bordo non segue i contorni del disegno;
 * - dentro si legge ancora lo stesso disegno, solo più scuro: la pittura lo coprirebbe;
 * - la si riconosce in ogni foto da quando compare fino all'ultima, così nel video non sparisce per poi tornare.
 */
private object LastShadows {
    private const val REFERENCES = 3
    private const val LOOK_BACK = 12

    /** Quanta parte del bordo può cadere sui contorni, e quanto il disegno deve somigliare (1 = identico). */
    private const val MAX_BORDER = 0.5f
    private const val MIN_LIKENESS = 0.8f

    /** Le stesse soglie, più larghe, dove l'ombra c'era già nella foto prima. */
    private const val MAX_BORDER_FOLLOWING = 0.7f
    private const val MIN_LIKENESS_FOLLOWING = 0.7f

    /** Una foto con le sue ombre: [area] è la zona intera, anche dove la pittura è troppo scura per misurarla. */
    private class Found(val area: BooleanArray, val gain: FloatArray)

    /** Quanta luce manca, per ogni foto con un'ombra di questo tipo (numero della foto, da zero). */
    fun find(images: List<Mat>): Map<Int, Mat> {
        val rows = images[0].rows()
        val bytes = images.map { it.bytes() } // non i logaritmi: con tante foto occuperebbero quattro volte tanto
        val found = arrayOfNulls<Found>(images.size)
        for (t in 1..images.lastIndex) found[t] = search(images, bytes, t, found, rows)

        // All'indietro dall'ultima foto: si tengono solo i pezzi che continuano fino in fondo.
        val result = HashMap<Int, Mat>()
        var next: BooleanArray? = null
        for (t in images.lastIndex downTo 1) {
            val here = found[t] ?: break
            val (label, count) = pieces(here.area, rows)
            val size = IntArray(count)
            val shared = IntArray(count)
            for (p in label.indices) {
                size[label[p]]++
                if (next == null || next[p]) shared[label[p]]++
            }
            val kept = BooleanArray(label.size) { label[it] > 0 && 2 * shared[label[it]] >= size[label[it]] }
            if (kept.none { it }) break
            val ramp = blur(FloatArray(kept.size) { if (kept[it]) 1f else 0f }, rows, 1, 1.5)
            val gain = FloatArray(here.gain.size) { here.gain[it] * ramp[it / 3] }
            val log = logOf(images[t])
            result[t] = ShadowFinder.smooth(gain, edges(log, rows), level(log), rows)
            next = kept
        }
        return result
    }

    private fun level(log: FloatArray) = FloatArray(log.size / 3) { p -> (exp(log[3 * p]) + exp(log[3 * p + 1]) + exp(log[3 * p + 2])) / 3 - OFFSET }

    private fun search(images: List<Mat>, bytes: List<ByteArray>, t: Int, found: Array<Found?>, rows: Int): Found? {
        val now = logOf(images[t])
        val n = now.size / 3
        val gain = FloatArray(3 * n)
        val least = FloatArray(n) { Float.MAX_VALUE }
        val nearest = IntArray(n) { -1 }
        val seen = IntArray(n)
        val refuted = BooleanArray(n)
        for (s in t - 1 downTo max(0, t - LOOK_BACK)) {
            val shaded = found[s]?.area
            if ((0 until n).none { seen[it] < REFERENCES && shaded?.get(it) != true }) break
            val d = difference(images[s], images[t]).let { m -> m.floats().also { m.release() } }
            for (p in 0 until n) {
                if (seen[p] >= REFERENCES || shaded?.get(p) == true) continue
                seen[p]++
                if (nearest[p] < 0) nearest[p] = s
                val light = mean3(d, p)
                if (light <= 0.02f) refuted[p] = true
                val tint = max(abs(d[3 * p] - light), max(abs(d[3 * p + 1] - light), abs(d[3 * p + 2] - light)))
                if (light > 0.02f && tint < 0.16f * max(1f, light / 0.35f) && light < least[p]) {
                    least[p] = light
                    d.copyInto(gain, 3 * p, 3 * p, 3 * p + 3)
                }
            }
        }
        for (p in 0 until n) if (refuted[p]) gain.fill(0f, 3 * p, 3 * p + 3)
        val level = level(now)
        val dark = ShadowFinder.extended(BooleanArray(n) { max3(gain, it) > STRONG && level[it] > DARK }.opened(rows, 2), rows)
        if (dark.none { it }) return null

        val reference = FloatArray(3 * n) { bytes[max(nearest[it / 3], 0)].log(it) }
        val (label, count) = pieces(dark, rows)
        val border = drawnBorder(label, count, edges(reference, rows), rows)
        val previous = found[t - 1]?.area
        val shadow = BooleanArray(count) { k ->
            if (k == 0) return@BooleanArray false
            val piece = BooleanArray(n) { label[it] == k }
            val following = previous != null && piece.indices.count { piece[it] && previous[it] } > 0.6 * piece.count { it }
            val likeness = likeness(reference, now, piece, rows)
            Log.d(TAG, "foto ${t + 1}: zona scurita, bordo %.2f, disegno %.2f%s".format(border[k], likeness, if (following) ", come prima" else ""))
            border[k] <= (if (following) MAX_BORDER_FOLLOWING else MAX_BORDER) && likeness >= (if (following) MIN_LIKENESS_FOLLOWING else MIN_LIKENESS)
        }
        val inside = BooleanArray(n) { shadow[label[it]] }
        if (inside.none { it }) return null
        // Quello che cambia anche attorno non è ombra: le due foto hanno una luce un po' diversa.
        val change = FloatArray(3 * n) { reference[it] - now[it] }
        val around = lightAround(change, inside.grown(rows, 7), rows, 20.0)
        for (i in gain.indices) if (inside[i / 3]) gain[i] -= around[i]
        // Un'ombra toglie a tutti la stessa parte di luce, o meno verso il bordo. Chi è cambiato in altro modo è stato dipinto: conta come un buco.
        val typical = FloatArray(3) { c -> gain.filterIndexed { i, _ -> i % 3 == c && inside[i / 3] }.sorted().let { it[it.size / 2] } }
        val strength = sq(typical[0]) + sq(typical[1]) + sq(typical[2]) + 1e-6f
        val sure = BooleanArray(n) { p ->
            val part = (0..2).sumOf { (gain[3 * p + it] * typical[it]).toDouble() }.toFloat() / strength
            inside[p] && part < 1.4f && (0..2).all { abs(gain[3 * p + it] - part * typical[it]) < 0.12f }
        }
        if (2 * sure.count { it } < inside.count { it }) return null
        // La zona intera: chiusi i buchi (pittura scura, o appena stesa) e un po' di bordo. Nei buchi la luce è quella dei vicini.
        val area = inside.morph(rows, Imgproc.MORPH_DILATE to 16, Imgproc.MORPH_ERODE to 9)
        val near = Local(gain, FloatArray(n) { if (sure[it]) 1f else 0f }, rows, 6.0, 1e-4f).mean
        return Found(area, FloatArray(3 * n) { if (sure[it / 3]) gain[it] else if (area[it / 3]) near[it] else 0f })
    }

    /** Quanto il disegno dentro [piece] è rimasto lo stesso, tolte le sfumature di luce: la correlazione fra i due, da -1 a 1. */
    private fun likeness(before: FloatArray, now: FloatArray, piece: BooleanArray, rows: Int): Float {
        val inside = piece.shrunk(rows, 3).let { m -> if (m.count { it } >= 60) m else piece }
        val weight = blur(FloatArray(piece.size) { if (piece[it]) 1f else 0f }, rows, 1, 6.0)
        fun details(log: FloatArray): FloatArray {
            val around = blur(FloatArray(piece.size) { if (piece[it]) mean3(log, it) else 0f }, rows, 1, 6.0)
            return FloatArray(piece.size) { mean3(log, it) - around[it] / (weight[it] + 1e-3f) }
        }
        val a = details(before)
        val b = details(now)
        var ab = 0.0
        var aa = 0.0
        var bb = 0.0
        for (p in piece.indices) if (inside[p]) {
            ab += a[p] * b[p]
            aa += a[p] * a[p]
            bb += b[p] * b[p]
        }
        return (ab / sqrt(aa * bb + 1e-9)).toFloat()
    }
}

/**
 * Secondo passo, al doppio della misura: dentro e attorno a ogni ombra trovata la luce si rimisura da capo, solo con foto che in quel punto
 * non hanno ombra. Con foto che hanno la stessa ombra appena spostata ne resterebbe il contorno. In [toTheEnd] le foto con un'ombra che non
 * va più via: per loro valgono solo le foto prima.
 */
private class ShadowEdges(private val images: List<Mat>, gains: List<Mat>, private val toTheEnd: Set<Int>) {
    private val rows = images[0].rows()
    private val n = rows * images[0].cols()
    private val rough: List<Mat?> = gains.map { g -> if (Core.norm(g, Core.NORM_INF) == 0.0) null else Mat().also { Imgproc.resize(g, it, images[0].size(), 0.0, 0.0, Imgproc.INTER_LINEAR) } }
    private val shadows: List<BooleanArray?> = rough.map { g ->
        g?.floats()?.let { f -> BooleanArray(n) { max3(f, it) > 0.08f }.opened(rows, 2) }?.takeIf { m -> m.count { it } >= n * MIN_AREA_AT_EDGE / 2 }
    }
    private val around: List<BooleanArray?> = shadows.map { it?.grown(rows, 14) }

    fun release() = rough.forEach { it?.release() }

    /** Quello che dicono le foto prima, o quelle dopo: la luce mancante, quante foto concordano, e dove ce n'è almeno una senza ombra. */
    private class Side(n: Int) {
        val gain = FloatArray(3 * n)

        /** Come [gain], ma secondo la sola foto più vicina nel tempo: è la meno probabile che sia stata dipinta nel frattempo. */
        val nearest = FloatArray(3 * n)

        /** La differenza dalla foto più vicina senza ombra lì, così com'è: senza chiedere che somigli al resto dell'ombra. */
        val plain = FloatArray(3 * n)
        val votes = IntArray(n)
        val free = BooleanArray(n)
    }

    /** La luce che manca alla foto [t], o null se non ha ombre. */
    fun refine(t: Int): Mat? {
        val shadow = shadows[t] ?: return null
        val first = rough[t]!!.floats()
        val edge = edges(logOf(images[t]), rows)
        val gain = FloatArray(3 * n)
        val known = measure(t, shadow, first, edge, gain)
        return blend(gain, known, first, edge, shadow)
    }

    /** Rimisura in [gain] la luce che manca e torna i punti in cui è certa. */
    private fun measure(t: Int, shadow: BooleanArray, first: FloatArray, edge: FloatArray, gain: FloatArray): BooleanArray {
        val typical = typical(first, shadow)
        val after = side(others(t + 1..images.lastIndex, shadow).take(AFTER), t, typical)
        val before = side(
            if (t in toTheEnd) others((0 until t).reversed(), shadow).take(BEFORE) else (max(0, t - BEFORE) until t).reversed().toList(), t, typical,
            surroundings = if (t in toTheEnd) around[t] else null,
        )

        // Fa fede dove prima e dopo concordano; se prima l'ombra c'era sempre, dove concordano almeno tre foto dopo.
        val known = BooleanArray(n) { p ->
            val seen = after.votes[p] > 0 && before.votes[p] > 0
            val both = seen && distance(after.gain, before.gain, p) < 0.07f
            val close = seen && !both && distance(after.nearest, before.nearest, p) < 0.07f
            // Una foto prima e una dopo che dicono la stessa cosa bastano, anche dove l'ombra è molto più scura che altrove: la pittura non torna indietro.
            val same = !both && !close && before.free[p] && after.free[p] && mean3(after.plain, p) > -FAINT && distance(after.plain, before.plain, p) < 0.07f
            val alone = !before.free[p] && after.votes[p] >= 3
            val onlyBefore = t in toTheEnd && !after.free[p] && before.votes[p] > 0
            for (i in 3 * p until 3 * p + 3) gain[i] = when {
                both -> (after.gain[i] + before.gain[i]) / 2
                close -> (after.nearest[i] + before.nearest[i]) / 2
                same -> (after.plain[i] + before.plain[i]) / 2
                alone -> after.gain[i]
                onlyBefore -> before.gain[i]
                else -> 0f
            }
            both || close || same || alone || onlyBefore
        }.opened(rows, 1)
        // Dove non concordano (lì si è dipinto) vale quella delle due che continua la zona già certa.
        for (step in 1..30) {
            val near = Local(gain, weights(known, edge), rows, 4.0, 1e-6f)
            var added = 0
            for (p in 0 until n) {
                if (known[p] || near.weight[p] <= 0.03f) continue
                val a = if (after.votes[p] > 0) distance(after.gain, near.mean, p) else 9f
                val b = if (before.votes[p] > 0) distance(before.gain, near.mean, p) else 9f
                if (min(a, b) >= 0.08f) continue
                (if (b < a) before else after).gain.copyInto(gain, 3 * p, 3 * p, 3 * p + 3)
                known[p] = true
                added++
            }
            if (added < 20) break
        }
        return known
    }

    /** Vicino ai contorni disegnati la misura vale meno: lì due foto non combaciano mai al pixel. */
    private fun weights(known: BooleanArray, edge: FloatArray) = FloatArray(n) { if (known[it]) 1 / (1 + sq(edge[it] / 0.08f)) else 0f }

    /** Dove la misura manca la si prende da più lontano, e in mancanza anche di quella dal primo passo; attorno all'ombra sfuma a zero. */
    private fun blend(gain: FloatArray, known: BooleanArray, first: FloatArray, edge: FloatArray, shadow: BooleanArray): Mat {
        val fine = Local(gain, weights(known, edge), rows, 1.2, 1e-4f)
        val wide = Local(gain, weights(known, edge), rows, 5.0, 1e-4f)
        // Il primo passo può aver perso un pezzo d'ombra, se lì si è dipinto subito dopo: dove la zona certa è arrivata, l'ombra continua.
        val fade = fade(connected(BooleanArray(n) { shadow[it] || known[it] && max3(gain, it) > 0.08f }.opened(rows, 2), shadow))
        return FloatArray(gain.size) { i ->
            val p = i / 3
            val k = (fine.weight[p] / 0.15f).coerceIn(0f, 1f)
            val w = (wide.weight[p] / 0.03f).coerceIn(0f, 1f)
            ((fine.mean[i] * k + wide.mean[i] * (1 - k)) * w + first[i] * (1 - w)) * fade[p]
        }.toMat(rows)
    }

    /** Prima le foto che nella zona di [shadow] sono quasi tutte senza ombra: le altre lì non hanno niente da dire. */
    private fun others(range: IntProgression, shadow: BooleanArray): List<Int> {
        val size = shadow.count { it }
        val (clean, covered) = range.partition { s -> around[s].let { a -> a == null || shadow.indices.count { shadow[it] && a[it] } < size / 2 } }
        return clean + covered
    }

    /** Forza e colore dell'ombra, presi dal suo interno e portati fino oltre il bordo. */
    private fun typical(gain: FloatArray, shadow: BooleanArray): FloatArray {
        val inside = shadow.shrunk(rows, 8)
        return Local(gain, FloatArray(n) { if (inside[it] && max3(gain, it) > 0.08f) 1f else 0f }, rows, 25.0, 1e-6f).mean
    }

    /** Con [surroundings] (la zona dell'ombra e poco oltre) si toglie la differenza di luce che le due foto hanno anche fuori da lì. */
    private fun side(which: List<Int>, t: Int, typical: FloatArray, surroundings: BooleanArray? = null): Side {
        val side = Side(n)
        if (which.isEmpty()) return side
        val masks = which.map { around[it] }
        val chosen = IntArray(which.size)
        val values = FloatArray(which.size)
        Differences(images, which, images[t]).use { differences ->
            if (surroundings != null) for (m in differences.all) {
                val change = m.floats()
                val around = lightAround(change, surroundings, rows, 40.0)
                m.put(0, 0, FloatArray(change.size) { change[it] - around[it] })
            }
            differences.forEachPoint { p, line, x ->
                val i = 3 * p
                val strength = sq(typical[i]) + sq(typical[i + 1]) + sq(typical[i + 2]) + 1e-6f
                var found = 0
                for (s in line.indices) {
                    if (masks[s]?.get(p) == true) continue
                    if (!side.free[p]) line[s].copyInto(side.plain, i, x, x + 3)
                    side.free[p] = true
                    // La differenza dev'essere una parte di quell'ombra, con lo stesso colore: se no lì è cambiata la pittura.
                    val d = line[s]
                    val part = (d[x] * typical[i] + d[x + 1] * typical[i + 1] + d[x + 2] * typical[i + 2]) / strength
                    if (part <= -0.35f || part >= 1.25f) continue
                    if (abs(d[x] - part * typical[i]) >= 0.07f || abs(d[x + 1] - part * typical[i + 1]) >= 0.07f || abs(d[x + 2] - part * typical[i + 2]) >= 0.07f) continue
                    chosen[found++] = s
                }
                side.votes[p] = found
                if (found > 0) {
                    for (c in 0..2) {
                        for (k in 0 until found) values[k] = line[chosen[k]][x + c]
                        side.nearest[i + c] = values[0]
                        values.sort(0, found)
                        side.gain[i + c] = (values[(found - 1) / 2] + values[found / 2]) / 2
                    }
                }
            }
        }
        return side
    }

    /** I pezzi di [area] che toccano [seed]. */
    private fun connected(area: BooleanArray, seed: BooleanArray): BooleanArray = withMats {
        val labels = mat()
        val count = Imgproc.connectedComponents(own(area.toMask(rows)), labels, 4, CvType.CV_32S)
        val label = IntArray(n).also { labels.get(0, 0, it) }
        val touched = BooleanArray(count)
        for (p in 0 until n) if (seed[p]) touched[label[p]] = true
        BooleanArray(n) { seed[it] || label[it] > 0 && touched[label[it]] }
    }

    /** 1 sull'ombra e fino a 12 punti dal bordo, poi scende dolcemente a zero in altri 18. */
    private fun fade(shadow: BooleanArray): FloatArray = withMats {
        val distance = mat()
        Imgproc.distanceTransform(own(BooleanArray(n) { !shadow[it] }.toMask(rows)), distance, Imgproc.DIST_L2, Imgproc.DIST_MASK_PRECISE)
        distance.floats().also { d -> for (p in d.indices) d[p] = ((30 - d[p]) / 18).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) } }
    }
}
