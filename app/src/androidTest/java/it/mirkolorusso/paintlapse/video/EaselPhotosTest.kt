package it.mirkolorusso.paintlapse.video

import android.content.Context
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import it.mirkolorusso.paintlapse.PaintLapseApp
import it.mirkolorusso.paintlapse.ResetAppDatabaseRule
import it.mirkolorusso.paintlapse.align.PhotoSet
import it.mirkolorusso.paintlapse.data.Session
import java.io.File
import java.time.Instant
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.sqrt
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Rect
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc

/** Difetti visti da Mirko sul Pixel il 27/12/2026, rifatti con le sue foto: dallo scatto al fotogramma che entra nel video. */
class EaselPhotosTest {
    @get:Rule
    val db = ResetAppDatabaseRule(seedTitle = "Maialino")

    private val app get() = ApplicationProvider.getApplicationContext<Context>() as PaintLapseApp
    private val repository get() = app.container.paintingRepository
    private val dir get() = File(app.cacheDir, "prova-cavalletto")

    @Before
    @After
    fun pulisci() {
        dir.deleteRecursively()
    }

    private fun align(photos: List<File>, vararg keepCut: Int): List<Session> = runBlocking {
        photos.forEachIndexed { i, photo ->
            val path = "paintings/${db.seededId}/$i.jpg"
            photo.copyTo(File(app.filesDir, path).also { it.parentFile!!.mkdirs() })
            val id = repository.addSession(db.seededId, path, aeLocked = true, awbLocked = true, takenAt = Instant.ofEpochSecond(1_000L + i))
            if (i in keepCut) repository.keepCut(id)
        }
        app.container.alignmentProcessor.processPending()
        repository.getSessions(db.seededId)
    }

    private fun frame(session: Session) = File(app.filesDir, session.alignedPath!!)

    /** Luce media di un rettangolo dato in parti della tela, in logaritmo. */
    private fun light(image: Mat, left: Double, top: Double, right: Double, bottom: Double): Double {
        val w = image.cols()
        val h = image.rows()
        val area = image.submat(Rect((left * w).toInt(), (top * h).toInt(), ((right - left) * w).toInt(), ((bottom - top) * h).toInt()))
        return ln(Core.mean(area).`val`.take(3).average() + 4)
    }

    @Test
    fun lOmbraDelMorsettoInCimaSparisce() {
        val frames = align(PhotoSet.easelShadow()).map(::frame)
        val clean = ShadowRemover(dir).clean(frames)
        // Quanto è più scuro il punto sotto il morsetto rispetto al cielo ai suoi lati.
        fun dip(file: File): Double {
            val image = Imgcodecs.imread(file.path)
            return light(image, 0.47, 0.02, 0.53, 0.12) - (light(image, 0.33, 0.02, 0.38, 0.12) + light(image, 0.62, 0.02, 0.67, 0.12)) / 2
        }
        val usual = (dip(frames[2]) + dip(frames[6])) / 2
        val left = listOf(3, 4, 5).map { i ->
            Log.i("Cavalletto", "foto ${i + 1}: %.2f -> %.2f (senza ombra %.2f)".format(dip(frames[i]), dip(clean[i]), usual))
            abs(dip(clean[i]) - usual)
        }
        assertTrue("ombra rimasta: $left", left.all { it < 0.08 })
        for (i in listOf(0, 1, 2, 6, 7)) assertTrue("foto ${i + 1} non ha ombre", clean[i] == frames[i])
    }

    @Test
    fun ilPezzoMancanteHaLaStessaLuceDelRestoDellaTela() {
        val sessions = align(PhotoSet.cutWithOtherLight(), 9)
        // Gradino più alto fra una colonna e l'altra nel cielo in basso a sinistra, dove passa il confine del pezzo aggiunto.
        fun step(session: Session): Double {
            val image = Imgcodecs.imread(frame(session).path)
            val columns = (4..56).map { x -> light(image, x / 400.0, 0.70, (x + 2) / 400.0, 0.84) }
            return (0 until columns.size - 3).maxOf { abs(columns[it + 3] - columns[it]) }
        }
        val usual = step(sessions[10])
        val cut = step(sessions[9])
        Log.i("Cavalletto", "gradino %.3f, foto intera %.3f".format(cut, usual))
        assertTrue("gradino $cut contro $usual", cut < usual + 0.02)
    }

