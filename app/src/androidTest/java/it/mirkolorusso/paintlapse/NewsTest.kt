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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** La pagina con le novità di tutte le versioni. L'avviso dopo un aggiornamento: `UpdatedNoticeTest`. */
@RunWith(AndroidJUnit4::class)
class NewsTest {
    private val rule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val catena: RuleChain = RuleChain.outerRule(ResetAppDatabaseRule(seedTitle = "Girasoli")).around(rule)

    private fun aspetta(testo: String) =
        rule.waitUntil(15_000) { rule.onAllNodes(hasText(testo, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun laPaginaElencaTutteLeVersioni() {
        aspetta("Girasoli")
        rule.onNodeWithText("stata aggiornata", substring = true).assertDoesNotExist()
        rule.onNodeWithContentDescription("Altre opzioni").performClick()
        rule.onNodeWithText("Cronologia aggiornamenti").performClick()
        aspetta("Versione ") // la più recente; le altre possono essere più in basso
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("24 dicembre 2026, ore 21:16"))
        rule.onNodeWithText("24 dicembre 2026, ore 21:16").assertIsDisplayed() // lo stesso giorno della 1.3.0
        for (version in listOf("1.3.1", "1.3.0", "1.2.0", "1.1.1", "1.1.0", "1.0")) {
            rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Versione $version"))
            rule.onNodeWithText("Versione $version").assertIsDisplayed()
        }
        rule.onNodeWithContentDescription("Indietro").performClick()
        aspetta("I miei quadri")
    }
}
