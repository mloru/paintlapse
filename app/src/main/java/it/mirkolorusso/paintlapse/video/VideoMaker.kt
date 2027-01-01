package it.mirkolorusso.paintlapse.video

import android.util.Log
import it.mirkolorusso.paintlapse.align.FRAME_HEIGHT
import it.mirkolorusso.paintlapse.align.LightNormalizer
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

/** Fin dove arriva la barra di avanzamento con le ombre tolte, poi con i colori pareggiati, poi senza riflessi. */
private const val SHADOWS = 0.40f
private const val COLORS = 0.50f
private const val GLARE = 0.58f

/** Parte che si ritaglia da ogni lato: il bordo della tela non è mai esattamente dritto, e oltre si vedrebbe il cavalletto. */
private const val EDGE = 0.012

/** Un fotogramma allineato, il momento dello scatto e la foto originale (serve solo per la luce vera). */
data class VideoPhoto(val file: File, val takenAt: Instant, val original: File? = null)

/** Monta il timelapse dai fotogrammi allineati. Il risultato sta in cache: si può sempre rifare dalle foto. */
class VideoMaker(
    private val dir: File,
    private val shadows: ShadowRemover,
    private val colors: ColorMatcher,
    private val glare: GlareRemover,
    private val trueLight: TrueLight,
) {
    private val finalLight = FinalLight(trueLight)

    /**
     * [photos]: fotogrammi in ordine di scatto, almeno due, da girare di [rotation] gradi in senso orario. [evenLight]: con luce e colori uniformati
     * e senza ombre di passaggio, altrimenti ogni foto con la sua. [onProgress] riceve 0..1. Cancellare la coroutine ferma tutto e non lascia file a metà.
     */
    suspend fun make(
        photos: List<VideoPhoto>, title: String, transition: Transition, stamp: DateStamp, rotation: Int = 0, evenLight: Boolean = true,
        timing: Timing = Timing(), onProgress: (Float) -> Unit,
    ): File =
        withContext(Dispatchers.Default) {
            if (!OpenCv.available) throw IOException("OpenCV non disponibile")
            dir.mkdirs()
            val now = System.currentTimeMillis()
            dir.listFiles { f -> f.lastModified() < now - KEEP.toMillis() }?.filter { it.isFile }?.forEach { it.delete() }
            trueLight.clean(now - KEEP.toMillis())
            shadows.forget(now - KEEP.toMillis())
            colors.forget(now - KEEP.toMillis())
            glare.forget(now - KEEP.toMillis())
            val target = File(dir, "${videoName(title)}-$now.mp4")
            val staging = File(dir, "${target.name}.tmp")
            try {
                val context = currentCoroutineContext()
                fun step(progress: Float) {
                    context.ensureActive()
                    onProgress(progress)
                }
                val lit = if (!evenLight) photos else {
                    // Prima le ombre: altrimenti conterebbero come colori diversi.
                    val clean = shadows.clean(photos.map { it.file }) { step(it * SHADOWS) }
                    val matched = colors.match(clean) { step(SHADOWS + it * (COLORS - SHADOWS)) }
                    glare.clean(matched) { step(COLORS + it * (GLARE - COLORS)) }.mapIndexed { i, file -> photos[i].copy(file = file) }
                }
                val start = if (evenLight) GLARE else 0f
                encode(lit, photos, timeline(photos.size, transition, timing), stamp, rotation, evenLight, staging) { onProgress(start + it * (1 - start)) }
                if (!staging.renameTo(target)) throw IOException("impossibile rinominare il video")
                Log.i("VideoMaker", "${photos.size} foto, $transition, $timing, luce ${if (evenLight) "uniforme" else "vera"}, ${target.length() / 1024} KB in ${System.currentTimeMillis() - now} ms")
                target
            } finally {
                staging.delete()
            }
        }

    private suspend fun encode(
        photos: List<VideoPhoto>, originals: List<VideoPhoto>, steps: List<Step>, stamp: DateStamp, rotation: Int, evenLight: Boolean, output: File,
        onProgress: (Float) -> Unit,
    ) = withMats {
        val gain = if (evenLight) finalLight.gain(originals)?.let(::own) else null
        val size = videoSize(own(read(photos[0].file, rotation)).size())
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
                val shot = photos[step.photo]
                val photo = read(if (evenLight) shot.file else trueLight.frame(shot), rotation, gain)
                // Un quadro girato di lato è più basso di 1080: va ingrandito, e lì INTER_AREA farebbe i quadretti.
                Imgproc.resize(photo, current, size, 0.0, 0.0, if (photo.rows() < size.height) Imgproc.INTER_CUBIC else Imgproc.INTER_AREA)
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

    private fun read(file: File, rotation: Int, gain: Mat? = null): Mat {
        val whole = Imgcodecs.imread(file.path, Imgcodecs.IMREAD_COLOR)
        if (whole.empty()) throw IOException("fotogramma illeggibile: $file")
        val image = withMats {
            own(whole)
            val lit = if (gain == null) whole else own(LightNormalizer.apply(whole, gain))
            val x = (whole.cols() * EDGE).roundToInt()
            val y = (whole.rows() * EDGE).roundToInt()
            own(lit.submat(y, whole.rows() - y, x, whole.cols() - x)).clone()
        }
        when (rotation) {
            90 -> Core.rotate(image, image, Core.ROTATE_90_CLOCKWISE)
            180 -> Core.rotate(image, image, Core.ROTATE_180)
            270 -> Core.rotate(image, image, Core.ROTATE_90_COUNTERCLOCKWISE)
        }
        return image
    }
}

/** Sempre alto 1080, con le proporzioni del quadro. Larghezza a multipli di 16: gli encoder hardware lavorano a blocchi, e altri valori su alcuni telefoni danno strisce verdi. */
internal fun videoSize(frame: Size) = Size((frame.width * FRAME_HEIGHT / frame.height / 16).roundToInt().coerceAtLeast(1) * 16.0, FRAME_HEIGHT.toDouble())

/** Nome del file che vede chi riceve il video: solo caratteri innocui per qualunque app. */
internal fun videoName(title: String): String =
    title.map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").trim().replace(Regex(" +"), "-").take(40).ifEmpty { "quadro" }
