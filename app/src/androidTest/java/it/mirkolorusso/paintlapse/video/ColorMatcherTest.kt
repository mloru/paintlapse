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
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfInt
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc

/** La stessa tela disegnata di [ShadowRemoverTest], con qualche foto fatta sotto un'altra luce. */
class ColorMatcherTest {
    private val dir = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "prova-colori")
    private val matcher = ColorMatcher(File(dir, "uscita"))

    @Before
    fun prepara() {
        assertTrue(OpenCv.available)
        dir.deleteRecursively()
        dir.mkdirs()
    }

    @After
    fun pulisci() {
        dir.deleteRecursively()
    }

    /** Un'altra luce: la tela bianca resta quasi uguale (ci pensa l'allineamento), gli altri colori si accendono ognuno a modo suo. */
    private fun daylight(image: Mat) = withMats {
        val mix = own(Mat(3, 3, CvType.CV_32F)).also { it.put(0, 0, 1.25, -0.15, -0.10, -0.12, 1.22, -0.10, -0.05, -0.30, 1.35) }
        Core.transform(image, image, mix)
    }

    private fun save(name: String, image: Mat): File = File(dir, name).also {
        Imgcodecs.imwrite(it.path, image, MatOfInt(Imgcodecs.IMWRITE_JPEG_QUALITY, 95))
        image.release()
    }

    private fun shots(seed: Int = 7, retouch: (Int, Mat) -> Unit): List<File> =
        (0 until SHOTS).map { i -> save("$seed-$i.jpg", drawnCanvas(i, seed).also { retouch(i, it) }) }

    /** Su più quadri diversi: nessuna foto deve cambiare. */
    private fun untouched(retouch: (Int, Mat) -> Unit) {
        for (seed in 1..5) shots(seed, retouch).let { assertEquals("quadro $seed", it, matcher.match(it)) }
    }

    private fun error(result: File, shot: Int): Double = withMats {
        val a = own(Imgcodecs.imread(result.path))
        val b = own(drawnCanvas(shot))
        for (m in listOf(a, b)) Imgproc.blur(m, m, Size(15.0, 15.0))
        val d = mat()
        Core.absdiff(a, b, d)
        Core.mean(d).`val`.take(3).average()
    }

    @Test
    fun laLuceCheVaETornaSiPareggiaELaPitturaNuovaResta() {
        val other = listOf(2, 3, 5)
        val files = shots { i, image -> if (i in other) daylight(image) }
        val originals = files.map { it.readBytes() }
        val result = matcher.match(files)
        for (i in other) {
            val before = error(files[i], i)
            val after = error(result[i], i)
            assertTrue("foto $i: $before -> $after", before > 4 && after < before * 0.6)
        }
        for (i in files.indices - other.toSet()) assertEquals("foto $i", files[i], result[i])
        files.forEachIndexed { i, f -> assertTrue("originale $i cambiato", originals[i].contentEquals(f.readBytes())) }
        // La seconda volta è già pronto.
        val times = result.map { it.lastModified() }
        assertEquals(result, matcher.match(files))
        assertEquals(times, result.map { it.lastModified() })
    }

    @Test
    fun laStessaLuceNonSiTocca() {
        untouched { _, _ -> }
    }

    /** Una seconda mano su metà delle caselle, che cambia tutti i colori: resta fino alla fine, quindi è pittura. */
    @Test
    fun laSecondaManoNonSiTocca() {
        untouched { i, image ->
            if (i >= 4) for (x in 0 until WIDTH step 2 * CELL) image.submat(Rect(x, 0, CELL, HEIGHT)).let { Core.multiply(it, Scalar(0.95, 0.85, 0.75), it) }
        }
    }

    /** Se la luce cambia e non torna più, non si può distinguere dalla pittura. */
    @Test
    fun laLuceCheCambiaPerSempreNonSiTocca() {
        untouched { i, image -> if (i >= 4) daylight(image) }
    }
}
