package it.mirkolorusso.paintlapse.video

import android.graphics.Bitmap
import android.util.Log
import androidx.core.graphics.createBitmap
import it.mirkolorusso.paintlapse.align.FRAME_HEIGHT
import it.mirkolorusso.paintlapse.align.LightNormalizer
import it.mirkolorusso.paintlapse.align.OpenCv
import it.mirkolorusso.paintlapse.align.withMats
import it.mirkolorusso.paintlapse.data.PhotoCorrections
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.opencv.android.Utils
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

/** Un fotogramma allineato, il momento dello scatto e la foto originale (serve solo per la luce vera). [corrections]: livelli suoi, null = come le altre. */
data class VideoPhoto(val file: File, val takenAt: Instant, val original: File? = null, val id: Long = 0, val corrections: PhotoCorrections? = null)

/** Monta il timelapse dai fotogrammi allineati. Il risultato sta in cache: si può sempre rifare dalle foto. */
class VideoMaker(
    private val dir: File,
    private val shadows: ShadowRemover,
    private val colors: ColorMatcher,
    private val glare: GlareRemover,
    private val trueLight: TrueLight,
    private val zones: ZoneLeveler,
) {
    private val finalLight = FinalLight(trueLight)
    private val preparing = Mutex()

    /**
     * [photos]: fotogrammi in ordine di scatto, almeno due, da girare di [rotation] gradi in senso orario. [evenLight]: con luce e colori uniformati
     * e senza ombre di passaggio, quanto dicono le [corrections]; altrimenti ogni foto con la sua. [onProgress] riceve 0..1. Cancellare la coroutine ferma tutto e non lascia file a metà.
     */
    suspend fun make(
        photos: List<VideoPhoto>, title: String, transition: Transition, stamp: DateStamp, rotation: Int = 0, evenLight: Boolean = true,
        timing: Timing = Timing(), corrections: Corrections = Corrections(), onProgress: (Float) -> Unit,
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
            zones.forget(now - KEEP.toMillis())
            val target = File(dir, "${videoName(title)}${if (evenLight) corrections.suffix() + ownSuffix(photos) else ""}-$now.mp4")
            val staging = File(dir, "${target.name}.tmp")
            try {
                val stages = if (evenLight) prepare(photos) { onProgress(it * GLARE) } else null
                val start = if (evenLight) GLARE else 0f
                encode(photos, stages, corrections, timeline(photos.size, transition, timing), stamp, rotation, staging) { onProgress(start + it * (1 - start)) }
                if (!staging.renameTo(target)) throw IOException("impossibile rinominare il video")
                Log.i("VideoMaker", "${photos.size} foto, $transition, $timing, luce ${if (evenLight) "uniforme $corrections" else "vera"}, ${target.length() / 1024} KB in ${System.currentTimeMillis() - now} ms")
                target
            } finally {
                staging.delete()
            }
        }

    /**
     * I passaggi di ogni foto, calcolati interi: la prima volta ci vogliono secondi, poi sono in cache. Uno alla volta: anteprima e video
     * scrivono gli stessi file.
     */
    suspend fun prepare(photos: List<VideoPhoto>, onProgress: (Float) -> Unit): List<Stages> = withContext(Dispatchers.Default) {
        preparing.withLock {
            val context = currentCoroutineContext()
            fun step(progress: Float) {
                context.ensureActive()
                onProgress(progress / GLARE)
            }
            // Prima le ombre: altrimenti conterebbero come colori diversi.
            val files = photos.map { it.file }
            val clean = shadows.clean(files) { step(it * SHADOWS) }
            val matched = colors.match(clean) { step(SHADOWS + it * (COLORS - SHADOWS)) }
            val shiny = glare.clean(matched) { step(COLORS + it * (GLARE - COLORS)) }
            photos.indices.map { Stages(listOf(files[it], clean[it], matched[it], shiny[it])) }
        }
    }

    /** La foto [index] come uscirà nel video, senza la data. [stages] viene da [prepare]. */
    suspend fun preview(photos: List<VideoPhoto>, stages: List<Stages>, index: Int, corrections: Corrections, rotation: Int): Bitmap = withContext(Dispatchers.Default) {
        withMats {
            val look = lookOf(photos, stages, corrections).also { look -> look.mats.forEach(::own) }
            val image = own(finish(stages[index].mix(corrections.of(photos[index])), rotation, look))
            Imgproc.cvtColor(image, image, Imgproc.COLOR_BGR2RGBA)
            createBitmap(image.cols(), image.rows()).also { Utils.matToBitmap(image, it) }
        }
    }

    /** Le correzioni uguali per tutto il video: la luce finale e le zone scure, null se non cambiano niente. I [mats] vanno rilasciati. */
    private class Look(val gain: Mat? = null, val zones: Zones? = null) {
        val mats: List<Mat> get() = listOfNotNull(gain, zones?.excess, zones?.last)
    }

    /** [excess]: quanto togliere, al livello [level]; [last]: l'ultima foto, per capire dove la pittura è già quella. */
    private class Zones(val excess: Mat, val last: Mat, val level: Int)

    private fun lookOf(photos: List<VideoPhoto>, stages: List<Stages>, corrections: Corrections): Look {
        if (corrections.light == 0 && corrections.zones == 0) return Look()
        val gain = finalLight.gain(photos)
        // Le zone si misurano con la luce finale intera, poi si attenua.
        val zones = if (corrections.zones == 0) null else Zones(zones.measure(stages.last().full, gain), stages.last().mix(corrections.of(photos.last())), corrections.zones)
        if (corrections.light == 0) gain?.release() else gain?.let { weaken(it, corrections.light) }
        return Look(gain.takeIf { corrections.light > 0 }, zones)
    }

    private suspend fun encode(
        photos: List<VideoPhoto>, stages: List<Stages>?, corrections: Corrections, steps: List<Step>, stamp: DateStamp, rotation: Int, output: File,
        onProgress: (Float) -> Unit,
    ) = withMats {
        val look = if (stages != null) lookOf(photos, stages, corrections) else Look()
        look.mats.forEach(::own)
        val size = videoSize(own(load(photos[0].file, rotation)).size())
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
                val photo = stages?.get(step.photo)?.let { finish(it.mix(corrections.of(photos[step.photo])), rotation, look) } ?: load(trueLight.frame(photos[step.photo]), rotation)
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

    private fun load(file: File, rotation: Int): Mat {
        val whole = Imgcodecs.imread(file.path, Imgcodecs.IMREAD_COLOR)
        if (whole.empty()) throw IOException("fotogramma illeggibile: $file")
        return finish(whole, rotation, Look())
    }

    /** Zone scure, luce finale, bordo tagliato e quadro dritto. Rilascia [whole]. */
    private fun finish(whole: Mat, rotation: Int, look: Look): Mat {
        val image = withMats {
            own(whole)
            val flat = look.zones?.let { own(zones.apply(whole, it.last, it.excess, it.level)) } ?: whole
            val lit = look.gain?.let { own(LightNormalizer.apply(flat, it)) } ?: flat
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

/** Quante foto hanno livelli propri, per riconoscere il video dal nome. */
private fun ownSuffix(photos: List<VideoPhoto>): String = photos.count { it.corrections != null }.let { if (it == 0) "" else "-singole$it" }

/** Nome del file che vede chi riceve il video: solo caratteri innocui per qualunque app. */
internal fun videoName(title: String): String =
    title.map { if (it.isLetterOrDigit()) it else ' ' }.joinToString("").trim().replace(Regex(" +"), "-").take(40).ifEmpty { "quadro" }
