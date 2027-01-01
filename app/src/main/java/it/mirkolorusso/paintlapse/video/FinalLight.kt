package it.mirkolorusso.paintlapse.video

import android.util.Log
import it.mirkolorusso.paintlapse.align.LightNormalizer
import it.mirkolorusso.paintlapse.align.withMats
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc

private const val TAG = "FinalLight"

/** Dove arrivano i punti più chiari: più su, i bianchi perderebbero i dettagli. */
private const val WHITE = 242.0

/** Quanto si può schiarire oltre la luce dell'ultima foto: in un quadro scuro il punto più chiaro non è bianco, e non deve diventarlo. */
private const val MAX_BOOST = 1.25

/** Quanta tinta dell'ultima foto si prende: tutta, sotto una lampada calda, ingrigirebbe gli azzurri. */
private const val TINT = 0.5

/**
 * La luce dell'intero video. Le foto sono tutte uniformate alla prima: se quella è scura, anche il quadro finito esce spento. Qui si misura
 * la sfumatura che riporta l'**ultima** foto alla luce del suo scatto, e si usa la stessa per tutte: uguale per tutte, non crea sbalzi.
 * Della luce si prende tutta la distribuzione, della tinta metà; poi si schiarisce finché i bianchi sono bianchi.
 */
class FinalLight(private val trueLight: TrueLight) {
    /** Da quali foto dipende la misura. I fotogrammi rifatti cambiano nome. */
    private data class Key(val first: File, val last: File, val original: File?)

    /** L'ultima misura: l'anteprima la richiede a ogni movimento di un cursore, sempre con le stesse foto. */
    private var measured: Pair<Key, Mat>? = null

    /** Guadagno per canale su una griglia piccola, da passare a [LightNormalizer.apply]; null se non c'è niente da correggere. È una copia, di chi la riceve: va rilasciata. */
    @Synchronized
    fun gain(photos: List<VideoPhoto>): Mat? {
        val key = Key(photos.first().file, photos.last().file, photos.last().original)
        measured?.let { (of, gain) -> if (of == key) return gain.clone() }
        val gain = measure(photos) ?: return null
        measured?.second?.release()
        measured = key to gain
        return gain.clone()
    }

    private fun measure(photos: List<VideoPhoto>): Mat? = withMats {
        val last = photos.last()
        val lit = trueLight.frame(last)
        if (lit == last.file) return null // originale assente o non riconosciuto
        val frame = own(Imgcodecs.imread(last.file.path, Imgcodecs.IMREAD_COLOR))
        val truth = own(Imgcodecs.imread(lit.path, Imgcodecs.IMREAD_COLOR))
        if (frame.empty() || truth.empty()) return null
        val gain = LightNormalizer.gain(frame, truth) ?: return null
        soften(gain)
        // Il punto più chiaro si cerca anche nella prima foto: la tela ancora bianca è più chiara di quella dipinta.
        val whitest = max(whitest(photos.first().file, gain), whitest(last.file, gain))
        val scale = min(WHITE / whitest, MAX_BOOST)
        Core.multiply(gain, Scalar.all(scale), gain)
        Log.i(TAG, "punto più chiaro %.0f, schiarito %.2f volte".format(whitest, scale))
        gain
    }

    /** Lascia intera la luminosità e riduce la tinta a [TINT]. */
    private fun soften(gain: Mat) {
        val values = FloatArray(gain.rows() * gain.cols() * 3).also { gain.get(0, 0, it) }
        for (i in values.indices step 3) {
            val light = 0.11 * values[i] + 0.59 * values[i + 1] + 0.30 * values[i + 2] // ordine BGR
            for (ch in 0 until 3) values[i + ch] = (light * (values[i + ch] / light).pow(TINT)).toFloat()
        }
        gain.put(0, 0, values)
    }

    private fun whitest(file: File, gain: Mat): Double = withMats {
        val image = own(Imgcodecs.imread(file.path, Imgcodecs.IMREAD_COLOR))
        if (image.empty()) return 1.0
        val small = mat()
        Imgproc.resize(image, small, Size(gain.cols().toDouble(), gain.rows().toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
        small.convertTo(small, gain.type())
        Core.multiply(small, gain, small)
        val values = FloatArray(small.rows() * small.cols() * 3).also { small.get(0, 0, it) }.also { it.sort() }
        values[(values.size * 0.995).toInt()].toDouble().coerceAtLeast(1.0)
    }
}
