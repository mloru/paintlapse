package it.mirkolorusso.paintlapse.backup

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Una cartella piatta di file. Interfaccia: nei test è una cartella qualsiasi. Ogni errore è una [IOException]. */
interface BackupFolder {
    /** Nome → dimensione in byte. */
    fun list(): Map<String, Long>
    fun read(name: String): InputStream

    /** Crea o sovrascrive. */
    fun write(name: String, content: (OutputStream) -> Unit)
    fun delete(name: String)

    /** [to] non deve esistere. */
    fun rename(from: String, to: String)
}

private const val SUBFOLDER = "PaintLapse copia"

/**
 * Cartella scelta da lei con il selettore di Android (Storage Access Framework): l'app può toccare solo quella, senza permessi.
 * Si lavora in una sottocartella, così i suoi altri file non c'entrano mai; se sceglie direttamente la sottocartella va bene lo stesso.
 */
class DocumentFolder(context: Context, private val tree: Uri) : BackupFolder {
    private val resolver: ContentResolver = context.contentResolver
    private val rootId: String = DocumentsContract.getTreeDocumentId(tree)

    private class Entry(val id: String, val name: String, val size: Long, val isDirectory: Boolean)

    /** Null finché la sottocartella non esiste: guardare dentro una cartella non deve crearci niente. */
    private var dirId: String? = null

    override fun list(): Map<String, Long> = entries().associate { it.name to it.size }

    override fun read(name: String): InputStream = guarded {
        resolver.openInputStream(uri(find(name)?.id ?: throw FileNotFoundException(name))) ?: throw IOException("non leggibile: $name")
    }

    override fun write(name: String, content: (OutputStream) -> Unit) = guarded {
        val target = find(name)?.let { uri(it.id) } ?: run {
            // Tipo generico: Android non aggiunge un'estensione al nome.
            DocumentsContract.createDocument(resolver, uri(ensureDir()), "application/octet-stream", name) ?: throw IOException("non creato: $name")
        }
        (resolver.openOutputStream(target, "wt") ?: throw IOException("non scrivibile: $name")).use(content)
    }

    override fun delete(name: String) = guarded {
        find(name)?.let { DocumentsContract.deleteDocument(resolver, uri(it.id)) }
        Unit
    }

    override fun rename(from: String, to: String) = guarded {
        val id = find(from)?.id ?: throw FileNotFoundException(from)
        DocumentsContract.renameDocument(resolver, uri(id), to) ?: throw IOException("nome non cambiato: $from")
        if (find(to) == null) throw IOException("nome non cambiato: $from")
    }

    private fun find(name: String): Entry? = entries().firstOrNull { it.name == name }

    private fun entries(): List<Entry> = guarded { resolveDir()?.let { id -> children(id).filterNot { it.isDirectory } }.orEmpty() }

    private fun resolveDir(): String? {
        dirId?.let { return it }
        val root = children(rootId)
        // Può aver scelto la sottocartella stessa, o una cartella con gli zip spostati a mano: si riconoscono dal contenuto.
        val found = root.firstOrNull { it.isDirectory && it.name == SUBFOLDER }?.id
            ?: rootId.takeIf { it.endsWith("/$SUBFOLDER") || it.endsWith(":$SUBFOLDER") || root.any(::isCopy) }
        return found.also { dirId = it }
    }

    private fun isCopy(entry: Entry): Boolean =
        !entry.isDirectory && isArchiveName(entry.name) && resolver.openInputStream(uri(entry.id))?.use(::readArchiveIndex) != null

    private fun ensureDir(): String = resolveDir() ?: run {
        val created = DocumentsContract.createDocument(resolver, uri(rootId), Document.MIME_TYPE_DIR, SUBFOLDER) ?: throw IOException("cartella non creata")
        DocumentsContract.getDocumentId(created).also { dirId = it }
    }

    private fun children(id: String): List<Entry> {
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_SIZE, Document.COLUMN_MIME_TYPE)
        val cursor = resolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, id), columns, null, null, null)
            ?: throw IOException("cartella non leggibile")
        return cursor.use { c ->
            buildList { while (c.moveToNext()) add(Entry(c.getString(0), c.getString(1).orEmpty(), c.getLong(2), c.getString(3) == Document.MIME_TYPE_DIR)) }
        }
    }

    private fun uri(id: String): Uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)

    /** Cartella cancellata o permesso revocato arrivano come eccezioni diverse a seconda del fornitore: qui diventano una sola. */
    private inline fun <T> guarded(block: () -> T): T = try {
        block()
    } catch (e: SecurityException) {
        throw IOException("accesso alla cartella revocato", e)
    } catch (e: IllegalArgumentException) {
        throw IOException("cartella non trovata", e)
    } catch (e: IllegalStateException) {
        throw IOException("cartella non disponibile", e)
    }
}
