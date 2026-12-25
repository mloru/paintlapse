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
import it.mirkolorusso.paintlapse.data.canKeepCut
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

    /** Seconda foto del set con il lato destro della tela fuori dall'inquadratura (manca circa il 4%). */
    private fun addCut(index: Int): Long {
        val whole = Imgcodecs.imread(PhotoSet.painting()[1].path)
        val file = File(app.cacheDir, "tagliata.jpg")
        Imgcodecs.imwrite(file.path, whole.submat(0, whole.rows(), 0, 1330))
        return add(file, index).also { file.delete() }
    }

    /** Le foto intere non devono mai finire tra quelle tagliate per un errore di pochi pixel sui bordi. */
    @Test
    fun soloLaFotoTagliataDelSetVieneEsclusa() {
        PhotoSet.painting().forEachIndexed { i, photo -> add(photo, i) }
        process()
        val excluded = sessions().withIndex().filter { it.value.alignmentStatus != AlignmentStatus.ALIGNED }
        assertEquals("quote: ${excluded.map { it.value.visibleShare }}", listOf(16), excluded.map { it.index })
        assertTrue(excluded.single().value.canKeepCut)
    }

    /** Prima foto col telefono in verticale, un'altra coricata: si allinea lo stesso, quindi nel video è dritta come le altre. */
    @Test
    fun fotoConIlTelefonoGiratoSiAllinea() {
        val set = PhotoSet.painting()
        add(set[0], 0)
        assertTrue(OpenCv.available) // carica la libreria prima di usarla qui
        val turned = org.opencv.core.Mat()
        org.opencv.core.Core.rotate(Imgcodecs.imread(set[1].path), turned, org.opencv.core.Core.ROTATE_90_CLOCKWISE)
        val file = File(app.cacheDir, "girata.jpg")
        Imgcodecs.imwrite(file.path, turned)
        add(file, 1).also { file.delete() }
        process()
        assertTrue(sessions().map { it.alignmentStatus }.toString(), sessions().all { it.alignmentStatus == AlignmentStatus.ALIGNED })
    }

    /** Eliminata la prima foto, le altre si riallineano alla seconda e sul disco non restano file orfani. */
    @Test
    fun eliminandoIlRiferimentoSiRiparteDallaFotoSuccessiva() {
        PhotoSet.painting().take(3).forEachIndexed { i, photo -> add(photo, i) }
        process()
        val before = sessions()
        runBlocking { repository.deleteSession(before[0].id) }
        assertTrue(sessions().all { it.alignmentStatus == AlignmentStatus.PENDING })
        process()

        val after = sessions()
        assertEquals(before.drop(1).map { it.id }, after.map { it.id })
        assertTrue(after.all { it.alignmentStatus == AlignmentStatus.ALIGNED })
        val painting = runBlocking { repository.getPainting(after[0].paintingId) }!!
        assertEquals(after[0].originalPath, painting.referencePhotoPath)
        before.forEach { assertTrue(!File(app.filesDir, it.alignedPath!!).exists()) }
        assertTrue(!File(app.filesDir, before[0].originalPath).exists())
    }

    /** Eliminata mentre veniva elaborata: il risultato arrivato tardi si butta. */
    @Test
    fun laFotoEliminataDuranteLElaborazioneNonTorna() = runBlocking {
        add(PhotoSet.painting()[0], 0)
        process()
        val session = sessions().single()
        val corners = repository.getPainting(session.paintingId)!!.corners!!
        val second = add(PhotoSet.painting()[1], 1)
        val stale = sessions().first { it.id == second }
        repository.deleteSession(second)
        assertTrue(!repository.setAligned(stale, corners, "x.jpg", 1.0))
        repository.setCanvas(session.paintingId, stale.originalPath, corners)
        assertEquals(session.originalPath, repository.getPainting(session.paintingId)!!.referencePhotoPath)
    }

    private fun sessions() = runBlocking { repository.getSessions(db.seededId) }
    private fun process() = runBlocking { processor.processPending() }

    /** Il criterio di completamento della feature 2. */
    @Test
    fun setDiProvaSottoIDuePixel() {
        // La 17 ha la tela tagliata a sinistra: qui si misura l'allineamento, quindi si tengono tutte.
        PhotoSet.painting().forEachIndexed { i, photo -> add(photo, i).also { runBlocking { repository.keepCut(it) } } }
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

    /** Difetto visto sul Pixel: la barra del cavalletto finiva dentro la tela. Posizioni controllate a occhio sulle foto. */
    @Test
    fun bordoBassoSullaTelaENonSulCavalletto() {
        val photos = PhotoSet.painting()
        for ((index, bottomLeft, bottomRight) in listOf(Triple(9, 0.6712, 0.6763), Triple(8, 0.6645, 0.6697))) {
            val corners = CanvasDetector.detect(Imgcodecs.imread(photos[index].path))!!
            assertEquals("foto ${index + 1}, a sinistra", bottomLeft, corners.bottomLeftY, 0.006)
            assertEquals("foto ${index + 1}, a destra", bottomRight, corners.bottomRightY, 0.006)
        }
    }

    /** Difetto visto sul Pixel: una riga scura dove la parte mancante si completa con il fotogramma precedente. */
    @Test
    fun fotoTagliataEsclusaFinoAllaSceltaEPoiCompletataSenzaRighe() {
        val photos = PhotoSet.painting()
        add(photos[0], 0)
        addCut(1)
        process()

        // Da sola resta fuori dal video: il pezzo mancante, preso da una foto vecchia, potrebbe essere sbagliato.
        val excluded = sessions()[1]
        assertTrue(excluded.canKeepCut)
        assertTrue("quota visibile ${excluded.visibleShare}", excluded.visibleShare!! in 0.93..0.985)

        runBlocking { repository.keepCut(excluded.id) }
        process()
        val done = sessions()
        assertEquals(List(2) { AlignmentStatus.ALIGNED }, done.map { it.alignmentStatus })

        val (before, after) = done.map { Imgcodecs.imread(File(app.filesDir, it.alignedPath!!).path, Imgcodecs.IMREAD_GRAYSCALE) }
        val from = before.cols() * 85 / 100
        val darkRows = (0 until before.rows()).count { y ->
            (from until before.cols()).any { x -> before.get(y, x)[0] - after.get(y, x)[0] > 60 }
        }
        assertTrue("righe con pixel scuri: $darkRows su ${before.rows()}", darkRows < before.rows() / 50)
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
