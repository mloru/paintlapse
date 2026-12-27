package it.mirkolorusso.paintlapse.align

import org.opencv.calib3d.Calib3d
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.DMatch
import org.opencv.core.Mat
import org.opencv.core.MatOfByte
import org.opencv.core.MatOfDMatch
import org.opencv.core.MatOfFloat
import org.opencv.core.MatOfKeyPoint
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.core.TermCriteria
import org.opencv.features2d.DescriptorMatcher
import org.opencv.features2d.ORB
import org.opencv.imgproc.Imgproc
import org.opencv.video.Video

private const val ORB_FEATURES = 5000
private const val MATCH_FEATURES = 1500

/** Ratio test di Lowe: una corrispondenza vale solo se è nettamente migliore della seconda. */
private const val MATCH_RATIO = 0.75f
private const val RANSAC_PIXELS = 3.0
private const val MIN_INLIERS = 25

/** Rifinitura: punti cercati su ogni fotogramma, distanza minima tra loro e riquadro confrontato attorno a ciascuno (px). */
private const val TRACK_POINTS = 3000
private const val TRACK_SPACING = 8.0
private const val TRACK_WINDOW = 21

/** Un punto seguito all'andata e al ritorno deve tornare qui vicino, altrimenti non è affidabile. */
private const val TRACK_RETURN = 0.5

/**
 * Punti d'accordo entro questa distanza. Largo apposta: una tela vera non è perfettamente piatta, e pretendendo 1 px vincerebbe solo una sua
 * parte, lasciando storto il resto. Tra 5 e 8 il risultato non cambia; sotto 4 le foto molto inclinate superano i 2 px.
 */
private const val TRACK_RANSAC_PIXELS = 6.0

/** Il secondo giro parte già quasi a posto e toglie l'errore rimasto dal primo. */
private const val TRACK_ROUNDS = 2

/** Con meno punti d'accordo il fotogramma non è attendibile. */
private const val TRACK_MIN_POINTS = 150

/** La rifinitura corregge poco: se sposta un angolo più di così (px del fotogramma) è andata fuori strada. */
private const val MAX_SHIFT = 25.0

/** Quota minima di tela dentro la foto: sotto, ne manca troppa anche per completarla. */
private const val MIN_VISIBLE = 0.92

/** Da qui in su la tela si considera intera: è il margine d'errore sui bordi. */
const val WHOLE_CANVAS = 0.99

/** Quota minima della foto occupata dalla tela. */
private const val MIN_AREA = 0.04

sealed interface AlignResult {
    /** [homography]: foto → fotogramma. [score]: quota di punti della tela ritrovati e d'accordo, 0..1. [visibleShare]: quota di tela inquadrata. */
    class Aligned(val homography: Mat, val score: Double, val visibleShare: Double) : AlignResult

    data class Rejected(val reason: String, val score: Double) : AlignResult
}

/** Grigio con contrasto locale equalizzato: ombre e luci diverse pesano meno nel confronto. */
fun toComparableGray(bgr: Mat): Mat {
    val gray = Mat()
    Imgproc.cvtColor(bgr, gray, Imgproc.COLOR_BGR2GRAY)
    Imgproc.createCLAHE(3.0, Size(8.0, 8.0)).apply(gray, gray)
    return gray
}

/** Raddrizza la tela [quad] di [photo] in un fotogramma largo [Quad.frameWidth]. */
fun straighten(photo: Mat, quad: Quad): Mat = withMats {
    val w = quad.frameWidth().toDouble()
    val h = FRAME_HEIGHT.toDouble()
    val from = own(MatOfPoint2f(*quad.points.map { Point(it.x, it.y) }.toTypedArray()))
    val to = own(MatOfPoint2f(Point(0.0, 0.0), Point(w, 0.0), Point(w, h), Point(0.0, h)))
    val homography = own(Imgproc.getPerspectiveTransform(from, to))
    Mat().also { Imgproc.warpPerspective(photo, it, homography, Size(w, h)) }
}

