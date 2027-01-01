package it.mirkolorusso.paintlapse.video

import android.content.Context
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import it.mirkolorusso.paintlapse.PaintLapseApp
import it.mirkolorusso.paintlapse.ResetAppDatabaseRule
import it.mirkolorusso.paintlapse.align.LightNormalizer
import it.mirkolorusso.paintlapse.align.PhotoSet
import it.mirkolorusso.paintlapse.align.withMats
import java.io.File
import java.time.Instant
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.opencv.core.Core
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.imgcodecs.Imgcodecs

/** Con le foto vere del primo quadro finito: nel video usciva spento, perché la prima foto è la più scura. */
class FinalLightTest {
    @get:Rule
    val db = ResetAppDatabaseRule(seedTitle = "Maiale")

    private val app get() = ApplicationProvider.getApplicationContext<Context>() as PaintLapseApp
    private val dir get() = File(app.cacheDir, "prova-finale")

    @Before
    fun pulisci() {
        dir.deleteRecursively()
    }

    private fun photos(): List<VideoPhoto> = runBlocking {
        val repository = app.container.paintingRepository
        PhotoSet.finished().forEachIndexed { i, photo ->
            val path = "paintings/${db.seededId}/$i.jpg"
            photo.copyTo(File(app.filesDir, path).also { it.parentFile!!.mkdirs() })
            repository.addSession(db.seededId, path, aeLocked = true, awbLocked = true, takenAt = Instant.parse("2026-12-2${minOf(i, 7) + 1}T18:00:00Z"))
        }
        app.container.alignmentProcessor.processPending()
        repository.getSessions(db.seededId).map { VideoPhoto(File(app.filesDir, it.alignedPath!!), it.takenAt, File(app.filesDir, it.originalPath)) }
    }

    /** Colore medio (BGR) di un quadrato di 60 punti; [x] e [y] in parti del fotogramma, che è coricato: il cielo è a destra. */
    private fun color(file: File, x: Double, y: Double) = withMats {
        val image = own(Imgcodecs.imread(file.path))
        Core.mean(image.submat(Rect((x * image.cols()).toInt(), (y * image.rows()).toInt(), 60, 60))).`val`.take(3)
    }

    @Test
    fun ilQuadroFinitoNonEPiuSpento() {
        val photos = photos()
        val gain = FinalLight(TrueLight(File(dir, "luce"))).gain(photos)!!
        fun fixed(photo: VideoPhoto) = File(dir, "fatta-${photo.file.name}").also { target ->
            withMats { Imgcodecs.imwrite(target.path, own(LightNormalizer.apply(own(Imgcodecs.imread(photo.file.path)), gain))) }
        }
        val first = photos.first()
        val last = photos.last()
        fun mean(file: File) = color(file, 0.45, 0.45).average()
        assertTrue("più chiaro: ${mean(last.file)} -> ${mean(fixed(last))}", mean(fixed(last)) > mean(last.file) * 1.1)

        // I due lati del cielo: nella prima foto uno era più scuro di un quarto.
        fun sides(file: File) = color(file, 0.90, 0.86).average() / color(file, 0.90, 0.06).average()
        Log.i("FinalLight", "cielo, un lato contro l'altro: %.2f -> %.2f".format(sides(last.file), sides(fixed(last))))
        assertTrue(abs(1 - sides(fixed(last))) < abs(1 - sides(last.file)) / 2)
        val sky = color(fixed(last), 0.90, 0.06)
        assertTrue("il cielo resta azzurro: $sky", sky[0] > sky[2] * 1.15)

        // Uguale per tutte: la differenza fra la prima e l'ultima non cambia.
        fun step(a: File, b: File) = color(a, 0.90, 0.06).average() / color(b, 0.90, 0.06).average()
        assertTrue(abs(step(fixed(first), fixed(last)) - step(first.file, last.file)) < 0.05)
        gain.release()
    }

    /** L'anteprima la chiede a ogni movimento di un cursore: si misura una volta sola, e chi la riceve può cambiarla senza rovinare la prossima. */
    @Test
    fun laLuceSiMisuraUnaVoltaSola() {
        val photos = photos()
        val light = File(dir, "luce")
        val finalLight = FinalLight(TrueLight(light))
        val first = finalLight.gain(photos)!!
        val expected = first.get(0, 0).toList()
        first.setTo(Scalar.all(0.0))
        first.release()
        assertTrue(light.deleteRecursively())

        val second = finalLight.gain(photos)!!
        assertEquals(expected, second.get(0, 0).toList())
        assertFalse("misurata di nuovo", light.exists())
        second.release()

        // Cambiata l'ultima foto, si rimisura.
        finalLight.gain(photos.dropLast(1))!!.release()
        assertTrue(light.exists())
    }

    @Test
    fun senzaLOriginaleNonSiCorregge() {
        assertNull(FinalLight(TrueLight(File(dir, "luce"))).gain(photos().map { it.copy(original = null) }))
    }

    /** Il video intero, da guardare a occhio: resta in `cache/video-prova`. */
    @Test
    fun ilVideoDelMaiale() = runBlocking {
        val photos = photos()
        val out = File(app.cacheDir, "video-prova").also { it.deleteRecursively() }
        val cache = File(dir, "cache")
        val maker = VideoMaker(
            out, ShadowRemover(File(cache, "ombre")), ColorMatcher(File(cache, "colori")), GlareRemover(File(cache, "riflessi")), TrueLight(File(cache, "luce")), ZoneLeveler(File(cache, "zone")),
        )
        val started = System.nanoTime()
        for (transition in Transition.entries) maker.make(photos, "Maiale $transition", transition, DateStamp(enabled = true), rotation = 270) {}
        Log.i("FinalLight", "due video in ${(System.nanoTime() - started) / 1_000_000} ms")
        assertTrue(out.listFiles()!!.size == 2)
    }
}
