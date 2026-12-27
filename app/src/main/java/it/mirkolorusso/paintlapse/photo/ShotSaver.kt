package it.mirkolorusso.paintlapse.photo

import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteFullException
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.util.Log
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.takePicture
import it.mirkolorusso.paintlapse.data.PaintingRepository
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "ShotSaver"

/** Sotto questa soglia di spazio libero non si scatta: una foto è ~1 MB, ma il temporaneo di CameraX arriva a ~20 MB. */
const val MIN_FREE_BYTES = 100L * 1024 * 1024

/** Qualità del JPEG salvato: oltre 90 i file raddoppiano senza differenza visibile. */
private const val JPEG_QUALITY = 90

/** Un `.tmp` più giovane di così potrebbe essere un salvataggio in corso: la pulizia non lo tocca. */
private val STALE_TMP_AGE: Duration = Duration.ofMinutes(10)

/** Perché uno scatto non è stato salvato. Il testo in italiano lo sceglie la UI. */
sealed interface ShotError {
    /** La camera si è chiusa durante lo scatto (rotazione o BACK nel primo mezzo secondo). */
    data object CameraClosed : ShotError

    /** CameraX non è riuscita a scattare. */
    data object CaptureFailed : ShotError

    /** Poco spazio sul telefono. */
    data object LowStorage : ShotError

    /** Il quadro non esiste più. */
    data object PaintingMissing : ShotError

    /** Qualunque altro errore di lettura, riduzione o scrittura. */
    data object SaveFailed : ShotError
}

/** Eccezione con il motivo già classificato (paragone PHP: un'eccezione di dominio, non `\RuntimeException`). */
class ShotException(val error: ShotError, cause: Throwable? = null) : Exception("scatto non salvato: $error", cause)

/**
 * Scatta, riduce a [SAVED_LONG_SIDE] px sul lato lungo, salva in `filesDir/paintings/<id>/` e registra la sessione.
 *
 * Il lavoro gira nello scope applicativo [scope] e non in quello della schermata: se lei esce subito dopo lo scatto,
 * la foto viene salvata lo stesso. Paragone PHP: un job in coda invece del codice dentro la richiesta HTTP.
 */
