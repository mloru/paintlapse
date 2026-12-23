package it.mirkolorusso.paintlapse.align

import it.mirkolorusso.paintlapse.data.CanvasCorners
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/** Lato lungo dell'immagine su cui si cercano i bordi: basta e avanza, e taglia il rumore. */
private const val WORK_SIDE = 600.0

/** Quante linee candidate tenere per direzione, dalla più votata. */
private const val MAX_LINES = 14

/**
 * Sotto questo punteggio la tela non è riconosciuta. Sulle foto di prova: tele intere 0,84–1,06; una tela tagliata 0,68;
 * una foto senza tela 0,75.
 */
private const val MIN_SCORE = 0.8

/** Punti per riga nel confronto dei colori. */
private const val BAND_SAMPLES = 60

/** Distanza Lab tra barra del cavalletto e tela: sulle foto di prova circa 100. */
private const val EASEL_DIFFERENCE = 30.0

/** Punti controllati lungo ogni lato. */
private const val SIDE_SAMPLES = 80

/**
 * Trova i 4 bordi della tela nella foto. Cerca linee dritte quasi orizzontali e quasi verticali (Hough) e sceglie il
 * quadrilatero attorno al centro i cui lati poggiano di più su bordi veri dell'immagine.
 */
object CanvasDetector {
    /** Linea in forma polare: x·cos + y·sin = rho. */
    private class Line(val rho: Double, val theta: Double) {
        val cos = kotlin.math.cos(theta)
        val sin = kotlin.math.sin(theta)

        fun cross(o: Line): Point2 {
            val det = cos * o.sin - sin * o.cos
            return Point2((rho * o.sin - o.rho * sin) / det, (cos * o.rho - o.cos * rho) / det)
        }
    }

    /** Mappa dei bordi come array: leggerla punto per punto da un `Mat` passerebbe ogni volta da JNI. */
    private class EdgeMap(mat: Mat) {
        val w = mat.cols()
        val h = mat.rows()
        val data = ByteArray(w * h).also { mat.get(0, 0, it) }

        /** Frazione del segmento che poggia su un bordo. */
        fun support(a: Point2, b: Point2): Double {
            var hits = 0
            for (i in 0 until SIDE_SAMPLES) {
                val t = i / (SIDE_SAMPLES - 1.0)
                val x = (a.x + (b.x - a.x) * t).roundToInt()
                val y = (a.y + (b.y - a.y) * t).roundToInt()
                if (x in 0 until w && y in 0 until h && data[y * w + x] != 0.toByte()) hits++
            }
            return hits / SIDE_SAMPLES.toDouble()
        }
    }

    /** Angoli normalizzati 0..1, o null se nessun quadrilatero è abbastanza convincente. */
    fun detect(bgr: Mat): CanvasCorners? = withMats {
        val k = WORK_SIDE / max(bgr.cols(), bgr.rows())
        val lab = mat()
        Imgproc.resize(bgr, lab, Size(), k, k, Imgproc.INTER_AREA)
        Imgproc.GaussianBlur(lab, lab, Size(5.0, 5.0), 0.0)
        Imgproc.cvtColor(lab, lab, Imgproc.COLOR_BGR2Lab)
        val (horizontal, vertical) = directionalEdges(lab)
        val w = lab.cols()
        val h = lab.rows()

        val rows = lines(horizontal, 65.0, 115.0)
        val cols = lines(vertical, -25.0, 25.0)
        val kernel = own(Mat.ones(3, 3, CvType.CV_8U))
        Imgproc.dilate(horizontal, horizontal, kernel)
        Imgproc.dilate(vertical, vertical, kernel)
        val horizontalMap = EdgeMap(horizontal)
        best(rows, cols, horizontalMap, EdgeMap(vertical), w, h)
            ?.let { withoutEasel(it, rows, horizontalMap, Colors(lab)) }
            ?.toCorners(w.toDouble(), h.toDouble())
    }

    /** Colori Lab dell'immagine ridotta, letti una volta sola. */
    private class Colors(lab: Mat) {
        private val w = lab.cols()
        private val h = lab.rows()
        private val data = ByteArray(w * h * 3).also { lab.get(0, 0, it) }

        /** Colore mediano della striscia tra il segmento [a]–[b] e quello sotto, [c]–[d]. */
        fun band(a: Point2, b: Point2, c: Point2, d: Point2): DoubleArray {
            val samples = Array(3) { IntArray(3 * BAND_SAMPLES) }
            var n = 0
            for (down in doubleArrayOf(0.25, 0.5, 0.75)) for (i in 0 until BAND_SAMPLES) {
                val t = 0.04 + 0.92 * i / (BAND_SAMPLES - 1)
                val x = (a.x + (b.x - a.x) * t) * (1 - down) + (c.x + (d.x - c.x) * t) * down
                val y = (a.y + (b.y - a.y) * t) * (1 - down) + (c.y + (d.y - c.y) * t) * down
                val at = (y.roundToInt().coerceIn(0, h - 1) * w + x.roundToInt().coerceIn(0, w - 1)) * 3
                for (ch in 0 until 3) samples[ch][n] = data[at + ch].toInt() and 0xFF
                n++
            }
            return DoubleArray(3) { samples[it].also { s -> s.sort() }[n / 2].toDouble() }
        }
    }

