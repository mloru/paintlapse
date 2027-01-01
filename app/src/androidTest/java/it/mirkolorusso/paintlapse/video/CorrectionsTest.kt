package it.mirkolorusso.paintlapse.video

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import it.mirkolorusso.paintlapse.align.OpenCv
import it.mirkolorusso.paintlapse.align.withMats
import it.mirkolorusso.paintlapse.data.PhotoCorrections
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.imgcodecs.Imgcodecs

/** Una foto grigia che ogni passaggio schiarisce di una quantità nota: il livello dice quanta ne arriva nel video. */
class CorrectionsTest {
    private val dir = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "prova-correzioni")

    @Before
    @After
    fun pulisci() {
        dir.deleteRecursively()
        assertTrue(OpenCv.available)
    }

    private fun gray(tone: Double) = File(dir.apply { mkdirs() }, "$tone.png").also { file ->
        withMats { Imgcodecs.imwrite(file.path, own(Mat(10, 10, CvType.CV_8UC3, Scalar.all(tone)))) }
    }

    private fun Stages.tone(corrections: Corrections) = withMats { own(mix(corrections)).get(5, 5)[0] }

    @Test
    fun ogniLivelloAggiungeLaSuaParte() {
        // Le ombre aggiungono 40, i colori tolgono 20, i riflessi tolgono 60.
        val stages = Stages(listOf(gray(100.0), gray(140.0), gray(120.0), gray(60.0)))
        assertEquals("tutto: il risultato dei passaggi", 60.0, stages.tone(Corrections()), 0.0)
        assertEquals("niente: la foto com'era", 100.0, stages.tone(Corrections(0, 0, 0, 0)), 0.0)
        assertEquals("solo le ombre", 140.0, stages.tone(Corrections(4, 0, 0)), 0.0)
        assertEquals("solo i riflessi", 40.0, stages.tone(Corrections(0, 0, 4)), 0.0)
        assertEquals("metà ombre e un quarto dei riflessi", 105.0, stages.tone(Corrections(2, 0, 1)), 0.0)
    }

    /** I livelli di una foto valgono solo per lei, e la luce finale resta quella di tutto il video. */
    @Test
    fun unaFotoPuoAvereLivelliSuoi() {
        val general = Corrections(4, 3, 2, 1)
        val photo = VideoPhoto(File("a"), java.time.Instant.EPOCH)
        assertEquals(general, general.of(photo))
        assertEquals(Corrections(0, 1, 2, light = 1), general.of(photo.copy(corrections = PhotoCorrections(0, 1, 2))))
    }

    /** I passaggi che non toccano la foto non contano, qualunque sia il livello. */
    @Test
    fun unaFotoMaiCorrettaRestaUguale() {
        val photo = gray(90.0)
        val stages = Stages(listOf(photo, photo, gray(50.0), gray(50.0)))
        assertEquals(listOf(false, true, false), (0..2).map(stages::changes))
        assertEquals(90.0, Stages(listOf(photo, photo, photo, photo)).tone(Corrections(1, 2, 3)), 0.0)
    }

    @Test
    fun laLuceFinaleSiAttenuaVersoNessunCambiamento() = withMats {
        val gain = own(Mat(1, 1, CvType.CV_32FC3, Scalar(1.4, 0.8, 1.0)))
        weaken(gain, 2)
        val values = FloatArray(3).also { gain.get(0, 0, it) }
        assertEquals(1.2f, values[0], 0.001f)
        assertEquals(0.9f, values[1], 0.001f)
        assertEquals(1.0f, values[2], 0.001f)
    }
}