/** Trova la trasformazione che porta uno scatto sopra il fotogramma di riferimento (pipeline, punto 3). */
object ShotAligner {
    /**
     * [reference]: primo fotogramma del quadro; [previous]: ultimo allineato (null se è il riferimento). Tutti in grigio
     * ([toComparableGray]). Si usano entrambi: il riferimento è fermo ma è la tela vuota, il precedente le somiglia di più.
     */
    fun align(photo: Mat, reference: Mat, previous: Mat?): AlignResult = withMats {
        val orb = ORB.create(ORB_FEATURES)
        val matcher = DescriptorMatcher.create(DescriptorMatcher.BRUTEFORCE_HAMMING)
        val photoFeatures = features(orb, photo)
        val from = mutableListOf<Point>()
        val to = mutableListOf<Point>()
        for (target in listOfNotNull(reference, previous)) match(matcher, photoFeatures, features(orb, target), from, to)
        if (from.size < MIN_INLIERS) return AlignResult.Rejected("corrispondenze: ${from.size}", 0.0)

        val mask = mat()
        val coarse = own(
            Calib3d.findHomography(
                own(MatOfPoint2f(*from.toTypedArray())), own(MatOfPoint2f(*to.toTypedArray())), Calib3d.RANSAC, RANSAC_PIXELS, mask,
            ),
        )
        val inliers = if (coarse.empty()) 0 else Core.countNonZero(mask)
        if (inliers < MIN_INLIERS) return AlignResult.Rejected("corrispondenze coerenti: $inliers", 0.0)
        val size = reference.size()
        geometryProblem(coarse, photo.size(), size)?.let { return AlignResult.Rejected(it, 0.0) }

        val (fine, score) = refine(photo, listOfNotNull(reference, previous), coarse) ?: return AlignResult.Rejected("rifinitura non riuscita", 0.0)
        geometryProblem(fine, photo.size(), size)?.let { return AlignResult.Rejected(it, score) }
        AlignResult.Aligned(release(fine), score, visibleShare(fine, photo.size(), size))
    }

    private class Features(val points: Array<Point>, val descriptors: Mat)

    private fun MatScope.features(orb: ORB, gray: Mat): Features {
        val keypoints = own(MatOfKeyPoint())
        val descriptors = mat()
        orb.detectAndCompute(gray, mat(), keypoints, descriptors)
        return Features(keypoints.toArray().map { it.pt }.toTypedArray(), descriptors)
    }

    private fun MatScope.match(matcher: DescriptorMatcher, photo: Features, frame: Features, from: MutableList<Point>, to: MutableList<Point>) {
        if (photo.descriptors.rows() < 2 || frame.descriptors.rows() < 2) return
        val pairs = mutableListOf<MatOfDMatch>()
        matcher.knnMatch(photo.descriptors, frame.descriptors, pairs, 2)
        for (pair in pairs) {
            val m: Array<DMatch> = own(pair).toArray()
            if (m.size == 2 && m[0].distance < MATCH_RATIO * m[1].distance) {
                from += photo.points[m[0].queryIdx]
                to += frame.points[m[0].trainIdx]
            }
        }
    }

    /** Null se la tela vista nella foto ha una forma plausibile ed è quasi tutta inquadrata; altrimenti il motivo. */
    private fun MatScope.geometryProblem(homography: Mat, photo: Size, frame: Size): String? {
        val inverse = mat()
        if (Core.invert(homography, inverse) == 0.0) return "trasformazione degenere"
        val corners = frameCorners(frame)
        val seen = own(MatOfPoint2f())
        Core.perspectiveTransform(corners, seen, inverse)
        val (tl, tr, br, bl) = seen.toArray().map { Point2(it.x, it.y) }
        val quad = Quad(tl, tr, br, bl)
        if (!quad.isConvex()) return "tela deformata"
        if (quad.area() < MIN_AREA * photo.area()) return "tela troppo piccola"
        val visible = visibleShare(homography, photo, frame)
        if (visible < MIN_VISIBLE) return "tela tagliata (visibile %.2f)".format(visible)
        return null
    }

    private fun MatScope.visibleShare(homography: Mat, photo: Size, frame: Size): Double =
        Core.countNonZero(visibleMask(homography, photo, frame)) / frame.area()

