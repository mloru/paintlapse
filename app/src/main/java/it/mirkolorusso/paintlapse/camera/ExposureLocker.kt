package it.mirkolorusso.paintlapse.camera

import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.os.SystemClock
import android.util.Log
import androidx.camera.camera2.interop.applyCamera2Interop
import androidx.camera.camera2.interop.cameraCharacteristics
import androidx.camera.camera2.interop.cameraId
import androidx.camera.core.Camera
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import it.mirkolorusso.paintlapse.photo.ExposureLock
import it.mirkolorusso.paintlapse.photo.LockReading
import it.mirkolorusso.paintlapse.photo.LockSupport
import it.mirkolorusso.paintlapse.photo.ReadingSource
import it.mirkolorusso.paintlapse.photo.ShotExposure
import it.mirkolorusso.paintlapse.photo.branchOf
import it.mirkolorusso.paintlapse.photo.chooseReading
import it.mirkolorusso.paintlapse.photo.confirmedAgainst
import it.mirkolorusso.paintlapse.photo.lockSupport
import it.mirkolorusso.paintlapse.photo.satisfies
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Tag unico per tutto ciò che riguarda la fotocamera: `adb logcat -s PaintLapseCamera`. */
const val CAMERA_LOG_TAG = "PaintLapseCamera"

/** Tempi massimi: oltre, si scatta lo stesso (meglio una foto senza blocco che nessuna foto). */
internal const val FOCUS_TIMEOUT_MS = 2_000L
/** Un solo tempo per la richiesta del blocco **e** l'attesa della conferma (la richiesta può restare sospesa se la camera si stacca). */
internal const val LOCK_CONFIRM_TIMEOUT_MS = 1_500L
internal const val STILL_RESULT_TIMEOUT_MS = 500L
internal const val CLEANUP_TIMEOUT_MS = 1_000L

/**
 * Blocco di AE/AWB attorno allo scatto, con la Camera2 interop V2 di CameraX 1.7.
 *
 * Camera2 lavora a richiesta/risposta: ogni fotogramma ha una `CaptureRequest` (cosa vogliamo) e un `CaptureResult` (cosa è
 * successo). Qui si richiede `CONTROL_AE_LOCK`/`CONTROL_AWB_LOCK` e si guarda nel risultato se lo stato è davvero `LOCKED`:
 * si registra solo il blocco confermato (vedi [LockReading]).
 *
 * Ciclo di vita: l'oggetto nasce con il ViewModel (i callback vanno dati a `ImageCapture.Builder` prima del bind),
 * [attach] lo collega alla fotocamera dopo ogni bind, [detach] allo sgancio.
 */
class ExposureLocker(private val diagnostics: CameraDiagnosticsStore) : ShotExposure {
    @Volatile private var camera: Camera? = null
    @Volatile private var support = LockSupport()

    /** Il blocco è stato chiesto per lo scatto in corso: [unlock] deve togliere qualcosa. */
    @Volatile private var engaged = false

    /** Ultima lettura dell'anteprima (callback ripetuto). `null` finché non arriva un fotogramma dopo [lock]. */
    private val previewReading = MutableStateFlow<LockReading?>(null)

    /** Lettura dell'anteprima che ha confermato il blocco dello scatto in corso: termine di paragone per lo scatto vero. */
    @Volatile private var lockedReading: LockReading? = null

    /** Sola lettura, per i test e il log. */
    val previewReadings: StateFlow<LockReading?> = previewReading.asStateFlow()

    /** Lettura dello scatto vero (callback dello still), una per scatto. */
    @Volatile private var stillReading: CompletableDeferred<LockReading>? = null

