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
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc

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

    /** Un velo bianco su [area]. */
    private fun veil(image: Mat, white: Double = 0.25) =
        image.submat(area).let { Core.addWeighted(it, 1 - white, Mat(it.size(), it.type(), Scalar.all(255.0)), white, 0.0, it) }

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

    /** Anche all'inizio e alla fine: una zona dipinta non sbiadisce verso il bianco. */
    @Test
    fun ancheNellaPrimaENellUltimaFoto() {
        for (veiled in listOf(0, 3)) {
            val frames = listOf(4, 4, 4, 4).mapIndexed { i, shot -> save(drawnCanvas(shot).also { if (i == veiled) veil(it) }, i) }
            val clean = GlareRemover(File(dir, "uscita$veiled")).clean(frames)
            assertTrue("foto ${veiled + 1}: resta ${far(clean[veiled], drawnCanvas(4))}", far(clean[veiled], drawnCanvas(4)) < 6)
            dir.listFiles { f -> f.extension == "png" }!!.forEach { it.delete() }
        }
    }

    /** Un filetto di tela ancora bianca fra due zone scure non è un riflesso: resta finché non viene dipinto, anche se intorno c'è un velo. */
    @Test
    fun ilFilettoNonDipintoResta() {
        fun mouth(painted: Boolean, width: Int) = drawnCanvas(4).also {
            Imgproc.rectangle(it, area, Scalar(40.0, 30.0, 60.0), -1)
            if (!painted) Imgproc.line(it, Point(area.x + 20.0, area.y + 50.0), Point(area.x + area.width - 20.0, area.y + 70.0), Scalar(228.0, 236.0, 238.0), width, Imgproc.LINE_AA)
        }
        for (width in listOf(5, 7)) {
            val frames = listOf(false, false, true, true).mapIndexed { i, painted -> save(mouth(painted, width).also { if (i == 1) veil(it) }, i) }
            val clean = GlareRemover(File(dir, "uscita$width")).clean(frames)
            for (i in 0..1) withMats {
                val line = Rect(area.x + 20, area.y + 40, area.width - 40, 40)
                val d = mat()
                Core.absdiff(own(Imgcodecs.imread(clean[i].path)).submat(line), own(mouth(false, width)).submat(line), d)
                assertTrue("largo $width, foto ${i + 1}: ${Core.mean(d)}", Core.mean(d).`val`.take(3).average() < 2)
            }
        }
    }

    /** Riflesso forte, e l'unica foto pulita viene dopo: si toglie lo stesso, perché prima lì c'era già pittura. */
    @Test
    fun ilRiflessoForteSuPitturaGiaVistaSparisce() {
        fun dark() = drawnCanvas(4).also { Imgproc.rectangle(it, area, Scalar(70.0, 50.0, 60.0), -1) }
        val frames = listOf(0.12, 0.45, 0.0).mapIndexed { i, white -> save(dark().also { veil(it, white) }, i) }
        val clean = GlareRemover(File(dir, "uscita")).clean(frames)
        assertTrue("resta ${far(clean[1], dark())}", far(clean[1], dark()) < 5)
    }

    /** Ogni casella cambia una volta sola: la pittura nuova non deve comparire prima del tempo, né sparire. */
    @Test
    fun laPitturaNuovaResta() {
        val frames = (1..SHOTS).map { save(drawnCanvas(it), it) }
        val clean = GlareRemover(File(dir, "uscita")).clean(frames)
        for (i in frames.indices) withMats {
            val d = mat()
            Core.absdiff(own(Imgcodecs.imread(clean[i].path)), own(Imgcodecs.imread(frames[i].path)), d)
            assertTrue("foto ${i + 1}", Core.mean(d).`val`.take(3).average() < 1.0)
        }
    }
}
