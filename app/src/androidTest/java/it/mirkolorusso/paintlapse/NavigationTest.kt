package it.mirkolorusso.paintlapse

import android.Manifest
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso.pressBack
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

    @Test
    fun nuovoQuadro_apreLaCamera_sopravvive_e_compareInLista() {
        val titolo = "Girasoli d'estate è così"

        rule.onNodeWithText("Qui troverai", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Nuovo quadro", useUnmergedTree = true).performClick()
        rule.onNode(hasSetTextAction()).performTextInput(titolo)
        rule.onNodeWithText("Crea").performClick()

        rule.waitUntil(5_000) { rule.cameraTitleShown() }
        rule.activityRule.scenario.recreate()
        assertTrue(rule.cameraTitleShown())

        pressBack()
        rule.onNodeWithText(titolo).assertIsDisplayed()
        rule.onNodeWithText("Iniziato il", substring = true).assertIsDisplayed()

        rule.activityRule.scenario.recreate()
        rule.onNodeWithText(titolo).assertIsDisplayed()
    }

    @Test
    fun titoloVuoto_creaIlQuadroPredefinito() {
        rule.onNodeWithText("Nuovo quadro", useUnmergedTree = true).performClick()
        rule.onNodeWithText("Crea").performClick()
        rule.waitUntil(5_000) { rule.cameraTitleShown() }
        pressBack()
        rule.onNodeWithText("Quadro del ", substring = true).assertIsDisplayed()
    }
}

/** Titolo della camera «Quadro N»: la regex esclude la riga di lista «Quadro del 21 dicembre». */
private fun androidx.compose.ui.test.junit4.ComposeTestRule.cameraTitleShown(): Boolean =
    onAllNodes(
        androidx.compose.ui.test.SemanticsMatcher("testo «Quadro N»") { node ->
            node.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)
                ?.any { it.text.matches(Regex("Quadro \\d+")) } == true
        },
    ).fetchSemanticsNodes().isNotEmpty()
