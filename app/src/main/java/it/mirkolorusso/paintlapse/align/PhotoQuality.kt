package it.mirkolorusso.paintlapse.align

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.Rect
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/** Sotto questo valore di [PhotoQuality.sharpness] la foto è mossa o sfocata. */
const val MIN_SHARPNESS = 0.25

/** La distanza, in punti, a cui un contorno è finito anche in una foto un po' morbida. */
private const val EDGE_REACH = 8

/** Contrasto minimo per giudicare: su una superficie liscia non ci sono contorni da misurare. */
private const val MIN_CONTRAST = 20

/** Lato della griglia su cui si misura la luce. */
private const val LIGHT_GRID = 6

/** Lato della griglia su cui si cercano i colori. */
private const val TINT_GRID = 45

/** Quanto la tinta di un punto deve scostarsi da quella più comune per contare come dipinto (quote di rosso, verde e blu, da 0 a 1). */
private const val TINT_STEP = 0.03

/** Parte di tela con tinte diverse oltre la quale il quadro è già cominciato. Foto vere: 0% la tela bianca, dal 25% in su quelle dipinte. */
private const val MAX_BLANK_TINTED = 0.10

/** Misure oggettive su una foto appena scattata. Niente AI: solo differenze fra punti. */
object PhotoQuality {
    /**
     * Quanto sono ripidi i contorni, da 0 a 1, nella parte centrale di [photo]: la differenza fra punti vicini rispetto a quella fra punti
     * lontani [EDGE_REACH]. In una foto nitida il salto avviene quasi tutto in un punto, in una mossa si spalma. Si prende la direzione
     * peggiore, perché il mosso ne rovina una sola. Null se non ci sono contorni. Non dipende da quanto è contrastato il quadro.
     */
    fun sharpness(photo: Mat): Double? = withMats {
        val w = photo.cols()
        val h = photo.rows()
        val gray = mat()
        Imgproc.cvtColor(own(photo.submat(Rect(w / 4, h / 4, w / 2, h / 2))), gray, Imgproc.COLOR_BGR2GRAY)
        val across = steepness(gray, 1, 0) ?: return null
        val down = steepness(gray, 0, 1) ?: return null
        min(across, down)
    }

    private fun steepness(gray: Mat, dx: Int, dy: Int): Double? {
        val far = strongStep(gray, dx * EDGE_REACH, dy * EDGE_REACH)
        return if (far < MIN_CONTRAST) null else strongStep(gray, dx, dy).toDouble() / far
    }

    /** La differenza superata solo dallo 0,5% delle coppie di punti distanti ([dx], [dy]). */
    private fun strongStep(gray: Mat, dx: Int, dy: Int): Int = withMats {
        val size = Size((gray.cols() - dx).toDouble(), (gray.rows() - dy).toDouble())
        val step = mat()
        Core.absdiff(
            own(gray.submat(Rect(org.opencv.core.Point(0.0, 0.0), size))),
            own(gray.submat(Rect(org.opencv.core.Point(dx.toDouble(), dy.toDouble()), size))),
            step,
        )
        val values = ByteArray(step.rows() * step.cols()).also { step.get(0, 0, it) }
        val counts = IntArray(256)
        for (v in values) counts[v.toInt() and 0xFF]++
        var above = values.size / 200
        var level = 255
        while (level > 0 && counts[level] <= above) above -= counts[level--]
        level
    }

    /** La luce sulla tela vuota [frame], in una griglia: in ogni casella conta la carta, non i contorni stampati. */
    fun canvasLight(frame: Mat): DoubleArray = withMats {
        val gray = mat()
        Imgproc.cvtColor(frame, gray, Imgproc.COLOR_BGR2GRAY)
        val cw = gray.cols() / LIGHT_GRID
        val ch = gray.rows() / LIGHT_GRID
        DoubleArray(LIGHT_GRID * LIGHT_GRID) { i ->
            val cell = own(own(gray.submat(Rect(i % LIGHT_GRID * cw, i / LIGHT_GRID * ch, cw, ch))).clone())
            val values = ByteArray(cw * ch).also { cell.get(0, 0, it) }
            val sorted = IntArray(values.size) { values[it].toInt() and 0xFF }.also { it.sort() }
            max(1.0, sorted[sorted.size * 3 / 4].toDouble())
        }
    }

    /**
     * La tela [frame] è ancora tutta da dipingere? Si guarda la tinta, cioè in che proporzione stanno rosso, verde e blu: un'ombra li abbassa
     * tutti e tre e non la cambia, la pittura sì.
     */
    fun isBlank(frame: Mat): Boolean = withMats {
        val small = mat()
        Imgproc.resize(frame, small, Size(TINT_GRID.toDouble(), TINT_GRID.toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
        val bytes = ByteArray(TINT_GRID * TINT_GRID * 3).also { small.get(0, 0, it) }
        val tints = List(bytes.size / 3) { i ->
            val point = List(3) { ch -> (bytes[i * 3 + ch].toInt() and 0xFF).toDouble() }
            point.map { it / (point.sum() + 1) }
        }
        val common = List(3) { ch -> tints.map { it[ch] }.sorted()[tints.size / 2] }
        tints.count { tint -> (0 until 3).any { abs(tint[it] - common[it]) > TINT_STEP } } <= tints.size * MAX_BLANK_TINTED
    }

    /** [light] moltiplicata per la sfumatura [gain] (vedi [LightNormalizer.gain]): la luce di un altro scatto della stessa tela. */
    fun lightWith(light: DoubleArray, gain: Mat): DoubleArray = withMats {
        val small = mat()
        Imgproc.resize(gain, small, Size(LIGHT_GRID.toDouble(), LIGHT_GRID.toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
        val v = FloatArray(light.size * 3).also { small.get(0, 0, it) }
        DoubleArray(light.size) { light[it] * (0.11 * v[it * 3] + 0.59 * v[it * 3 + 1] + 0.30 * v[it * 3 + 2]) }
    }

    /** Zona più scura contro zona più chiara: 1 = luce uguale dappertutto. */
    fun balance(light: DoubleArray): Double = light.min() / light.max()
}
