package it.mirkolorusso.paintlapse.photo

import android.content.Context
import android.database.sqlite.SQLiteFullException
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.ExifInterface
import androidx.camera.core.ImageCapture
import androidx.test.core.app.ApplicationProvider
import it.mirkolorusso.paintlapse.data.DbTestBase
import it.mirkolorusso.paintlapse.data.PaintingRepository
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** Immagini sintetiche: il quadrante in alto a sinistra è rosso, il resto blu. Cartelle temporanee, DB in memoria. */
class ShotSaverTest : DbTestBase() {
    private lateinit var root: File
    private lateinit var filesDir: File
    private lateinit var cacheDir: File
    private lateinit var saver: ShotSaver
    private lateinit var repo: PaintingRepository
    private val job = Job()
    private val takenAt = Instant.parse("2026-12-21T14:30:05.123Z")

    @Before
    fun preparaCartelle() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        root = File(context.cacheDir, "shotsaver-test-${UUID.randomUUID()}").apply { mkdirs() }
        filesDir = File(root, "files").apply { mkdirs() }
        cacheDir = File(root, "cache").apply { mkdirs() }
        repo = PaintingRepository(db, Clock.fixed(takenAt, ZoneOffset.UTC))
        saver = ShotSaver(filesDir, cacheDir, repo, CoroutineScope(job))
    }

    @After
    fun pulisci() {
        job.cancel()
        root.deleteRecursively()
    }

    /** JPEG [w]x[h] con quadrante rosso in alto a sinistra e l'EXIF orientation indicato. */
    private fun jpeg(w: Int, h: Int, orientation: Int = ExifInterface.ORIENTATION_NORMAL): File {
        val file = File(cacheDir, "sorgente-${UUID.randomUUID()}.jpg")
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(Color.BLUE)
            drawRect(0f, 0f, w / 2f, h / 2f, Paint().apply { color = Color.RED })
        }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        bitmap.recycle()
        ExifInterface(file.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
            saveAttributes()
        }
        return file
    }

    private fun savedFiles(): List<File> = File(filesDir, ShotFiles.ROOT_DIR).walkTopDown().filter { it.isFile }.toList()

    private fun isRed(p: Int) = Color.red(p) > 200 && Color.blue(p) < 80
    private fun isBlue(p: Int) = Color.blue(p) > 200 && Color.red(p) < 80

    @Test
    fun fotoRuotata_diventa1500x2000_ruotataDiritta_senzaTmp_conSessioneERiferimento() = runBlocking {
        val id = repo.createPainting("Girasoli")
        // Sensore 4080x3060 (orizzontale) con EXIF 6 = telefono in verticale: va mostrata 3060x4080.
        val source = jpeg(4080, 3060, ExifInterface.ORIENTATION_ROTATE_90)

        val sessionId = saver.saveFromFile(source, id, takenAt, ExposureLock())

        val path = "paintings/$id/20261221-143005-123.jpg"
        val file = File(filesDir, path)
        assertTrue(file.isFile)
        assertEquals(listOf(file), savedFiles()) // nessun .tmp, nessun altro file
        assertTrue("la sorgente non va toccata", source.isFile)

        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, opts)
        assertEquals(1500, opts.outWidth)
        assertEquals(2000, opts.outHeight)

        val bmp = BitmapFactory.decodeFile(file.path)!!
        // Il rosso (alto a sinistra nel sensore) dopo la rotazione di 90° in senso orario sta in alto a destra.
        assertTrue("alto a destra rosso", isRed(bmp.getPixel(1125, 500)))
        assertTrue("alto a sinistra blu", isBlue(bmp.getPixel(375, 500)))
        assertTrue("basso a destra blu", isBlue(bmp.getPixel(1125, 1500)))
        bmp.recycle()

        // Il framework dà «0» (non null) per «orientamento non indicato»: conta che non chieda alcuna rotazione.
        val orientation = ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        assertTrue("nessuna rotazione da reinterpretare", orientation == ExifInterface.ORIENTATION_UNDEFINED || orientation == ExifInterface.ORIENTATION_NORMAL)

        val session = repo.lastSession(id)!!
        assertEquals(sessionId, session.id)
        assertEquals(path, session.originalPath)
        assertEquals(takenAt, session.takenAt)
        assertFalse(session.aeLocked)
        assertFalse(session.awbLocked)
        assertEquals(path, repo.getPainting(id)!!.referencePhotoPath)
    }

    @Test
    fun fotoOrizzontale_senzaRotazione_resta2000x1500() = runBlocking {
        val id = repo.createPainting("A")
        saver.saveFromFile(jpeg(4000, 3000), id, takenAt, ExposureLock())
        val bmp = BitmapFactory.decodeFile(savedFiles().single().path)!!
        assertEquals(2000, bmp.width)
        assertEquals(1500, bmp.height)
        assertTrue("alto a sinistra rosso", isRed(bmp.getPixel(500, 375)))
        assertTrue("alto a destra blu", isBlue(bmp.getPixel(1500, 375)))
        bmp.recycle()
    }

    @Test
    fun secondoScatto_nonCambiaIlRiferimento() = runBlocking {
        val id = repo.createPainting("A")
        val first = saver.saveFromFile(jpeg(1000, 800), id, takenAt, ExposureLock())
        val second = saver.saveFromFile(jpeg(1000, 800), id, takenAt.plusSeconds(60), ExposureLock(ae = true, awb = true))
        assertTrue(second > first)
        assertEquals("paintings/$id/20261221-143005-123.jpg", repo.getPainting(id)!!.referencePhotoPath)
        assertEquals("paintings/$id/20261221-143105-123.jpg", repo.lastSession(id)!!.originalPath)
        assertTrue(repo.lastSession(id)!!.aeLocked)
        assertEquals(2, savedFiles().size)
    }

    @Test
    fun immaginePiccola_nonVieneIngrandita() = runBlocking {
        val id = repo.createPainting("A")
        saver.saveFromFile(jpeg(800, 600), id, takenAt, ExposureLock())
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(savedFiles().single().path, opts)
        assertEquals(800, opts.outWidth)
        assertEquals(600, opts.outHeight)
    }

    @Test
    fun quadroInesistente_dannoMappatoENessunFile() = runBlocking {
        try {
            saver.saveFromFile(jpeg(800, 600), 999, takenAt, ExposureLock())
            fail("doveva fallire")
        } catch (e: ShotException) {
            assertEquals(ShotError.PaintingMissing, e.error)
        }
        assertTrue(savedFiles().isEmpty())
    }

    @Test
    fun immagineIllegibile_dannoMappatoENessunFile() = runBlocking {
        val id = repo.createPainting("A")
        val garbage = File(cacheDir, "rotto.jpg").apply { writeText("non sono un jpeg") }
        try {
            saver.saveFromFile(garbage, id, takenAt, ExposureLock())
            fail("doveva fallire")
        } catch (e: ShotException) {
            assertEquals(ShotError.SaveFailed, e.error)
        }
        assertTrue(savedFiles().isEmpty())
        assertEquals(null, repo.lastSession(id))
        assertEquals(null, repo.getPainting(id)!!.referencePhotoPath)
    }

    @Test
    fun databaseFallitoDopoIlRename_ilFileVieneCancellato() = runBlocking {
        val id = repo.createPainting("A")
        val failing = ShotSaver(filesDir, cacheDir, repo, CoroutineScope(job), recordSession = { _, _, _, _, _ -> throw IllegalStateException("db rotto") })
        try {
            failing.saveFromFile(jpeg(800, 600), id, takenAt, ExposureLock())
            fail("doveva fallire")
        } catch (e: IllegalStateException) {
            assertEquals("db rotto", e.message)
        }
        assertTrue("nessuna foto senza sessione", savedFiles().isEmpty())
        assertEquals(null, repo.lastSession(id))
    }

    @Test
    fun databasePienoConPocoSpazio_siRispondeLowStorage() = runBlocking {
        val id = repo.createPainting("A")
        var free = Long.MAX_VALUE
        val failing = ShotSaver(
            filesDir, cacheDir, repo, CoroutineScope(job),
            usableSpace = { free },
            recordSession = { _, _, _, _, _ -> free = MIN_FREE_BYTES - 1; throw SQLiteFullException("database or disk is full") },
        )
        try {
            failing.saveFromFile(jpeg(800, 600), id, takenAt, ExposureLock())
            fail("doveva fallire")
        } catch (e: ShotException) {
            assertEquals(ShotError.LowStorage, e.error)
        }
        assertTrue(savedFiles().isEmpty())
    }

    @Test
    fun pocoSpazio_siRifiutaDiScattareENonLasciaNulla() = runBlocking {
        val id = repo.createPainting("A")
        val poorSaver = ShotSaver(filesDir, cacheDir, repo, CoroutineScope(job), usableSpace = { MIN_FREE_BYTES - 1 })
        val job = poorSaver.captureAndSave(ImageCapture.Builder().build(), id, NoExposureLock)
        try {
            job.await()
            fail("doveva fallire")
        } catch (e: ShotException) {
            assertEquals(ShotError.LowStorage, e.error)
        }
        assertTrue(savedFiles().isEmpty())
        assertTrue(File(cacheDir, ShotFiles.CACHE_DIR).listFiles().orEmpty().isEmpty())
    }

    /** Registra l'ordine delle chiamate; [lockThrows] simula un blocco che esplode. */
    private class RecordingExposure(private val lockThrows: Boolean = false) : ShotExposure {
        val calls = java.util.Collections.synchronizedList(mutableListOf<String>())
        override suspend fun lock() {
            calls += "lock"
            if (lockThrows) throw IllegalStateException("blocco esploso")
        }
        override suspend fun result(): ExposureLock = ExposureLock(ae = true, awb = true).also { calls += "result" }
        override suspend fun unlock() { calls += "unlock" }
    }

    @Test
    fun scattoFallito_sbloccaComunque() = runBlocking {
        val id = repo.createPainting("A")
        val exposure = RecordingExposure()
        // ImageCapture non collegata a nessuna camera: takePicture fallisce, ma lock e unlock devono essere stati chiamati.
        val job = saver.captureAndSave(ImageCapture.Builder().build(), id, exposure)
        try {
            job.await()
            fail("doveva fallire")
        } catch (e: ShotException) {
            assertTrue(e.error == ShotError.CaptureFailed || e.error == ShotError.CameraClosed)
        }
        assertEquals(listOf("lock", "unlock"), exposure.calls.toList())
        assertTrue(savedFiles().isEmpty())
    }

    @Test
    fun bloccoCheEsplode_siScattaLoStessoESiSblocca() = runBlocking {
        val id = repo.createPainting("A")
        val exposure = RecordingExposure(lockThrows = true)
        val job = saver.captureAndSave(ImageCapture.Builder().build(), id, exposure)
        try {
            job.await()
            fail("doveva fallire")
        } catch (e: ShotException) {
            // L'errore è quello dello scatto (camera non collegata), non quello del blocco.
            assertTrue(e.error == ShotError.CaptureFailed || e.error == ShotError.CameraClosed)
        }
        assertEquals(listOf("lock", "unlock"), exposure.calls.toList())
    }

    @Test
    fun pulizia_togliTemporaneiVecchiENonLeFoto() = runBlocking {
        val id = repo.createPainting("A")
        saver.saveFromFile(jpeg(800, 600), id, takenAt, ExposureLock())
        val dir = File(filesDir, "paintings/$id")
        val vecchio = File(dir, "vecchio.jpg.tmp").apply { writeText("x"); setLastModified(System.currentTimeMillis() - 3_600_000) }
        val recente = File(dir, "recente.jpg.tmp").apply { writeText("x") }
        val cache = File(cacheDir, ShotFiles.CACHE_DIR).apply { mkdirs() }
        val inCache = File(cache, "a.jpg").apply { writeText("x"); setLastModified(System.currentTimeMillis() - 3_600_000) }
        val inCacheRecente = File(cache, "b.jpg").apply { writeText("x") }

        saver.cleanUp()

        assertFalse(vecchio.exists())
        assertTrue("potrebbe essere un salvataggio in corso", recente.exists())
        assertFalse(inCache.exists())
        assertTrue("potrebbe essere uno scatto in corso", inCacheRecente.exists())
        assertNotNull(savedFiles().single { it.extension == "jpg" })
    }
}