    /** Da passare a `ImageCapture.Builder().camera2Interop { setStillCaptureCallback(...) }`. */
    val stillCallback: CameraCaptureSession.CaptureCallback = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
            stillReading?.complete(readingOf(request, result))
        }
    }

    private val repeatingCallback: CameraCaptureSession.CaptureCallback = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(session: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) {
            previewReading.value = readingOf(request, result)
        }
    }

    /**
     * Da chiamare dopo ogni `bindToLifecycle`: legge e registra nel log cosa dichiara la fotocamera, e azzera ogni opzione o
     * messa a fuoco rimasta da uno scatto interrotto (il controllo della camera vive quanto il processo, non quanto il bind).
     */
    suspend fun attach(camera: Camera) {
        this.camera = camera
        engaged = false
        previewReading.value = null
        val characteristics = runCatching { camera.cameraInfo.cameraCharacteristics }.getOrNull()
        support = lockSupport(
            aeAvailable = characteristics?.get(CameraCharacteristics.CONTROL_AE_LOCK_AVAILABLE),
            awbAvailable = characteristics?.get(CameraCharacteristics.CONTROL_AWB_LOCK_AVAILABLE),
        )
        if (characteristics != null) logCharacteristics(camera, characteristics)
        // `commit()` scrive su disco in modo sincrono: mai sul main thread (attach gira in un LaunchedEffect).
        withContext(Dispatchers.IO) {
            diagnostics.update {
                it.copy(
                    hardwareLevel = characteristics?.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)?.let(::hardwareLevelName),
                    aeLockAvailable = support.ae,
                    awbLockAvailable = support.awb,
                )
            }
        }
        // Senza blocchi disponibili non si è mai impostato nulla: niente da azzerare (e niente attesa inutile prima di «Scatta»).
        if (support.any) release(camera, "azzeramento dopo il bind")
    }

    /** Allo sgancio della fotocamera (unbind): niente più riferimenti, niente più lavoro. */
    fun detach() {
        camera = null
        engaged = false
    }

    override suspend fun lock() {
        val cam = camera ?: return
        val wanted = support
        stillReading = null
        lockedReading = null
        previewReading.value = null
        if (!wanted.any) {
            Log.i(CAMERA_LOG_TAG, "scatto: nessun blocco AE/AWB dichiarato dalla fotocamera → ramo normalizzazione")
            return
        }
        engaged = true
        stillReading = CompletableDeferred()
        val start = SystemClock.elapsedRealtime()
        val focusOk = focus(cam)
        val focusMs = SystemClock.elapsedRealtime() - start

        // La camera si è staccata durante il fuoco (BACK, HOME, unbind): non c'è più nulla da bloccare. Senza questo
        // controllo la richiesta resterebbe sospesa finché non torna una camera, e verrebbe applicata alla sessione nuova.
        if (camera !== cam) {
            engaged = false
            Log.i(CAMERA_LOG_TAG, "scatto: fotocamera staccata durante il fuoco, nessun blocco richiesto")
            return
        }

        // Un solo tempo massimo su richiesta + conferma. Se scade durante la richiesta, l'`await` smette di aspettare ma
        // CameraX non annulla l'operazione (future «nonCancellationPropagating»): al bind successivo `attach` azzera comunque le opzioni.
        val confirmedReading = try {
            withTimeoutOrNull(LOCK_CONFIRM_TIMEOUT_MS) {
                cam.cameraControl.applyCamera2Interop {
                    if (wanted.ae) setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, true)
                    if (wanted.awb) setCaptureRequestOption(CaptureRequest.CONTROL_AWB_LOCK, true)
                    // Le opzioni si sommano (non sostituiscono) e sopravvivono all'unbind; il callback è un'opzione come le altre, già registrata da `attach`.
                    repeatingCaptureCallback = repeatingCallback
                }
                previewReading.first { it.satisfies(wanted) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(CAMERA_LOG_TAG, "scatto: richiesta del blocco fallita, si scatta senza", e)
            null
        }
        lockedReading = confirmedReading
        val totalMs = SystemClock.elapsedRealtime() - start
        Log.i(
            CAMERA_LOG_TAG,
            "scatto: fuoco ${if (focusOk) "ok" else "no"} in $focusMs ms, blocco richiesto ae=${wanted.ae} awb=${wanted.awb}, " +
                "confermato dall'anteprima=${confirmedReading != null} (esposizione ${confirmedReading?.exposureTimeNs?.let { it / 1000 }} µs, " +
                "ISO ${confirmedReading?.iso}), prima dello scatto +$totalMs ms",
        )
    }

    override suspend fun result(): ExposureLock {
        if (camera == null) return ExposureLock()
        if (!engaged) return record(ExposureLock(), ReadingSource.NONE, null)
        val still = withTimeoutOrNull(STILL_RESULT_TIMEOUT_MS) { stillReading?.await() }
        val (reading, source) = chooseReading(still, previewReading.value)
        return record(reading?.confirmedAgainst(lockedReading) ?: ExposureLock(), source, reading)
    }

    override suspend fun unlock() {
        val cam = camera
        if (!engaged || cam == null) return
        engaged = false
        withContext(NonCancellable) { release(cam, "sblocco dopo lo scatto") }
    }

    private suspend fun record(lock: ExposureLock, source: ReadingSource, reading: LockReading?): ExposureLock {
        Log.i(
            CAMERA_LOG_TAG,
            "scatto: confermato ae=${lock.ae} awb=${lock.awb} (fonte $source) → ramo ${branchOf(lock)}; " +
                "esposizione ${reading?.exposureTimeNs?.let { it / 1000 }} µs, ISO ${reading?.iso}; " +
                // Dati grezzi: dicono se è mancata la richiesta (lock=false) o la conferma (stato diverso da 3 = LOCKED).
                "grezzo: AE lock=${reading?.aeRequested} stato=${reading?.aeState}, AWB lock=${reading?.awbRequested} stato=${reading?.awbState}",
        )
        withContext(Dispatchers.IO) {
            diagnostics.update { it.copy(lastShotAt = System.currentTimeMillis(), lastAeLocked = lock.ae, lastAwbLocked = lock.awb) }
        }
        return lock
    }

    /** Messa a fuoco al centro, senza misurare AE/AWB (quelli si bloccano a parte). `true` = a fuoco. Non lancia (salvo la cancellazione). */
    private suspend fun focus(cam: Camera): Boolean {
        return try {
            val point = SurfaceOrientedMeteringPointFactory(1f, 1f).createPoint(0.5f, 0.5f)
            val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF).disableAutoCancel().build()
            if (!cam.cameraInfo.isFocusMeteringSupported(action)) {
                Log.i(CAMERA_LOG_TAG, "scatto: messa a fuoco non supportata, salto")
                return false
            }
            withTimeoutOrNull(FOCUS_TIMEOUT_MS) { cam.cameraControl.startFocusAndMetering(action).await().isFocusSuccessful } ?: false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(CAMERA_LOG_TAG, "scatto: messa a fuoco fallita", e)
            false
        }
    }

    /** Toglie blocchi e messa a fuoco. Con tempo massimo e senza lanciare: serve anche dopo errori e cancellazioni. */
    private suspend fun release(cam: Camera, what: String) {
        // Due passi indipendenti, ciascuno con il suo tempo massimo: se il primo si blocca il secondo parte lo stesso.
        step("$what: opzioni") {
            cam.cameraControl.applyCamera2Interop {
                clearCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK)
                clearCaptureRequestOption(CaptureRequest.CONTROL_AWB_LOCK)
                repeatingCaptureCallback = repeatingCallback // registrato qui al bind, vale finché la camera è collegata
            }
        }
        step("$what: messa a fuoco") { cam.cameraControl.cancelFocusAndMetering().await() }
    }

    private suspend fun step(what: String, block: suspend () -> Unit) {
        val start = SystemClock.elapsedRealtime()
        try {
            if (withTimeoutOrNull(CLEANUP_TIMEOUT_MS) { block() } == null) {
                Log.w(CAMERA_LOG_TAG, "$what: tempo scaduto (${CLEANUP_TIMEOUT_MS} ms)")
            } else {
                Log.d(CAMERA_LOG_TAG, "$what: ${SystemClock.elapsedRealtime() - start} ms")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(CAMERA_LOG_TAG, "$what: errore ignorato", e)
        }
    }

    private fun readingOf(request: CaptureRequest, result: CaptureResult) = LockReading(
        aeRequested = request.get(CaptureRequest.CONTROL_AE_LOCK),
        aeState = result.get(CaptureResult.CONTROL_AE_STATE),
        awbRequested = request.get(CaptureRequest.CONTROL_AWB_LOCK),
        awbState = result.get(CaptureResult.CONTROL_AWB_STATE),
        exposureTimeNs = result.get(CaptureResult.SENSOR_EXPOSURE_TIME),
        iso = result.get(CaptureResult.SENSOR_SENSITIVITY),
    )

    private fun logCharacteristics(camera: Camera, c: CameraCharacteristics) {
        val capabilities = c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)?.joinToString(",")
        val regions = "AE=${c.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AE)} " +
            "AWB=${c.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AWB)} AF=${c.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AF)}"
        Log.i(
            CAMERA_LOG_TAG,
            "camera ${camera.cameraInfo.cameraId}: livello ${c.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)?.let(::hardwareLevelName)}, " +
                "blocco AE=${c.get(CameraCharacteristics.CONTROL_AE_LOCK_AVAILABLE)} AWB=${c.get(CameraCharacteristics.CONTROL_AWB_LOCK_AVAILABLE)}, " +
                "modi AF=${c.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)?.joinToString(",")}, regioni $regions, " +
                "capacità [$capabilities], pixel array ${c.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)}",
        )
    }
}

private fun hardwareLevelName(level: Int): String = when (level) {
    CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "LEGACY"
    CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
    CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
    CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3"
    CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "EXTERNAL"
    else -> "?$level"
}
