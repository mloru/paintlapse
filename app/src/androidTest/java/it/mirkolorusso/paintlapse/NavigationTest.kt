package it.mirkolorusso.paintlapse

import android.Manifest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Usa il database REALE dell'app e lo svuota prima di partire (vedi [ResetAppDatabaseRule]): solo build debug,
 * solo emulatore o dispositivi di sviluppo.
 */
@RunWith(AndroidJUnit4::class)
class NavigationTest {
    // Senza permesso il dialogo di sistema coprirebbe l'app e pressBack chiuderebbe il dialogo.
    private val permesso: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.CAMERA)

    private val rule = createAndroidComposeRule<MainActivity>()

    // L'ordine conta: svuota il DB, concedi il permesso, poi parte l'Activity.
    @get:Rule
    val catena: RuleChain = RuleChain.outerRule(ResetAppDatabaseRule()).around(permesso).around(rule)

    /** Direttamente all'app: con il tasto, se la tastiera del titolo è ancora in arrivo, si chiuderebbe quella e non la schermata. */
    private fun indietro() = rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }

    @Test
    fun nuovoQuadro_apreLaCamera_sopravvive_e_compareInLista() {
        val titolo = "Girasoli d'estate è così"

        rule.onNodeWithText("Qui troverai", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Nuovo quadro", useUnmergedTree = true).performClick()
        rule.onNode(hasSetTextAction()).performTextInput(titolo)
        rule.onNodeWithText("Crea").performClick()

        rule.waitUntil(15_000) { rule.cameraShown() }
        rule.onNodeWithText(titolo).assertIsDisplayed()
        rule.activityRule.scenario.recreate()
        assertTrue(rule.cameraShown())
        rule.onNodeWithText(titolo).assertIsDisplayed()

        indietro()
        // Il titolo c'è in tutte e due le schermate: si aspetta ciò che c'è solo nella lista, a passaggio finito.
        rule.waitUntil(15_000) { rule.onNodeWithText("Iniziato il", substring = true).isDisplayed() }
        rule.onNodeWithText(titolo).assertIsDisplayed()

        rule.activityRule.scenario.recreate()
        rule.onNodeWithText(titolo).assertIsDisplayed()
    }

    @Test
    fun titoloVuoto_creaIlQuadroPredefinito() {
        rule.onNodeWithText("Nuovo quadro", useUnmergedTree = true).performClick()
        rule.onNodeWithText("Crea").performClick()
        rule.waitUntil(15_000) { rule.cameraShown() }
        indietro()
        rule.waitUntil(15_000) { rule.onNodeWithText("Iniziato il", substring = true).isDisplayed() }
        rule.onNodeWithText("Quadro del ", substring = true).assertIsDisplayed()
    }
}

/** La schermata di scatto è visibile: c'è il pulsante «Scatta» (il titolo è quello del quadro, uguale a quello in lista). */
private fun androidx.compose.ui.test.junit4.ComposeTestRule.cameraShown(): Boolean =
    onAllNodes(hasContentDescription("Scatta")).fetchSemanticsNodes().isNotEmpty()
