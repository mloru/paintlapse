package it.mirkolorusso.paintlapse.video

import android.util.Log
import it.mirkolorusso.paintlapse.align.withMats
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc

private const val TAG = "ColorMatcher"

/** Da cambiare quando cambia il calcolo (vedi [FrameCache]). */
private const val VERSION = 1

/** Altezza a cui si confrontano i colori, e bordo da ignorare: lì spesso si vede il cavalletto. */
private const val SMALL = 240
private const val MARGIN = 8

/** Foto con cui confrontarsi: le ultime che non è servito correggere, le prossime, e quante coppie se ne usano. */
private const val BEFORE = 2
private const val AFTER = 12
private const val PAIRS = 3

/** Punti che bastano per imparare: di più rallentano e non cambiano il risultato. */
private const val ENOUGH = 40_000

/** Distanza fra due colori (Lab: 2 si vede appena, 10 è un altro colore) entro cui un punto è lo stesso prima e dopo. */
private const val EQUAL = 5f

/** Parte della tela che dev'essere uguale prima e dopo: con meno non c'è una prova. */
private const val MIN_PROOF = 0.2

/** Si corregge solo se i colori sono lontani almeno così, e se la correzione li avvicina di almeno tanto, in valore e in proporzione. */
private const val MIN_DISTANCE = 2.0
private const val MIN_GAIN = 0.8
private const val MAX_LEFT = 0.8

/** Lato in punti dei quadretti con cui la tela si divide in due metà: su una si calcola, sull'altra si controlla. */
private const val CHECK = 24

/**
 * Rende simili i colori delle foto fatte con un'altra luce. L'allineamento pareggia già luminosità e tinta generale, ma di giorno e sotto una
 * lampada ogni pittura cambia a modo suo: il rosa si accende, il beige no. Qui si misura lo spostamento colore per colore.
 *
 * La regola è quella delle ombre: la luce va e torna, la pittura resta. Contano solo i punti uguali prima **e** dopo la foto da correggere: se
 * lì in mezzo il colore è diverso, era la luce. Una luce che cambia e non torna più non si tocca, perché potrebbe essere pittura nuova.
 * Foto e fotogrammi salvati non cambiano: il risultato sta in [dir], nella cache.
 */
class ColorMatcher(dir: File) {
    private val cache = FrameCache(dir, VERSION, "colori")

    /** Come [ShadowRemover.clean]: [frames] in ordine di scatto, e quelli già a posto tornano come sono. */
    fun match(frames: List<File>, onStep: (Float) -> Unit = {}): List<File> = cache.retouch(frames) { target -> correct(frames, target, onStep) }

    fun forget(before: Long) = cache.forget(before)

    private fun correct(frames: List<File>, target: (Int) -> File, onStep: (Float) -> Unit): List<Int> {
        val steps = frames.size * 2f
        val small = ArrayList<Small>(frames.size)
        frames.forEachIndexed { i, file ->
            small += Small.read(file, small.firstOrNull())
            onStep((i + 1) / steps)
        }
        val labs = HashMap<Int, FloatArray>() // solo quelle che servono adesso: tutte insieme occuperebbero troppo
        fun lab(i: Int) = labs.getOrPut(i) { small[i].lab() }
        val good = ArrayDeque(listOf(lab(0))) // le ultime foto lasciate com'erano: una corretta non è perfetta, e l'errore passerebbe alle altre
        val changed = ArrayList<Int>()
        for (t in 1..frames.lastIndex) {
            val now = lab(t)
            val after = (t + 1..minOf(t + AFTER, frames.lastIndex)).map(::lab)
            val shift = findShift(now, good, after, small[t].cols)
            labs.remove(t)
            if (shift != null) {
                withMats {
                    val image = own(Imgcodecs.imread(frames[t].path, Imgcodecs.IMREAD_COLOR))
                    if (image.empty()) throw IOException("fotogramma illeggibile: ${frames[t]}")
                    ColorCube(shift).applyTo(image)
                    cache.write(image, target(t))
                }
                changed += t
            } else {
                good += now
                if (good.size > BEFORE) good.removeFirst()
            }
            onStep((frames.size + t + 1) / steps)
        }
        return changed
    }

