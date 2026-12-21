package it.mirkolorusso.paintlapse

import android.Manifest
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import org.junit.rules.RuleChain
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CameraPreviewTest {
    // Usa il database reale dell'app (vedi ResetAppDatabaseRule): svuotato, con un solo quadro.
    private val db = ResetAppDatabaseRule(seedTitle = "Girasoli")
    private val permesso: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.CAMERA)
    private val rule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val catena: RuleChain = RuleChain.outerRule(db).around(permesso).around(rule)

    @Test
    fun con_il_permesso_concesso_arriva_la_superficie_dell_anteprima() {
        rule.onNodeWithText("Girasoli").performClick()

        // Il nodo "anteprima" esiste solo quando CameraX ha consegnato lo SurfaceRequest.
        rule.waitUntil(timeoutMillis = 5_000) {
            rule.onAllNodes(hasTestTag("anteprima")).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("anteprima").assertExists()
        // Titolo vero del quadro (non più «Quadro N») e pulsante di scatto attivo.
        rule.onNodeWithText("Girasoli").assertExists()
        rule.onNodeWithContentDescription("Scatta").assertExists()
    }
}
