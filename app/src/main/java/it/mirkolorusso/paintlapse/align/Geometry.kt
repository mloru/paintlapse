package it.mirkolorusso.paintlapse.align

import it.mirkolorusso.paintlapse.data.CanvasCorners
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Altezza dei fotogrammi allineati: quella del video (feature 3). */
const val FRAME_HEIGHT = 1080

/** Punto con decimali. Classe nostra e non `org.opencv.core.Point`: così la geometria si prova senza Android. */
data class Point2(val x: Double, val y: Double) {
    fun distanceTo(o: Point2) = hypot(x - o.x, y - o.y)
}

/** Quadrilatero in senso orario da in alto a sinistra: tl, tr, br, bl. */
data class Quad(val tl: Point2, val tr: Point2, val br: Point2, val bl: Point2) {
    /** Gli stessi angoli, nello stesso ordine, sull'immagine girata di [degrees] in senso orario. Coordinate 0..1. */
    fun turned(degrees: Int): Quad {
        var points = points
        repeat(degrees / 90 % 4) { points = points.map { Point2(1 - it.y, it.x) } }
        return Quad(points[0], points[1], points[2], points[3])
    }

    val points get() = listOf(tl, tr, br, bl)

    /** Area con la formula di Gauss (positiva se i vertici sono in senso orario sullo schermo, dove y cresce verso il basso). */
    private fun signedArea(): Double {
        val p = points
        return p.indices.sumOf { i -> val n = p[(i + 1) % 4]; p[i].x * n.y - n.x * p[i].y } / 2
    }

    fun area() = abs(signedArea())

    /** Convesso e nel verso giusto: esclude lati incrociati e tele ribaltate. */
    fun isConvex(): Boolean = turns().all { it > 0 }

    private fun turns(): List<Double> {
        val p = points
        return p.indices.map { i -> cross(p[i], p[(i + 1) % 4], p[(i + 2) % 4]) }
    }

    fun contains(c: Point2): Boolean {
        val p = points
        return p.indices.all { cross(p[it], p[(it + 1) % 4], c) >= 0 }
    }

    /** Larghezza del fotogramma alto [height] con le proporzioni della tela; pari, perché H.264 non accetta lati dispari. */
    fun frameWidth(height: Int = FRAME_HEIGHT): Int {
        val w = tl.distanceTo(tr) + bl.distanceTo(br)
        val h = tl.distanceTo(bl) + tr.distanceTo(br)
        return ((height * w / h) / 2).roundToInt().coerceAtLeast(1) * 2
    }

    fun toCorners(width: Double, height: Double) = CanvasCorners(
        tl.x / width, tl.y / height, tr.x / width, tr.y / height, br.x / width, br.y / height, bl.x / width, bl.y / height,
    )

    private fun cross(a: Point2, b: Point2, c: Point2) = (b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x)
}

/** Angoli normalizzati → pixel di una foto [width]×[height]. */
fun CanvasCorners.toQuad(width: Double, height: Double) = Quad(
    Point2(topLeftX * width, topLeftY * height),
    Point2(topRightX * width, topRightY * height),
    Point2(bottomRightX * width, bottomRightY * height),
    Point2(bottomLeftX * width, bottomLeftY * height),
)