    /** Lo spostamento dei colori da applicare alla foto [now], o null se è già a posto o manca la prova. */
    private fun findShift(now: FloatArray, before: List<FloatArray>, after: List<FloatArray>, cols: Int): ColorShift? {
        val n = now.size / 3
        val rows = n / cols
        val inside = BooleanArray(n) { it / cols in MARGIN until rows - MARGIN && it % cols in MARGIN until cols - MARGIN }
        // Per ogni coppia (una foto prima, una dopo) i punti uguali in tutte e due. Si tengono solo le coppie migliori: le altre occuperebbero memoria.
        var pairs = emptyList<Proof>()
        for (later in after) {
            for (earlier in before) {
                val points = equalPoints(earlier, later, inside)
                if (pairs.size < PAIRS || points.size > pairs.last().points.size) {
                    pairs = (pairs + Proof.of(earlier, later, points)).sortedByDescending { it.points.size }.take(PAIRS)
                }
            }
        }
        pairs = pairs.filter { it.points.size >= MIN_PROOF * n }
        if (pairs.isEmpty()) return null
        val step = pairs.sumOf { it.points.size } / ENOUGH + 1
        pairs = pairs.map { it.every(step) }
        val distance = pairs.map { it.distance(now) }.average()
        if (distance < MIN_DISTANCE) return null
        // La prova del nove: quello che si impara su metà tela deve funzionare anche sull'altra metà.
        val (white, black) = pairs.map { pair -> pair.split { p -> (p / cols / CHECK + p % cols / CHECK) % 2 == 0 } }.unzip()
        if ((white + black).any { it.points.isEmpty() }) return null
        // Tre calcoli che non dipendono uno dall'altro, insieme: è la parte lenta.
        val shifts = listOf(white, black, pairs).parallelStream().map { ColorShift.learn(now, it) }.toList()
        fun left(shift: ColorShift, check: List<Proof>) = shift.apply(now).let { fixed -> check.map { it.distance(fixed) }.average() }
        val left = (left(shifts[0], black) + left(shifts[1], white)) / 2
        val useful = left <= distance * MAX_LEFT && distance - left >= MIN_GAIN
        Log.d(TAG, "distanza dei colori %.1f, corretta %.1f: %s".format(distance, left, if (useful) "si corregge" else "resta com'è"))
        return if (useful) shifts[2] else null
    }
}

/** Una foto rimpicciolita. Tiene i byte e non i colori Lab, che occupano quattro volte tanto: si ricavano quando servono. */
private class Small(private val bytes: ByteArray, val cols: Int) {
    fun lab(): FloatArray = convert(FloatArray(bytes.size) { (bytes[it].toInt() and 0xFF) / 255f }, Imgproc.COLOR_BGR2Lab)

