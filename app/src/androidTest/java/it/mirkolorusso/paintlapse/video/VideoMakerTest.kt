package it.mirkolorusso.paintlapse.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.io.IOException
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Il video prodotto si rilegge con gli strumenti di Android: formato, durata, colori, stacchi. */
@RunWith(AndroidJUnit4::class)
class VideoMakerTest {
    private val dir = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "prova-video")
    private val maker = VideoMaker(File(dir, "uscita"))
    private val colors = listOf(Color.rgb(200, 60, 50), Color.rgb(60, 170, 80), Color.rgb(50, 80, 190))

    @Before
    @After
    fun pulisci() {
        dir.deleteRecursively()
    }

    private fun photos(width: Int = 1354, height: Int = 1080): List<File> = colors.mapIndexed { i, color ->
        File(dir.apply { mkdirs() }, "$i.jpg").also { file ->
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 100, it) }
        }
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
        val video = runBlocking { maker.make(photos(), "Prova d'estate", Transition.STOP_MOTION) { progress += it } }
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
        val video = runBlocking { maker.make(photos(720), "x", Transition.DISSOLVE) {} }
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
            runBlocking { coroutineScope { maker.make(photos(), "x", Transition.STOP_MOTION) { if (it > 0.3f) cancel() } } }
        }
        assertEquals(emptyList<File>(), File(dir, "uscita").listFiles().orEmpty().toList())
    }

    @Test
    fun fotoIllegibileDaErroreENonLasciaFile() {
        val files = photos().also { it[1].writeText("non è una foto") }
        assertThrows(IOException::class.java) { runBlocking { maker.make(files, "x", Transition.STOP_MOTION) {} } }
        assertEquals(emptyList<File>(), File(dir, "uscita").listFiles().orEmpty().toList())
    }
}
