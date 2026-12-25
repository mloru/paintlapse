package it.mirkolorusso.paintlapse.backup

import android.util.Log
import it.mirkolorusso.paintlapse.data.PaintingRepository
import it.mirkolorusso.paintlapse.data.Session
import java.io.File
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val TAG = "Copia"
private const val INDEX_PREFIX = "indice-"
private const val INDEX_SUFFIX = ".json"

/** Non `.jpg`: la galleria mostrerebbe le foto della copia. */
private const val PHOTO_SUFFIX = ".copia"
private const val STAGING_DIR = "ripristino"

fun isIndexName(name: String): Boolean = name.startsWith(INDEX_PREFIX) && name.endsWith(INDEX_SUFFIX)

/** Cosa c'è nella cartella scelta. */
sealed interface FolderContent {
    data object Empty : FolderContent

    /** Copia scritta da questa installazione. */
    data object Ours : FolderContent

    /** Copia di un'altra installazione (di solito: l'app reinstallata). Si può solo ripristinare, mai sovrascrivere. */
    data class Other(val index: BackupIndex) : FolderContent

    /** C'è una copia ma non si riesce a leggerla: nel dubbio non si tocca. */
    data object Unreadable : FolderContent
}

/** La cartella contiene la copia di qualcun altro: scriverci la distruggerebbe. */
class ForeignBackupException : IOException("la cartella contiene un'altra copia")

data class RestoreResult(val paintings: Int, val photos: Int, val missing: Int)

/**
 * Copia quadri e foto in una cartella esterna e li ripristina.
 *
 * L'ordine della scrittura protegge la copia: prima le foto nuove, poi un indice nuovo, solo alla fine si cancella ciò che non serve.
 * Se si interrompe a metà resta valido l'indice di prima.
 */
class BackupManager(private val filesDir: File, private val repository: PaintingRepository, private val now: () -> Long = System::currentTimeMillis) {
    private val mutex = Mutex()

    suspend fun inspect(folder: BackupFolder, ownId: String?): FolderContent = withContext(Dispatchers.IO) { look(folder, ownId) }

    private fun look(folder: BackupFolder, ownId: String?): FolderContent {
        val files = folder.list()
        val indexes = files.keys.filter(::isIndexName)
        // Foto senza indice: una prima copia interrotta. Non si potrebbe comunque ripristinare, quindi si ricomincia.
        if (indexes.isEmpty()) return FolderContent.Empty
        val index = newestIndex(folder, indexes) ?: return FolderContent.Unreadable
        return if (index.backupId == ownId) FolderContent.Ours else FolderContent.Other(index)
    }

    /** Il nome contiene l'ora in millisecondi, sempre 13 cifre: l'ordine alfabetico è quello cronologico. */
    private fun newestIndex(folder: BackupFolder, names: Collection<String>): BackupIndex? =
        names.sortedDescending().firstNotNullOfOrNull { name -> decodeBackupIndex(folder.read(name).use { it.readBytes() }) }

