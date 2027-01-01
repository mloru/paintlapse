package it.mirkolorusso.paintlapse.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.io.IOException
import java.time.Instant
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Il video prodotto si rilegge con gli strumenti di Android: formato, durata, colori, stacchi. */
@RunWith(AndroidJUnit4::class)
class VideoMakerTest {
    private val dir = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "prova-video")
    private val maker = VideoMaker(File(dir, "uscita"), ShadowRemover(File(dir, "ombre")), ColorMatcher(File(dir, "colori")), GlareRemover(File(dir, "riflessi")), TrueLight(File(dir, "luce")), ZoneLeveler(File(dir, "zone")))
    private val colors = listOf(Color.rgb(200, 60, 50), Color.rgb(60, 170, 80), Color.rgb(50, 80, 190))

    @Before
    @After
    fun pulisci() {
        dir.deleteRecursively()
    }

    private fun photos(width: Int = 1354, height: Int = 1080, colors: List<Int> = this.colors): List<VideoPhoto> = colors.mapIndexed { i, color ->
        val file = File(dir.apply { mkdirs() }, "$i.jpg").also { file ->
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it) }
        }
        VideoPhoto(file, Instant.parse("2026-1${i}-11T11:00:00Z"))
    }

    private fun <T> MediaMetadataRetriever.reading(video: File, block: MediaMetadataRetriever.() -> T): T = use {
        setDataSource(video.path)
        block()
    }

    private fun assertColor(expected: Int, actual: Int, where: String) {
        val distance = listOf<(Int) -> Int>(Color::red, Color::green, Color::blue).maxOf { abs(it(expected) - it(actual)) }
        assertTrue("$where: atteso ${Integer.toHexString(expected)}, letto ${Integer.toHexString(actual)}", distance <= 8)
    }

    @Test
    fun stopMotion() {
        val progress = mutableListOf<Float>()
        val video = runBlocking { maker.make(photos(), "Prova d'estate", Transition.STOP_MOTION, DateStamp()) { progress += it } }
        assertTrue(video.name.startsWith("Prova-d-estate-"))
        assertEquals(1f, progress.last(), 0f)

        val extractor = MediaExtractor().apply { setDataSource(video.path) }
        val format = extractor.getTrackFormat(0)
        assertEquals(1, extractor.trackCount)
        assertEquals(MediaFormat.MIMETYPE_VIDEO_AVC, format.getString(MediaFormat.KEY_MIME))
        assertEquals(1360, format.getInteger(MediaFormat.KEY_WIDTH))
        assertEquals(1080, format.getInteger(MediaFormat.KEY_HEIGHT))
        extractor.release()

        MediaMetadataRetriever().reading(video) {
            assertEquals(123 * 1000.0 / 30, extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toDouble(), 70.0)
            // Ultimo fotogramma di una foto, primo di quella dopo: stacco netto. Angoli compresi, dove gli encoder sbagliano.
            for ((frame, color) in listOf(0 to 0, 35 to 0, 36 to 1, 47 to 1, 48 to 2, 122 to 2)) {
                val image = getFrameAtIndex(frame)!!
                for ((x, y) in listOf(680 to 540, 4 to 4, 1355 to 4, 4 to 1075, 1355 to 1075)) {
                    assertColor(colors[color], image.getPixel(x, y), "fotogramma $frame in $x,$y")
                }
            }
        }
    }

    @Test
    fun dissolvenza() {
        val video = runBlocking { maker.make(photos(720), "x", Transition.DISSOLVE, DateStamp()) {} }
        MediaMetadataRetriever().reading(video) {
            assertEquals("720", extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH))
            val middle = getFrameAtIndex(41)!!.getPixel(300, 500) // sesto dei 12: t = 6/13
            val t = smoothstep(6 / 13.0)
            fun mix(channel: (Int) -> Int) = (channel(colors[0]) * (1 - t) + channel(colors[1]) * t).toInt()
            assertColor(Color.rgb(mix(Color::red), mix(Color::green), mix(Color::blue)), middle, "a metà dissolvenza")
        }
    }

    @Test
    fun annullareNonLasciaFile() {
        assertThrows(CancellationException::class.java) {
            runBlocking { coroutineScope { maker.make(photos(), "x", Transition.STOP_MOTION, DateStamp()) { if (it > 0.3f) cancel() } } }
        }
        assertEquals(emptyList<File>(), File(dir, "uscita").listFiles().orEmpty().toList())
    }

    @Test
    fun fotoIllegibileDaErroreENonLasciaFile() {
        val files = photos().also { it[1].file.writeText("non è una foto") }
        assertThrows(IOException::class.java) { runBlocking { maker.make(files, "x", Transition.STOP_MOTION, DateStamp()) {} } }
        assertEquals(emptyList<File>(), File(dir, "uscita").listFiles().orEmpty().toList())
    }

    /** Il riquadro dei punti diversi dallo sfondo: dov'è scritta la data. null = nessuna scritta. */
    private fun written(image: Bitmap, background: Int): Rect? {
        var box: Rect? = null
        for (y in 0 until image.height step 2) for (x in 0 until image.width step 2) {
            if (abs(Color.green(image.getPixel(x, y)) - Color.green(background)) > 40) box?.union(x, y) ?: run { box = Rect(x, y, x + 1, y + 1) }
        }
        return box
    }

    private fun difference(a: Bitmap, b: Bitmap): Int =
        (0 until a.height step 2).sumOf { y -> (0 until a.width step 2).count { x -> abs(Color.green(a.getPixel(x, y)) - Color.green(b.getPixel(x, y))) > 60 } }

    @Test
    fun dataNellaPosizioneScelta() {
        for (position in DatePosition.entries) {
            val stamp = DateStamp(enabled = true, format = DateFormat.DATE_TIME, position = position)
            val video = runBlocking { maker.make(photos(720), "x", Transition.STOP_MOTION, stamp) {} }
            MediaMetadataRetriever().reading(video) {
                for ((frame, color) in listOf(0 to 0, 40 to 1, 100 to 2)) {
                    val box = written(getFrameAtIndex(frame)!!, colors[color])
                    assertNotNull("$position: nessuna data nel fotogramma $frame", box)
                    assertTrue("$position: $box fuori dai margini", box!!.left >= 10 && box.right <= 710 && box.top >= 10 && box.bottom <= 1070)
                    val top = position == DatePosition.TOP_LEFT || position == DatePosition.TOP_RIGHT
                    assertTrue("$position: $box", if (top) box.bottom < 200 else box.top > 880)
                    when (position) {
                        DatePosition.TOP_LEFT, DatePosition.BOTTOM_LEFT -> assertTrue("$position: $box", box.left < 80)
                        DatePosition.TOP_RIGHT, DatePosition.BOTTOM_RIGHT -> assertTrue("$position: $box", box.right > 640)
                        DatePosition.BOTTOM_CENTER -> assertEquals(360f, box.exactCenterX(), 20f)
                    }
                }
            }
        }
    }

    /** Sfondo uguale per tutte: cambia solo la scritta, che deve passare di colpo da una data all'altra. */
    @Test
    fun nellaDissolvenzaMaiDueDateInsieme() {
        val same = List(2) { Color.rgb(120, 120, 120) }
        val video = runBlocking { maker.make(photos(720, colors = same), "x", Transition.DISSOLVE, DateStamp(enabled = true)) {} }
        MediaMetadataRetriever().reading(video) {
            val before = getFrameAtIndex(20)!!
            val after = getFrameAtIndex(80)!!
            val change = difference(before, after)
            assertTrue("le due date devono essere diverse: $change", change > 50)
            for (frame in 36..41) assertTrue("fotogramma $frame", difference(before, getFrameAtIndex(frame)!!) < change / 5)
            for (frame in 42..47) assertTrue("fotogramma $frame", difference(after, getFrameAtIndex(frame)!!) < change / 5)
        }
    }

    private fun drawn(stamp: DateStamp, background: Int = Color.GRAY) =
        Bitmap.createBitmap(720, 1080, Bitmap.Config.ARGB_8888).also {
            it.eraseColor(background)
            drawDate(Canvas(it), 720f, 1080f, "25/12/2026 18:30", stamp)
        }

    private fun Bitmap.count(color: Int): Int =
        (0 until height).sumOf { y -> (0 until width).count { x -> getPixel(x, y) == color } }

    @Test
    fun riempimentoEBordoHannoIColoriScelti() {
        val fill = Color.rgb(10, 200, 90)
        val edge = Color.rgb(190, 20, 220)
        for (font in DateFont.entries) {
            val with = drawn(DateStamp(true, font = font, fill = fill, outlineColor = edge))
            assertTrue("$font riempimento", with.count(fill) > 300)
            assertTrue("$font bordo", with.count(edge) > 300)
            val without = drawn(DateStamp(true, font = font, fill = fill, outline = false, outlineColor = edge))
            assertTrue("$font senza bordo, riempimento", without.count(fill) > 300)
            assertEquals("$font senza bordo", 0, without.count(edge))
        }
        // Il bordo serve a questo: leggere la data su uno sfondo dello stesso colore.
        assertNotNull(written(drawn(DateStamp(true, fill = fill, outlineColor = edge), fill), fill))
    }

    /** Grassetto, corsivo e sottolineato si vedono da soli e anche insieme, con ogni carattere. */
    @Test
    fun gliStiliSiCombinano() {
        for (font in DateFont.entries) {
            val plain = DateStamp(true, font = font, outline = false)
            val looks = listOf(
                plain, plain.copy(bold = true), plain.copy(italic = true), plain.copy(underline = true),
                plain.copy(bold = true, italic = true), plain.copy(bold = true, italic = true, underline = true),
            ).map { drawn(it) }
            for (i in looks.indices) for (j in 0 until i) assertTrue("$font: $i uguale a $j", !looks[i].sameAs(looks[j]))
            val low = written(looks.last(), Color.GRAY)!!
            assertTrue("$font: $low", low.bottom <= 1070 && low.right <= 710)
        }
    }

    /** Una tela stretta non taglia la scritta. */
    @Test
    fun suUnaTelaStrettaLaDataSiRimpicciolisce() {
        val image = Bitmap.createBitmap(320, 1080, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GRAY) }
        drawDate(Canvas(image), 320f, 1080f, "25/12/2026 18:30", DateStamp(true, font = DateFont.TYPEWRITER, bold = true, underline = true))
        val box = written(image, Color.GRAY)!!
        assertTrue("$box", box.left >= 4 && box.right <= 316)
    }

    /** Foto coricate (telefono in orizzontale): il video esce dritto, alto 1080, con la data in basso a destra di chi guarda. */
    @Test
    fun quadroGirato() {
        val files = photos(800, 1080).onEach { photo ->
            // Metà sinistra scura: girando di 90° in senso orario deve finire in alto.
            val bitmap = Bitmap.createBitmap(800, 1080, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(200, 200, 200)) }
            Canvas(bitmap).drawRect(0f, 0f, 400f, 1080f, android.graphics.Paint().apply { color = Color.rgb(40, 40, 40) })
            photo.file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it) }
        }
        val stamp = DateStamp(enabled = true, fill = Color.rgb(250, 0, 250), outline = false)
        for ((rotation, darkOnTop) in listOf(90 to true, 270 to false)) {
            val video = runBlocking { maker.make(files, "x", Transition.STOP_MOTION, stamp, rotation) {} }
            MediaMetadataRetriever().reading(video) {
                assertEquals("1456", extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH))
                assertEquals("1080", extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT))
                val image = getFrameAtIndex(5)!!
                assertEquals(darkOnTop, Color.green(image.getPixel(200, 200)) < 100)
                assertEquals(!darkOnTop, Color.green(image.getPixel(200, 900)) < 100)
                var date: Rect? = null
                for (y in 0 until 1080 step 2) for (x in 0 until 1456 step 2) image.getPixel(x, y).let { c ->
                    if (Color.red(c) - Color.green(c) > 100) date = (date ?: Rect(x, y, x, y)).apply { union(x, y) }
                }
                assertTrue("data in $date", date!!.left > 900 && date!!.top > 980 && date!!.width() > 4 * date!!.height())
            }
        }
    }
}
