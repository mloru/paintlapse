package it.mirkolorusso.paintlapse.photo

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Nomi e path delle foto salvate. Funzioni pure: si provano senza Android. */
object ShotFiles {
    /** Cartella delle foto, relativa a `filesDir`. */
    const val ROOT_DIR = "paintings"

    /** Cartella dei file temporanei degli scatti, relativa a `cacheDir`. */
    const val CACHE_DIR = "scatti"

    // UTC: il nome non cambia se lei viaggia o cambia l'ora legale, e l'ordine alfabetico è quello cronologico.
    private val NAME_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS").withZone(ZoneOffset.UTC)

    /** Es. `20261221-143005-123.jpg`. */
    fun fileName(takenAt: Instant): String = "${NAME_FORMAT.format(takenAt)}.jpg"

    /** Es. `paintings/7`: tutto ciò che riguarda un quadro sta qui dentro. */
    fun paintingDir(paintingId: Long): String = "$ROOT_DIR/$paintingId"

    /** Es. `paintings/7/20261221-143005-123.jpg`: è il valore salvato in `Session.originalPath`. */
    fun relativePath(paintingId: Long, takenAt: Instant): String =
        "${paintingDir(paintingId)}/${fileName(takenAt)}"

    /**
     * Fotogramma allineato di [originalPath], es. `paintings/7/allineate/20261221-143005-123-1766400000000.jpg`.
     * [version] rende il nome sempre nuovo: rifacendo l'allineamento la UI vede un path diverso e ricarica l'immagine.
     */
    fun alignedPath(originalPath: String, version: Long): String {
        val dir = originalPath.substringBeforeLast('/')
        val name = originalPath.substringAfterLast('/').substringBeforeLast('.')
        return "$dir/allineate/$name-$version.jpg"
    }
}
