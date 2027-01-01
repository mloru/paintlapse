package it.mirkolorusso.paintlapse.video

import android.content.Context
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import it.mirkolorusso.paintlapse.align.OpenCv
import it.mirkolorusso.paintlapse.align.withMats
import java.io.File
import kotlin.random.Random
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.core.Size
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

    /** Una zona scura, con la trama della tela diversa in ogni foto: [seed]. */
    private fun textured(seed: Int) = drawnCanvas(4).also { image ->
        Imgproc.rectangle(image, area, Scalar(70.0, 50.0, 90.0), -1)
        val random = Random(seed)
        for (x in area.x until area.x + area.width step 2) {
            val tone = random.nextInt(-5, 6)
            Imgproc.line(image, Point(x.toDouble(), area.y.toDouble()), Point(x.toDouble(), area.y + area.height - 1.0), Scalar(70.0 + tone, 50.0 + tone, 90.0 + tone))
        }
    }

    /** Il riflesso si sposta a ogni foto: ripulita, la stessa pittura deve restare ferma, trama compresa. */
    @Test
    fun laStessaPitturaNonCambiaDaUnaFotoAllAltra() {
        val half = area.width / 2
        val frames = (0..4).map { i ->
            val image = textured(i)
            val shiny = Rect(if (i % 2 == 0) area.x else area.x + half, area.y, half, area.height)
            image.submat(shiny).let { Core.addWeighted(it, 0.8, Mat(it.size(), it.type(), Scalar.all(255.0)), 0.2, 0.0, it) }
            save(image, i)
        }
        val clean = GlareRemover(File(dir, "uscita")).clean(frames)
        for (i in 1..4) withMats {
            val step = far(clean[i], own(Imgcodecs.imread(clean[i - 1].path)))
            assertTrue("fra la foto $i e la ${i + 1} cambia di $step", step < 0.5)
        }
    }

    /** Un velo così leggero che da solo non si nota, ma in mezzo alle altre foto fa lampeggiare la zona. */
    @Test
    fun ancheIlVeloLeggeroSparisce() {
        fun dark() = drawnCanvas(4).also { Imgproc.rectangle(it, area, Scalar(70.0, 50.0, 90.0), -1) }
        val frames = (0..4).map { i -> save(dark().also { if (i == 2) veil(it, 0.04) }, i) }
        val clean = GlareRemover(File(dir, "uscita")).clean(frames)
        assertTrue("resta ${far(clean[2], dark())}", far(clean[2], dark()) < 2)
    }

    /** Una foto fatta con una lampada più calda: lo stesso marrone, un po' più rosso. */
    @Test
    fun laTintaDellaLampadaNonSembraUnAltroColore() {
        fun dark() = drawnCanvas(4).also { Imgproc.rectangle(it, area, Scalar(51.0, 40.0, 84.0), -1) }
        // La lampada tinge tutta la tela; sul marrone si aggiunge un po' di luce.
        val frames = (0..4).map { i ->
            val image = dark()
            if (i == 3) {
                Core.multiply(image, Scalar(0.94, 1.0, 1.06), image)
                image.submat(area).let { Core.multiply(it, Scalar.all(1.2), it) }
            }
            save(image, i)
        }
        val clean = GlareRemover(File(dir, "uscita")).clean(frames)
        assertTrue("resta ${far(clean[3], dark())}", far(clean[3], dark()) < 2)
    }

    /** Sotto una lampada calda la tela è beige, non bianca: resta tela finché non viene dipinta. */
    @Test
    fun laTelaBeigeNonSiDipingePrimaDelTempo() {
        fun warm(shot: Int) = drawnCanvas(shot).also { Core.multiply(it, Scalar(0.66, 0.78, 0.9), it) }
        fun zone(painted: Boolean, shot: Int) = warm(shot).also {
            Imgproc.rectangle(it, area, if (painted) Scalar(90.0, 110.0, 128.0) else Scalar(150.0, 184.0, 214.0), -1)
        }
        val shots = listOf(2, 3, 4, 5, 6)
        val frames = shots.mapIndexed { i, shot -> save(zone(i >= 3, shot), i) }
        val clean = GlareRemover(File(dir, "uscita")).clean(frames)
        for (i in frames.indices) assertTrue("foto ${i + 1}: ${far(clean[i], zone(i >= 3, shots[i]))}", far(clean[i], zone(i >= 3, shots[i])) < 2)
    }

    /** Una zona ripassata con un colore più chiaro, o più scuro, e rimasta così: è pittura, e ogni foto tiene il suo colore. */
    @Test
    fun unaZonaRidipintaTieneIlColoreNuovo() {
        fun zone(tone: Double) = drawnCanvas(4).also { Imgproc.rectangle(it, area, Scalar(60.0 + tone, 60.0 + tone, 90.0 + tone), -1) }
        for (after in listOf(25.0, -25.0)) {
            val tones = listOf(0.0, 0.0, 0.0, after, after, after)
            val frames = tones.mapIndexed { i, tone -> save(zone(tone), i) }
            val clean = GlareRemover(File(dir, "uscita$after")).clean(frames)
            for (i in frames.indices) assertTrue("foto ${i + 1}, $after: ${far(clean[i], zone(tones[i]))}", far(clean[i], zone(tones[i])) < 2)
        }
    }

    /**
     * Quadri, luci e fotocamere a caso: riflesso in un punto qualsiasi, tinta, luminosità e disturbo diversi a ogni foto. Il quadro vero si conosce,
     * quindi si può chiedere la cosa che conta: il ritocco non deve mai allontanare in modo visibile una foto dal vero (mezzo livello su 255), e in tutto deve avvicinarle.
     * Tinta e luminosità variano il doppio di quanto misurato nelle foto vere dopo i passaggi precedenti.
     */
    @Test
    fun conLuciEFotocamereDiverseNonPeggioraMai() {
        var before = 0.0
        var after = 0.0
        for (seed in 1..6) {
            val random = Random(seed)
            val noise = random.nextDouble(0.0, 5.0)
            val tint = random.nextDouble(0.0, 0.02)
            val strength = random.nextDouble(0.0, 0.35)
            val truth = (2..7).map { drawnCanvas(it, seed) }
            val frames = truth.mapIndexed { i, clean -> save(shoot(clean, random, noise, tint, strength), i) }
            val fixed = GlareRemover(File(dir, "uscita$seed")).clean(frames)
            for (i in frames.indices) {
                val was = error(frames[i], truth[i])
                val now = error(fixed[i], truth[i])
                Log.i("GlareRemoverTest", "quadro $seed (disturbo %.1f, tinta %.2f, riflesso %.2f) foto ${i + 1}: %.2f -> %.2f".format(noise, tint, strength, was, now))
                assertTrue("quadro $seed, foto ${i + 1}: errore da $was a $now", now < was + 0.5)
                before += was
                after += now
            }
        }
        assertTrue("in tutto $before -> $after", after < before * 0.9)
    }

    /** [clean] vista da una fotocamera: un riflesso tondo e sfumato, una tinta, un'esposizione e la grana. */
    private fun shoot(clean: Mat, random: Random, noise: Double, tint: Double, strength: Double): Mat = withMats {
        val image = mat()
        clean.convertTo(image, CvType.CV_32FC3)
        val shine = own(Mat.zeros(clean.size(), CvType.CV_32FC3))
        Imgproc.circle(shine, Point(random.nextDouble(0.0, WIDTH.toDouble()), random.nextDouble(0.0, HEIGHT.toDouble())), 220, Scalar.all(strength), -1)
        Imgproc.GaussianBlur(shine, shine, Size(0.0, 0.0), 60.0)
        val white = own(Mat(clean.size(), CvType.CV_32FC3, Scalar.all(250.0)))
        Core.subtract(white, image, white)
        Core.multiply(white, shine, white)
        Core.add(image, white, image)
        val warm = random.nextDouble(-tint, tint)
        val light = random.nextDouble(0.985, 1.015)
        Core.multiply(image, Scalar(light * (1 - warm), light, light * (1 + warm)), image)
        val grain = own(Mat(clean.size(), CvType.CV_32FC3))
        Core.setRNGSeed(random.nextInt())
        Core.randn(grain, 0.0, noise + 0.01)
        Core.add(image, grain, image)
        Mat().also { image.convertTo(it, CvType.CV_8UC3) }
    }

    private fun error(file: File, truth: Mat): Double = withMats {
        val d = mat()
        Core.absdiff(own(Imgcodecs.imread(file.path)), truth, d)
        Core.mean(d).`val`.take(3).average()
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
