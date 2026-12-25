package it.mirkolorusso.paintlapse.backup

import java.io.EOFException
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private const val INDEX_ENTRY = "indice.json"
private const val ARCHIVE_SUFFIX = ".zip"

/** Uno zip ancora da finire o da controllare: con questo nome non viene mai scambiato per una copia buona. */
internal const val PARTIAL_SUFFIX = ".parziale"

internal fun isArchiveName(name: String): Boolean = name.endsWith(ARCHIVE_SUFFIX)

internal fun archiveName(title: String, stamp: String): String = "$title-$stamp$ARCHIVE_SUFFIX"

/** Il nome arriva da un file esterno: deve restare un semplice nome di foto, senza percorsi. */
internal fun isSafePhotoName(name: String): Boolean = Regex("""[\w-]+\.jpg""").matches(name)

/** L'indice per primo, così si legge senza scorrere le foto. Le foto non si comprimono: un JPEG lo è già. */
internal fun writeArchive(out: OutputStream, index: BackupIndex, copyPhoto: (BackupPhoto, OutputStream) -> Unit) {
    val zip = ZipOutputStream(out)
    zip.putNextEntry(ZipEntry(INDEX_ENTRY))
    zip.write(index.encode())
    zip.closeEntry()
    zip.setLevel(Deflater.NO_COMPRESSION)
    for (photo in index.paintings.flatMap { it.photos }) {
        zip.putNextEntry(ZipEntry(photo.name))
        copyPhoto(photo, zip)
        zip.closeEntry()
    }
    zip.finish()
    zip.flush()
}

/** Null se non è uno zip della copia, o se è rovinato all'inizio. Gli altri errori di lettura si propagano. */
internal fun readArchiveIndex(input: InputStream): BackupIndex? = tolerant {
    val zip = ZipInputStream(input)
    if (zip.nextEntry?.name == INDEX_ENTRY) decodeBackupIndex(zip.readBytes()) else null
}

/**
 * Passa a [onPhoto] il contenuto delle foto, una alla volta. Restituisce i nomi di quelle lette fino in fondo: lo zip contiene un
 * codice di controllo per ognuna, quindi una foto alterata non risulta letta. Da un file rovinato a metà si salvano quelle prima.
 */
internal fun readArchivePhotos(input: InputStream, onPhoto: (name: String, content: InputStream) -> Unit): Set<String> {
    val good = mutableSetOf<String>()
    tolerant {
        val zip = ZipInputStream(input)
        while (true) {
            val entry = zip.nextEntry ?: break
            if (entry.name == INDEX_ENTRY || !isSafePhotoName(entry.name)) continue
            onPhoto(entry.name, zip)
            zip.closeEntry() // legge il resto e verifica il codice di controllo
            good += entry.name
        }
    }
    return good
}

internal fun File.receive(content: InputStream) = outputStream().use { content.copyTo(it) }

private fun <T> tolerant(block: () -> T): T? = try {
    block()
} catch (_: ZipException) {
    null
} catch (_: EOFException) {
    null
} catch (_: IllegalArgumentException) { // nomi scritti con caratteri non validi
    null
}
