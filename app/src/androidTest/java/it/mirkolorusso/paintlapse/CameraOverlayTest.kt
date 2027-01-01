package it.mirkolorusso.paintlapse

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import it.mirkolorusso.paintlapse.ui.camera.OverlaySettingsStore
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** Overlay dell'ultima foto sulla schermata di scatto, con la camera virtuale dell'emulatore. Solo build debug. */
@RunWith(AndroidJUnit4::class)
class CameraOverlayTest {
    private val db = ResetAppDatabaseRule(seedTitle = "Girasoli")
    private val permesso: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.CAMERA)
    private val rule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val catena: RuleChain = RuleChain.outerRule(db).around(permesso).around(rule)

    private val app get() = rule.activity.application as PaintLapseApp
    private val slider = "Opacità della foto precedente"

    /** Foto sintetica 300×400 nel posto in cui le mette ShotSaver, più la sessione che la descrive. */
    private fun aggiungiSessione(scriviFile: Boolean) {
        val path = "paintings/${db.seededId}/20261221-100000-000.jpg"
        if (scriviFile) {
            val file = File(app.filesDir, path).also { it.parentFile!!.mkdirs() }
            val bitmap = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        }
        runBlocking { app.container.paintingRepository.addSession(db.seededId, path, aeLocked = false, awbLocked = false) }
    }

    private fun apriLaSchermataDiScatto() {
        rule.onNodeWithText("Girasoli").performClick()
        rule.waitUntil(10_000) { runCatching { rule.onNodeWithContentDescription("Scatta").assertIsEnabled() }.isSuccess }
    }

    private fun ComposeTestRule.esiste(tag: String) = onAllNodesWithTagCount(tag) > 0
    private fun ComposeTestRule.onAllNodesWithTagCount(tag: String) =
        onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.TestTag, tag)).fetchSemanticsNodes().size

    @Test
    fun overlayVisibileConOpacita40ENascondiMostra() {
        aggiungiSessione(scriviFile = true)
        apriLaSchermataDiScatto()
        rule.waitUntil(15_000) { rule.esiste("overlay") }
        rule.onNodeWithContentDescription(slider)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "40%"))

        rule.onNodeWithText("Nascondi foto").performClick()
        rule.waitUntil(15_000) { !rule.esiste("overlay") }
        rule.onNodeWithText("Mostra foto").performClick()
        rule.waitUntil(15_000) { rule.esiste("overlay") }
    }

    @Test
    fun ilContornoSiSpegneESiRicorda() {
        aggiungiSessione(scriviFile = true)
        apriLaSchermataDiScatto()
        rule.waitUntil(15_000) { rule.esiste("overlay") }
        rule.onNodeWithText("Contorno").assertIsSelected().performClick()
        rule.onNodeWithText("Contorno").assertIsNotSelected()
        rule.waitUntil(15_000) { !OverlaySettingsStore(app).snap }
        rule.onNodeWithText("Contorno").performClick()
        rule.waitUntil(15_000) { OverlaySettingsStore(app).snap }
    }

    @Test
    fun iConsigliSiVedonoPrimaDiScattareESiSpengono() {
        apriLaSchermataDiScatto()
        rule.waitUntil(15_000) { rule.onAllNodes(hasText("Meglio di giorno", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        aggiungiSessione(scriviFile = true)
        rule.waitUntil(15_000) { rule.onAllNodes(hasText("L'ultima foto del quadro", substring = true)).fetchSemanticsNodes().isNotEmpty() }

        rule.onNodeWithText("Consigli").assertIsSelected().performClick()
        rule.onNodeWithText("Consigli").assertIsNotSelected()
        rule.onNodeWithText("L'ultima foto del quadro", substring = true).assertDoesNotExist()
        rule.waitUntil(15_000) { !OverlaySettingsStore(app).tips }
    }

    @Test
    fun alPrimoScattoNienteOverlayNeSlider() {
        apriLaSchermataDiScatto()
        rule.waitUntil(15_000) { rule.onAllNodes(hasText("Primo scatto", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("la tela ancora bianca, prima di dipingere", substring = true).assertExists()
        assertEquals(false, rule.esiste("overlay"))
        assertEquals(false, rule.esiste("contorno"))
        rule.onNodeWithContentDescription(slider).assertDoesNotExist()
        rule.onNodeWithText("Contorno").assertDoesNotExist()
    }

    @Test
    fun fileMancanteNienteOverlayNessunCrash() {
        aggiungiSessione(scriviFile = false)
        apriLaSchermataDiScatto() // la camera funziona comunque
        // La decodifica gira su Dispatchers.IO e waitForIdle non la aspetta: si lascia un margine (la decodifica di un file
        // mancante è immediata) perché un eventuale crash o un overlay fantasma emergano prima delle asserzioni.
        rule.waitForIdle()
        Thread.sleep(1_500)
        rule.waitForIdle()
        assertEquals(false, rule.esiste("overlay"))
        rule.onNodeWithContentDescription(slider).assertDoesNotExist()
        assertEquals(0, rule.onAllNodes(hasText("Primo scatto", substring = true)).fetchSemanticsNodes().size)
    }

    @Test
    fun opacitaRicordataInUnaNuovaIstanzaDelloStore() {
        aggiungiSessione(scriviFile = true)
        apriLaSchermataDiScatto()
        rule.waitUntil(15_000) { rule.esiste("overlay") }
        rule.onNodeWithContentDescription(slider).performSemanticsAction(SemanticsActions.SetProgress) { it(0.7f) }
        rule.onNodeWithContentDescription(slider)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "70%"))
        // Come dopo la morte del processo: un oggetto nuovo, che legge dalle SharedPreferences. apply() è asincrono: si attende.
        rule.waitUntil(15_000) { OverlaySettingsStore(app).opacity == 0.7f }
    }
}