    private fun MatScope.frameCorners(frame: Size) = own(
        MatOfPoint2f(Point(0.0, 0.0), Point(frame.width, 0.0), Point(frame.width, frame.height), Point(0.0, frame.height)),
    )

    /**
     * Rifinisce sotto il pixel. Tanti piccoli dettagli (contorni, numeri) si seguono uno per uno dal fotogramma alla foto già raddrizzata, poi
     * decide la maggioranza: il bordo di un'ombra o una zona appena dipinta non concordano con gli altri punti e restano fuori. Il confronto
     * dell'immagine intera (ECC, usato fino alla 1.5.0) invece si faceva trascinare proprio da ombre e pittura nuova.
     */
    private fun MatScope.refine(photo: Mat, frames: List<Mat>, coarse: Mat): Pair<Mat, Double>? {
        var homography = coarse
        var score = 0.0
        repeat(TRACK_ROUNDS) {
            val (correction, share) = trackAll(photo, frames, homography) ?: return null
            homography = own(correction.matMul(homography))
            score = share
        }
        val total = own(homography.matMul(own(coarse.inv())))
        val corners = frameCorners(frames[0].size())
        val moved = own(MatOfPoint2f())
        Core.perspectiveTransform(corners, moved, total)
        val drift = corners.toArray().zip(moved.toArray()).maxOf { (a, b) -> Point2(a.x, a.y).distanceTo(Point2(b.x, b.y)) }
        return if (drift <= MAX_SHIFT) homography to score else null
    }

    /** Correzione da applicare dopo [homography] e quota di punti d'accordo nel fotogramma che somiglia di più alla foto. */
    private fun MatScope.trackAll(photo: Mat, frames: List<Mat>, homography: Mat): Pair<Mat, Double>? {
        val size = frames[0].size()
        val straight = mat()
        Imgproc.warpPerspective(photo, straight, homography, size)
        val valid = visibleMask(homography, photo.size(), size)
        // Lontano dai bordi della foto: il riquadro attorno al punto deve starci tutto.
        val margin = TRACK_WINDOW + 4.0
        Imgproc.erode(valid, valid, own(Mat.ones(Size(margin, margin), CvType.CV_8U)), Point(-1.0, -1.0), 1, Core.BORDER_CONSTANT, Scalar(0.0))
        val from = mutableListOf<Point>()
        val to = mutableListOf<Point>()
        val groups = frames.map { frame ->
            val first = from.size
            val tried = track(frame, straight, valid, from, to)
            Triple(first, from.size, tried)
        }
        if (from.size < TRACK_MIN_POINTS) return null
        val mask = mat()
        val correction = own(
            Calib3d.findHomography(
                own(MatOfPoint2f(*from.toTypedArray())), own(MatOfPoint2f(*to.toTypedArray())), Calib3d.RANSAC, TRACK_RANSAC_PIXELS, mask,
            ),
        )
        if (correction.empty() || Core.countNonZero(mask) < TRACK_MIN_POINTS) return null
        val agreed = own(mask.reshape(1, 1)).let { row -> ByteArray(row.cols()).also { row.get(0, 0, it) } }
        val share = groups.maxOf { (first, last, tried) -> if (tried == 0) 0.0 else (first until last).count { agreed[it] != 0.toByte() } / tried.toDouble() }
        return correction to share
    }