    /**
     * La barra del cavalletto su cui poggia la tela ha un bordo dritto quanto la tela, e più in basso: il quadrilatero più grande
     * finisce per comprenderla. Se poco sopra il lato basso c'è un'altra linea, e la striscia in mezzo ha un colore molto diverso
     * dalla tela subito sopra, il lato vero è quello.
     */
    private fun withoutEasel(q: Quad, rows: List<Line>, hor: EdgeMap, colors: Colors): Quad {
        val height = (q.bl.y + q.br.y - q.tl.y - q.tr.y) / 2
        val left = lineThrough(q.tl, q.bl)
        val right = lineThrough(q.tr, q.br)
        return rows.mapNotNull { line ->
            val bl = line.cross(left)
            val br = line.cross(right)
            val low = minOf(q.bl.y - bl.y, q.br.y - br.y)
            val high = maxOf(q.bl.y - bl.y, q.br.y - br.y)
            if (low < 0.012 * height || high > 0.09 * height) return@mapNotNull null
            val support = hor.support(bl, br)
            if (support < 0.6) return@mapNotNull null
            val strip = colors.band(bl, br, q.bl, q.br)
            val canvas = colors.band(Point2(bl.x, bl.y - high), Point2(br.x, br.y - high), bl, br)
            val difference = kotlin.math.sqrt((0 until 3).sumOf { (strip[it] - canvas[it]) * (strip[it] - canvas[it]) })
            if (difference > EASEL_DIFFERENCE) support to q.copy(bl = bl, br = br) else null
        }.maxByOrNull { it.first }?.second ?: q
    }

    private fun lineThrough(a: Point2, b: Point2): Line {
        val theta = kotlin.math.atan2(b.x - a.x, a.y - b.y)
        return Line(a.x * kotlin.math.cos(theta) + a.y * kotlin.math.sin(theta), theta)
    }

    /** Bordi separati per direzione: un lato orizzontale non deve essere «sostenuto» da un tratto verticale che lo incrocia. */
    private fun MatScope.directionalEdges(lab: Mat): Pair<Mat, Mat> {
        val w = lab.cols()
        val h = lab.rows()
        val edges = BooleanArray(w * h)
        val bestSquared = FloatArray(w * h)
        val bestX = FloatArray(w * h)
        val bestY = FloatArray(w * h)
        val gx = FloatArray(w * h)
        val gy = FloatArray(w * h)
        val canny = ByteArray(w * h)
        val channel = mat()
        val work = mat()
        for (c in 0 until 3) {
            Core.extractChannel(lab, channel, c)
            Imgproc.Canny(channel, work, 25.0, 70.0)
            work.get(0, 0, canny)
            Imgproc.Sobel(channel, work, CvType.CV_32F, 1, 0)
            work.get(0, 0, gx)
            Imgproc.Sobel(channel, work, CvType.CV_32F, 0, 1)
            work.get(0, 0, gy)
            for (i in edges.indices) {
                if (canny[i] != 0.toByte()) edges[i] = true
                val m = gx[i] * gx[i] + gy[i] * gy[i]
                if (m > bestSquared[i]) {
                    bestSquared[i] = m
                    bestX[i] = gx[i]
                    bestY[i] = gy[i]
                }
            }
        }
        val hor = ByteArray(w * h)
        val ver = ByteArray(w * h)
        for (i in edges.indices) {
            if (!edges[i]) continue
            val norm = hypot(bestX[i], bestY[i])
            if (abs(bestY[i]) > 0.85f * norm) hor[i] = -1
            if (abs(bestX[i]) > 0.85f * norm) ver[i] = -1
        }
        return own(Mat(h, w, CvType.CV_8U).apply { put(0, 0, hor) }) to own(Mat(h, w, CvType.CV_8U).apply { put(0, 0, ver) })
    }

    /** Le linee più votate, senza quasi-doppioni. */
    private fun MatScope.lines(edges: Mat, fromDegrees: Double, toDegrees: Double): List<Line> {
        val found = mat()
        Imgproc.HoughLines(edges, found, 1.0, Math.PI / 360, 40, 0.0, 0.0, Math.toRadians(fromDegrees), Math.toRadians(toDegrees))
        val result = mutableListOf<Line>()
        val value = FloatArray(found.channels())
        for (i in 0 until found.total().toInt()) {
            if (result.size >= MAX_LINES) break
            if (found.rows() == 1) found.get(0, i, value) else found.get(i, 0, value)
            val line = Line(value[0].toDouble(), value[1].toDouble())
            if (result.all { abs(it.rho - line.rho) > 6 || abs(it.theta - line.theta) > Math.toRadians(2.5) }) result += line
        }
        return result
    }

    private fun best(rows: List<Line>, cols: List<Line>, hor: EdgeMap, ver: EdgeMap, w: Int, h: Int): Quad? {
        var bestScore = MIN_SCORE
        var best: Quad? = null
        val center = Point2(w / 2.0, h / 2.0)
        for (top in rows) for (bottom in rows) {
            if (top === bottom) continue
            for (left in cols) for (right in cols) {
                if (left === right) continue
                val q = Quad(top.cross(left), top.cross(right), bottom.cross(right), bottom.cross(left))
                if (q.tr.x - q.tl.x < 0.3 * w || q.br.x - q.bl.x < 0.3 * w) continue
                if (q.bl.y - q.tl.y < 0.2 * h || q.br.y - q.tr.y < 0.2 * h) continue
                if (q.points.any { it.x < -3 || it.y < -3 || it.x > w + 3 || it.y > h + 3 }) continue
                if (!q.isConvex() || !q.contains(center)) continue
                val s = doubleArrayOf(hor.support(q.tl, q.tr), hor.support(q.bl, q.br), ver.support(q.tl, q.bl), ver.support(q.tr, q.br))
                // Conta soprattutto il lato peggiore: tre bordi giusti e uno inventato non sono la tela. A parità, la più grande.
                val score = s.min() * 0.5 + s.average() * 0.5 + 0.15 * q.area() / (w.toDouble() * h)
                if (score > bestScore) {
                    bestScore = score
                    best = q
                }
            }
        }
        return best
    }
}
