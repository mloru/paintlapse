package it.mirkolorusso.paintlapse.photo

import android.util.Log
import it.mirkolorusso.paintlapse.align.LightNormalizer
import it.mirkolorusso.paintlapse.align.MIN_SHARPNESS
import it.mirkolorusso.paintlapse.align.OpenCv
import it.mirkolorusso.paintlapse.align.PhotoQuality
import it.mirkolorusso.paintlapse.align.withMats
import it.mirkolorusso.paintlapse.data.PaintingRepository
import it.mirkolorusso.paintlapse.data.Session
import it.mirkolorusso.paintlapse.video.TrueLight
import it.mirkolorusso.paintlapse.video.VideoPhoto
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.opencv.core.CvException
import org.opencv.imgcodecs.Imgcodecs

private const val TAG = "PhotoInspector"

/** Prima foto, tela vuota: sotto questo rapporto fra zona scura e zona chiara la luce è sbilanciata. Nelle foto vere buone è 0,66-0,71. */
private const val MIN_FIRST_BALANCE = 0.6

/** Dalla seconda: quanto può scendere rispetto alla prima. Le foto vere buone stanno da 0,87 in su, quelle sbilanciate da 0,79 in giù. */
private const val MIN_BALANCE_SHARE = 0.83

enum class PhotoProblem { BLURRED, UNEVEN }

/** Guarda com'è venuta una foto già allineata. Non cambia niente: dice solo se conviene rifarla. */
class PhotoInspector(private val filesDir: File, private val repository: PaintingRepository, private val trueLight: TrueLight) {
    /** Null se la foto va bene, o se non si può giudicare: nel dubbio non si disturba. */
    suspend fun inspect(paintingId: Long, sessionId: Long): PhotoProblem? = withContext(Dispatchers.Default) {
        if (!OpenCv.available) return@withContext null
        val sessions = repository.getSessions(paintingId)
        val session = sessions.firstOrNull { it.id == sessionId } ?: return@withContext null
        val referencePath = repository.getPainting(paintingId)?.referencePhotoPath
        val reference = sessions.firstOrNull { it.originalPath == referencePath } ?: return@withContext null
        try {
            when {
                isBlurred(session) -> PhotoProblem.BLURRED
                isUneven(session, reference) -> PhotoProblem.UNEVEN
                else -> null
            }
        } catch (e: CvException) {
            Log.w(TAG, "foto $sessionId non giudicata", e)
            null
        }
    }

    private fun isBlurred(session: Session): Boolean = withMats {
        val photo = own(Imgcodecs.imread(file(session.originalPath).path))
        if (photo.empty()) return false
        val sharpness = PhotoQuality.sharpness(photo)
        Log.i(TAG, "foto ${session.id}: nitidezza $sharpness")
        sharpness != null && sharpness < MIN_SHARPNESS
    }

    /**
     * I colori del quadro contano come luce: una zona dipinta di viola sembra in ombra. Per questo, dalla seconda foto, non si misura la foto
     * ma la sua differenza di luce con la prima ([LightNormalizer.gain]), che la pittura nuova non tocca.
     */
    private fun isUneven(session: Session, reference: Session): Boolean = withMats {
        val first = own(Imgcodecs.imread(file(reference.alignedPath ?: return false).path))
        if (first.empty()) return false
        val firstLight = PhotoQuality.canvasLight(first)
        val firstBalance = PhotoQuality.balance(firstLight)
        if (session.id == reference.id) {
            val blank = PhotoQuality.isBlank(first)
            Log.i(TAG, "foto ${session.id}: luce %.2f (prima foto, tela ${if (blank) "bianca" else "già dipinta"})".format(firstBalance))
            return blank && firstBalance < MIN_FIRST_BALANCE // su una tela già dipinta i colori scuri sembrerebbero ombre
        }
        val saved = file(session.alignedPath ?: return false)
        val lit = trueLight.frame(VideoPhoto(saved, session.takenAt, file(session.originalPath)))
        if (lit == saved) return false // luce vera non ricavabile
        val frame = own(Imgcodecs.imread(saved.path))
        val truth = own(Imgcodecs.imread(lit.path))
        if (frame.empty() || truth.empty()) return false
        val gain = own(LightNormalizer.gain(frame, truth) ?: return false)
        val share = PhotoQuality.balance(PhotoQuality.lightWith(firstLight, gain)) / firstBalance
        Log.i(TAG, "foto ${session.id}: luce %.2f della prima".format(share))
        share < MIN_BALANCE_SHARE
    }

    private fun file(path: String) = File(filesDir, path)
}
