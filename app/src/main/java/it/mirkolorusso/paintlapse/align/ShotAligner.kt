package it.mirkolorusso.paintlapse.align

import org.opencv.calib3d.Calib3d
import org.opencv.core.Core
import org.opencv.core.CvException
import org.opencv.core.CvType
import org.opencv.core.DMatch
import org.opencv.core.Mat
import org.opencv.core.MatOfDMatch
import org.opencv.core.MatOfKeyPoint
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

/** ECC contro il riferimento sopra questa soglia: la tela gli somiglia ancora, e usarlo evita di accumulare errori. */
private const val ECC_TRUST_REFERENCE = 0.55

/** Sotto questa correlazione il fotogramma non è attendibile. */
private const val ECC_MIN = 0.4

/** Prima a metà risoluzione (regge errori più grandi), poi a piena: serve se la tela è piccola nella foto. */
private const val ECC_COARSE_SCALE = 0.5
private const val ECC_FINE_SCALE = 1.0

/** ECC deve solo rifinire: se sposta un angolo più di così (px del fotogramma) è andato fuori strada. */
private const val ECC_MAX_SHIFT = 25.0

/** Quota minima di tela dentro la foto: sotto, ne manca troppa anche per completarla. */
private const val MIN_VISIBLE = 0.92

/** Da qui in su la tela si considera intera: è il margine d'errore sui bordi. */
const val WHOLE_CANVAS = 0.99

/** Quota minima della foto occupata dalla tela. */
private const val MIN_AREA = 0.04

sealed interface AlignResult {
    /** [homography]: foto → fotogramma. [score]: correlazione finale, 0..1. [visibleShare]: quota di tela inquadrata. */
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

        val onReference = refine(photo, reference, coarse)
        val onPrevious = if (previous != null && (onReference == null || onReference.second < ECC_TRUST_REFERENCE)) {
            refine(photo, previous, coarse)
        } else {
            null
        }
        val (fine, score) = onPrevious ?: onReference ?: return AlignResult.Rejected("rifinitura non riuscita", 0.0)
        if (score < ECC_MIN) return AlignResult.Rejected("correlazione bassa", score)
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

    private fun MatScope.refine(photo: Mat, frame: Mat, coarse: Mat): Pair<Mat, Double>? {
        val half = refineAt(ECC_COARSE_SCALE, 60, photo, frame, coarse) ?: return null
        return refineAt(ECC_FINE_SCALE, 40, photo, frame, half.first) ?: half
    }

    /** Una passata di ECC partendo dalla foto già raddrizzata con [coarse]: resta da trovare una correzione piccola. */
    private fun MatScope.refineAt(eccScale: Double, iterations: Int, photo: Mat, frame: Mat, coarse: Mat): Pair<Mat, Double>? {
        // Da coordinate piene a ridotte, con il centro dei pixel al posto giusto: senza l'offset resterebbe mezzo pixel di errore.
        val offset = 0.5 * eccScale - 0.5
        val scale = own(Mat.eye(3, 3, CvType.CV_64F)).apply {
            put(0, 0, eccScale, 0.0, offset, 0.0, eccScale, offset, 0.0, 0.0, 1.0)
        }
        val small = mat()
        Imgproc.resize(frame, small, Size(), eccScale, eccScale, Imgproc.INTER_AREA)
        val toSmall = own(scale.matMul(coarse))
        val warped = mat()
        Imgproc.warpPerspective(photo, warped, toSmall, small.size())
        val valid = visibleMask(toSmall, photo.size(), small.size())
        Imgproc.erode(valid, valid, own(Mat.ones(9, 9, CvType.CV_8U)), Point(-1.0, -1.0), 1, Core.BORDER_CONSTANT, Scalar(0.0))
        val correction = own(Mat.eye(3, 3, CvType.CV_32F))
        val score = try {
            Video.findTransformECC(
                small, warped, correction, Video.MOTION_HOMOGRAPHY,
                TermCriteria(TermCriteria.COUNT + TermCriteria.EPS, iterations, 1e-6), valid, 5,
            )
        } catch (_: CvException) {
            return null // OpenCV segnala così la mancata convergenza
        }
        if (!score.isFinite()) return null
        correction.convertTo(correction, CvType.CV_64F)
        // correction porta il fotogramma sulla foto raddrizzata: serve il verso opposto, riportato a risoluzione piena.
        val back = mat()
        if (Core.invert(correction, back) == 0.0) return null
        val scaleInverse = mat()
        Core.invert(scale, scaleInverse)
        val shift = own(own(scaleInverse.matMul(back)).matMul(scale))
        val corners = frameCorners(frame.size())
        val moved = own(MatOfPoint2f())
        Core.perspectiveTransform(corners, moved, shift)
        val drift = corners.toArray().zip(moved.toArray()).maxOf { (a, b) -> Point2(a.x, a.y).distanceTo(Point2(b.x, b.y)) }
        if (!(drift <= ECC_MAX_SHIFT)) return null
        return own(shift.matMul(coarse)) to score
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
