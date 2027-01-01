package it.mirkolorusso.paintlapse.video

import android.content.Context
import androidx.core.content.edit
import it.mirkolorusso.paintlapse.align.withMats
import java.io.File
import java.io.IOException
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.imgcodecs.Imgcodecs

/**
 * Quanto applicare ogni correzione del video, da 0 (niente) a [FULL] (tutta).
 * [zones], le zone scure da rendere di un colore solo, è spenta di base: finora è provata su un quadro solo.
 */
data class Corrections(val shadows: Int = FULL, val colors: Int = FULL, val glare: Int = FULL, val light: Int = FULL, val zones: Int = 0) {
    /** Da aggiungere al nome del video, per riconoscere le versioni: vuoto con i valori consigliati. */
    fun suffix(): String = if (this == Corrections()) "" else "-ombre$shadows-colori$colors-riflessi$glare-luce$light" + if (zones > 0) "-zone$zones" else ""

    /** I livelli di [photo]: i suoi, se ne ha, altrimenti questi. */
    fun of(photo: VideoPhoto): Corrections = photo.corrections?.let { copy(shadows = it.shadows, colors = it.colors, glare = it.glare) } ?: this

    companion object {
        const val FULL = 4
        val RANGE = 0..FULL
    }
}

/**
 * Una foto dopo ogni passaggio: com'era, senza ombre, con i colori pareggiati, senza riflessi. I passaggi si calcolano sempre interi e restano
 * nella cache; il livello si applica solo qui, mescolando, quindi un altro video con livelli diversi non rifà i calcoli.
 */
class Stages(private val files: List<File>) {
    /** La foto con tutti i passaggi interi. */
    val full: File get() = files.last()

    /** False se il passaggio [step] (0 ombre, 1 colori, 2 riflessi) non ha trovato niente da correggere in questa foto. */
    fun changes(step: Int): Boolean = files[step + 1] != files[step]

    /**
     * Ogni passaggio aggiunge la sua differenza, in parte: 0 non la aggiunge, [Corrections.FULL] la aggiunge tutta. Restituisce un `Mat` da rilasciare.
     */
    fun mix(corrections: Corrections): Mat {
        val levels = listOf(corrections.shadows, corrections.colors, corrections.glare)
        // I passaggi che non hanno cambiato questa foto restituiscono lo stesso file.
        val steps = (1..files.lastIndex).filter { files[it] != files[it - 1] }
        if (steps.all { levels[it - 1] == Corrections.FULL }) return read(files.last())
        if (steps.all { levels[it - 1] == 0 }) return read(files.first())
        return withMats {
            val sum = mat()
            own(read(files.first())).convertTo(sum, CvType.CV_32F)
            for (step in steps) {
                val share = levels[step - 1] / Corrections.FULL.toDouble()
                if (share == 0.0) continue
                val before = mat()
                val after = mat()
                own(read(files[step - 1])).convertTo(before, CvType.CV_32F)
                own(read(files[step])).convertTo(after, CvType.CV_32F)
                Core.scaleAdd(after, share, sum, sum)
                Core.scaleAdd(before, -share, sum, sum)
            }
            Mat().also { sum.convertTo(it, CvType.CV_8U) }
        }
    }

    private fun read(file: File): Mat = Imgcodecs.imread(file.path, Imgcodecs.IMREAD_COLOR).also {
        if (it.empty()) throw IOException("fotogramma illeggibile: $file")
    }
}

/** La sfumatura della luce finale portata al livello scelto: 1 vuol dire «non cambiare». */
internal fun weaken(gain: Mat, level: Int) {
    val share = level / Corrections.FULL.toDouble()
    Core.multiply(gain, Scalar.all(share), gain)
    Core.add(gain, Scalar.all(1 - share), gain)
}

/** Ricorda i livelli per i video successivi. */
class CorrectionsStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): Corrections {
        val default = Corrections()
        fun level(key: String, default: Int) = prefs.getInt(key, default).coerceIn(Corrections.RANGE)
        return Corrections(level(SHADOWS, default.shadows), level(COLORS, default.colors), level(GLARE, default.glare), level(LIGHT, default.light), level(ZONES, default.zones))
    }

    fun save(corrections: Corrections) = prefs.edit {
        putInt(SHADOWS, corrections.shadows)
        putInt(COLORS, corrections.colors)
        putInt(GLARE, corrections.glare)
        putInt(LIGHT, corrections.light)
        putInt(ZONES, corrections.zones)
    }

    companion object {
        const val PREFS_NAME = "correzioni-video"
        private const val SHADOWS = "ombre"
        private const val COLORS = "colori"
        private const val GLARE = "riflessi"
        private const val LIGHT = "luce"
        private const val ZONES = "zone"
    }
}
