package it.mirkolorusso.paintlapse.align

import android.content.Context
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import it.mirkolorusso.paintlapse.PaintLapseApp
import it.mirkolorusso.paintlapse.ResetAppDatabaseRule
import it.mirkolorusso.paintlapse.data.AlignmentStatus
import it.mirkolorusso.paintlapse.data.CanvasCorners
import it.mirkolorusso.paintlapse.data.alignmentStatus
import java.io.File
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.opencv.imgcodecs.Imgcodecs

/** Tutta la catena con le foto vere: database, file, OpenCV. */
@RunWith(AndroidJUnit4::class)
class AlignmentProcessorTest {
    @get:Rule
    val db = ResetAppDatabaseRule(seedTitle = "Maialino")

    private val app get() = ApplicationProvider.getApplicationContext<Context>() as PaintLapseApp
    private val repository get() = app.container.paintingRepository
    private val attempts get() = AttemptCounter(app)
    private val processor get() = app.container.alignmentProcessor

    @Before
    fun azzeraTentativi() {
        app.getSharedPreferences(AttemptCounter.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun add(photo: File, index: Int): Long {
        val path = "paintings/${db.seededId}/$index.jpg"
        photo.copyTo(File(app.filesDir, path).also { it.parentFile!!.mkdirs() })
        return runBlocking {
            repository.addSession(db.seededId, path, aeLocked = true, awbLocked = true, takenAt = Instant.ofEpochSecond(1_000L + index))
        }
    }

    private fun sessions() = runBlocking { repository.getSessions(db.seededId) }
    private fun process() = runBlocking { processor.processPending() }

    /** Il criterio di completamento della feature 2. */
    @Test
    fun setDiProvaSottoIDuePixel() {
        PhotoSet.painting().forEachIndexed { i, photo -> add(photo, i) }
        process()

        val done = sessions()
        assertEquals(List(done.size) { AlignmentStatus.ALIGNED }, done.map { it.alignmentStatus })
        val frames = done.map { Imgcodecs.imread(File(app.filesDir, it.alignedPath!!).path) }
        assertEquals(1, frames.map { it.size().toString() }.distinct().size)
        assertEquals(FRAME_HEIGHT, frames[0].rows())
        val residuals = frames.zipWithNext { a, b -> residual(a, b) }
        residuals.forEachIndexed { i, r -> Log.i("Residuo", "${i + 1}-${i + 2} mediana %.2f p95 %.2f su ${r.samples}".format(r.median, r.p95)) }
        residuals.forEachIndexed { i, r -> assertTrue("coppia ${i + 1}: $r", r.p95 < 2.0 && r.samples > 60) }
    }

    @Test
    fun fotoSenzaTelaRifiutataELeAltreProseguono() {
        val photos = PhotoSet.painting()
        add(photos[0], 0)
        add(PhotoSet.other(), 1)
        add(photos[1], 2)
        process()
        assertEquals(listOf(AlignmentStatus.ALIGNED, AlignmentStatus.FAILED, AlignmentStatus.ALIGNED), sessions().map { it.alignmentStatus })
    }

    @Test
    fun telaNonTrovataPoiTrovataNelloScattoDopo() {
        add(PhotoSet.other(), 0)
        process()
        assertEquals(AlignmentStatus.FAILED, sessions().single().alignmentStatus)
        assertNull(runBlocking { repository.getPainting(db.seededId) }!!.corners)

        add(PhotoSet.painting()[0], 1)
        process()
        val painting = runBlocking { repository.getPainting(db.seededId) }!!
        assertNotNull(painting.corners)
        assertEquals("paintings/${db.seededId}/1.jpg", painting.referencePhotoPath)
        assertEquals(listOf(AlignmentStatus.FAILED, AlignmentStatus.ALIGNED), sessions().map { it.alignmentStatus })
    }

    @Test
    fun correggereIBordiRifaTuttoECancellaIVecchiFotogrammi() {
        PhotoSet.painting().take(2).forEachIndexed { i, photo -> add(photo, i) }
        process()
        val before = sessions().map { it.alignedPath!! }
        val painting = runBlocking { repository.getPainting(db.seededId) }!!
        val moved = painting.corners!!.copy(topLeftX = painting.corners!!.topLeftX + 0.02)
        runBlocking { repository.setCanvas(db.seededId, painting.referencePhotoPath!!, moved) }
        assertEquals(List(2) { AlignmentStatus.PENDING }, sessions().map { it.alignmentStatus })
        before.forEach { assertFalse(File(app.filesDir, it).exists()) }

        process()
        sessions().zip(before).forEach { (session, old) ->
            assertNotEquals(old, session.alignedPath)
            assertTrue(File(app.filesDir, session.alignedPath!!).exists())
            assertTrue(File(app.filesDir, session.originalPath).exists())
        }
    }

    /** Un crash nativo lascia il tentativo aperto: dopo tre non si riprova più, altrimenti l'app si chiuderebbe a ogni avvio. */
    @Test
    fun dopoTreTentativiInterrottiSiArrende() {
        val id = add(PhotoSet.painting()[0], 0)
        repeat(3) { assertTrue(attempts.begin(id)) }
        process()
        assertEquals(AlignmentStatus.FAILED, sessions().single().alignmentStatus)
    }

    @Test
    fun fotogrammaConBordiVecchiNonSiRegistra() = runBlocking {
        val id = repository.addSession(db.seededId, "x.jpg", aeLocked = true, awbLocked = true)
        val session = repository.getSessions(db.seededId).single { it.id == id }
        val old = CanvasCorners(0.0, 0.0, 1.0, 0.0, 1.0, 1.0, 0.0, 1.0)
        repository.setCanvas(db.seededId, "x.jpg", old.copy(topLeftX = 0.1))
        assertFalse(repository.setAligned(session, old, "y.jpg", 1.0))
        assertNull(repository.getSessions(db.seededId).single().alignedPath)
    }

    @Test
    fun fotoMancanteNonBlocca() {
        val id = runBlocking { repository.addSession(db.seededId, "paintings/manca.jpg", aeLocked = true, awbLocked = true) }
        process()
        assertEquals(AlignmentStatus.FAILED, sessions().single { it.id == id }.alignmentStatus)
    }
}
