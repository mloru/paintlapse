package it.mirkolorusso.paintlapse

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** Dalla lista alle foto di un quadro. Solo build debug. */
@RunWith(AndroidJUnit4::class)
class PhotosTest {
    private val db = ResetAppDatabaseRule(seedTitle = "Girasoli")
    private val rule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val catena: RuleChain = RuleChain.outerRule(db).around(rule)

    private val app get() = rule.activity.application as PaintLapseApp

    private fun aggiungiFoto(giorno: Int, scriviFile: Boolean = true) {
        val path = "paintings/${db.seededId}/2026120$giorno-100000-000.jpg"
        if (scriviFile) {
            val file = File(app.filesDir, path).also { it.parentFile!!.mkdirs() }
            val bitmap = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        }
        runBlocking {
            app.container.paintingRepository.addSession(
                db.seededId, path, aeLocked = true, awbLocked = true, takenAt = Instant.parse("2026-12-0${giorno}T10:00:00Z"),
            )
        }
    }

    private fun aspettaTesto(testo: String) =
        rule.waitUntil(5_000) { rule.onAllNodes(hasText(testo)).fetchSemanticsNodes().isNotEmpty() }

    private fun apriFoto() {
        aspettaTesto("Foto")
        rule.onNodeWithText("Foto").performClick()
    }

    @Test
    fun siApreSullUltimaFotoESiScorreIndietro() {
        (1..3).forEach { aggiungiFoto(it) }
        apriFoto()

        aspettaTesto("3 di 3")
        rule.onNodeWithText("3 dicembre 2026", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Successiva").assertIsNotEnabled()
        rule.waitUntil(5_000) {
            rule.onAllNodes(hasContentDescription("Foto del 3 dicembre 2026", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }

        rule.onNodeWithText("Precedente").performClick()
        aspettaTesto("2 di 3")
        rule.onRoot().performTouchInput { swipeRight() }
        aspettaTesto("1 di 3")
        rule.onNodeWithText("Precedente").assertIsNotEnabled()

        rule.activityRule.scenario.recreate()
        aspettaTesto("1 di 3")

        rule.onNodeWithContentDescription("Indietro").performClick()
        aspettaTesto("I miei quadri")
    }

    @Test
    fun fotoMancanteMostraUnMessaggio() {
        aggiungiFoto(1, scriviFile = false)
        apriFoto()
        aspettaTesto("Non riesco ad aprire questa foto.")
    }

    @Test
    fun senzaScattiNienteTastoFoto() {
        aspettaTesto("Girasoli")
        rule.onNodeWithText("Foto").assertDoesNotExist()
    }
}
