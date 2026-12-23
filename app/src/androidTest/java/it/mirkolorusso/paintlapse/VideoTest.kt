package it.mirkolorusso.paintlapse

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** Dalle foto al video pronto da condividere. Solo build debug. */
@RunWith(AndroidJUnit4::class)
class VideoTest {
    private val db = ResetAppDatabaseRule(seedTitle = "Girasoli")
    private val rule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val catena: RuleChain = RuleChain.outerRule(db).around(rule)

    private val app get() = rule.activity.application as PaintLapseApp
    private val videoDir get() = File(app.cacheDir, "video")

    private fun aggiungi(n: Int, allineata: Boolean = true) {
        val path = "paintings/${db.seededId}/$n.jpg"
        val file = File(app.filesDir, path).also { it.parentFile!!.mkdirs() }
        val bitmap = Bitmap.createBitmap(1354, 1080, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(40 * n, 120, 200 - 40 * n)) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        runBlocking {
            app.container.paintingRepository.addSession(
                db.seededId, path, aeLocked = true, awbLocked = true, takenAt = Instant.ofEpochSecond(n.toLong()),
                alignedPath = path.takeIf { allineata }, alignmentScore = if (allineata) 0.9 else 0.0,
            )
        }
    }

    private fun aspetta(testo: String, millis: Long = 5_000) =
        rule.waitUntil(millis) { rule.onAllNodes(hasText(testo, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    private fun apriVideo() {
        aspetta("Foto")
        rule.onNodeWithText("Foto").performClick()
        aspetta("Video")
        rule.onNodeWithText("Video").performClick()
    }

    @Test
    fun creaIlVideoECambiaTransizione() {
        videoDir.deleteRecursively()
        (1..3).forEach { aggiungi(it) }
        aggiungi(4, allineata = false)
        apriVideo()
        aspetta("Metto in fila 3 foto")
        rule.onNodeWithText("Stop-motion", substring = true).assertIsSelected()

        rule.onNodeWithText("Crea il video").performClick()
        aspetta("Condividi", 30_000)
        rule.waitUntil(5_000) { rule.onAllNodes(hasTestTag("video")).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(1, videoDir.listFiles()!!.size)

        // Cambiando transizione il video pronto non vale più.
        rule.onNodeWithText("Dissolvenza", substring = true).performClick()
        aspetta("Crea il video")
    }

    @Test
    fun conUnaFotoSpiegaCosaManca() {
        aggiungi(1)
        apriVideo()
        aspetta("servono almeno due foto")
        rule.onNodeWithText("Crea il video").assertDoesNotExist()
    }

    /** Si condividono solo i video: le foto e il resto dei dati non sono raggiungibili. */
    @Test
    fun ilProviderEsponeSoloIVideo() {
        val authority = "${app.packageName}.video"
        val video = File(videoDir.apply { mkdirs() }, "x.mp4")
        assertTrue(FileProvider.getUriForFile(app, authority, video).toString().startsWith("content://$authority/"))
        assertThrows(IllegalArgumentException::class.java) { FileProvider.getUriForFile(app, authority, File(app.filesDir, "paintings/1/1.jpg")) }
        assertThrows(IllegalArgumentException::class.java) { FileProvider.getUriForFile(app, authority, File(app.cacheDir, "update/a.apk")) }
    }
}
