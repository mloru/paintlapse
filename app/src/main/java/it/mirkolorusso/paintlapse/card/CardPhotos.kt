package it.mirkolorusso.paintlapse.card

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import it.mirkolorusso.paintlapse.photo.PixelSize
import it.mirkolorusso.paintlapse.photo.scaledToLongSide
import java.io.File

/** Per i colori basta poco: rimpicciolendo, numeri e contorni stampati si fondono con la tela. */
private const val PALETTE_SIDE = 240

/** Colori principali di [now]; [blank] è la prima foto, solo se il quadro è ancora in corso. Lancia IOException se un file non si legge. */
fun paletteOf(now: File, blank: File?): List<ColorShare> {
    val current = decode(now) { scaledToLongSide(it, PALETTE_SIDE) }
    val size = PixelSize(current.width, current.height)
    return extractPalette(current.pixels(), blank?.let { decode(it) { size }.pixels() })
}

/** Decodifica in memoria normale: di una bitmap hardware non si possono leggere i pixel né disegnarla su un `Canvas` software. */
internal fun decode(file: File, target: (PixelSize) -> PixelSize): Bitmap =
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
        val size = target(PixelSize(info.size.width, info.size.height))
        decoder.setTargetSize(size.width, size.height)
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }

private fun Bitmap.pixels() = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }
