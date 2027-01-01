package it.mirkolorusso.paintlapse.backup

import android.util.Log
import it.mirkolorusso.paintlapse.data.PaintingRepository
import it.mirkolorusso.paintlapse.video.videoName
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.IdentityHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val TAG = "Copia"
private const val STAGING_DIR = "ripristino"
private val STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")

/** Uno zip della copia: il nome del file e quello che contiene. */
data class Archive(val name: String, val index: BackupIndex)

/** Una copia completa: gli zip di tutti i quadri scritti dalla stessa installazione. */
data class BackupCopy(
    val archives: List<Archive>,
    /** Zip che non si riescono a leggere. Non si toccano e si dice che ci sono. */
    val unreadable: Int = 0,
    /** Zip già sostituiti da uno nuovo, rimasti lì per un'interruzione: non contano e si possono togliere. */
    val leftovers: List<String> = emptyList(),
) {
    val backupId: String get() = archives.first().index.backupId
    val writtenAt: Long get() = archives.maxOf { it.index.writtenAt }
    val paintings: List<BackupPainting> get() = archives.flatMap { it.index.paintings }
    val photoCount: Int get() = archives.sumOf { it.index.photoCount }
}

/** Cosa c'è nella cartella scelta. */
sealed interface FolderContent {
    data object Empty : FolderContent

    /** Copia scritta da questa installazione. */
    data class Ours(val copy: BackupCopy) : FolderContent

    /** Copia di un'altra installazione (di solito: l'app reinstallata). Si può solo ripristinare, mai sovrascrivere. */
    data class Other(val copy: BackupCopy) : FolderContent

    /** C'è una copia ma non si riesce a leggerla: nel dubbio non si tocca. */
    data object Unreadable : FolderContent
}

/** La cartella contiene la copia di qualcun altro: scriverci la distruggerebbe. */
class ForeignBackupException : IOException("la cartella contiene un'altra copia")

/** [missing]: foto che nella copia mancano o sono rovinate. [unreadable]: quadri interi che non si leggono. */
data class RestoreResult(val paintings: Int, val photos: Int, val missing: Int, val unreadable: Int = 0) {
    val complete: Boolean get() = missing == 0 && unreadable == 0
}

/**
 * Copia quadri e foto in una cartella esterna, uno zip per quadro, e li ripristina. Si riscrive solo lo zip dei quadri cambiati.
 *
 * L'ordine della scrittura protegge la copia: zip nuovo con un nome provvisorio, riletto tutto, nome definitivo, e solo allora via quello
 * vecchio. Se si interrompe a metà resta valido quello di prima.
 */
class BackupManager(private val filesDir: File, private val repository: PaintingRepository, private val now: () -> Long = System::currentTimeMillis) {
    private val mutex = Mutex()

    suspend fun inspect(folder: BackupFolder, ownId: String?): FolderContent = withContext(Dispatchers.IO) { look(folder, folder.list().keys, ownId) }

    private fun look(folder: BackupFolder, names: Collection<String>, ownId: String?): FolderContent {
        val zips = names.filter(::isArchiveName)
        if (zips.isEmpty()) return FolderContent.Empty
        val read = zips.mapNotNull { name -> folder.read(name).use(::readArchiveIndex)?.let { Archive(name, it) } }
        if (read.isEmpty()) return FolderContent.Unreadable
        // Mai due copie nella stessa cartella, ma se lei ne ha unite due a mano vale la più recente.
        val id = read.maxBy { it.index.writtenAt }.index.backupId
        // Sostituito solo da uno più recente: con l'orologio spostato indietro un nome potrebbe ripetersi.
        val replaced = read.filter { old -> read.any { it.index.replaces == old.name && it.index.writtenAt > old.index.writtenAt } }.map { it.name }.toSet()
        val (leftovers, archives) = read.filter { it.index.backupId == id }.sortedBy { it.name }.partition { it.name in replaced }
        val copy = BackupCopy(archives, unreadable = zips.size - read.size, leftovers.map { it.name })
        return if (id == ownId) FolderContent.Ours(copy) else FolderContent.Other(copy)
    }

    /** Aggiorna la copia. Non scrive nulla per i quadri che non sono cambiati. */
    suspend fun backUp(folder: BackupFolder, ownId: String): Unit = withContext(Dispatchers.IO) {
        mutex.withLock {
            val names = folder.list().keys.toMutableSet()
            val copy = when (val content = look(folder, names, ownId)) {
                FolderContent.Empty -> null
                is FolderContent.Ours -> content.copy
                is FolderContent.Other, FolderContent.Unreadable -> throw ForeignBackupException()
            }
            val existing = copy?.archives.orEmpty()
            // Resti di una copia interrotta: li ha scritti l'app e non sono mai stati una copia valida.
            names.filter { it.endsWith(PARTIAL_SUFFIX) }.forEach(folder::delete)

            val old = existing.toMutableList()
            val changed = describe(existing).filterNot { painting -> old.remove(old.find { it.index.paintings == listOf(painting) }) }
            for (painting in changed) {
                ensureActive()
                val previous = versionBefore(painting, old)?.also(old::remove)
                val name = freeName(painting.title, names).also(names::add)
                // L'ora dell'orologio può tornare indietro: il nuovo deve risultare comunque più recente.
                val writtenAt = maxOf(now(), (previous?.index?.writtenAt ?: 0) + 1)
                writeChecked(folder, name, BackupIndex(backupId = ownId, writtenAt = writtenAt, paintings = listOf(painting), replaces = previous?.name), existing)
                // Subito: la copia non occupa mai più di un quadro in più del necessario.
                previous?.let { folder.delete(it.name) }
            }
            // Solo adesso quelli dei quadri eliminati, e i resti di un giro interrotto.
            val useless = old.map { it.name } + copy?.leftovers.orEmpty()
            useless.forEach(folder::delete)
            Log.i(TAG, "copia aggiornata: ${changed.size} quadri scritti, ${useless.size} zip tolti")
        }
    }

    /** I quadri come sono adesso, con le foto che si possono davvero copiare. */
    private suspend fun describe(existing: List<Archive>): List<BackupPainting> = repository.snapshot().map { (painting, sessions) ->
        BackupPainting(
            title = painting.title,
            startedAt = painting.startedAt.toEpochMilli(),
            finishedAt = painting.finishedAt?.toEpochMilli(),
            status = painting.status.code,
            reference = painting.referencePhotoPath?.let(::photoName),
            corners = painting.corners?.toList(),
            photos = sessions.mapNotNull { session ->
                val name = photoName(session.originalPath)
                val file = File(filesDir, session.originalPath)
                // Sparita dal telefono: si tiene quella della copia. Non c'è nemmeno lì: persa.
                val size = if (file.isFile) file.length() else existing.photo(name)?.second?.size ?: return@mapNotNull null
                BackupPhoto(name, size, session.takenAt.toEpochMilli(), session.note, session.aeLocked, session.awbLocked, session.keepCut, session.corrections?.toList())
            },
            purchasedOn = painting.purchasedOn?.toEpochDay(),
            link = painting.link,
            rotation = painting.rotation,
        )
    }

    private fun List<Archive>.photo(name: String): Pair<Archive, BackupPhoto>? =
        firstNotNullOfOrNull { archive -> archive.index.paintings.flatMap { it.photos }.find { it.name == name }?.let { archive to it } }

    /** Lo zip dello stesso quadro prima delle modifiche: quello con più foto in comune (i loro nomi non si ripetono tra quadri). */
    private fun versionBefore(painting: BackupPainting, candidates: List<Archive>): Archive? {
        val photos = painting.photos.map { it.name }.toSet()
        fun common(archive: Archive) = archive.index.paintings.flatMap { it.photos }.count { it.name in photos }
        return candidates.maxByOrNull(::common)?.takeIf { common(it) > 0 }
            ?: candidates.find { a -> a.index.paintings.any { it.startedAt == painting.startedAt && it.title == painting.title } }
    }

    /** Titolo e ora, così si riconoscono a occhio: `Girasoli-20261225-183000.zip`. */
    private fun freeName(title: String, taken: Set<String>): String {
        val start = Instant.ofEpochMilli(now()).atZone(ZoneId.systemDefault())
        return generateSequence(start) { it.plusSeconds(1) }.map { archiveName(videoName(title), STAMP.format(it)) }.first { it !in taken }
    }

    /** Scrive lo zip e lo rilegge per intero prima di dargli il nome definitivo. */
    private suspend fun writeChecked(folder: BackupFolder, name: String, index: BackupIndex, existing: List<Archive>) {
        val partial = name + PARTIAL_SUFFIX
        val photos = index.paintings.flatMap { it.photos }
        val paths = repository.snapshot().flatMap { it.sessions }.map { it.originalPath }.associateBy(::photoName)
        folder.write(partial) { out ->
            writeArchive(out, index) { photo, target -> copyPhoto(folder, File(filesDir, paths[photo.name].orEmpty()), photo, existing, target) }
        }
        val sizes = mutableMapOf<String, Long>()
        val good = folder.read(partial).use { input -> readArchivePhotos(input) { photo, content -> sizes[photo] = content.countBytes() } }
        val same = folder.read(partial).use(::readArchiveIndex) == index
        if (!same || photos.any { it.name !in good || sizes[it.name] != it.size }) throw IOException("copia scritta male: $name")
        folder.rename(partial, name)
    }

