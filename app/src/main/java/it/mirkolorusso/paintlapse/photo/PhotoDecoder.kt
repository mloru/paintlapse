package it.mirkolorusso.paintlapse.photo

import android.graphics.ImageDecoder
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "PhotoDecoder"

/**
 * Decodifica una foto salvata, girata di [rotation] gradi e rimpicciolita perché stia in [limit], fuori dal thread principale.
 * File mancante o illeggibile: `null` e un log, mai un'eccezione verso la UI.
 */
suspend fun decodePhoto(file: File, limit: PixelSize, rotation: Int = 0): ImageBitmap? = withContext(Dispatchers.IO) {
    try {
        val source = ImageDecoder.createSource(file)
        // Allocatore di default: bitmap hardware, in memoria grafica e non nell'heap dell'app.
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val target = fitWithin(PixelSize(info.size.width, info.size.height), limit.rotated(rotation))
            decoder.setTargetSize(target.width, target.height)
        }.rotated(rotation).asImageBitmap()
    } catch (e: IOException) { // include ImageDecoder.DecodeException e FileNotFoundException
        Log.w(TAG, "foto non leggibile: $file", e)
        null
    }
}