class ShotSaver(
    private val filesDir: File,
    private val cacheDir: File,
    private val repository: PaintingRepository,
    private val scope: CoroutineScope,
    private val clock: Clock = Clock.systemUTC(),
    private val usableSpace: () -> Long = { filesDir.usableSpace },
    /** Chiamato a foto salvata, qualunque schermata sia aperta: qui parte l'allineamento. */
    private val onSaved: () -> Unit = {},
    /** Registra la sessione nel database. Iniettabile per provare il ramo «file scritto, database fallito». */
    private val recordSession: suspend (paintingId: Long, originalPath: String, aeLocked: Boolean, awbLocked: Boolean, takenAt: Instant) -> Long =
        { paintingId, originalPath, aeLocked, awbLocked, takenAt ->
            repository.addSession(
                paintingId = paintingId,
                originalPath = originalPath,
                aeLocked = aeLocked,
                awbLocked = awbLocked,
                takenAt = takenAt,
            )
        },
) {
    private val photosDir get() = File(filesDir, ShotFiles.ROOT_DIR)
    private val tempDir get() = File(cacheDir, ShotFiles.CACHE_DIR)

    /**
     * Avvia cattura e salvataggio. Il [Deferred] termina con l'id della sessione o con [ShotException]; il chiamante
     * può smettere di aspettarlo (schermata chiusa) senza fermare il lavoro.
     */
    fun captureAndSave(
        imageCapture: ImageCapture,
        paintingId: Long,
        exposure: ShotExposure,
        /** Come va girata la foto per vederla dritta; conta solo per la prima del quadro. Null = non si sa. */
        rotation: Int? = null,
    ): Deferred<Long> = scope.async(Dispatchers.IO) {
        if (usableSpace() < MIN_FREE_BYTES) throw ShotException(ShotError.LowStorage)
        val raw = File(tempDir.apply { mkdirs() }, "${UUID.randomUUID()}.jpg")
        var unlocking: Job? = null
        try {
            // La `targetRotation` di ImageCapture è fissa (ROTATION_0, la schermata di scatto è bloccata in verticale):
            // CameraX scrive l'EXIF e `ImageDecoder` lo applica in saveFromFile.
            val appliedLock = try {
                safely(Unit) { exposure.lock() }
                try {
                    imageCapture.takePicture(ImageCapture.OutputFileOptions.Builder(raw).build())
                } catch (e: ImageCaptureException) {
                    Log.w(TAG, "cattura fallita (codice ${e.imageCaptureError})", e)
                    val error = if (e.imageCaptureError == ImageCapture.ERROR_CAMERA_CLOSED) {
                        ShotError.CameraClosed
                    } else {
                        ShotError.CaptureFailed
                    }
                    throw ShotException(error, e)
                }
                safely(ExposureLock()) { exposure.result() }
            } finally {
                // Sempre, anche se lo scatto fallisce o viene cancellato: un blocco dimenticato lascerebbe l'anteprima ferma.
                // Parte subito e va avanti mentre si riduce e si salva la foto (non è cancellabile: vive oltre questa coroutine).
                unlocking = launch(NonCancellable) { safely(Unit) { exposure.unlock() } }
            }
            if (rotation != null) repository.setInitialRotation(paintingId, rotation)
            saveFromFile(raw, paintingId, Instant.now(clock), appliedLock).also { onSaved() }
        } finally {
            raw.delete()
            withContext(NonCancellable) { unlocking?.join() }
        }
    }

    /** Il blocco di AE/AWB non deve mai far perdere uno scatto: un suo errore si registra e si prosegue con [fallback]. */
    private suspend fun <T> safely(fallback: T, block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "blocco AE/AWB fallito, si prosegue senza", e)
        fallback
    }

    /**
     * Riduce [source] (JPEG con eventuale EXIF di orientamento), lo scrive in modo atomico e registra la sessione.
     * Non cancella [source]. Se fallisce non lascia nulla in `filesDir`.
     */
    suspend fun saveFromFile(source: File, paintingId: Long, takenAt: Instant, exposure: ExposureLock): Long =
        withContext(Dispatchers.IO) {
            try {
                if (repository.getPainting(paintingId) == null) throw ShotException(ShotError.PaintingMissing)
                val relativePath = ShotFiles.relativePath(paintingId, takenAt)
                val target = File(filesDir, relativePath)
                val staging = File(target.parentFile, "${target.name}.tmp")
                target.parentFile!!.mkdirs()
                if (target.exists()) throw IOException("esiste già: ${target.name}")

                var committed = false
                try {
                    writeScaledJpeg(source, staging)
                    // ATOMIC_MOVE = rename(2): il file finale compare intero o non compare.
                    Files.move(staging.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
                    syncDirectory(target.parentFile!!)
                    val sessionId = recordSession(paintingId, relativePath, exposure.ae, exposure.awb, takenAt)
                    committed = true
                    sessionId
                } finally {
                    staging.delete()
                    // Il rename è fatto ma il database ha fallito: la foto senza record non serve a nessuno.
                    if (!committed) target.delete()
                }
            } catch (e: ShotException) {
                throw e
            } catch (e: SQLiteConstraintException) {
                throw ShotException(ShotError.PaintingMissing, e)
            } catch (e: ImageDecoder.DecodeException) {
                // Prima di IOException, di cui è una sottoclasse: altrimenti questo ramo non scatterebbe mai.
                Log.w(TAG, "immagine illeggibile", e)
                throw ShotException(ShotError.SaveFailed, e)
            } catch (e: IOException) {
                Log.w(TAG, "salvataggio fallito", e)
                throw ShotException(failureFor(), e)
            } catch (e: SQLiteFullException) {
                Log.w(TAG, "database pieno", e)
                throw ShotException(failureFor(), e)
            }
        }

    /** Disco pieno si riconosce dallo spazio rimasto, non dal testo dell'eccezione (varia con la versione e la lingua). */
    private fun failureFor(): ShotError = if (usableSpace() < MIN_FREE_BYTES) ShotError.LowStorage else ShotError.SaveFailed

    /** `fsync` della cartella: rende durevole il rename. Best effort, se non riesce la foto è comunque salvata. */
    private fun syncDirectory(dir: File) {
        runCatching { FileChannel.open(dir.toPath(), StandardOpenOption.READ).use { it.force(true) } }
            .onFailure { Log.w(TAG, "fsync della cartella non riuscito", it) }
    }

    /** Decodifica già ridotta (mai 50 MP in memoria), applica l'orientamento EXIF e scrive un JPEG senza EXIF. */
    private fun writeScaledJpeg(source: File, out: File) {
        val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(source)) { decoder, info, _ ->
            val target = scaledToLongSide(PixelSize(info.size.width, info.size.height))
            decoder.setTargetSize(target.width, target.height)
            // Software: un bitmap hardware non si può comprimere.
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        try {
            FileOutputStream(out).use { stream ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, stream)) {
                    throw IOException("compressione JPEG fallita")
                }
                stream.fd.sync() // i byte sono su disco prima del rename
            }
        } finally {
            bitmap.recycle()
        }
    }

    /**
     * Da chiamare all'avvio del processo: toglie i temporanei degli scatti interrotti (in cache e in `paintings/`),
     * ma solo quelli più vecchi di [STALE_TMP_AGE]: uno più giovane potrebbe essere uno scatto in corso. Non cancella mai i `.jpg`:
     * un errore nel confronto con il database butterebbe via foto vere.
     */
    fun cleanUp() {
        runCatching {
            val limit = clock.millis() - STALE_TMP_AGE.toMillis()
            tempDir.listFiles { f -> f.lastModified() < limit }?.forEach { it.delete() }
            photosDir.listFiles()?.forEach { paintingDir ->
                paintingDir.listFiles { f -> f.extension == "tmp" && f.lastModified() < limit }?.forEach { it.delete() }
            }
        }.onFailure { Log.w(TAG, "pulizia fallita", it) }
    }
}