    /** Aggiorna la copia. Non fa nulla se è già uguale. */
    suspend fun backUp(folder: BackupFolder, ownId: String): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            val before = folder.list()
            val oldIndexes = before.keys.filter(::isIndexName)
            when (look(folder, ownId)) {
                FolderContent.Empty, FolderContent.Ours -> Unit
                is FolderContent.Other, FolderContent.Unreadable -> throw ForeignBackupException()
            }
            val paintings = repository.snapshot().map { (painting, sessions) ->
                val photos = sessions.mapNotNull { copyPhoto(folder, before, it) }
                BackupPainting(
                    title = painting.title,
                    startedAt = painting.startedAt.toEpochMilli(),
                    finishedAt = painting.finishedAt?.toEpochMilli(),
                    status = painting.status.code,
                    reference = painting.referencePhotoPath?.let(::photoName),
                    corners = painting.corners?.toList(),
                    photos = photos,
                    purchasedOn = painting.purchasedOn?.toEpochDay(),
                    link = painting.link,
                )
            }
            val index = BackupIndex(backupId = ownId, writtenAt = now(), paintings = paintings)
            val old = newestIndex(folder, oldIndexes)
            if (old == null || old.copy(writtenAt = index.writtenAt) != index) {
                // Mai lo stesso nome di uno esistente: il vecchio indice resta intero finché il nuovo non è al sicuro.
                val stamp = maxOf(index.writtenAt, (old?.writtenAt ?: 0) + 1)
                val name = "$INDEX_PREFIX$stamp$INDEX_SUFFIX"
                val bytes = index.copy(writtenAt = stamp).encode()
                folder.write(name) { it.write(bytes) }
                if (!folder.read(name).use { it.readBytes() }.contentEquals(bytes)) throw IOException("indice scritto male")
                oldIndexes.filter { it != name }.forEach(folder::delete)
            }
            val needed = paintings.flatMap { p -> p.photos.map { it.name } }.toSet()
            before.keys.filter { it.endsWith(PHOTO_SUFFIX) && it !in needed }.forEach(folder::delete)
            Log.i(TAG, "copia aggiornata: ${paintings.size} quadri, ${needed.size} foto")
        }
    }

    /** Null se la foto non esiste più da nessuna parte. Se manca solo sul telefono, si tiene quella della copia. */
    private suspend fun copyPhoto(folder: BackupFolder, present: Map<String, Long>, session: Session): BackupPhoto? {
        currentCoroutineContext().ensureActive()
        val name = photoName(session.originalPath)
        val source = File(filesDir, session.originalPath)
        val size = if (source.isFile) source.length() else present[name] ?: return null
        if (present[name] != size) {
            folder.write(name) { out -> source.inputStream().use { it.copyTo(out) } }
            if (folder.list()[name] != size) throw IOException("foto copiata male: $name")
        }
        return BackupPhoto(name, size, session.takenAt.toEpochMilli(), session.note, session.aeLocked, session.awbLocked, session.keepCut)
    }

    /** `paintings/7/20261221-143005-123.jpg` → `20261221-143005-123.jpg.copia`: il nome contiene i millisecondi, non si ripete tra quadri. */
    private fun photoName(path: String): String = path.substringAfterLast('/') + PHOTO_SUFFIX

    /**
     * Aggiunge i quadri della copia a quelli presenti. Prima si scaricano tutte le foto in una cartella di appoggio, poi una sola
     * transazione inserisce le righe e mette a posto i file: interrotto a metà, non lascia quadri a metà né doppioni.
     */
    suspend fun restore(folder: BackupFolder, index: BackupIndex): RestoreResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            val staging = File(filesDir, STAGING_DIR)
            staging.deleteRecursively()
            staging.mkdirs()
            try {
                val available = folder.list()
                val good = mutableSetOf<String>()
                val all = index.paintings.flatMap { it.photos }
                for (photo in all.distinctBy { it.name }) {
                    ensureActive()
                    // Il nome arriva da un file esterno: non deve poter uscire dalla cartella.
                    if (available[photo.name] != photo.size || photo.name.contains('/') || !photo.name.endsWith(PHOTO_SUFFIX)) continue
                    val target = File(staging, photo.name)
                    folder.read(photo.name).use { input -> target.outputStream().use { input.copyTo(it) } }
                    if (target.length() == photo.size) good += photo.name
                }
                repository.restore(index.paintings.map { it to it.photos.filter { photo -> photo.name in good } }) { photo, path ->
                    val target = File(filesDir, path)
                    target.parentFile!!.mkdirs()
                    // Copia e non spostamento: recuperando sopra quadri già presenti, due quadri hanno la stessa foto.
                    File(staging, photo.name).copyTo(target, overwrite = true)
                }
                RestoreResult(index.paintings.size, all.count { it.name in good }, all.count { it.name !in good }).also { Log.i(TAG, "ripristino: $it") }
            } finally {
                staging.deleteRecursively()
            }
        }
    }

    companion object {
        /** Nome del file nell'app a partire da quello nella copia. */
        fun originalName(name: String): String = name.removeSuffix(PHOTO_SUFFIX)
    }
}
