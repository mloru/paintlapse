package it.mirkolorusso.paintlapse.video

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import it.mirkolorusso.paintlapse.align.OpenCv
import it.mirkolorusso.paintlapse.align.withMats
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.imgcodecs.Imgcodecs

/** Quadri disegnati: un velo chiaro che va e viene sparisce, la pittura nuova resta. */
class GlareRemoverTest {
    private val dir = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "prova-riflessi")
    private val area = Rect(200, 200, 400, 300)

    @Before
    @After
    fun pulisci() {
        dir.deleteRecursively()
        assertTrue(OpenCv.available)
    }

    private fun save(image: Mat, i: Int) = File(dir.apply { mkdirs() }, "f$i.png").also { Imgcodecs.imwrite(it.path, image) }

    /** Un velo bianco al 25% su [area]. */
    private fun veil(image: Mat) = image.submat(area).let { Core.addWeighted(it, 0.75, Mat(it.size(), it.type(), Scalar.all(255.0)), 0.25, 0.0, it) }

    private fun far(file: File, wanted: Mat): Double = withMats {
        val d = mat()
        Core.absdiff(own(Imgcodecs.imread(file.path)).submat(area), wanted.submat(area), d)
        Core.mean(d).`val`.take(3).average()
    }

    @Test
    fun ilVeloInMezzoSparisce() {
        // Dalla quarta alla sesta la tela è la stessa.
        val shots = listOf(1, 2, 4, 4, 4, 6)
        val frames = shots.mapIndexed { i, shot -> save(drawnCanvas(shot).also { if (i == 3) veil(it) }, i) }
        val clean = GlareRemover(File(dir, "uscita")).clean(frames)
        val wanted = drawnCanvas(4)
        assertTrue("il velo si vedeva: ${far(frames[3], wanted)}", far(frames[3], wanted) > 15)
        // Qualcosa resta sulle caselle quasi bianche, dove un velo bianco non si vede.
        assertTrue("resta ${far(clean[3], wanted)}", far(clean[3], wanted) < 6)
        for (i in frames.indices - 3) assertEquals("foto ${i + 1}", frames[i], clean[i])
    }

    /** Senza una foto dopo non c'è la prova: potrebbe essere una mano di pittura più chiara. */
    @Test
    fun nellUltimaFotoNonSiTocca() {
        val frames = listOf(4, 4, 4, 4).mapIndexed { i, shot -> save(drawnCanvas(shot).also { if (i == 3) veil(it) }, i) }
        assertEquals(frames, GlareRemover(File(dir, "uscita")).clean(frames))
    }

    /** Ogni casella cambia una volta sola e poi resta: niente da togliere, nemmeno se la pittura è più chiara di prima. */
    @Test
    fun laPitturaNuovaResta() {
        val frames = (1..SHOTS).map { save(drawnCanvas(it), it) }
        assertEquals(frames, GlareRemover(File(dir, "uscita")).clean(frames))
    }
}
