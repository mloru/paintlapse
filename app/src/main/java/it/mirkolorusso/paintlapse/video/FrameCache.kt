package it.mirkolorusso.paintlapse.video

import android.util.Log
import it.mirkolorusso.paintlapse.align.OpenCv
import it.mirkolorusso.paintlapse.align.withMats
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import org.opencv.core.CvException
import org.opencv.core.Mat
import org.opencv.core.MatOfInt
import org.opencv.imgcodecs.Imgcodecs

/**
 * I fotogrammi ritoccati per il video, in [dir] nella cache: le stesse foto non si ricalcolano. [version] cambia quando cambia il calcolo, così
 * i fotogrammi fatti con quello vecchio non valgono più. [what] serve solo ai messaggi nel log.
 */
class FrameCache(private val dir: File, private val version: Int, private val what: String) {
    /**
     * [work] ritocca le foto che ne hanno bisogno, scrive ognuna nel file che gli si dà e ne torna le posizioni; le altre restano gli stessi
     * file. Se il calcolo non riesce si tengono tutte com'erano: meglio un video imperfetto che nessun video.
     */
    fun retouch(frames: List<File>, work: (target: (Int) -> File) -> List<Int>): List<File> {
        if (frames.size < 3 || !OpenCv.available) return frames
        val key = key(frames)
        val done = File(dir, "$key.txt") // quali foto sono cambiate: c'è solo se il lavoro era finito
        fun target(i: Int) = File(dir, "$key-$i.jpg")
        fun result(changed: List<Int>) = frames.mapIndexed { i, f -> if (i in changed) target(i) else f }
        if (done.isFile) {
            val changed = done.readText().split(' ').mapNotNull { it.toIntOrNull() }
            if (changed.all { target(it).isFile }) return result(changed)
        }
        return try {
            dir.mkdirs()
            val changed = work(::target)
            done.writeText(changed.joinToString(" "))
            result(changed)
        } catch (e: CvException) {
            Log.w("FrameCache", "$what: non riuscito", e)
            frames
        } catch (e: OutOfMemoryError) {
            Log.w("FrameCache", "$what: memoria finita", e)
            frames
        }
    }

    /** Il nome di un fotogramma cambia ogni volta che lo si rifà: gli stessi nomi sono le stesse immagini. */
    private fun key(frames: List<File>): String =
        MessageDigest.getInstance("SHA-256").digest((listOf("v$version") + frames.map { it.path }).joinToString("\n").toByteArray())
            .take(8).joinToString("") { "%02x".format(it) }

    /** Scrive [image] in [target] tutta intera o per niente. */
    fun write(image: Mat, target: File) = withMats {
        val staging = File(dir, "tmp-${target.name}")
        if (!Imgcodecs.imwrite(staging.path, image, own(MatOfInt(Imgcodecs.IMWRITE_JPEG_QUALITY, 95))) || !staging.renameTo(target)) {
            staging.delete()
            throw IOException("fotogramma non scritto: $target")
        }
    }

    /** Via quelli più vecchi di [before] (ms dal 1970). */
    fun forget(before: Long) {
        dir.listFiles { f -> f.lastModified() < before }?.forEach { it.delete() }
    }
}
