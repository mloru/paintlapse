package it.mirkolorusso.paintlapse.backup

import androidx.test.core.app.ApplicationProvider
import it.mirkolorusso.paintlapse.data.CanvasCorners
import it.mirkolorusso.paintlapse.data.DbTestBase
import it.mirkolorusso.paintlapse.data.PaintingRepository
import it.mirkolorusso.paintlapse.data.PaintingStatus
import it.mirkolorusso.paintlapse.data.PhotoCorrections
import it.mirkolorusso.paintlapse.data.isPending
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.util.zip.ZipFile
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        var renamesLeft = Int.MAX_VALUE
        override fun list() = dir.listFiles().orEmpty().associate { it.name to it.length() }
        var readsLeft = Int.MAX_VALUE
        var onRead: () -> Unit = {}
        override fun read(name: String): InputStream {
            if (readsLeft-- <= 0) throw IOException("cavo staccato")
            onRead()
            return File(dir, name).inputStream()
        }
        override fun write(name: String, content: (OutputStream) -> Unit) {
            if (writesLeft-- <= 0) throw IOException("spazio finito")
            writes++
            File(dir, name).outputStream().use(content)
        }
        override fun delete(name: String) { File(dir, name).delete() }
        override fun rename(from: String, to: String) {
            if (renamesLeft-- <= 0) throw IOException("cavo staccato")
            check(!File(dir, to).exists() && File(dir, from).renameTo(File(dir, to)))
        }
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
        repo.setCorrections(repo.getSessions(id)[2].id, PhotoCorrections(0, 2, 4))
        repo.finishPainting(id)
        return id
    }

    /** Come dopo una disinstallazione: telefono e database vuoti. */
    private fun reinstall() { phone.deleteRecursively(); phone.mkdirs(); chiudiDb(); creaDb() }

    private fun copy(ownId: String = "un'altra") = (runBlocking { manager.inspect(folder, ownId) } as FolderContent.Other).copy

    private fun zips() = folder.dir.listFiles()!!.filter { it.name.endsWith(".zip") }.sortedBy { it.name }

    @Test fun dopoLaReinstallazioneTornaTutto() = runBlocking {
        val old = seed()
        // Diretto sulla tabella: qui si prova la copia, non il salvataggio dei dettagli.
        db.openHelper.writableDatabase.execSQL("UPDATE painting SET purchased_on = 20000, link = 'https://kit.it/1' WHERE id = $old")
        repo.rotatePainting(old)
        val before = repo.getPainting(old)!!
        val bytes = File(phone, "paintings/$old/foto-$old-2.jpg").readBytes()
        manager.backUp(folder, "vecchia")
        reinstall()
        val altro = repo.createPainting("Già iniziato")

        val found = manager.inspect(folder, "nuova") as FolderContent.Other
        assertEquals(RestoreResult(1, 3, 0), manager.restore(folder, found.copy))

        val painting = repo.snapshot().map { it.painting }.single { it.id != altro }
        assertEquals("Girasoli d'estate", painting.title)
        assertEquals(PaintingStatus.FINISHED, painting.status)
        assertEquals(CORNERS, painting.corners)
        assertEquals(java.time.LocalDate.ofEpochDay(20_000), painting.purchasedOn)
        assertEquals("https://kit.it/1", painting.link)
        assertEquals(90, painting.rotation)
        assertEquals(before.startedAt.toEpochMilli(), painting.startedAt.toEpochMilli())
        assertEquals("paintings/${painting.id}/foto-$old-1.jpg", painting.referencePhotoPath)
        val sessions = repo.getSessions(painting.id)
        assertEquals(listOf(false, true, false), sessions.map { it.keepCut })
        assertEquals(listOf(null, null, PhotoCorrections(0, 2, 4)), sessions.map { it.corrections })
        assertTrue(sessions.all { it.isPending && it.aeLocked && !it.awbLocked })
        assertArrayEquals(bytes, File(phone, sessions[1].originalPath).readBytes())
        assertFalse(File(phone, "ripristino").exists())
        // Si prosegue la stessa copia, che ora contiene anche il quadro nuovo.
        manager.backUp(folder, "vecchia")
        assertEquals(2, copy().paintings.size)
    }

    /** Requisito: le copie scritte da ogni versione dell'app si recuperano per intero. Vedi `BackupCompatibilityTest`. */
    @Test fun leCopieDiOgniVersioneSiRecuperano() = runBlocking {
        val assets = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().context.assets
        val versions = assets.list("copie")!!
        assertTrue("mancano le copie di riferimento", versions.isNotEmpty())
        for (version in versions) {
            reinstall()
            folder.dir.deleteRecursively()
            folder.dir.mkdirs()
            File(folder.dir, "vecchia.zip").outputStream().use { out -> assets.open("copie/$version").use { it.copyTo(out) } }

            val found = manager.inspect(folder, "nuova") as FolderContent.Other
            assertEquals(version, RestoreResult(1, found.copy.photoCount, 0), manager.restore(folder, found.copy))
            val (painting, sessions) = repo.snapshot().single()
            val saved = found.copy.paintings.single()
            assertEquals(version, saved.title, painting.title)
            assertEquals(version, saved.photos.map { it.takenAt }, sessions.map { it.takenAt.toEpochMilli() })
            assertEquals(version, saved.photos.map { it.size }, sessions.map { File(phone, it.originalPath).length() })
            assertEquals(version, saved.reference, painting.referencePhotoPath?.substringAfterLast('/'))
            assertEquals(version, saved.rotation, painting.rotation)
            assertEquals(version, saved.photos.map { it.corrections }, sessions.map { it.corrections?.toList() })
            // E da lì in poi la copia continua, nella forma di oggi.
            manager.backUp(folder, found.copy.backupId)
            assertEquals(version, found.copy.photoCount, copy().photoCount)
        }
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

    @Test fun unaCopiaIllegibileNonSiTocca() = runBlocking {
        seed()
        manager.backUp(folder, "id")
        val zip = zips().single()
        zip.writeBytes(zip.readBytes().copyOf(100))
        assertEquals(FolderContent.Unreadable, manager.inspect(folder, "id"))
        assertThrows(ForeignBackupException::class.java) { runBlocking { manager.backUp(folder, "id") } }
        assertEquals(mapOf(zip.name to 100L), folder.list())
    }

    /** Uno zip per quadro, con il titolo nel nome; dentro, le foto con il loro nome, apribili con qualsiasi programma. */
    @Test fun unoZipPerQuadro() = runBlocking {
        val first = seed()
        val second = repo.createPainting("Faro/al tramonto")
        shot(second, 9)
        manager.backUp(folder, "id")
        assertEquals(2, folder.list().size)
        assertTrue(zips()[0].name, zips()[0].name.matches(Regex("""Faro-al-tramonto-\d{8}-\d{6}\.zip""")))
        ZipFile(zips()[1]).use { zip ->
            assertEquals(listOf("indice.json") + (1..3).map { "foto-$first-$it.jpg" }, zip.entries().toList().map { it.name })
            assertArrayEquals(File(phone, "paintings/$first/foto-$first-2.jpg").readBytes(), zip.getInputStream(zip.getEntry("foto-$first-2.jpg")).readBytes())
        }

        // Cambia un quadro solo: l'altro zip non si riscrive.
        val untouched = zips()[1]
        val stamp = untouched.lastModified()
        folder.writes = 0
        shot(second, 10)
        manager.backUp(folder, "id")
        assertEquals(1, folder.writes)
        assertEquals(stamp, untouched.lastModified())
        assertEquals(5, copy().photoCount)
        assertEquals(2, folder.list().size)

        repo.renamePainting(second, "Il faro")
        manager.backUp(folder, "id")
        assertEquals(listOf("Girasoli-d-estate", "Il-faro"), zips().map { it.name.dropLast(20) })
        repo.deletePainting(second)
        manager.backUp(folder, "id")
        assertEquals(listOf("Girasoli-d-estate"), zips().map { it.name.dropLast(20) })
    }

    @Test fun seSiInterrompeRestaValidaLaCopiaDiPrima() = runBlocking {
        val id = seed()
        manager.backUp(folder, "id")
        shot(id, 4)
        folder.writesLeft = 0
        assertThrows(IOException::class.java) { runBlocking { manager.backUp(folder, "id") } }
        assertEquals(3, copy().photoCount)
        // Scritto ma senza il nome definitivo: non conta ancora.
        folder.writesLeft = Int.MAX_VALUE
        folder.renamesLeft = 0
        assertThrows(IOException::class.java) { runBlocking { manager.backUp(folder, "id") } }
        assertEquals(2, folder.list().size)
        assertEquals(3, copy().photoCount)
        folder.renamesLeft = Int.MAX_VALUE
        manager.backUp(folder, "id")
        assertEquals(1, folder.list().size)
        assertEquals(4, copy().photoCount)
    }

    /** Spento tra lo zip nuovo e la cancellazione del vecchio: non si recupera il quadro due volte. */
    @Test fun ilVecchioZipSostituitoNonConta() = runBlocking {
        val id = seed()
        manager.backUp(folder, "id")
        val old = zips().single().let { it.name to it.readBytes() }
        shot(id, 4)
        manager.backUp(folder, "id")
        File(folder.dir, old.first).writeBytes(old.second)
        assertEquals(1, copy().paintings.size)
        assertEquals(4, copy().photoCount)
        manager.backUp(folder, "id")
        assertEquals(1, folder.list().size)
    }

    @Test fun senzaModificheNonRiscriveNiente() = runBlocking {
        seed()
        manager.backUp(folder, "id")
        val writes = folder.writes
        manager.backUp(folder, "id")
        assertEquals(writes, folder.writes)
    }

    /** Un bit cambiato in una foto: quella si scarta, il resto si recupera, e si sa che ne manca una. */
    @Test fun fotoRovinataNellaCopiaSiDiceESiRipristinaIlResto() = runBlocking {
        val old = seed()
        manager.backUp(folder, "vecchia")
        val zip = zips().single()
        val bytes = zip.readBytes()
        val photo = File(phone, "paintings/$old/foto-$old-3.jpg").readBytes()
        val at = (0..bytes.size - photo.size).first { i -> photo.indices.all { bytes[i + it] == photo[it] } }
        bytes[at + 500] = (bytes[at + 500] + 1).toByte()
        zip.writeBytes(bytes)
        reinstall()
        val result = manager.restore(folder, copy())
        assertEquals(RestoreResult(1, 2, 1), result)
        assertFalse(result.complete)
        assertEquals(2, repo.snapshot().single().sessions.size)
    }

    @Test fun troncatoAMetaSiSalvanoLePrimeFoto() = runBlocking {
        seed()
        manager.backUp(folder, "vecchia")
        val zip = zips().single()
        zip.writeBytes(zip.readBytes().copyOf((zip.length() - 800).toInt()))
        reinstall()
        assertEquals(RestoreResult(1, 2, 1), manager.restore(folder, copy()))
        assertEquals(CORNERS, repo.snapshot().single().painting.corners)
    }

    @Test fun unQuadroIllegibileNonNascondeGliAltri() = runBlocking {
        seed()
        shot(repo.createPainting("Faro"), 9)
        manager.backUp(folder, "vecchia")
        zips().first { it.name.startsWith("Faro") }.writeText("rovinato")
        reinstall()
        val result = manager.restore(folder, copy())
        assertEquals(RestoreResult(1, 3, 0, unreadable = 1), result)
        assertFalse(result.complete)
    }

    /** Il file della foto non c'è più sul telefono ma c'è nella copia: riscrivendo lo zip non si perde. */
    @Test fun fotoSparitaDalTelefonoRestaNellaCopia() = runBlocking {
        val id = seed()
        manager.backUp(folder, "id")
        val photo = File(phone, "paintings/$id/foto-$id-2.jpg")
        val bytes = photo.readBytes()
        photo.delete()
        shot(id, 4)
        manager.backUp(folder, "id")
        assertEquals(4, copy().photoCount)
        ZipFile(zips().single()).use { assertArrayEquals(bytes, it.getInputStream(it.getEntry(photo.name)).readBytes()) }
    }

    /** Uno zip modificato apposta non deve poter scrivere fuori dalla cartella dei quadri. */
    @Test fun nomiConPercorsoSiIgnorano() = runBlocking {
        val photo = BackupPhoto("../../fuori.jpg", 3, 1)
        val index = BackupIndex(backupId = "x", writtenAt = 1, paintings = listOf(BackupPainting("T", 1, status = "IN_CORSO", photos = listOf(photo))))
        File(folder.dir, "a.zip").outputStream().use { writeArchive(it, index) { _, out -> out.write(byteArrayOf(1, 2, 3)) } }
        assertEquals(RestoreResult(1, 0, 1), manager.restore(folder, copy()))
        assertFalse(base.walk().any { it.name == "fuori.jpg" })
    }

    /** Un quadro che sul telefono ha perso una foto non è più uguale alla copia: torna intero, accanto all'altro. */
    @Test fun recuperareUnQuadroCambiatoNonRompeLaCopia() = runBlocking {
        val id = seed()
        manager.backUp(folder, "id")
        val before = copy()
        repo.deleteSession(repo.getSessions(id).last().id)
        manager.restore(folder, before)
        manager.backUp(folder, "id")
        assertEquals(5, copy().photoCount)
        reinstall()
        assertEquals(RestoreResult(2, 5, 0), manager.restore(folder, copy()))
        assertTrue(repo.snapshot().flatMap { it.sessions }.all { File(phone, it.originalPath).isFile })
    }

    @Test fun recuperareDueVolteNonFaDoppioni() = runBlocking {
        seed()
        repo.createPainting("Senza foto")
        manager.backUp(folder, "vecchia")
        reinstall()
        repeat(2) { assertEquals(RestoreResult(2, 3, 0), manager.restore(folder, copy())) }
        assertEquals(listOf(0, 3), repo.snapshot().map { it.sessions.size }.sorted())
    }

    @Test fun quadroConUnFilePersoSiRecupera() = runBlocking {
        val id = seed()
        manager.backUp(folder, "vecchia")
        assertTrue(File(phone, repo.getSessions(id).last().originalPath).delete())
        manager.restore(folder, copy())
        assertEquals(2, repo.snapshot().size)
    }

    @Test fun interrottoAMetaRiprendeDaDoveEra() = runBlocking {
        seed()
        val second = repo.createPainting("Mare")
        shot(second, 4)
        manager.backUp(folder, "vecchia")
        val copy = copy()
        reinstall()
        folder.readsLeft = 1
        assertThrows(IOException::class.java) { runBlocking { manager.restore(folder, copy) } }
        val first = repo.snapshot().single()
        assertTrue("il quadro già recuperato è intero", first.sessions.isNotEmpty() && first.sessions.all { File(phone, it.originalPath).isFile })
        folder.readsLeft = Int.MAX_VALUE
        assertEquals(RestoreResult(2, 4, 0), manager.restore(folder, copy))
        assertEquals(listOf("Girasoli d'estate", "Mare"), repo.snapshot().map { it.painting.title }.sorted())
    }

    /** Lo spazio in più richiesto è quello di un quadro, non di tutta la copia. */
    @Test fun nellAppoggioCeUnQuadroAllaVolta() = runBlocking {
        val photos = (1..3).associate { n -> repo.createPainting("Quadro $n").let { id -> shot(id, n); id to n } }
        manager.backUp(folder, "vecchia")
        val copy = copy()
        reinstall()
        val staged = mutableListOf<Int>()
        folder.onRead = { staged += File(phone, "ripristino").walk().count(File::isFile) }
        manager.restore(folder, copy)
        assertEquals("prima di leggere ogni quadro l'appoggio è vuoto", List(photos.size) { 0 }, staged)
    }

    @Test fun ripristinoFallitoNonLasciaQuadriAMeta() = runBlocking {
        seed()
        manager.backUp(folder, "vecchia")
        val copy = copy()
        reinstall()
        // Un file al posto della cartella dei quadri: le foto non si possono spostare.
        File(phone, "paintings").writeText("intralcio")
        assertThrows(IOException::class.java) { runBlocking { manager.restore(folder, copy) } }
        assertTrue(repo.snapshot().isEmpty())
    }
}
