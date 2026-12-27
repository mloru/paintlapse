package it.mirkolorusso.paintlapse.align

import android.content.Context
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.core.content.edit
import it.mirkolorusso.paintlapse.data.CanvasCorners
import it.mirkolorusso.paintlapse.data.Painting
import it.mirkolorusso.paintlapse.data.PaintingRepository
import it.mirkolorusso.paintlapse.data.Session
import it.mirkolorusso.paintlapse.data.isPending
import it.mirkolorusso.paintlapse.photo.ShotFiles
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfByte
import org.opencv.core.MatOfInt
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc

private const val TAG = "Allineamento"
private const val JPEG_QUALITY = 92

/**
 * Quante volte si prova uno scatto se il processo muore a metà. OpenCV è codice nativo: un suo crash chiude l'app, e
 * riprovare a ogni avvio la renderebbe inutilizzabile.
 */
private const val MAX_ATTEMPTS = 3

/** Conta i tentativi iniziati e mai finiti. Scrittura sincrona: deve essere su disco prima dell'eventuale crash. */
class AttemptCounter(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Registra un nuovo tentativo; false se sono finiti. */
    fun begin(sessionId: Long): Boolean {
        val done = prefs.getInt(sessionId.toString(), 0)
        if (done >= MAX_ATTEMPTS) return false
        prefs.edit(commit = true) { putInt(sessionId.toString(), done + 1) }
        return true
    }

    /** Il tentativo è arrivato in fondo, comunque sia andato. */
    fun end(sessionId: Long) = prefs.edit(commit = true) { remove(sessionId.toString()) }

    companion object {
        const val PREFS_NAME = "allineamento"
    }
}

/**
 * Elabora gli scatti in attesa: tela raddrizzata, sovrapposta al primo fotogramma e con la stessa luce.
 * La foto originale non viene mai modificata: si può sempre rifare tutto.
 */
