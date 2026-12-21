package it.mirkolorusso.paintlapse

import android.Manifest
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import it.mirkolorusso.paintlapse.ui.paintings.fakePaintings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CameraPreviewTest {
    @get:Rule(order = 0)
    val permesso: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.CAMERA)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun con_il_permesso_concesso_arriva_la_superficie_dell_anteprima() {
        rule.onNodeWithText(fakePaintings[1].title).performClick()

        // Il nodo "anteprima" esiste solo quando CameraX ha consegnato lo SurfaceRequest.
        rule.waitUntil(timeoutMillis = 5_000) {
            rule.onAllNodes(hasTestTag("anteprima")).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag("anteprima").assertExists()
    }
}
