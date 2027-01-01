package it.mirkolorusso.paintlapse.video

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import it.mirkolorusso.paintlapse.align.OpenCv
import it.mirkolorusso.paintlapse.align.withMats
import java.io.File
import kotlin.math.exp
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc

/** Una tela chiara con una fascia marrone e un cielo azzurro, e una lampada che schiarisce il centro di tutti e due. */
class ZoneLevelerTest {
    private val dir = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "prova-zone")
    private val band = Rect(260, 600, 480, 70)
    private val sky = Rect(0, 0, 1000, 400)

    @Before
    @After
    fun pulisci() {
        dir.deleteRecursively()
        assertTrue(OpenCv.available)
    }

    private fun canvas(painted: Boolean): Mat {
        val image = Mat(800, 1000, CvType.CV_8UC3, Scalar(190.0, 205.0, 215.0))
        Imgproc.rectangle(image, sky, Scalar(190.0, 140.0, 90.0), -1)
        if (painted) Imgproc.rectangle(image, band, Scalar(52.0, 42.0, 95.0), -1)
        return image
    }

    /** Un velo bianco largo, più forte al centro. */
    private fun lamp(image: Mat): Mat {
        val p = ByteArray(image.total().toInt() * 3).also { image.get(0, 0, it) }
        for (i in p.indices) {
            val x = i / 3 % image.cols()
            val veil = 0.18 * exp(-((x - 500) * (x - 500)) / (2.0 * 130 * 130))
            val v = p[i].toInt() and 255
            p[i] = (v + (255 - v) * veil).toInt().toByte()
        }
        image.put(0, 0, p)
        return image
    }

    /** Scarto massimo tra un tratto e l'altro, sul canale che cambia di più. */
    private fun spread(image: Mat, area: Rect): Double = withMats {
        val parts = (0 until 10).map { Core.mean(own(image.submat(Rect(area.x + 10 + it * (area.width - 20) / 10, area.y + 10, (area.width - 20) / 10, area.height - 20)))).`val` }
        (0..2).maxOf { ch -> parts.maxOf { it[ch] } - parts.minOf { it[ch] } }
    }

    private fun <T> withExcess(last: Mat, block: (ZoneLeveler, Mat) -> T): T = withMats {
        val file = File(dir.apply { mkdirs() }, "ultima.png").also { Imgcodecs.imwrite(it.path, last) }
        val leveler = ZoneLeveler(File(dir, "misure"))
        block(leveler, own(leveler.measure(file, null)))
    }

    @Test
    fun laFasciaTornaDiUnColoreSoloEIlCieloNonSiTocca() = withMats {
        val last = own(lamp(own(canvas(painted = true))))
        withExcess(last) { leveler, excess ->
            val fixed = own(leveler.apply(last, last, excess, Corrections.FULL))
            assertTrue("il riflesso si vedeva: ${spread(last, band)}", spread(last, band) > 25)
            assertTrue("resta ${spread(fixed, band)}", spread(fixed, band) < 5)
            val half = spread(own(leveler.apply(last, last, excess, 2)), band)
            assertTrue("a metà: $half", half in spread(last, band) * .35..spread(last, band) * .65)
            val change = mat()
            Core.absdiff(own(last.submat(sky)), own(fixed.submat(sky)), change)
            assertEquals("cielo", 0.0, Core.mean(change).`val`.max(), 0.05)
        }
    }

    /** Dove la fascia non è ancora dipinta la tela resta com'è: niente macchie scure prima del tempo. */
    @Test
    fun laTelaNonDipintaResta() = withMats {
        val last = own(lamp(own(canvas(painted = true))))
        val first = own(lamp(own(canvas(painted = false))))
        withExcess(last) { leveler, excess ->
            val fixed = own(leveler.apply(first, last, excess, Corrections.FULL))
            val change = mat()
            Core.absdiff(own(first.submat(band)), own(fixed.submat(band)), change)
            assertEquals(0.0, Core.mean(change).`val`.max(), 0.3)
        }
    }
}
