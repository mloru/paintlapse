package it.mirkolorusso.paintlapse.card

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.IOException
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PostcardMakerTest {
    private val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
    private val dir = File(cache, "cartoline-test")
    private val photo = File(cache, "cartolina-foto.jpg")

    @After
    fun pulisci() {
        dir.deleteRecursively()
        photo.delete()
    }

    private fun foto(w: Int, h: Int) = photo.also { file ->
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(200, 40, 40)) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
    }

    private fun crea(title: String = "Girasoli", w: Int = 1354, h: Int = 1080): Bitmap {
        val colors = listOf(ColorShare(Color.rgb(20, 60, 180), 0.99), ColorShare(Color.rgb(30, 160, 60), 0.01))
        val file = runBlocking { PostcardMaker(dir).make(Postcard(title, "3 dicembre 2026", foto(w, h), colors)) }
        return BitmapFactory.decodeFile(file.path)
    }

    private fun Bitmap.count(r: Int, g: Int, b: Int): Int {
        var n = 0
        for (y in 0 until height step 4) for (x in 0 until width step 4) {
            val c = getPixel(x, y)
            if (abs(Color.red(c) - r) < 25 && abs(Color.green(c) - g) < 25 && abs(Color.blue(c) - b) < 25) n++
        }
        return n
    }

    @Test
    fun contieneQuadroEColoriAncheRari() {
        val card = crea()
        assertEquals(1080, card.width)
        assertTrue("quadro", card.count(200, 40, 40) > 20_000)
        assertTrue("colore principale", card.count(20, 60, 180) > 500)
        assertTrue("colore raro", card.count(30, 160, 60) > 20)
        assertTrue("sfondo chiaro", Color.luminance(card.getPixel(5, 5)) > 0.8f)
    }

    /** Un quadro alto e stretto non deve dare una cartolina lunghissima. */
    @Test
    fun quadroAltoETitoloLungo() {
        val card = crea("Un titolo lunghissimo che non sta in una riga sola e nemmeno in due righe ".repeat(3), 600, 1080)
        assertTrue("${card.width}x${card.height}", card.height <= 1920)
        assertTrue(card.count(200, 40, 40) > 20_000)
    }

    /** Foto coricata: sulla cartolina il quadro è largo, quindi la cartolina è bassa. */
    @Test
    fun quadroGirato() {
        fun height(rotation: Int): Int {
            val card = Postcard("X", "2026", foto(600, 1080), emptyList(), rotation)
            return BitmapFactory.decodeFile(runBlocking { PostcardMaker(dir).make(card) }.path).height
        }
        assertTrue(height(90) < height(0) - 400)
    }

    @Test
    fun fotoMancanteNonLasciaFile() {
        assertThrows(IOException::class.java) {
            runBlocking { PostcardMaker(dir).make(Postcard("X", "", File(cache, "non-esiste.jpg"), emptyList())) }
        }
        assertTrue(dir.listFiles().orEmpty().isEmpty())
    }
}