    /** Aggiunge a [from] (foto raddrizzata) e [to] (fotogramma) i punti seguiti bene. Restituisce quanti ne ha provati. */
    private fun MatScope.track(frame: Mat, straight: Mat, valid: Mat, from: MutableList<Point>, to: MutableList<Point>): Int {
        val found = own(MatOfPoint())
        Imgproc.goodFeaturesToTrack(frame, found, TRACK_POINTS, 0.01, TRACK_SPACING, valid)
        if (found.empty()) return 0
        val start = own(MatOfPoint2f(*found.toArray()))
        val there = own(MatOfPoint2f())
        val back = own(MatOfPoint2f())
        val okThere = own(MatOfByte())
        val okBack = own(MatOfByte())
        val error = own(MatOfFloat())
        val window = Size(TRACK_WINDOW.toDouble(), TRACK_WINDOW.toDouble())
        val stop = TermCriteria(TermCriteria.COUNT + TermCriteria.EPS, 30, 0.01)
        Video.calcOpticalFlowPyrLK(frame, straight, start, there, okThere, error, window, 2, stop)
        Video.calcOpticalFlowPyrLK(straight, frame, there, back, okBack, error, window, 2, stop)
        val a = start.toArray()
        val b = there.toArray()
        val c = back.toArray()
        val ok = okThere.toArray().zip(okBack.toArray()) { x, y -> x == 1.toByte() && y == 1.toByte() }
        for (k in a.indices) if (ok[k] && Point2(a[k].x, a[k].y).distanceTo(Point2(c[k].x, c[k].y)) < TRACK_RETURN) {
            from += b[k]
            to += a[k]
        }
        return a.size
    }
}

/** Lato lungo su cui si confrontano uno scatto e il suo stesso fotogramma: sono la stessa immagine, basta poco. */
private const val MATCH_SIDE = 1000.0

/**
 * Trasformazione da uno scatto al **suo** fotogramma, già allineato in passato. Più semplice e veloce di [ShotAligner.align]: il contenuto è
 * identico, quindi bastano i punti notevoli. Precisa a meno di un pixel o due, null se non si trova.
 */
fun MatScope.matchFrame(shot: Mat, frame: Mat): Mat? {
    fun smallGray(image: Mat, k: Double): Mat {
        val small = own(toComparableGray(image))
        Imgproc.resize(small, small, Size(), k, k, Imgproc.INTER_AREA)
        return small
    }
    val shotScale = minOf(1.0, MATCH_SIDE / maxOf(shot.cols(), shot.rows()))
    val frameScale = minOf(1.0, MATCH_SIDE / maxOf(frame.cols(), frame.rows()))
    val orb = ORB.create(MATCH_FEATURES)
    val shotPoints = own(MatOfKeyPoint())
    val framePoints = own(MatOfKeyPoint())
    val shotDescriptors = mat()
    val frameDescriptors = mat()
    orb.detectAndCompute(smallGray(shot, shotScale), mat(), shotPoints, shotDescriptors)
    orb.detectAndCompute(smallGray(frame, frameScale), mat(), framePoints, frameDescriptors)
    if (shotDescriptors.rows() < 2 || frameDescriptors.rows() < 2) return null
    val pairs = mutableListOf<MatOfDMatch>()
    DescriptorMatcher.create(DescriptorMatcher.BRUTEFORCE_HAMMING).knnMatch(shotDescriptors, frameDescriptors, pairs, 2)
    val a = shotPoints.toArray()
    val b = framePoints.toArray()
    val good = pairs.map { own(it).toArray() }.filter { it.size == 2 && it[0].distance < MATCH_RATIO * it[1].distance }.map { it[0] }
    if (good.size < MIN_INLIERS) return null
    val from = good.map { m -> a[m.queryIdx].pt.let { Point(it.x / shotScale, it.y / shotScale) } }
    val to = good.map { m -> b[m.trainIdx].pt.let { Point(it.x / frameScale, it.y / frameScale) } }
    val mask = mat()
    val homography = own(Calib3d.findHomography(own(MatOfPoint2f(*from.toTypedArray())), own(MatOfPoint2f(*to.toTypedArray())), Calib3d.RANSAC, RANSAC_PIXELS, mask))
    return homography.takeIf { !it.empty() && Core.countNonZero(mask) >= MIN_INLIERS }
}

/** 255 dove il fotogramma è coperto dalla foto, 0 dove la foto non arriva. */
fun MatScope.visibleMask(homography: Mat, photo: Size, frame: Size): Mat {
    val full = own(Mat(photo, CvType.CV_8U, Scalar(255.0)))
    val mask = mat()
    Imgproc.warpPerspective(full, mask, homography, frame, Imgproc.INTER_NEAREST)
    return mask
}