    /** Nelle ultime foto una lampada bassa si riflette sul viola lucido dell'acqua: prima non era in ombra, e non si deve schiarire. */
    @Test
    fun laPitturaScuraCheDopoRifletteLaLampadaNonSiTocca() {
        val photos = PhotoSet.painting().drop(12) // dalla tredicesima: le prime due hanno un'ombra vera, la quinta è tagliata
        val frames = align(photos, 4).map(::frame)
        val clean = ShadowRemover(dir).clean(frames)
        assertTrue("la prima ha un'ombra", clean[0] != frames[0])
        for (i in 2 until frames.size) assertTrue("foto ${i + 13} non ha ombre", clean[i] == frames[i])
    }

    /** Tre foto fatte di mattina, fra altre fatte di sera: sul Pixel le orecchie diventavano di colpo rosa acceso, e poi tornavano come prima. */
    @Test
    fun iColoriDellaMattinaDiventanoComeQuelliDellaSera() {
        val frames = align(PhotoSet.shadowToTheEnd(), 10, 11, 12).filter { it.alignedPath != null }.map(::frame)
        val clean = ShadowRemover(File(dir, "ombre")).clean(frames)
        val started = System.nanoTime()
        val matched = ColorMatcher(File(dir, "colori")).match(clean)
        Log.i("Cavalletto", "colori di ${frames.size} foto in ${(System.nanoTime() - started) / 1_000_000} ms, corrette ${matched.indices.filter { matched[it] != clean[it] }.map { it + 1 }}")
        fun ear(file: File) = lab(file, 0.25, 0.24, 0.28, 0.27)
        fun nose(file: File) = lab(file, 0.585, 0.46, 0.61, 0.51)
        fun water(file: File) = lab(file, 0.05, 0.42, 0.20, 0.50)
        for (i in 3..5) for ((name, part) in listOf("orecchio" to ::ear, "muso" to ::nose)) {
            val before = far(part(clean[i]), part(clean[2]))
            val after = far(part(matched[i]), part(clean[2]))
            Log.i("Cavalletto", "foto ${i + 1}, $name: distanza %.1f -> %.1f".format(before, after))
            assertTrue("$name della foto ${i + 1}: $before -> $after", after < 5)
        }
        // L'azzurro dipinto dopo il 25 resta: non c'è una foto dopo che torni com'era.
        for (i in 8..matched.lastIndex) assertTrue("acqua della foto ${i + 1}", far(water(matched[i]), water(clean[i])) < 2.5)
        for (i in listOf(0, 1, 2, matched.lastIndex)) assertTrue("foto ${i + 1} già a posto", matched[i] == clean[i])
    }

    /** Colore medio Lab di un rettangolo dato in parti della tela. */
    private fun lab(file: File, left: Double, top: Double, right: Double, bottom: Double): List<Double> {
        val image = Imgcodecs.imread(file.path)
        val w = image.cols()
        val h = image.rows()
        val area = Mat()
        image.submat(Rect((left * w).toInt(), (top * h).toInt(), ((right - left) * w).toInt(), ((bottom - top) * h).toInt())).convertTo(area, CvType.CV_32FC3, 1 / 255.0)
        Imgproc.cvtColor(area, area, Imgproc.COLOR_BGR2Lab)
        return Core.mean(area).`val`.take(3)
    }

    private fun far(a: List<Double>, b: List<Double>) = sqrt(a.zip(b).sumOf { (x, y) -> (x - y) * (x - y) })

    /** Le ultime foto hanno tutte la stessa ombra, in basso a destra: nessuna foto dopo dice che lì è passata, solo quelle prima. */
    @Test
    fun lOmbraCheRestaFinoAllUltimaFotoSparisce() {
        val frames = align(PhotoSet.shadowToTheEnd(), 10, 11, 12).filter { it.alignedPath != null }.map(::frame)
        val clean = ShadowRemover(dir).clean(frames)
        // Acqua in ombra contro acqua appena fuori, alla stessa altezza.
        fun dip(file: File): Double {
            val image = Imgcodecs.imread(file.path)
            return light(image, 0.80, 0.68, 0.84, 0.70) - light(image, 0.94, 0.68, 0.98, 0.70)
        }
        val usual = dip(frames[7])
        val last = (8..frames.lastIndex).map { i ->
            Log.i("Cavalletto", "foto ${i + 1}: %.2f -> %.2f (senza ombra %.2f)".format(dip(frames[i]), dip(clean[i]), usual))
            abs(dip(clean[i]) - usual)
        }
        assertTrue("foto con l'ombra: ${last.size}", last.size >= 4)
        assertTrue("ombra rimasta: $last", last.all { it < 0.1 })
        for (i in listOf(0, 1, 2, 6, 7)) assertTrue("foto ${i + 1} non ha ombre", clean[i] == frames[i])
    }
}
