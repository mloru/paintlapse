package it.mirkolorusso.paintlapse

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** La scheda di un quadro, dalla lista alla cartolina. Solo build debug. */
@RunWith(AndroidJUnit4::class)
class PaintingCardTest {
    private val db = ResetAppDatabaseRule(seedTitle = "Girasoli")
    private val rule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val catena: RuleChain = RuleChain.outerRule(db).around(rule)

    private val app get() = rule.activity.application as PaintLapseApp

    /** Tela bianca, con la parte sinistra dipinta di rosso per [painted] della larghezza. */
    private fun aggiungi(giorno: Int, painted: Double, allineata: Boolean = true) {
        val path = "paintings/${db.seededId}/$giorno.jpg"
        val file = File(app.filesDir, path).also { it.parentFile!!.mkdirs() }
        val bitmap = Bitmap.createBitmap(1354, 1080, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(232, 230, 224)) }
        val red = android.graphics.Paint().apply { color = Color.rgb(200, 40, 40) }
        android.graphics.Canvas(bitmap).drawRect(Rect(0, 0, (1354 * painted).toInt(), 1080), red)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        runBlocking {
            app.container.paintingRepository.addSession(
                db.seededId, path, aeLocked = true, awbLocked = true, takenAt = Instant.parse("2026-12-0${giorno}T10:00:00Z"),
                alignedPath = path.takeIf { allineata }, alignmentScore = if (allineata) 0.9 else 0.0,
            )
        }
    }

    private fun finisci() = runBlocking { app.container.database.paintingDao().finish(db.seededId, Instant.parse("2027-01-10T10:00:00Z")) }

    private fun aspetta(testo: String, millis: Long = 10_000) =
        rule.waitUntil(millis) { rule.onAllNodes(hasText(testo, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    private fun aspettaTag(tag: String) =
        rule.waitUntil(10_000) { rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }

    private fun apriDalMenu() {
        aspetta("Girasoli")
        rule.onNodeWithContentDescription("Opzioni di Girasoli").performClick()
        rule.onNodeWithText("Scheda").performClick()
    }

    @Test
    fun inCorsoSiApreDalMenuENonContaLaTelaBianca() {
        aggiungi(1, 0.0)
        aggiungi(2, 0.4)
        apriDalMenu()
        aspetta("2 sessioni")
        rule.onNodeWithText("Iniziato il", substring = true).assertExists()
        rule.onNodeWithText("Finito il", substring = true).assertDoesNotExist()
        aspettaTag("colori")
        // Un solo colore: il bianco della tela non dipinta non conta.
        rule.onNodeWithContentDescription("1 colore principale").assertExists()
    }

    @Test
    fun finitoSiApreConUnToccoEContaAncheIlBianco() {
        aggiungi(1, 0.0)
        aggiungi(2, 0.4)
        finisci()
        aspetta("Finito")
        rule.onNodeWithText("Girasoli").performClick()
        aspetta("Finito il 10 gennaio 2027")
        aspettaTag("colori")
        rule.onNodeWithContentDescription("2 colori principali").assertExists()
    }

    @Test
    fun laLineaTraPrimaEDopoSiTrascina() {
        aggiungi(1, 0.0)
        aggiungi(2, 1.0)
        apriDalMenu()
        aspettaTag("prima-e-dopo")
        val node = rule.onNodeWithTag("prima-e-dopo")
        fun position() = node.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current
        assertEquals(0.5f, position(), 0.01f)
        node.performTouchInput {
            down(center)
            repeat(10) { moveBy(androidx.compose.ui.geometry.Offset(width * 0.03f, 0f)) }
            up()
        }
        rule.waitForIdle()
        assertTrue("posizione ${position()}", position() > 0.7f)
        // Con TalkBack si sposta senza trascinare.
        node.performSemanticsAction(SemanticsActions.SetProgress) { it(0.1f) }
        rule.waitForIdle()
        assertEquals(0.1f, position(), 0.01f)
    }

    @Test
    fun conUnaFotoSolaNienteConfronto() {
        aggiungi(1, 0.5)
        apriDalMenu()
        aspetta("1 sessione")
        rule.waitUntil(10_000) { rule.onAllNodes(hasContentDescription("Il quadro oggi")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("prima-e-dopo").assertDoesNotExist()
    }

    @Test
    fun senzaFotoRaddrizzateLoDiceENienteCartolina() {
        aggiungi(1, 0.5, allineata = false)
        apriDalMenu()
        aspetta("Qui compariranno")
        rule.onNodeWithText("Condividi la cartolina").assertDoesNotExist()
        rule.onNodeWithText("Nuova foto").performScrollTo().assertIsDisplayed()
    }

    /** Mentre la foto si carica il suo spazio c'è già: altrimenti i pulsanti sotto si spostano proprio mentre lei li tocca. */
    @Test
    fun iPulsantiNonSiSpostanoQuandoArrivaLaFoto() {
        aggiungi(1, 0.0)
        aggiungi(2, 0.6)
        val tops = mutableListOf<Float>()
        apriDalMenu()
        // Prima misura appena la scheda compare, le altre a foto caricata.
        rule.waitUntil(10_000) { rule.onAllNodes(hasText("Iniziato il", substring = true)).fetchSemanticsNodes().also { n -> n.firstOrNull()?.let { tops += it.positionInRoot.y } }.isNotEmpty() }
        aspettaTag("prima-e-dopo")
        rule.waitForIdle()
        tops += rule.onNodeWithText("Iniziato il", substring = true).fetchSemanticsNode().positionInRoot.y
        assertEquals("$tops", tops.last(), tops.first(), 2f)
    }

    @Test
    fun fotoIllegibileLoDice() {
        aggiungi(1, 0.5)
        File(app.filesDir, "paintings/${db.seededId}/1.jpg").writeText("non è una foto")
        apriDalMenu()
        aspetta("Non riesco ad aprire questa foto.")
    }

    @Test
    fun condivideLaCartolina() {
        aggiungi(1, 0.0)
        aggiungi(2, 0.6)
        apriDalMenu()
        aspettaTag("colori")
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val dir = File(app.cacheDir, "cartoline").also { it.deleteRecursively() }
        // Il foglio di condivisione non si apre davvero: si risponde al suo posto.
        val monitor = Instrumentation.ActivityMonitor(
            IntentFilter(Intent.ACTION_CHOOSER), Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null), true,
        )
        instrumentation.addMonitor(monitor)
        try {
            rule.onNodeWithText("Condividi la cartolina").performScrollTo().performClick()
            rule.waitUntil(10_000) { monitor.hits > 0 }
        } finally {
            instrumentation.removeMonitor(monitor)
        }
        assertEquals(1, dir.listFiles()!!.size)
        assertTrue(dir.listFiles()!!.single().name.startsWith("Girasoli"))
    }

    @Test
    fun dataDiAcquistoELinkSiAggiungonoESiTolgono() {
        aggiungi(1, 0.5)
        apriDalMenu()
        aspetta("Iniziato il")
        rule.onNodeWithText("Comprato il", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Apri la pagina del kit").assertDoesNotExist()

        rule.onNodeWithText("Modifica").performScrollTo().performClick()
        rule.onNodeWithText("Finito").assertDoesNotExist()
        rule.onNodeWithText("Scegli").performClick()
        rule.onNodeWithText("Va bene").performClick() // il calendario parte da oggi
        rule.onNode(hasSetTextAction()).performTextInput("non è un link")
        rule.onNodeWithText("Salva").performClick()
        rule.onNodeWithText("Non sembra un indirizzo web", substring = true).assertIsDisplayed()
        rule.onNode(hasSetTextAction()).performTextReplacement("www.kit.it/maiale")
        rule.onNodeWithText("Salva").performClick()

        aspetta("Comprato il")
        val saved = runBlocking { app.container.paintingRepository.getPainting(db.seededId) }!!
        assertEquals("https://www.kit.it/maiale", saved.link)
        assertEquals(java.time.LocalDate.now(), saved.purchasedOn)

        val monitor = Instrumentation.ActivityMonitor(
            IntentFilter(Intent.ACTION_VIEW).apply { addDataScheme("https") }, Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null), true,
        )
        InstrumentationRegistry.getInstrumentation().addMonitor(monitor)
        try {
            rule.onNodeWithText("Apri la pagina del kit").performScrollTo().performClick()
            rule.waitUntil(15_000) { monitor.hits > 0 }
        } finally {
            InstrumentationRegistry.getInstrumentation().removeMonitor(monitor)
        }

        rule.onNodeWithText("Modifica").performScrollTo().performClick()
        rule.onNodeWithText("Togli").performClick()
        rule.onNode(hasSetTextAction()).performTextReplacement("")
        rule.onNodeWithText("Salva").performClick()
        rule.waitUntil(15_000) { rule.onAllNodes(hasText("Comprato il", substring = true)).fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithText("Apri la pagina del kit").assertDoesNotExist()
    }
}
