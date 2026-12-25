package it.mirkolorusso.paintlapse.backup

import androidx.test.core.app.ApplicationProvider
import it.mirkolorusso.paintlapse.data.CanvasCorners
import it.mirkolorusso.paintlapse.data.DbTestBase
import it.mirkolorusso.paintlapse.data.PaintingRepository
import it.mirkolorusso.paintlapse.data.PaintingStatus
import it.mirkolorusso.paintlapse.data.isPending
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private val CORNERS = CanvasCorners(0.1, 0.1, 0.9, 0.12, 0.88, 0.9, 0.11, 0.87)

/** Copia e ripristino con cartelle vere ma database in memoria: non toccano i dati dell'app. */
class BackupManagerTest : DbTestBase() {
    private val base = File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "prova-copia")
    private val phone = File(base, "telefono")
    private val folder = DirFolder(File(base, "copia"))
    private var time = 1_800_000_000_000L
    private val repo get() = PaintingRepository(db)
    private val manager get() = BackupManager(phone, repo, now = { time++ })

    @Before fun pulisciPrima() { base.deleteRecursively(); phone.mkdirs(); folder.dir.mkdirs() }
    @After fun pulisciDopo() { base.deleteRecursively() }

    private class DirFolder(val dir: File) : BackupFolder {
        /** Scritture ancora permesse: serve a simulare disco pieno o cavo staccato. */
        var writesLeft = Int.MAX_VALUE
        var writes = 0
        override fun list() = dir.listFiles().orEmpty().associate { it.name to it.length() }
        override fun read(name: String): InputStream = File(dir, name).inputStream()
        override fun write(name: String, content: (OutputStream) -> Unit) {
            if (writesLeft-- <= 0) throw IOException("spazio finito")
            writes++
            File(dir, name).outputStream().use(content)
        }
        override fun delete(name: String) { File(dir, name).delete() }
    }

    private suspend fun shot(painting: Long, n: Int): Long {
        val path = "paintings/$painting/foto-$painting-$n.jpg"
        File(phone, path).also { it.parentFile!!.mkdirs() }.writeBytes(ByteArray(1000 + n) { (it * n).toByte() })
        return repo.addSession(painting, path, aeLocked = true, awbLocked = false, takenAt = Instant.ofEpochMilli(1000L * n))
    }

    private suspend fun seed(): Long {
        val id = repo.createPainting("Girasoli d'estate")
        (1..3).forEach { shot(id, it) }
        repo.setCanvas(id, "paintings/$id/foto-$id-1.jpg", CORNERS)
        repo.keepCut(repo.getSessions(id)[1].id)
        repo.finishPainting(id)
        return id
    }

    /** Come dopo una disinstallazione: telefono e database vuoti. */
    private fun reinstall() { phone.deleteRecursively(); phone.mkdirs(); chiudiDb(); creaDb() }

    private fun index() = decodeBackupIndex(folder.dir.listFiles()!!.single { isIndexName(it.name) }.readBytes())!!

    @Test fun dopoLaReinstallazioneTornaTutto() = runBlocking {
        val old = seed()
        // Diretto sulla tabella: qui si prova la copia, non il salvataggio dei dettagli.
        db.openHelper.writableDatabase.execSQL("UPDATE painting SET purchased_on = 20000, link = 'https://kit.it/1' WHERE id = $old")
        val before = repo.getPainting(old)!!
        val bytes = File(phone, "paintings/$old/foto-$old-2.jpg").readBytes()
        manager.backUp(folder, "vecchia")
        reinstall()
        val altro = repo.createPainting("Già iniziato")

        val found = manager.inspect(folder, "nuova") as FolderContent.Other
        assertEquals(RestoreResult(1, 3, 0), manager.restore(folder, found.index))

        val painting = repo.snapshot().map { it.painting }.single { it.id != altro }
        assertEquals("Girasoli d'estate", painting.title)
        assertEquals(PaintingStatus.FINISHED, painting.status)
        assertEquals(CORNERS, painting.corners)
        assertEquals(java.time.LocalDate.ofEpochDay(20_000), painting.purchasedOn)
        assertEquals("https://kit.it/1", painting.link)
        assertEquals(before.startedAt.toEpochMilli(), painting.startedAt.toEpochMilli())
        assertEquals("paintings/${painting.id}/foto-$old-1.jpg", painting.referencePhotoPath)
        val sessions = repo.getSessions(painting.id)
        assertEquals(listOf(false, true, false), sessions.map { it.keepCut })
        assertTrue(sessions.all { it.isPending && it.aeLocked && !it.awbLocked })
        assertArrayEquals(bytes, File(phone, sessions[1].originalPath).readBytes())
        assertFalse(File(phone, "ripristino").exists())
        // Si prosegue la stessa copia, che ora contiene anche il quadro nuovo.
        manager.backUp(folder, "vecchia")
        assertEquals(2, index().paintings.size)
    }

    /** Il caso peggiore: app appena reinstallata, vuota, e la copia buona nella cartella. */
    @Test fun unAppVuotaNonSovrascriveLaCopia() = runBlocking {
        seed()
        manager.backUp(folder, "vecchia")
        val before = folder.list()
        reinstall()
        assertThrows(ForeignBackupException::class.java) { runBlocking { manager.backUp(folder, "nuova") } }
        assertEquals(before, folder.list())
    }

    @Test fun unIndiceIllegibileNonSiTocca() = runBlocking {
        seed()
        manager.backUp(folder, "id")
        val file = folder.dir.listFiles()!!.single { isIndexName(it.name) }
        file.writeText(file.readText().dropLast(20))
        assertEquals(FolderContent.Unreadable, manager.inspect(folder, "id"))
        assertThrows(ForeignBackupException::class.java) { runBlocking { manager.backUp(folder, "id") } }
        assertEquals(4, folder.list().size)
    }

    @Test fun seSiInterrompeRestaValidaLaCopiaDiPrima() = runBlocking {
        val id = seed()
        manager.backUp(folder, "id")
        shot(id, 4)
        repo.deleteSession(repo.getSessions(id)[1].id)
        folder.writesLeft = 1 // passa la foto nuova, non l'indice
        assertThrows(IOException::class.java) { runBlocking { manager.backUp(folder, "id") } }
        assertEquals(3, index().photoCount)
        assertTrue(index().paintings.single().photos.all { folder.list()[it.name] == it.size })
        folder.writesLeft = Int.MAX_VALUE
        manager.backUp(folder, "id")
        assertEquals(4, folder.list().size) // tre foto e un solo indice
        assertEquals(3, index().photoCount)
    }

    @Test fun senzaModificheNonRiscriveNiente() = runBlocking {
        seed()
        manager.backUp(folder, "id")
        val writes = folder.writes
        manager.backUp(folder, "id")
        assertEquals(writes, folder.writes)
    }

    @Test fun fotoMancanteNellaCopiaSiDiceESiRipristinaIlResto() = runBlocking {
        val old = seed()
        manager.backUp(folder, "vecchia")
        folder.delete("foto-$old-1.jpg.copia") // era il riferimento
        reinstall()
        val result = manager.restore(folder, index())
        assertEquals(RestoreResult(1, 2, 1), result)
        val (painting, sessions) = repo.snapshot().single()
        assertEquals(sessions.first().originalPath, painting.referencePhotoPath)
        assertNull(painting.corners)
    }

    /** Recuperata sopra gli stessi quadri: doppioni sì, ma la copia successiva deve restare recuperabile. */
    @Test fun recuperareDueVolteNonRompeLaCopia() = runBlocking {
        seed()
        manager.backUp(folder, "id")
        manager.restore(folder, index())
        manager.backUp(folder, "id")
        assertEquals(6, index().photoCount)
        reinstall()
        assertEquals(RestoreResult(2, 6, 0), manager.restore(folder, index()))
        assertTrue(repo.snapshot().flatMap { it.sessions }.all { File(phone, it.originalPath).isFile })
    }

    @Test fun ripristinoFallitoNonLasciaQuadriAMeta() = runBlocking {
        seed()
        manager.backUp(folder, "vecchia")
        val index = index()
        reinstall()
        // Un file al posto della cartella dei quadri: le foto non si possono spostare.
        File(phone, "paintings").writeText("intralcio")
        assertThrows(IOException::class.java) { runBlocking { manager.restore(folder, index) } }
        assertTrue(repo.snapshot().isEmpty())
    }
}