class AlignmentProcessor(
    private val filesDir: File,
    private val repository: PaintingRepository,
    private val attempts: AttemptCounter,
) {
    private val mutex = Mutex()

    /** Un giro completo su tutti i quadri. Gli scatti non riusciti non si riprovano da soli. */
    suspend fun processPending() = withContext(Dispatchers.Default) {
        mutex.withLock {
            for (id in repository.paintingsToAlign()) if (OpenCv.available) processPainting(id)
        }
    }

    /** Solo per i test: tiene ferma l'elaborazione durante [block], come su un telefono lento. */
    @VisibleForTesting
    internal suspend fun <T> whilePaused(block: suspend () -> T): T = mutex.withLock { block() }

    private suspend fun processPainting(paintingId: Long) {
        // Ogni passaggio elabora uno scatto e rilegge lo stato: nel frattempo lei può aver scattato o corretto i bordi.
        while (true) {
            currentCoroutineContext().ensureActive()
            val painting = repository.getPainting(paintingId) ?: return
            val sessions = repository.getSessions(paintingId)
            val corners = painting.corners
            val session = if (corners == null) {
                sessions.firstOrNull { it.isPending }
            } else {
                // Il riferimento va per primo: gli altri si appoggiano a lui.
                sessions.firstOrNull { it.isPending && it.originalPath == painting.referencePhotoPath } ?: sessions.firstOrNull { it.isPending }
            } ?: return
            val result = attempt(session) {
                if (corners == null) findCanvas(paintingId, session) else alignSession(painting, corners, session, sessions)
            }
            // Senza riferimento non c'è nulla a cui allineare: si aspettano i bordi indicati a mano.
            if (!result && corners != null && session.originalPath == painting.referencePhotoPath) return
        }
    }

    /** Esegue [block] contando il tentativo. Un errore imprevisto vale «non riuscito», mai un crash o un ciclo infinito. */
    private suspend fun attempt(session: Session, block: suspend () -> Boolean): Boolean {
        if (!attempts.begin(session.id)) {
            Log.w(TAG, "scatto ${session.id}: troppi tentativi interrotti")
            repository.markNotAligned(session.id, 0.0)
            attempts.end(session.id)
            return false
        }
        val started = System.nanoTime()
        val done = try {
            block()
        } catch (e: CancellationException) {
            attempts.end(session.id) // fermato dal sistema, non un crash: lo scatto resta in attesa e si riproverà
            throw e
        } catch (e: IOException) {
            Log.w(TAG, "scatto ${session.id}: errore di file", e)
            repository.markNotAligned(session.id, 0.0)
            false
        } catch (e: org.opencv.core.CvException) {
            Log.w(TAG, "scatto ${session.id}: errore di OpenCV", e)
            repository.markNotAligned(session.id, 0.0)
            false
        }
        attempts.end(session.id)
        Log.i(TAG, "scatto ${session.id}: ${if (done) "ok" else "non riuscito"} in ${(System.nanoTime() - started) / 1_000_000} ms")
        return done
    }

    /** Quadro senza bordi noti: il primo scatto in cui si riconosce la tela diventa il riferimento. */
    private suspend fun findCanvas(paintingId: Long, session: Session): Boolean {
        val corners = withMats { CanvasDetector.detect(read(session.originalPath)) }
        if (corners == null) {
            repository.markNotAligned(session.id, 0.0)
            return false
        }
        repository.setCanvas(paintingId, session.originalPath, corners)
        return true
    }

    private suspend fun alignSession(painting: Painting, corners: CanvasCorners, session: Session, sessions: List<Session>): Boolean = withMats {
        val photo = read(session.originalPath)
        val referencePath = painting.referencePhotoPath
        if (session.originalPath == referencePath) {
            val frame = own(straighten(photo, corners.toQuad(photo.cols().toDouble(), photo.rows().toDouble())))
            return save(frame, session, corners, 1.0)
        }
        val referenceFrame = sessions.firstOrNull { it.originalPath == referencePath }?.alignedPath
        if (referenceFrame == null) {
            repository.markNotAligned(session.id, 0.0)
            return false
        }
        val reference = read(referenceFrame)
        val previousPath = sessions.takeWhile { it.id != session.id }.lastOrNull { it.alignedPath != null }?.alignedPath
        val previous = previousPath?.takeIf { it != referenceFrame }?.let { read(it) }

        val result = ShotAligner.align(
            own(toComparableGray(photo)), own(toComparableGray(reference)), previous?.let { own(toComparableGray(it)) },
        )
        when (result) {
            is AlignResult.Rejected -> {
                Log.w(TAG, "scatto ${session.id} rifiutato: ${result.reason}")
                repository.markNotAligned(session.id, result.score)
                false
            }
            is AlignResult.Aligned -> {
                val homography = own(result.homography)
                if (result.visibleShare < WHOLE_CANVAS && !session.keepCut) {
                    // Il pezzo mancante si può prendere solo da una foto più vecchia: se lei ha dipinto lì, sarebbe sbagliato.
                    Log.w(TAG, "scatto ${session.id} escluso: tela visibile %.3f".format(result.visibleShare))
                    repository.markCut(session.id, result.score, result.visibleShare)
                    return false
                }
                val frame = mat()
                Imgproc.warpPerspective(photo, frame, homography, reference.size())
                val visible = visibleMask(homography, photo.size(), reference.size())
                val lit = own(LightNormalizer.normalize(frame, visible, listOfNotNull(reference, previous)))
                // Il pezzo fuori dalla foto (margine d'errore, o tenuto per scelta sua) si prende dal fotogramma precedente.
                val missing = mat()
                // Sul confine i pixel sono già mescolati con il nero di fuori: si scartano, altrimenti resta una riga scura.
                Imgproc.erode(visible, visible, own(Mat.ones(7, 7, CvType.CV_8U)))
                Core.bitwise_not(visible, missing)
                if (Core.countNonZero(missing) > 0) own(LightNormalizer.matchAtSeam(previous ?: reference, lit, visible)).copyTo(lit, missing)
                save(lit, session, corners, result.score)
            }
        }
    }

    private fun MatScope.read(path: String): Mat {
        val image = own(Imgcodecs.imread(File(filesDir, path).path, Imgcodecs.IMREAD_COLOR))
        if (image.empty()) throw IOException("foto illeggibile: $path")
        return image
    }

    /** Scrittura atomica come per gli originali; il file si tiene solo se il database lo registra. */
    private suspend fun MatScope.save(frame: Mat, session: Session, corners: CanvasCorners, score: Double): Boolean {
        val jpeg = own(MatOfByte())
        if (!Imgcodecs.imencode(".jpg", frame, jpeg, own(MatOfInt(Imgcodecs.IMWRITE_JPEG_QUALITY, JPEG_QUALITY)))) {
            throw IOException("compressione JPEG fallita")
        }
        val path = ShotFiles.alignedPath(session.originalPath, System.currentTimeMillis())
        val target = File(filesDir, path)
        val staging = File(target.path + ".tmp")
        target.parentFile!!.mkdirs()
        var recorded = false
        try {
            FileOutputStream(staging).use {
                it.write(jpeg.toArray())
                it.fd.sync()
            }
            Files.move(staging.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
            recorded = repository.setAligned(session, corners, path, score)
        } finally {
            staging.delete()
            if (!recorded) target.delete()
        }
        return recorded
    }

}
