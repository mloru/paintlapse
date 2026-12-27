package it.mirkolorusso.paintlapse.snap

import android.os.SystemClock
import android.util.Log
import android.util.Size
import android.view.Surface
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import it.mirkolorusso.paintlapse.align.CanvasDetector
import it.mirkolorusso.paintlapse.align.OpenCv
import it.mirkolorusso.paintlapse.align.Quad
import it.mirkolorusso.paintlapse.align.toQuad
import it.mirkolorusso.paintlapse.align.withMats
import java.io.File
import java.util.concurrent.Executors
import org.opencv.core.Core
import org.opencv.core.CvException
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc

/** Non più di un'analisi ogni tanto: per la mano bastano, e il telefono non si scalda. */
private const val MIN_INTERVAL_MILLIS = 100L
private const val LOG_EVERY = 50
private const val LOG_DISTANCE_EVERY = 5
private const val TAG = "CanvasWatcher"

/** Cerca la tela in ogni fotogramma dell'anteprima e la confronta con quella dello scatto da ripetere. */
class CanvasWatcher(private val onState: (SnapState) -> Unit) {
    private val executor = Executors.newSingleThreadExecutor()

    /** Null = non si guarda niente (foto in corso, nessuna tela di riferimento…). */
    @Volatile private var tracker: SnapTracker? = null
    private var lastStart = 0L
    private var frames = 0
    private var totalMillis = 0L

    /** Terzo uso della fotocamera, oltre ad anteprima e foto. Se arriva un fotogramma mentre si lavora, si tiene solo l'ultimo. */
    val analysis: ImageAnalysis = ImageAnalysis.Builder()
        .setResolutionSelector(
            ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                .build(),
        )
        .setTargetRotation(Surface.ROTATION_0)
        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
        .build()
        .apply { setAnalyzer(executor) { image -> image.use(::look) } }

    fun start(target: Quad?) {
        tracker = SnapTracker(target)
    }

    fun stop() {
        tracker = null
        onState(SnapState())
    }

    fun close() {
        tracker = null
        analysis.clearAnalyzer()
        executor.shutdown()
    }

    private fun look(image: ImageProxy) {
        val current = tracker ?: return
        val now = SystemClock.elapsedRealtime()
        if (now - lastStart < MIN_INTERVAL_MILLIS || !OpenCv.available) return
        lastStart = now
        // Un errore qui toglie l'aiuto per un fotogramma, mai la foto.
        val seen = try {
            detect(image)
        } catch (e: CvException) {
            Log.w(TAG, "fotogramma saltato", e)
            null
        }
        val state = current.update(seen, SystemClock.elapsedRealtime())
        if (tracker === current) onState(state) // nel frattempo si può essere fermato
        logSpeed(SystemClock.elapsedRealtime() - now, image)
        // Per tarare le soglie sulle prove vere.
        if (state.justSnapped || frames % LOG_DISTANCE_EVERY == 0) {
            Log.i(TAG, "distanza ${state.distance?.let { "%.1f%%".format(it * 100) } ?: "—"}${if (state.snapped) ", agganciato" else ""}")
        }
    }

    private fun detect(image: ImageProxy): Quad? = withMats {
        val plane = image.planes[0]
        val rgba = own(Mat(image.height, image.width, CvType.CV_8UC4, plane.buffer, plane.rowStride.toLong()))
        val bgr = mat()
        Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_RGBA2BGR)
        // Il sensore è coricato rispetto al telefono: si raddrizza come fa la foto salvata.
        when (image.imageInfo.rotationDegrees) {
            90 -> Core.rotate(bgr, bgr, Core.ROTATE_90_CLOCKWISE)
            180 -> Core.rotate(bgr, bgr, Core.ROTATE_180)
            270 -> Core.rotate(bgr, bgr, Core.ROTATE_90_COUNTERCLOCKWISE)
        }
        CanvasDetector.detect(bgr)?.toQuad(FRAME_ASPECT, 1.0)
    }

    /** Per sapere quanto regge l'A25: tempo medio nel log, ogni tanto. */
    private fun logSpeed(millis: Long, image: ImageProxy) {
        totalMillis += millis
        if (++frames % LOG_EVERY == 0) {
            Log.i(TAG, "analisi ${image.width}x${image.height}: ${totalMillis / LOG_EVERY} ms a fotogramma")
            totalMillis = 0
        }
    }

    companion object {
        /** La tela nello scatto da ripetere. Letta piccola come i fotogrammi dal vivo, così un'eventuale incertezza sul bordo è la stessa. */
        fun canvasIn(photo: File): Quad? {
            if (!OpenCv.available) return null
            return withMats {
                val image = own(Imgcodecs.imread(photo.path, Imgcodecs.IMREAD_REDUCED_COLOR_2))
                if (image.empty()) null else CanvasDetector.detect(image)?.toQuad(FRAME_ASPECT, 1.0)
            }
        }
    }
}
