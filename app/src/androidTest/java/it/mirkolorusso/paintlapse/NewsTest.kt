package it.mirkolorusso.paintlapse

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** Le novità dopo un aggiornamento e la pagina con tutte le versioni. Solo build debug. */
@RunWith(AndroidJUnit4::class)
class NewsTest {
    private val rule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val catena: RuleChain = RuleChain.outerRule(ResetAppDatabaseRule(seedTitle = "Girasoli")).around(rule)

    private val news get() = (rule.activity.application as PaintLapseApp).container.news

    private fun aspetta(testo: String) =
        rule.waitUntil(5_000) { rule.onAllNodes(hasText(testo, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    /** Come se la 1.3.1 (6) fosse stata appena installata sopra la 1.3.0 (5). */
    private fun aggiorna() {
        news.lastSeen = 5
        news.refresh(installed = 6)
        aspetta("Che cosa c'è di nuovo")
    }

    @Test
    fun dopoUnAggiornamentoLeMostraUnaVoltaSola() {
        aggiorna()
        rule.onNodeWithText("Versione 1.3.1").assertIsDisplayed()
        rule.onNodeWithText("24 dicembre 2026").assertIsDisplayed()
        rule.onNodeWithText("Non aspettare", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Versione 1.3.0").assertDoesNotExist()

        // Non ancora chiuso: una rotazione non lo fa sparire.
        rule.activityRule.scenario.recreate()
        aspetta("Che cosa c'è di nuovo")
        rule.onNodeWithText("Ho capito").performClick()
        rule.onNodeWithText("Che cosa c'è di nuovo").assertDoesNotExist()
        assertEquals(6L, news.lastSeen)
        news.refresh(installed = 6)
        assertTrue(news.unseen.value.isEmpty())
    }

    @Test
    fun laPaginaElencaTutteLeVersioni() {
        aspetta("Girasoli")
        rule.onNodeWithText("Che cosa c'è di nuovo").assertDoesNotExist()
        rule.onNodeWithContentDescription("Altre opzioni").performClick()
        rule.onNodeWithText("Novità").performClick()
        aspetta("Versione 1.3.1")
        for (version in listOf("1.3.0", "1.2.0", "1.1.1", "1.1.0", "1.0")) {
            rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Versione $version"))
            rule.onNodeWithText("Versione $version").assertIsDisplayed()
        }
        rule.onNodeWithContentDescription("Indietro").performClick()
        aspetta("I miei quadri")
    }
}
