package it.mirkolorusso.paintlapse.align

import org.opencv.core.Mat

/**
 * I `Mat` di OpenCV tengono i pixel in memoria nativa, che il garbage collector non vede: vanno liberati a mano.
 * Dentro [withMats] ogni matrice creata con [mat] o affidata con [own] viene liberata all'uscita, anche in caso di errore.
 * Paragone PHP: come `imagedestroy()` delle immagini GD, ma in un `finally` che non ci si può dimenticare.
 */
class MatScope {
    private val owned = mutableListOf<Mat>()

    fun mat(): Mat = own(Mat())

    fun <T : Mat> own(m: T): T = m.also { owned += it }

    /** Da usare per il risultato che deve sopravvivere al blocco. */
    fun <T : Mat> release(m: T): T = m.also { kept -> owned.removeAll { it === kept } }

    fun close() = owned.forEach { it.release() }
}

inline fun <T> withMats(block: MatScope.() -> T): T {
    val scope = MatScope()
    try {
        return scope.block()
    } finally {
        scope.close()
    }
}
