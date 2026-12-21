package it.mirkolorusso.paintlapse

import android.Manifest
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import it.mirkolorusso.paintlapse.ui.paintings.fakePaintings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavigationTest {
    // Senza permesso il dialogo di sistema coprirebbe l'app e pressBack chiuderebbe il dialogo.
    @get:Rule(order = 0)
    val permesso: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.CAMERA)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    @Test
    fun dalla_lista_alla_camera_sopravvive_al_recreate_e_torna_indietro() {
        val quadro = fakePaintings[1]
        val segnaposto = rule.activity.getString(R.string.camera_titolo, quadro.id)

        rule.onNodeWithText(quadro.title).performClick()
        rule.onNodeWithText(segnaposto).assertExists()

        rule.activityRule.scenario.recreate()
        rule.onNodeWithText(segnaposto).assertExists()

        pressBack()
        rule.onNodeWithText(segnaposto).assertDoesNotExist()
        rule.onNodeWithText(quadro.title).assertExists()
    }
}
