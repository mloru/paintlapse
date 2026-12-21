package it.mirkolorusso.paintlapse.photo

/** Lato lungo delle foto salvate (pipeline, punto 1). */
const val SAVED_LONG_SIDE = 2000

/**
 * Dimensioni in pixel. Una data class nostra e non `android.util.Size`: quest'ultima non esiste nei test JVM
 * (paragone PHP: un value object puro, testabile senza framework).
 */
data class PixelSize(val width: Int, val height: Int) {
    init {
        require(width > 0 && height > 0) { "dimensioni non valide: ${width}x$height" }
    }

    val longSide: Int get() = maxOf(width, height)
}

/**
 * Dimensioni ridotte in modo che il lato lungo sia [longSide], con le stesse proporzioni.
 * Non ingrandisce mai: un'immagine già più piccola resta com'è.
 */
fun scaledToLongSide(size: PixelSize, longSide: Int = SAVED_LONG_SIDE): PixelSize {
    require(longSide > 0) { "lato lungo non valido: $longSide" }
    if (size.longSide <= longSide) return size
    val factor = longSide.toDouble() / size.longSide
    return PixelSize(
        width = (size.width * factor).roundToPositiveInt(),
        height = (size.height * factor).roundToPositiveInt(),
    )
}

private fun Double.roundToPositiveInt(): Int = Math.round(this).toInt().coerceAtLeast(1)
