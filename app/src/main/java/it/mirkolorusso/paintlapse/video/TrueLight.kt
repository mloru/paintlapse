package it.mirkolorusso.paintlapse.video

import android.util.Log
import it.mirkolorusso.paintlapse.align.LightNormalizer
import it.mirkolorusso.paintlapse.align.OpenCv
import it.mirkolorusso.paintlapse.align.matchFrame
import it.mirkolorusso.paintlapse.align.visibleMask
import it.mirkolorusso.paintlapse.align.withMats
import java.io.File
import java.io.IOException
import org.opencv.core.CvException
import org.opencv.core.MatOfInt
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc

private const val TAG = "TrueLight"

/**
 * Il fotogramma con la luce vera del suo scatto. Quello salvato ha già la luce uniformata a quella delle altre foto: confrontandolo con
 * l'originale si ricava la correzione, che è una sfumatura morbida, e la si toglie. Posizione e dettagli restano quelli del fotogramma,
 * quindi nel video la tela non si sposta. Foto e fotogrammi salvati non cambiano: il risultato sta in [dir], nella cache.
 */
class TrueLight(private val dir: File) {
    /** [photo] con la sua luce; il fotogramma com'è se l'originale manca o non si riconosce. */
    @Synchronized // anteprima e video possono chiedere la stessa foto insieme
    fun frame(photo: VideoPhoto): File {
        val original = photo.original?.takeIf { it.isFile } ?: return photo.file
        // Il nome del fotogramma cambia ogni volta che lo si rifà: quello in cache non può essere vecchio.
        val cached = File(dir, photo.file.name)
        if (cached.isFile) return cached
        if (!OpenCv.available) return photo.file
        return try {
            if (render(original, photo.file, cached)) cached else photo.file.also { Log.w(TAG, "originale non riconosciuto: ${photo.file.name}") }
        } catch (e: CvException) {
            Log.w(TAG, "luce vera non ricavata: ${photo.file.name}", e)
            photo.file
        }
    }

    private fun render(original: File, aligned: File, target: File): Boolean = withMats {
        val shot = own(Imgcodecs.imread(original.path, Imgcodecs.IMREAD_COLOR))
        val frame = own(Imgcodecs.imread(aligned.path, Imgcodecs.IMREAD_COLOR))
        if (shot.empty() || frame.empty()) return false
        val homography = matchFrame(shot, frame) ?: return false
        val raw = mat()
        Imgproc.warpPerspective(shot, raw, homography, frame.size())
        // Stesso calcolo della correzione, al contrario. Basta una sovrapposizione approssimata: la luce si misura su quadretti di 8 pixel.
        val result = own(LightNormalizer.normalize(frame, visibleMask(homography, shot.size(), frame.size()), listOf(raw)))
        dir.mkdirs()
        val staging = File(dir, "tmp-${target.name}")
        if (!Imgcodecs.imwrite(staging.path, result, own(MatOfInt(Imgcodecs.IMWRITE_JPEG_QUALITY, 95))) || !staging.renameTo(target)) {
            staging.delete()
            throw IOException("fotogramma non scritto: $target")
        }
        true
    }

    /** Via quelli più vecchi di [before] (ms dal 1970). */
    fun clean(before: Long) {
        dir.listFiles { f -> f.lastModified() < before }?.forEach { it.delete() }
    }
}