    private fun copyPhoto(folder: BackupFolder, source: File, photo: BackupPhoto, existing: List<Archive>, target: OutputStream) {
        if (source.isFile) {
            source.inputStream().use { it.copyTo(target) }
            return
        }
        val archive = existing.photo(photo.name)?.first ?: throw FileNotFoundException(photo.name)
        folder.read(archive.name).use { input -> readArchivePhotos(input) { name, content -> if (name == photo.name) content.copyTo(target) } }
    }

    private fun InputStream.countBytes(): Long {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0L
        while (true) total += read(buffer).also { if (it < 0) return total }
    }

    /** `paintings/7/20261221-143005-123.jpg` → `20261221-143005-123.jpg`: ci sono i millisecondi, non si ripete tra quadri. */
    private fun photoName(path: String): String = path.substringAfterLast('/')

    /**
     * Aggiunge i quadri della copia a quelli presenti, uno alla volta: foto in una cartella di appoggio, poi una transazione che inserisce
     * le righe e mette a posto i file. Così serve solo lo spazio di un quadro in più, e nessun quadro resta a metà. Se si interrompe,
     * quelli già tornati restano: riprovando si saltano, perché identici a quelli della copia.
     */
    suspend fun restore(folder: BackupFolder, copy: BackupCopy): RestoreResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            val staging = File(filesDir, STAGING_DIR)
            val present = repository.snapshot().map { it.toKey() }.toMutableList()
            var photos = 0
            try {
                for (archive in copy.archives) {
                    ensureActive()
                    val paintings = archive.index.paintings
                    if (present.removeEach(paintings.map { it.toKey(it.photos) })) {
                        photos += archive.index.photoCount
                        continue
                    }
                    staging.deleteRecursively()
                    val files = extract(folder, archive, staging)
                    for (painting in paintings) {
                        val good = painting.photos.filter(files::containsKey)
                        photos += good.size
                        // Con una foto rovinata nella copia, il quadro già tornato è uguale a questo solo contando quelle buone.
                        if (present.remove(painting.toKey(good))) continue
                        repository.restore(painting, good) { photo, path ->
                            val target = File(filesDir, path)
                            target.parentFile!!.mkdirs()
                            files.getValue(photo).copyTo(target, overwrite = true)
                        }
                    }
                }
                RestoreResult(copy.paintings.size, photos, copy.photoCount - photos, copy.unreadable).also { Log.i(TAG, "ripristino: $it") }
            } finally {
                staging.deleteRecursively()
            }
        }
    }

    /**
     * Ciò che rende un quadro lo stesso: inizio e foto (i nomi hanno i millisecondi, non si ripetono). Non il titolo, che lei può aver
     * cambiato dopo il primo tentativo. Una foto senza più il suo file non conta: quel quadro va recuperato.
     */
    private data class PaintingKey(val startedAt: Long, val photos: Set<String>)

    private fun PaintingWithSessions.toKey() =
        PaintingKey(painting.startedAt.toEpochMilli(), sessions.map { it.originalPath }.filter { File(filesDir, it).isFile }.map(::photoName).toSet())

    private fun BackupPainting.toKey(photos: List<BackupPhoto>) = PaintingKey(startedAt, photos.map { it.name }.toSet())

    /** Toglie [keys] solo se ci sono tutte. Ognuna una volta sola: due quadri uguali nella copia restano due. */
    private fun MutableList<PaintingKey>.removeEach(keys: List<PaintingKey>): Boolean {
        val rest = toMutableList()
        if (!keys.all(rest::remove)) return false
        clear()
        addAll(rest)
        return true
    }

    private fun CoroutineScope.extract(folder: BackupFolder, archive: Archive, into: File): Map<BackupPhoto, File> {
        into.mkdirs()
        val good = folder.read(archive.name).use { input ->
            readArchivePhotos(input) { name, content ->
                ensureActive()
                File(into, name).receive(content)
            }
        }
        val result = IdentityHashMap<BackupPhoto, File>()
        for (photo in archive.index.paintings.flatMap { it.photos }) {
            val file = File(into, photo.name)
            if (photo.name in good && file.length() == photo.size) result[photo] = file
        }
        return result
    }
}
