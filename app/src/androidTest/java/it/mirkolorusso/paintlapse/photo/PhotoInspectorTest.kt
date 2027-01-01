package it.mirkolorusso.paintlapse.photo

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import it.mirkolorusso.paintlapse.PaintLapseApp
import it.mirkolorusso.paintlapse.ResetAppDatabaseRule
import it.mirkolorusso.paintlapse.align.MatScope
import it.mirkolorusso.paintlapse.align.OpenCv
import it.mirkolorusso.paintlapse.align.PhotoSet
import it.mirkolorusso.paintlapse.align.withMats
import it.mirkolorusso.paintlapse.data.CanvasCorners
import java.io.File
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc

/** Con foto vere: quelle buone non devono far comparire niente, o gli avvisi diventano un fastidio. */
class PhotoInspectorTest {
    @get:Rule
    val db = ResetAppDatabaseRule(seedTitle = "Maiale")

    private val app get() = ApplicationProvider.getApplicationContext<Context>() as PaintLapseApp

    /** La libreria si carica alla prima richiesta: qui si rovinano le foto prima che lo faccia l'app. */
    @Before
    fun caricaOpenCv() = assertTrue(OpenCv.available)

    private fun problems(photos: List<File>, corners: CanvasCorners? = null, spoil: (Int, File) -> Unit = { _, _ -> }): List<PhotoProblem?> = runBlocking {
        val repository = app.container.paintingRepository
        photos.forEachIndexed { i, photo ->
            val path = "paintings/${db.seededId}/$i.jpg"
            val copy = photo.copyTo(File(app.filesDir, path).also { it.parentFile!!.mkdirs() })
            spoil(i, copy)
            repository.addSession(db.seededId, path, aeLocked = true, awbLocked = true, takenAt = Instant.ofEpochSecond(1_780_000_000L + i * 86_400))
        }
        corners?.let { repository.setCanvas(db.seededId, "paintings/${db.seededId}/0.jpg", it) }
        app.container.alignmentProcessor.processPending()
        repository.getSessions(db.seededId).map { app.container.photoInspector.inspect(db.seededId, it.id) }
    }

    /** Nella settima foto il lato destro è molto più scuro. */
    @Test
    fun segnalaSoloLaFotoConUnLatoInOmbra() {
        assertEquals(List(8) { if (it == 6) PhotoProblem.UNEVEN else null }, problems(PhotoSet.finished()))
    }

    @Test
    fun segnalaLeFotoSfocateEQuelleMosse() {
        val first = PhotoSet.finished().first()
        val found = problems(listOf(first, first, first, first)) { i, file ->
            if (i == 1) blur(file)
            if (i == 2) shake(file, Size(9.0, 1.0))
            if (i == 3) shake(file, Size(1.0, 9.0))
        }
        assertEquals(listOf(null, PhotoProblem.BLURRED, PhotoProblem.BLURRED, PhotoProblem.BLURRED), found)
    }

    /** Sulla prima foto non c'è niente con cui confrontare: si guarda solo lei. */
    @Test
    fun segnalaLaPrimaFotoConLaLuceDaUnLato() {
        val found = problems(listOf(PhotoSet.cat().first())) { _, file ->
            edit(file) { image ->
                val ramp = own(Mat(1, 2, CvType.CV_32FC3))
                ramp.put(0, 0, floatArrayOf(1f, 1f, 1f, 0.35f, 0.35f, 0.35f))
                Imgproc.resize(ramp, ramp, image.size(), 0.0, 0.0, Imgproc.INTER_LINEAR)
                image.convertTo(image, CvType.CV_32FC3)
                Core.multiply(image, ramp, image)
                image.convertTo(image, CvType.CV_8UC3)
            }
        }
        assertEquals(listOf(PhotoProblem.UNEVEN), found)
    }

    /** Chi comincia a metà quadro: i colori scuri non sono ombre. */
    @Test
    fun laPrimaFotoDiUnQuadroGiaCominciatoNonSiGiudica() {
        val corners = CanvasCorners(0.0, 0.202, 0.95, 0.202, 0.95, 0.754, 0.033, 0.79) // tela tagliata a sinistra: da soli non si trovano
        assertEquals(listOf(null), problems(listOf(PhotoSet.alreadyStarted()), corners))
        assertNotNull(runBlocking { app.container.paintingRepository.getSessions(db.seededId).single().alignedPath })
    }

    @Test
    fun leFotoDelGattoVannoBene() {
        assertEquals(listOf(null, null), problems(PhotoSet.cat()))
    }

    /** La prima foto fa da riferimento a tutte: rifatta quella, la nuova prende anche quel ruolo. */
    @Test
    fun rifattaLaPrimaFotoLaNuovaDiventaIlRiferimento() = runBlocking {
        val first = PhotoSet.finished().first()
        problems(listOf(first, first)) { i, file -> if (i == 0) blur(file) }
        val repository = app.container.paintingRepository
        val (old, new) = repository.getSessions(db.seededId)

        app.container.replacePhoto(old.id, new.id).join()
        app.container.alignmentProcessor.processPending()

        val left = repository.getSessions(db.seededId).single()
        assertEquals(new.id, left.id)
        assertNotNull(left.alignedPath)
        assertEquals(new.originalPath, repository.getPainting(db.seededId)!!.referencePhotoPath)
    }

    /** Se la nuova non si allinea, quella mossa è meglio di niente. */
    @Test
    fun seLaNuovaNonSiAllineaRestaLaVecchia() = runBlocking {
        problems(listOf(PhotoSet.finished().first(), PhotoSet.finished()[1], PhotoSet.other()))
        val repository = app.container.paintingRepository
        val (_, old, new) = repository.getSessions(db.seededId)
        assertNull(new.alignedPath)

        app.container.replacePhoto(old.id, new.id).join()

        assertEquals(3, repository.getSessions(db.seededId).size)
    }

    private fun blur(file: File) = edit(file) { Imgproc.GaussianBlur(it, it, Size(0.0, 0.0), 2.0) }

    private fun shake(file: File, size: Size) = edit(file) { Imgproc.blur(it, it, size) }

    private fun edit(file: File, change: MatScope.(Mat) -> Unit) = withMats {
        val image = own(Imgcodecs.imread(file.path))
        change(image)
        Imgcodecs.imwrite(file.path, image)
        Unit
    }
}