    companion object {
        fun read(file: File, first: Small?): Small = withMats {
            val image = own(Imgcodecs.imread(file.path, Imgcodecs.IMREAD_COLOR))
            if (image.empty()) throw IOException("fotogramma illeggibile: $file")
            val cols = first?.cols ?: (image.cols() * SMALL / image.rows().toDouble()).roundToInt()
            val small = mat()
            Imgproc.resize(image, small, Size(cols.toDouble(), SMALL.toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
            Small(ByteArray(SMALL * cols * 3).also { small.get(0, 0, it) }, cols)
        }
    }
}

/** I punti di [inside] che hanno lo stesso colore nelle due foto. */
private fun equalPoints(before: FloatArray, after: FloatArray, inside: BooleanArray): IntArray {
    val found = IntArray(inside.size)
    var n = 0
    for (p in inside.indices) if (inside[p] && distance(before, p, after, p) < EQUAL) found[n++] = p
    return found.copyOf(n)
}

/** Lato in unità Lab dei gruppi di colori simili, per pesarli. */
private const val GROUP = 10f

/** I [points] della tela rimasti uguali fra una foto prima e una dopo, con il loro colore Lab ([colors], tre valori a punto). */
private class Proof(val points: IntArray, val colors: FloatArray) {
    /** Quanto conta ogni punto: meno se il suo colore è molto diffuso. Su un quadro appena iniziato la tela bianca coprirebbe i pochi colori dipinti. */
    val weights: FloatArray by lazy {
        fun group(k: Int) = (colors[3 * k] / GROUP).toInt() * 1024 + ((colors[3 * k + 1] + 128) / GROUP).toInt() * 32 + ((colors[3 * k + 2] + 128) / GROUP).toInt()
        val count = IntArray(16 * 1024)
        for (k in points.indices) count[group(k)]++
        FloatArray(points.size) { 1 / sqrt(count[group(it)].toFloat()) }
    }

    /** Quanto sono lontani, in media, i colori di [image] da quelli attesi. */
    fun distance(image: FloatArray): Double {
        var sum = 0.0
        var total = 0.0
        for (k in points.indices) {
            sum += weights[k] * distance(image, points[k], colors, k)
            total += weights[k]
        }
        return sum / total
    }

    /** Un punto ogni [step]: per imparare bastano. */
    fun every(step: Int) = if (step <= 1) this else part(points.indices.step(step).toList())

    fun split(first: (Int) -> Boolean): Pair<Proof, Proof> {
        val (a, b) = points.indices.partition { first(points[it]) }
        return part(a) to part(b)
    }

    private fun part(which: List<Int>) = Proof(IntArray(which.size) { points[which[it]] }, FloatArray(which.size * 3) { colors[3 * which[it / 3] + it % 3] })

    companion object {
        fun of(before: FloatArray, after: FloatArray, points: IntArray) =
            Proof(points, FloatArray(points.size * 3) { i -> (3 * points[i / 3] + i % 3).let { (before[it] + after[it]) / 2 } })
    }
}

/**
 * Come cambia ogni colore. Prima una matrice, che mescola rosso, verde e blu e dà una risposta sensata anche per i colori mai visti; poi una
 * tabella con quello che la matrice sbaglia, colore per colore, dove ci sono abbastanza punti per saperlo.
 */
private class ColorShift(private val matrix: FloatArray, private val table: ColorTable) {
    /** [lab]: colori Lab, tre valori a punto. */
    fun apply(lab: FloatArray): FloatArray {
        val result = convert(multiply(convert(lab, Imgproc.COLOR_Lab2LBGR), matrix), Imgproc.COLOR_LBGR2Lab)
        val extra = FloatArray(3)
        for (p in 0 until lab.size / 3) {
            table.read(lab, p, extra)
            for (c in 0..2) result[3 * p + c] += extra[c]
        }
        return result
    }

    companion object {
        fun learn(now: FloatArray, proofs: List<Proof>): ColorShift {
            val wanted = FloatArray(proofs.sumOf { it.colors.size })
            val from = FloatArray(wanted.size)
            var i = 0
            for (proof in proofs) for (k in proof.points.indices) for (c in 0..2) {
                from[i] = now[3 * proof.points[k] + c]
                wanted[i++] = proof.colors[3 * k + c]
            }
            val light = convert(from, Imgproc.COLOR_Lab2LBGR)
            val matrix = fitMatrix(light, convert(wanted, Imgproc.COLOR_Lab2LBGR), proofs.flatMap { it.weights.asList() }.toFloatArray())
            val moved = convert(multiply(light, matrix), Imgproc.COLOR_LBGR2Lab)
            return ColorShift(matrix, ColorTable.learn(from, FloatArray(wanted.size) { wanted[it] - moved[it] }))
        }
    }
}

/** Quanto poco si crede a una matrice lontana da «non toccare niente», e l'errore (relativo) sotto cui un punto conta per intero. */
private const val CAUTION = 0.003
private const val MIN_SPREAD = 0.03f

/**
 * La matrice 3×3 (per righe) che porta i colori [from] a [to], in luce lineare. [importance] dice quanto conta ogni punto, e quelli che non ci stanno
 * contano sempre meno.
 */
private fun fitMatrix(from: FloatArray, to: FloatArray, importance: FloatArray): FloatArray = withMats {
    val n = from.size / 3
    val identity = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
    val scale = FloatArray(n) { 1 / ((from[3 * it] + from[3 * it + 1] + from[3 * it + 2]) / 3 + 0.05f) } // lo stesso errore si vede di più sullo scuro
    val weight = FloatArray(n) { 1f }
    val error = FloatArray(n)
    var matrix = identity
    val a = own(Mat(3, 3, CvType.CV_64F))
    val b = own(Mat(3, 3, CvType.CV_64F))
    val x = mat()
    repeat(12) {
        val left = DoubleArray(9)
        val right = DoubleArray(9)
        var total = 0.0
        for (p in 0 until n) {
            val w = (weight[p] * scale[p]).let { it * it * importance[p] }.toDouble()
            total += weight[p] * weight[p] * importance[p]
            for (r in 0..2) for (c in 0..2) {
                left[3 * r + c] += w * from[3 * p + r] * from[3 * p + c]
                right[3 * r + c] += w * from[3 * p + r] * (to[3 * p + c] - from[3 * p + c])
            }
        }
        for (d in 0..2) left[4 * d] += CAUTION * total + 1e-9
        a.put(0, 0, *left)
        b.put(0, 0, *right)
        Core.solve(a, b, x, Core.DECOMP_SVD)
        val change = DoubleArray(9).also { x.get(0, 0, it) }
        matrix = FloatArray(9) { identity[it] + change[it].toFloat() }
        val moved = multiply(from, matrix, clip = false)
        for (p in 0 until n) error[p] = distance(moved, p, to, p) * scale[p]
        val spread = max(1.5f * error.sortedArray()[n / 2], MIN_SPREAD)
        for (p in 0 until n) weight[p] = 1 / (1 + (error[p] / spread).let { it * it })
    }
    matrix
}

/** Passo della tabella in unità Lab, e caselle per ogni asse: L va da 0 a 100, a e b da -88 a 88. */
private const val STEP = 3f
private const val LOW = -88f
private val SIZES = intArrayOf(36, 60, 60)
private val CELLS = SIZES[0] * SIZES[1] * SIZES[2]

/** Sfocatura che mette d'accordo colori vicini: pesi a distanza 0, 1 e 2 caselle. */
private val BLUR = floatArrayOf(1f, 0.1353f, 0.0003f).let { k -> val sum = k[0] + 2 * (k[1] + k[2]); FloatArray(3) { k[it] / sum } }

/** Punti (sfocati) sotto cui un colore è troppo raro, ed errore oltre cui un punto è un'eccezione. */
private const val FEW = 0.2f
private const val EXCEPTION = 4f

/** Parte dei punti di un colore che devono essere d'accordo: sotto il primo valore non si corregge, dal secondo in poi del tutto. */
private const val DISCORD = 0.25f
private const val ACCORD = 0.5f

/** Giri per lasciare fuori le eccezioni. */
private const val ROUNDS = 6

/** Una griglia di colori Lab: ogni casella dice di quanto spostare quel colore. Fra una casella e l'altra si sfuma. */
private class ColorTable(private val shift: FloatArray) {
    fun read(lab: FloatArray, p: Int, out: FloatArray) {
        out.fill(0f)
        corners(lab, p) { cell, w -> for (c in 0..2) out[c] += shift[3 * cell + c] * w }
    }

    companion object {
        /** [colors] sono i colori di partenza, [errors] quanto manca a ognuno: vince lo spostamento più comune fra i punti dello stesso colore. */
        fun learn(colors: FloatArray, errors: FloatArray): ColorTable {
            val n = colors.size / 3
            val weight = FloatArray(n) { 1f }
            val all = FloatArray(CELLS)
            for (p in 0 until n) corners(colors, p) { cell, w -> all[cell] += w }
            blur(all, 1)
            val sum = FloatArray(CELLS * 3)
            val count = FloatArray(CELLS)
            val shift = FloatArray(CELLS * 3)
            val table = ColorTable(shift)
            val guess = FloatArray(3)
            repeat(ROUNDS) {
                sum.fill(0f)
                count.fill(0f)
                for (p in 0 until n) corners(colors, p) { cell, w ->
                    count[cell] += w * weight[p]
                    for (c in 0..2) sum[3 * cell + c] += w * weight[p] * errors[3 * p + c]
                }
                blur(sum, 3)
                blur(count, 1)
                for (i in shift.indices) shift[i] = sum[i] / (count[i / 3] + FEW)
                for (p in 0 until n) {
                    table.read(colors, p, guess)
                    for (c in 0..2) guess[c] -= errors[3 * p + c]
                    val e = distance(guess, 0, ZERO, 0) / EXCEPTION
                    weight[p] = 1 / ((1 + e * e) * (1 + e * e))
                }
            }
            for (i in shift.indices) {
                val share = count[i / 3] / (all[i / 3] + 1e-6f)
                val trust = ((share - DISCORD) / (ACCORD - DISCORD)).coerceIn(0f, 1f)
                shift[i] *= trust * trust * (3 - 2 * trust)
            }
            return table
        }

        private val ZERO = FloatArray(3)

        /** Le otto caselle attorno al colore [p] di [lab], ognuna con il suo peso. */
        private inline fun corners(lab: FloatArray, p: Int, visit: (Int, Float) -> Unit) {
            val x = (lab[3 * p] / STEP).coerceIn(0f, SIZES[0] - 1.001f)
            val y = ((lab[3 * p + 1] - LOW) / STEP).coerceIn(0f, SIZES[1] - 1.001f)
            val z = ((lab[3 * p + 2] - LOW) / STEP).coerceIn(0f, SIZES[2] - 1.001f)
            val fx = x - x.toInt()
            val fy = y - y.toInt()
            val fz = z - z.toInt()
            val cell = (x.toInt() * SIZES[1] + y.toInt()) * SIZES[2] + z.toInt()
            for (i in 0..1) for (j in 0..1) for (k in 0..1) {
                visit(cell + (i * SIZES[1] + j) * SIZES[2] + k, (if (i == 1) fx else 1 - fx) * (if (j == 1) fy else 1 - fy) * (if (k == 1) fz else 1 - fz))
            }
        }

        /** Sfoca una griglia con [channels] valori a casella, un asse alla volta. */
        private fun blur(grid: FloatArray, channels: Int) {
            val source = FloatArray(grid.size)
            val strides = intArrayOf(SIZES[1] * SIZES[2], SIZES[2], 1)
            for (axis in 0..2) {
                grid.copyInto(source)
                for (cell in 0 until CELLS) {
                    val at = cell / strides[axis] % SIZES[axis]
                    for (c in 0 until channels) {
                        val i = cell * channels + c
                        var v = source[i] * BLUR[0]
                        for (d in 1..2) {
                            val jump = d * strides[axis] * channels
                            if (at >= d) v += source[i - jump] * BLUR[d]
                            if (at + d < SIZES[axis]) v += source[i + jump] * BLUR[d]
                        }
                        grid[i] = v
                    }
                }
            }
        }
    }
}

/** Valori per lato del cubo: uno ogni 4 livelli su 255. */
private const val SIDE = 65

/** Lo spostamento già calcolato per 65×65×65 colori: per i milioni di punti di un fotogramma basta sfumare fra i più vicini. */
private class ColorCube(shift: ColorShift) {
    private val values: FloatArray

    init {
        val nodes = FloatArray(SIDE * SIDE * SIDE * 3) { i ->
            val node = i / 3
            when (i % 3) {
                0 -> node / (SIDE * SIDE)
                1 -> node / SIDE % SIDE
                else -> node % SIDE
            } / (SIDE - 1f)
        }
        values = convert(shift.apply(convert(nodes, Imgproc.COLOR_BGR2Lab)), Imgproc.COLOR_Lab2BGR)
        for (i in values.indices) values[i] = values[i].coerceIn(0f, 1f) * 255
    }

    /** Cambia i colori di [image] (BGR), riga per riga. */
    fun applyTo(image: Mat) {
        val line = ByteArray(image.cols() * 3)
        val jumps = intArrayOf(SIDE * SIDE, SIDE, 1)
        val base = IntArray(3)
        val part = FloatArray(3)
        for (y in 0 until image.rows()) {
            image.get(y, 0, line)
            for (x in 0 until image.cols()) {
                for (c in 0..2) {
                    val v = (line[3 * x + c].toInt() and 0xFF) * (SIDE - 1) / 255f
                    base[c] = v.toInt().coerceAtMost(SIDE - 2)
                    part[c] = v - base[c]
                }
                val cell = base[0] * jumps[0] + base[1] * jumps[1] + base[2]
                var b = 0f
                var g = 0f
                var r = 0f
                for (k in 0..7) {
                    val i = k shr 2
                    val j = k shr 1 and 1
                    val l = k and 1
                    val w = (if (i == 1) part[0] else 1 - part[0]) * (if (j == 1) part[1] else 1 - part[1]) * (if (l == 1) part[2] else 1 - part[2])
                    val at = 3 * (cell + i * jumps[0] + j * jumps[1] + l)
                    b += w * values[at]
                    g += w * values[at + 1]
                    r += w * values[at + 2]
                }
                line[3 * x] = b.roundToInt().toByte()
                line[3 * x + 1] = g.roundToInt().toByte()
                line[3 * x + 2] = r.roundToInt().toByte()
            }
            image.put(y, 0, line)
        }
    }
}

// --- Attrezzi: liste di colori, tre valori ciascuno.

/** Cambia il modo di scrivere i colori con OpenCV. «L» davanti a BGR vuol dire luce lineare, quella che si può sommare e moltiplicare. */
private fun convert(colors: FloatArray, code: Int): FloatArray = withMats {
    if (colors.isEmpty()) return colors
    val m = own(Mat(colors.size / 3, 1, CvType.CV_32FC3)).also { it.put(0, 0, colors) }
    val out = mat()
    Imgproc.cvtColor(m, out, code)
    FloatArray(colors.size).also { out.get(0, 0, it) }
}

private fun multiply(colors: FloatArray, matrix: FloatArray, clip: Boolean = true) = FloatArray(colors.size) { i ->
    val p = i - i % 3
    val c = i % 3
    val v = colors[p] * matrix[c] + colors[p + 1] * matrix[3 + c] + colors[p + 2] * matrix[6 + c]
    if (clip) v.coerceIn(0f, 1f) else v
}

/** Distanza fra il colore [i] di [a] e il colore [j] di [b]. */
private fun distance(a: FloatArray, i: Int, b: FloatArray, j: Int): Float {
    val x = a[3 * i] - b[3 * j]
    val y = a[3 * i + 1] - b[3 * j + 1]
    val z = a[3 * i + 2] - b[3 * j + 2]
    return sqrt(x * x + y * y + z * z)
}
