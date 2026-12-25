package it.mirkolorusso.paintlapse

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import it.mirkolorusso.paintlapse.ui.update.UpdateBanner
import it.mirkolorusso.paintlapse.ui.update.UpdateViewModel
import it.mirkolorusso.paintlapse.update.InstalledVersion
import it.mirkolorusso.paintlapse.update.updatedNotice
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Dopo un aggiornamento: un banner solo, con dentro le novità. Chiuso, non torna fino al prossimo. */
class UpdatedNoticeTest {
    @get:Rule val rule = createComposeRule()
    private val container = (ApplicationProvider.getApplicationContext<android.content.Context>() as PaintLapseApp).container
    private val store = container.updateStore

    @After fun ripristina() = store.update { it.copy(lastLaunchedVersion = 0) }

    /** Ogni chiamata è come un nuovo avvio della 1.3.1 (versionCode 6). */
    private fun viewModel() = UpdateViewModel(
        container.updateCoordinator, enabled = false, container.cameraDiagnosticsStore.record, container.news, InstalledVersion(6, "1.3.1"),
    )

    private fun aggiornataDa(versione: Long) = store.update { it.copy(lastLaunchedVersion = versione) }

    private fun nonTorna() {
        rule.onNodeWithText("stata aggiornata", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Che cosa c'è di nuovo").assertDoesNotExist()
        assertFalse(updatedNotice(store.record.value, 6))
        assertTrue(viewModel().uiState.value.run { !bannerIsUpdatedNotice && news.isEmpty() })
        assertTrue("al prossimo aggiornamento ricompare", updatedNotice(store.record.value, 7))
    }

    @Test
    fun leNovitaSiApronoDalBannerESiChiudonoInsieme() {
        aggiornataDa(5)
        val vm = viewModel()
        val state = StateRestorationTester(rule)
        state.setContent { UpdateBanner(vm = vm) }
        rule.onNodeWithText("aggiornata alla versione 1.3.1", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Che cosa c'è di nuovo").assertDoesNotExist() // non si apre da solo
        rule.onNodeWithText("Novità").performClick()
        rule.onNodeWithText("Versione 1.3.1").assertIsDisplayed()
        rule.onNodeWithText("24 dicembre 2026").assertIsDisplayed()
        rule.onNodeWithText("Versione 1.3.0").assertDoesNotExist()
        state.emulateSavedInstanceStateRestore() // rotazione
        rule.onNodeWithText("Versione 1.3.1").assertIsDisplayed()
        rule.onNodeWithText("Chiudi").performClick()
        nonTorna()
    }

    @Test
    fun chiusoIlBannerNonTornano() {
        aggiornataDa(5)
        val vm = viewModel()
        rule.setContent { UpdateBanner(vm = vm) }
        rule.onNodeWithText("Ho capito").performClick()
        nonTorna()
    }

    @Test
    fun seHaSaltatoVersioniLeRaccontaTutte() {
        aggiornataDa(4)
        assertTrue(viewModel().uiState.value.news.map { it.name } == listOf("1.3.1", "1.3.0"))
    }
}
