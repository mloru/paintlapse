package it.mirkolorusso.paintlapse.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import it.mirkolorusso.paintlapse.data.PaintingOverview
import it.mirkolorusso.paintlapse.data.PaintingStatus
import it.mirkolorusso.paintlapse.ui.paintings.MAX_TITLE_LENGTH
import it.mirkolorusso.paintlapse.ui.paintings.PaintingListScreen
import it.mirkolorusso.paintlapse.ui.paintings.PaintingListUiState
import it.mirkolorusso.paintlapse.ui.theme.PaintLapseTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Schermata senza ViewModel né database: lo stato lo decide il test (state hoisting). */
class PaintingListScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val created = mutableListOf<Pair<String, String>>()

    private fun mostra(stato: PaintingListUiState) {
        rule.setContent {
            PaintLapseTheme {
                PaintingListScreen(
                    uiState = stato,
                    onPaintingClick = {},
                    onOpenUpdates = {},
                    onCreatePainting = { input, fallback -> created += input to fallback },
                    today = LocalDate.of(2026, 12, 21),
                    zone = ZoneOffset.UTC,
                )
            }
        }
    }

    private fun quadro(id: Long, titolo: String, stato: PaintingStatus = PaintingStatus.IN_PROGRESS, sessioni: Int = 0) =
        PaintingOverview(id, titolo, Instant.parse("2026-12-03T10:00:00Z"), stato, sessioni)

    @Test
    fun caricamentoNonMostraLoStatoVuoto() {
        mostra(PaintingListUiState.Loading)
        rule.onNodeWithText("Carico i quadri…").assertDoesNotExist()
        rule.onNodeWithText("Qui troverai", substring = true).assertDoesNotExist()
    }

    @Test
    fun statoVuotoSpiegaCosaFare() {
        mostra(PaintingListUiState.Loaded(emptyList()))
        rule.onNodeWithText("Qui troverai", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Nuovo quadro", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun ilPulsanteNuovoQuadroHaUnaDescrizioneEUnaAzioneDiClic() {
        mostra(PaintingListUiState.Loaded(emptyList()))
        rule.onNodeWithContentDescription("Nuovo quadro").assertHasClickAction()
        // Una sola descrizione: il testo interno non deve essere letto una seconda volta.
        rule.onAllNodesWithContentDescription("Nuovo quadro").assertCountEquals(1)
    }

    @Test
    fun rigaConDataESessioni() {
        mostra(PaintingListUiState.Loaded(listOf(quadro(1, "Girasoli", sessioni = 12), quadro(2, "Faro", sessioni = 1))))
        rule.onNodeWithText("Girasoli").assertIsDisplayed()
        rule.onNodeWithText("Iniziato il 3 dic 2026 · 12 sessioni").assertIsDisplayed()
        rule.onNodeWithText("Iniziato il 3 dic 2026 · 1 sessione").assertIsDisplayed()
        rule.onNodeWithText("Finito").assertDoesNotExist()
    }

    @Test
    fun etichettaFinitoSoloPerIQuadriFiniti() {
        mostra(PaintingListUiState.Loaded(listOf(quadro(1, "Girasoli"), quadro(2, "Faro", PaintingStatus.FINISHED))))
        rule.onNodeWithText("Finito").assertIsDisplayed()
    }

    private fun apriDialog() = rule.onNodeWithText("Nuovo quadro", useUnmergedTree = true).performClick()

    @Test
    fun titoloVuotoUsaIlPredefinito() {
        mostra(PaintingListUiState.Loaded(emptyList()))
        apriDialog()
        rule.waitForIdle() // il campo prende il fuoco e solo allora mostra il suggerimento
        rule.onNodeWithText("Quadro del 21 dicembre").assertIsDisplayed()
        rule.onNodeWithText("Crea").performClick()
        assertEquals(listOf("" to "Quadro del 21 dicembre"), created)
        rule.onNodeWithText("Come si chiama il quadro?").assertDoesNotExist()
    }

    @Test
    fun titoloScrittoArrivaTalQuale() {
        mostra(PaintingListUiState.Loaded(emptyList()))
        apriDialog()
        rule.onNode(hasSetTextAction()).performTextInput("L'albero è così")
        rule.onNodeWithText("Crea").performClick()
        assertEquals("L'albero è così", created.single().first)
    }

    @Test
    fun ilCampoNonAccettaOltreIlMassimo() {
        mostra(PaintingListUiState.Loaded(emptyList()))
        apriDialog()
        rule.onNode(hasSetTextAction()).performTextInput("a".repeat(MAX_TITLE_LENGTH + 10))
        rule.onNodeWithText("Crea").performClick()
        assertEquals(MAX_TITLE_LENGTH, created.single().first.length)
    }

    @Test
    fun annullaChiudeSenzaCreare() {
        mostra(PaintingListUiState.Loaded(emptyList()))
        apriDialog()
        rule.onNodeWithText("Annulla").performClick()
        rule.onNodeWithText("Come si chiama il quadro?").assertDoesNotExist()
        assertTrue(created.isEmpty())
    }
}
