package it.mirkolorusso.paintlapse

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import it.mirkolorusso.paintlapse.ui.update.UpdateBanner
import it.mirkolorusso.paintlapse.ui.update.UpdateScreen
import it.mirkolorusso.paintlapse.ui.update.UpdateViewModel
import it.mirkolorusso.paintlapse.update.InstalledVersion
import it.mirkolorusso.paintlapse.update.OfferedVersion
import it.mirkolorusso.paintlapse.update.UpdateCoordinator
import it.mirkolorusso.paintlapse.update.UpdateOutcome
import it.mirkolorusso.paintlapse.update.UpdateRecord
import it.mirkolorusso.paintlapse.update.UpdateStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

private const val STORE = "prova-aggiornamento-pronto"

private const val CHANGELOG = """
## 9.1 (versionCode 901) — 02/01/2027, 10:00
### Novità
- La cosa nuova.

## 9.0 (versionCode 900) — 01/01/2027, 10:00
### Novità
- Questa ce l'ha già.
"""

/** Un aggiornamento pronto: quale versione è, le novità prima di installarlo, un pulsante solo per installarlo. */
class UpdateReadyTest {
    @get:Rule val rule = createComposeRule()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val container = (context as PaintLapseApp).container

    // Registro tutto suo: in quello dell'app scrive anche il controllo vero, che parte all'avvio negli altri test.
    private val store = UpdateStore(context, STORE)
    private val coordinator = UpdateCoordinator(context, container.updateManager, store, enabled = false, CoroutineScope(Dispatchers.Default))

    @After fun ripristina() {
        context.deleteSharedPreferences(STORE)
    }

    private fun pronto(changelog: String = CHANGELOG): UpdateViewModel {
        store.update { UpdateRecord(UpdateOutcome.SCHEDULED, versionCode = 901, at = 1, offered = OfferedVersion(901, "9.1", changelog)) }
        return UpdateViewModel(
            coordinator, enabled = true, container.cameraDiagnosticsStore.record, container.news, InstalledVersion(900, "9.0"),
        )
    }

    @Test
    fun ilBannerMostraLeNovitaERestaDopoAverleLette() {
        val vm = pronto()
        rule.setContent { UpdateBanner(vm = vm) }
        rule.onNodeWithText("l'aggiornamento 9.1", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Novità").performClick()
        rule.onNodeWithText("La cosa nuova.").assertIsDisplayed()
        rule.onNodeWithText("Questa ce l'ha già.").assertDoesNotExist()
        rule.onNodeWithText("Chiudi").performClick()
        rule.onNodeWithText("La cosa nuova.").assertDoesNotExist()
        rule.onNodeWithText("Installa ora").assertIsDisplayed()
    }

    @Test
    fun nellaSchermataRestaSoloInstallaOra() {
        val vm = pronto()
        rule.setContent { UpdateScreen(onBack = {}, vm = vm) }
        rule.onNodeWithText("Installa ora").assertIsDisplayed()
        rule.onNodeWithText("Controlla ora").assertDoesNotExist()
        rule.onNodeWithText("Novità").performClick()
        rule.onNodeWithText("La cosa nuova.").assertIsDisplayed()
    }

    @Test
    fun senzaNovitaLeggibiliNientePulsanteMaSiInstalla() {
        val vm = pronto(changelog = "## 9.1 (versionCode 901) — 45/13/2027, 10:00\n### Novità\n- x")
        rule.setContent { UpdateBanner(vm = vm) }
        rule.onNodeWithText("Installa ora").assertIsDisplayed()
        rule.onNodeWithText("Novità").assertDoesNotExist()
    }

    @Test
    fun laVersionePropostaSiRicordaDopoUnRiavvio() {
        pronto()
        assertEquals(store.record.value, UpdateStore(context, STORE).record.value)
    }
}
