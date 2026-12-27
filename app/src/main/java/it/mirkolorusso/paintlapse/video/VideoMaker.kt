package it.mirkolorusso.paintlapse.video

import android.util.Log
import it.mirkolorusso.paintlapse.align.OpenCv
import it.mirkolorusso.paintlapse.align.withMats
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc

/** I video vecchi si buttano dopo un giorno, non subito: WhatsApp potrebbe leggerli ancora. */
private val KEEP: Duration = Duration.ofDays(1)

/** Un fotogramma allineato e il momento dello scatto. */
data class VideoPhoto(val file: File, val takenAt: Instant)

/** Monta il timelapse dai fotogrammi allineati. Il risultato sta in cache: si può sempre rifare dalle foto. */
class VideoMaker(private val dir: File) {
    /**
     * [photos]: fotogrammi in ordine di scatto, almeno due. [onProgress] riceve 0..1. Cancellare la coroutine ferma tutto e non
     * lascia file a metà.
     */
    suspend fun make(photos: List<VideoPhoto>, title: String, transition: Transition, stamp: DateStamp, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.Default) {
            if (!OpenCv.available) throw IOException("OpenCV non disponibile")
            dir.mkdirs()
            val now = System.currentTimeMillis()
            dir.listFiles { f -> f.lastModified() < now - KEEP.toMillis() }?.forEach { it.delete() }
            val target = File(dir, "${videoName(title)}-$now.mp4")
            val staging = File(dir, "${target.name}.tmp")
            try {
                encode(photos, timeline(photos.size, transition), stamp, staging, onProgress)
                if (!staging.renameTo(target)) throw IOException("impossibile rinominare il video")
                Log.i("VideoMaker", "${photos.size} foto, $transition, ${target.length() / 1024} KB in ${System.currentTimeMillis() - now} ms")
                target
            } finally {
                staging.delete()
            }
        }

    private suspend fun encode(
        photos: List<VideoPhoto>, steps: List<Step>, stamp: DateStamp, output: File, onProgress: (Float) -> Unit,
    ) = withMats {
        val size = videoSize(own(read(photos[0].file)).size())
        val yuv = YuvFrame(size.width.toInt(), size.height.toInt())
        val total = steps.totalFrames().toFloat()
        var done = 0
        var previous = mat()
        var current = mat()
        val frame = mat()
        var previousDate = DateLayer(mat(), mat())
        var currentDate = DateLayer(mat(), mat())
        VideoEncoder(output, size.width.toInt(), size.height.toInt()).use { encoder ->
            for (step in steps) {
                previous = current.also { current = previous }
                previousDate = currentDate.also { currentDate = previousDate }
                val photo = read(photos[step.photo].file)
                Imgproc.resize(photo, current, size, 0.0, 0.0, Imgproc.INTER_AREA)
                photo.release()
                if (stamp.enabled) currentDate.draw(size.width.toInt(), size.height.toInt(), stamp.format.text(photos[step.photo].takenAt), stamp)
                for (i in 1..step.fade) {
                    val t = smoothstep(i / (step.fade + 1.0))
                    Core.addWeighted(previous, 1 - t, current, t, 0.0, frame)
                    // La data non sfuma: a metà strada si passa di colpo alla nuova, così non se ne vedono mai due insieme.
                    if (stamp.enabled) (if (t < 0.5) previousDate else currentDate).applyTo(frame)
                    yuv.load(frame)
                    encoder.add(yuv)
                    onProgress(++done / total)
                    currentCoroutineContext().ensureActive()
                }
                current.copyTo(frame) // [current] resta senza data: serve alla dissolvenza successiva
                if (stamp.enabled) currentDate.applyTo(frame)
                yuv.load(frame)
                repeat(step.hold) {
                    encoder.add(yuv)
                    onProgress(++done / total)
                    currentCoroutineContext().ensureActive()
                }
            }
            encoder.finish()
        }
    }

    private fun read(file: File): Mat =
        Imgcodecs.imread(file.path, Imgcodecs.IMREAD_COLOR).also { if (it.empty()) throw IOException("fotogramma illeggibile: $file") }
}

/** Larghezza a multipli di 16: gli encoder hardware lavorano a blocchi, e altri valori su alcuni telefoni danno strisce verdi. */
internal fun videoSize(frame: Size) = Size((frame.width / 16).roundToInt().coerceAtLeast(1) * 16.0, frame.height)

/** Nome del file che vede chi riceve il video: solo caratteri innocui per qualunque app. */
internal fun videoName(title: String): String =
    title.map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").trim().replace(Regex(" +"), "-").take(40).ifEmpty { "quadro" }
