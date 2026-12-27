package it.mirkolorusso.paintlapse.video

import android.content.Context
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import it.mirkolorusso.paintlapse.align.OpenCv
import it.mirkolorusso.paintlapse.align.withMats
import java.io.File
import kotlin.random.Random
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfInt
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc

private const val WIDTH = 1000
private const val HEIGHT = 800
private const val CELL = 100
private const val SHOTS = 8

/** Una tela disegnata dal test, dipinta un po' alla volta: di ogni foto si conosce anche la versione senza ombra. */
class ShadowRemoverTest {
    private val dir = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "prova-ombre")
    private val remover = ShadowRemover(File(dir, "uscita"))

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

    /** La tela alla foto [shot]: ogni casella si dipinge a una foto precisa, qualcuna mai. */
    private fun canvas(shot: Int): Mat {
        val random = Random(7)
        val image = Mat(HEIGHT, WIDTH, CvType.CV_8UC3, Scalar(228.0, 236.0, 238.0))
        for (y in 0 until HEIGHT step CELL) for (x in 0 until WIDTH step CELL) {
            val color = Scalar(List(3) { random.nextInt(40, 225).toDouble() }.toDoubleArray())
            val cell = Rect(x, y, CELL, CELL)
            if (random.nextInt(1, SHOTS + 3) <= shot) Imgproc.rectangle(image, cell, color, -1)
            else Imgproc.putText(image, "${x / CELL}", Point(x + 40.0, y + 60.0), Imgproc.FONT_HERSHEY_SIMPLEX, 0.6, Scalar(150.0, 130.0, 120.0), 1)
            Imgproc.rectangle(image, cell, Scalar(150.0, 130.0, 120.0), 1)
        }
        return image
    }

    /** Ombra larga 200 punti, di traverso, sfumata sul bordo. [light]: luce che resta, per colore. */
    private fun shade(image: Mat, light: Scalar, shift: Double = 0.0): Mat = withMats {
        val mask = own(Mat.zeros(HEIGHT, WIDTH, CvType.CV_32FC3))
        Imgproc.line(mask, Point(250.0 + shift, -100.0), Point(520.0 + shift, 900.0), Scalar.all(1.0), 200)
        Imgproc.GaussianBlur(mask, mask, Size(0.0, 0.0), 6.0)
        Core.multiply(mask, Scalar(light.`val`[0] - 1, light.`val`[1] - 1, light.`val`[2] - 1), mask)
        Core.add(mask, Scalar.all(1.0), mask)
        val lit = own(image)
        lit.convertTo(lit, CvType.CV_32FC3)
        Core.multiply(lit, mask, lit)
        Mat().also { lit.convertTo(it, CvType.CV_8UC3) }
    }

    private fun save(name: String, image: Mat): File = File(dir, name).also {
        Imgcodecs.imwrite(it.path, image, MatOfInt(Imgcodecs.IMWRITE_JPEG_QUALITY, 95))
        image.release()
    }

    private fun shots(shaded: Map<Int, (Mat) -> Mat>): List<File> = (0 until SHOTS).map { i -> save("$i.jpg", canvas(i).let { shaded[i]?.invoke(it) ?: it }) }

    /** Scarto medio dalla verità, scarto del punto peggiore dopo una sfocatura leggera (così contano macchie e contorni, non i puntini del JPEG). */
    private fun error(result: File, shot: Int): Pair<Double, Double> = withMats {
        val a = own(Imgcodecs.imread(result.path))
        val b = own(canvas(shot))
        for (m in listOf(a, b)) Imgproc.blur(m, m, Size(15.0, 15.0))
        val d = mat()
        Core.absdiff(a, b, d)
        Core.mean(d).`val`.take(3).average() to Core.minMaxLoc(d.reshape(1)).maxVal
    }

    @Test
    fun leOmbreSparisconoELaPitturaResta() {
        val shaded = mapOf<Int, (Mat) -> Mat>(
            2 to { shade(it, Scalar.all(0.5)) }, // netta e scura
            4 to { shade(it, Scalar(0.95, 0.85, 0.75), 250.0) }, // leggera e azzurrina
            5 to { shade(it, Scalar.all(0.6), 270.0) }, // subito dopo, quasi nello stesso posto: qui nascevano i contorni
        )
        val files = shots(shaded)
        val before = files.map { it.readBytes() }
        val started = System.nanoTime()
        val result = remover.clean(files)
        Log.i("ShadowRemover", "$SHOTS foto in ${(System.nanoTime() - started) / 1_000_000} ms")
        val worst = shaded.keys.map { i ->
            val (m0, w0) = error(files[i], i)
            val (m, w) = error(result[i], i)
            Log.i("ShadowRemover", "foto $i: media %.2f -> %.2f, punto peggiore %.0f -> %.0f".format(m0, m, w0, w))
            assertNotEquals("foto $i non corretta", files[i], result[i])
            Triple(i, m, w)
        }
        for ((i, m, w) in worst) assertTrue("foto $i: media $m, punto peggiore $w", m < 1.5 && w < 16)
        for (i in files.indices - shaded.keys) assertEquals("foto $i senza ombra", files[i], result[i])
        files.forEachIndexed { i, f -> assertArrayEquals("il fotogramma salvato non cambia", before[i], f.readBytes()) }
    }

    /** Senza ombre non si tocca niente, nemmeno le caselle scure appena dipinte. */
    @Test
    fun senzaOmbreRestanoGliStessiFile() {
        val files = shots(emptyMap())
        assertEquals(files, remover.clean(files))
    }

    /** Una foto con la tela tagliata ha una striscia nera: non è un'ombra, e non deve lasciare macchie né lì né nelle altre foto. */
    @Test
    fun laStrisciaNeraDiUnaTelaTagliataNonEUnOmbra() {
        fun cut(image: Mat) = image.also { Imgproc.rectangle(it, Rect(0, 0, WIDTH, 120), Scalar.all(0.0), -1) }
        val files = shots(mapOf(3 to ::cut))
        assertEquals(files, remover.clean(files))
        val shaded = shots(mapOf(3 to ::cut, 2 to { shade(it, Scalar.all(0.5)) }))
        val result = remover.clean(shaded.map { f -> f.copyTo(File(dir, "b-${f.name}")) })
        val (mean, worst) = error(result[2], 2)
        assertTrue("media $mean, punto peggiore $worst", mean < 1.5 && worst < 16)
    }

    /**
     * Nessuna foto dopo smentisce l'ombra: bastano quelle prima, se sotto si legge ancora il disegno. Il punto peggiore è più largo che negli
     * altri test: dove si è dipinto proprio in quella foto, sul bordo dell'ombra, nessuna foto dice com'era il colore.
     */
    @Test
    fun lOmbraNelleUltimeFotoSparisce() {
        val shaded = listOf(SHOTS - 2, SHOTS - 1)
        val files = shots(shaded.associateWith { i -> { image: Mat -> shade(image, Scalar.all(0.55), i * 3.0) } })
        val result = remover.clean(files)
        for (i in shaded) {
            val (m0, w0) = error(files[i], i)
            val (m, w) = error(result[i], i)
            Log.i("ShadowRemover", "ultime, foto $i: media %.2f -> %.2f, punto peggiore %.0f -> %.0f".format(m0, m, w0, w))
            assertTrue("foto $i: media $m, punto peggiore $w", m < 1.5 && w < 80)
        }
        for (i in files.indices - shaded) assertEquals("foto $i senza ombra", files[i], result[i])
    }

    /** Molte caselle vicine dipinte di scuro nell'ultima foto: è pittura, e nel quadro finito deve restare scura. */
    @Test
    fun laPitturaScuraDellUltimaFotoNonSiTocca() {
        fun paint(image: Mat) = image.also {
            Imgproc.rectangle(it, Rect(200, 100, 400, 500), Scalar(48.0, 40.0, 44.0), -1)
            Imgproc.circle(it, Point(750.0, 450.0), 150, Scalar(90.0, 96.0, 92.0), -1)
        }
        val files = shots(mapOf(SHOTS - 1 to ::paint))
        assertEquals(files, remover.clean(files))
    }

    @Test
    fun laSecondaVoltaUsaLaCache() {
        val files = shots(mapOf(2 to { shade(it, Scalar.all(0.5)) }))
        val first = remover.clean(files)
        var steps = 0
        assertEquals(first, remover.clean(files) { steps++ })
        assertEquals(0, steps)
        // Se Android svuota la cache a metà, si rifà.
        assertTrue(first[2].delete())
        assertEquals(first, remover.clean(files))
        assertTrue(first[2].isFile)
    }

    @Test
    fun fermatoAMetaNonLasciaUnRisultatoCheSembraFinito() {
        val files = shots(mapOf(2 to { shade(it, Scalar.all(0.5)) }))
        assertThrows(IllegalStateException::class.java) { remover.clean(files) { if (it > 0.9f) error("fermo") } }
        assertNotEquals(files[2], remover.clean(files)[2])
    }
}
