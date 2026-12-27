package it.mirkolorusso.paintlapse.video

import android.content.Context
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import it.mirkolorusso.paintlapse.align.AlignResult
import it.mirkolorusso.paintlapse.align.CanvasDetector
import it.mirkolorusso.paintlapse.align.LightNormalizer
import it.mirkolorusso.paintlapse.align.OpenCv
import it.mirkolorusso.paintlapse.align.PhotoSet
import it.mirkolorusso.paintlapse.align.ShotAligner
import it.mirkolorusso.paintlapse.align.straighten
import it.mirkolorusso.paintlapse.align.toComparableGray
import it.mirkolorusso.paintlapse.align.toQuad
import it.mirkolorusso.paintlapse.align.visibleMask
import it.mirkolorusso.paintlapse.align.withMats
import java.io.File
import java.time.Instant
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc

/** Con le foto vere: dal fotogramma con la luce corretta si torna alla luce dello scatto, senza spostare niente. */
class TrueLightTest {
    private val dir = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "prova-luce")
    private val trueLight = TrueLight(File(dir, "uscita"))

    @Before
    @After
    fun pulisci() {
        dir.deleteRecursively()
    }

    private fun difference(a: Mat, b: Mat): Double = withMats {
        val d = mat()
        Core.absdiff(a, b, d)
        Core.mean(d).`val`.take(3).average()
    }

    @Test
    fun siTornaAllaLuceDelloScatto() = withMats {
        assertTrue(OpenCv.available)
        val set = PhotoSet.painting()
        val first = own(Imgcodecs.imread(set[0].path))
        val reference = own(straighten(first, CanvasDetector.detect(first)!!.toQuad(first.cols().toDouble(), first.rows().toDouble())))
        val referenceGray = own(toComparableGray(reference))
        dir.mkdirs()
        // Tutte le luci, mix di lampade diverse, inclinata, da vicino.
        for (i in listOf(3, 11, 12, 14, 15, 18)) {
            val photo = own(Imgcodecs.imread(set[i].path))
            val aligned = ShotAligner.align(own(toComparableGray(photo)), referenceGray, null) as AlignResult.Aligned
            val raw = mat()
            Imgproc.warpPerspective(photo, raw, own(aligned.homography), reference.size())
            val lit = own(LightNormalizer.normalize(raw, visibleMask(aligned.homography, photo.size(), reference.size()), listOf(reference)))
            val saved = File(dir, "$i.jpg").also { Imgcodecs.imwrite(it.path, lit) }

            val started = System.nanoTime()
            val result = own(Imgcodecs.imread(trueLight.frame(VideoPhoto(saved, Instant.EPOCH, original = set[i])).path))
            val ms = (System.nanoTime() - started) / 1_000_000
            val before = difference(lit, raw)
            val after = difference(result, raw)
            Log.i("TrueLight", "foto $i: correzione %.1f, dopo il ritorno %.1f, %d ms".format(before, after, ms))
            Imgcodecs.imwrite(File(dir.parentFile, "luce-$i.jpg").path, own(sideBySide(result, lit)))
            assertTrue("foto $i: resta $after su $before", after < 3.0)
            assertEquals(reference.size(), result.size())
        }
    }

    private fun sideBySide(a: Mat, b: Mat) = Mat().also { Core.hconcat(listOf(a, b), it) }

    /** Senza l'originale (o se non si riconosce) il video si fa lo stesso, con la luce corretta. */
    @Test
    fun senzaOriginaleRestaIlFotogramma() {
        dir.mkdirs()
        val saved = PhotoSet.painting()[0].copyTo(File(dir, "a.jpg"))
        assertEquals(saved, trueLight.frame(VideoPhoto(saved, Instant.EPOCH, original = null)))
        assertEquals(saved, trueLight.frame(VideoPhoto(saved, Instant.EPOCH, original = File(dir, "manca.jpg"))))
    }
}
