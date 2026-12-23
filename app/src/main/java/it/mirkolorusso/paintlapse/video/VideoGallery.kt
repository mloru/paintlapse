package it.mirkolorusso.paintlapse.video

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Copia un video nella galleria del telefono (cartella Movies/PaintLapse). Solo su richiesta esplicita, mai le foto. */
class VideoGallery(context: Context) {
    private val resolver = context.applicationContext.contentResolver

    /** Nessun permesso: un'app può sempre aggiungere file propri. Finché è «pending» le altre app non lo vedono a metà. */
    suspend fun save(video: File): Uri = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, video.name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/PaintLapse")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: throw IOException("la galleria non accetta il video")
        var done = false
        try {
            val output = resolver.openOutputStream(uri) ?: throw IOException("la galleria non si apre")
            output.use { out -> video.inputStream().use { it.copyTo(out) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
            done = true
            uri
        } finally {
            if (!done) resolver.delete(uri, null, null)
        }
    }
}
