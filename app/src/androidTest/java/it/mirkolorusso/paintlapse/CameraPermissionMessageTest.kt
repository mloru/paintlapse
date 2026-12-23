package it.mirkolorusso.paintlapse

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import it.mirkolorusso.paintlapse.ui.camera.CameraPermissionMessage
import it.mirkolorusso.paintlapse.ui.camera.CameraPermissionState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CameraPermissionMessageTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun testo(id: Int) = rule.activity.getString(id)

    @Test
    fun negato_mostra_la_spiegazione_e_riprova() {
        var riprovato = 0
        rule.setContent { CameraPermissionMessage(CameraPermissionState.DENIED, { riprovato++ }, {}) }

        rule.onNodeWithText(testo(R.string.camera_permesso_negato)).assertExists()
        rule.onNodeWithText(testo(R.string.camera_apri_impostazioni)).assertDoesNotExist()
        rule.onNodeWithText(testo(R.string.camera_riprova)).performClick()
        assertEquals(1, riprovato)
    }

    @Test
    fun negato_per_sempre_offre_le_impostazioni_e_riprova() {
        var riprovato = 0
        var impostazioni = 0
        rule.setContent {
            CameraPermissionMessage(CameraPermissionState.PERMANENTLY_DENIED, { riprovato++ }, { impostazioni++ })
        }

        rule.onNodeWithText(testo(R.string.camera_permesso_negato_sempre)).assertExists()
        rule.onNodeWithText(testo(R.string.camera_apri_impostazioni)).performClick()
        rule.onNodeWithText(testo(R.string.camera_riprova)).performClick()
        assertEquals(1, impostazioni)
        assertEquals(1, riprovato)
    }

    @Test
    fun concesso_non_mostra_nulla() {
        rule.setContent { CameraPermissionMessage(CameraPermissionState.GRANTED, {}, {}) }

        rule.onNodeWithText(testo(R.string.camera_riprova)).assertDoesNotExist()
    }
}
