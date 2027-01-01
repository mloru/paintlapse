package it.mirkolorusso.paintlapse

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** Dalla lista alle foto di un quadro. Solo build debug. */
@RunWith(AndroidJUnit4::class)
class PhotosTest {
    private val db = ResetAppDatabaseRule(seedTitle = "Girasoli")
    private val rule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val catena: RuleChain = RuleChain.outerRule(db).around(rule)

    private val app get() = rule.activity.application as PaintLapseApp

    private fun aggiungiFoto(giorno: Int, scriviFile: Boolean = true) {
        val path = "paintings/${db.seededId}/2026120$giorno-100000-000.jpg"
        if (scriviFile) {
            val file = File(app.filesDir, path).also { it.parentFile!!.mkdirs() }
            val bitmap = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        }
        runBlocking {
            app.container.paintingRepository.addSession(
                db.seededId, path, aeLocked = true, awbLocked = true, takenAt = Instant.parse("2026-12-0${giorno}T10:00:00Z"),
            )
        }
    }

    private fun aspettaTesto(testo: String) =
        rule.waitUntil(15_000) { rule.onAllNodes(hasText(testo)).fetchSemanticsNodes().isNotEmpty() }

    private fun apriFoto() {
        aspettaTesto("Foto")
        rule.onNodeWithText("Foto").performClick()
    }

    @Test
    fun siApreSullUltimaFotoESiScorreIndietro() {
        (1..3).forEach { aggiungiFoto(it) }
        apriFoto()

        aspettaTesto("3 di 3")
        rule.onNodeWithText("3 dicembre 2026", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Successiva").assertIsNotEnabled()
        rule.waitUntil(15_000) {
            rule.onAllNodes(hasContentDescription("Foto del 3 dicembre 2026", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }

        rule.onNodeWithText("Precedente").performClick()
        aspettaTesto("2 di 3")
        rule.onRoot().performTouchInput { swipeRight() }
        aspettaTesto("1 di 3")
        rule.onNodeWithText("Precedente").assertIsNotEnabled()

        rule.activityRule.scenario.recreate()
        aspettaTesto("1 di 3")

        rule.onNodeWithContentDescription("Indietro").performClick()
        aspettaTesto("I miei quadri")
    }

    /** «Ruota» gira tutte le foto del quadro insieme, e i file restano com'erano. */
    @Test
    fun ruotaGiraTutteLeFoto() {
        (1..2).forEach { aggiungiFoto(it) }
        val file = File(app.filesDir, "paintings/${db.seededId}/20261201-100000-000.jpg")
        val prima = file.readBytes()
        apriFoto()
        aspettaTesto("2 di 2")
        val foto = hasContentDescription("Foto del 2 dicembre 2026", substring = true)
        rule.waitUntil(15_000) { rule.onAllNodes(foto).fetchSemanticsNodes().isNotEmpty() }
        // Sfondo bianco attorno alla foto rossa: contando le righe rosse si vede se è alta o larga.
        fun larga(): Boolean {
            val image = rule.onNode(foto).captureToImage().asAndroidBitmap()
            fun rosso(x: Int, y: Int) = image.getPixel(x, y).let { Color.red(it) > 200 && Color.green(it) < 60 }
            return (0 until image.width).count { rosso(it, image.height / 2) } > (0 until image.height).count { rosso(image.width / 2, it) }
        }
        assertFalse(larga())
        rule.onNodeWithText("Ruota").performClick()
        rule.waitUntil(15_000) { larga() }
        rule.onNodeWithText("Precedente").performClick()
        aspettaTesto("1 di 2")
        assertEquals(90, runBlocking { app.container.paintingRepository.getPainting(db.seededId)!!.rotation })
        assertArrayEquals(prima, file.readBytes())
        repeat(3) { rule.onNodeWithText("Ruota").performClick() }
        rule.waitUntil(15_000) { runBlocking { app.container.paintingRepository.getPainting(db.seededId)!!.rotation } == 0 }
    }

    @Test
    fun fotoMancanteMostraUnMessaggio() {
        aggiungiFoto(1, scriviFile = false)
        apriFoto()
        aspettaTesto("Non riesco ad aprire questa foto.")
    }

    @Test
    fun senzaScattiNienteTastoFoto() {
        aspettaTesto("Girasoli")
        rule.onNodeWithText("Foto").assertDoesNotExist()
    }

    /** Esclusa perché tagliata: lei può riammetterla dal visore. */
    @Test
    fun fotoTagliataSiPuoUsareLoStesso() {
        aggiungiFoto(1)
        runBlocking {
            val repository = app.container.paintingRepository
            val session = repository.lastSession(db.seededId)!!
            repository.markCut(session.id, 0.9, 0.95)
        }
        // Senza bordi il visore chiederebbe prima quelli.
        runBlocking {
            val dao = app.container.database.paintingDao()
            dao.setCanvas(db.seededId, "altro.jpg", 0.1, 0.1, 0.9, 0.1, 0.9, 0.9, 0.1, 0.9)
        }
        apriFoto()
        aspettaTesto("Manca un pezzo di tela: questa foto è fuori dal video.")
        rule.onNodeWithText("Usala lo stesso").performClick()
        rule.waitUntil(10_000) { rule.onAllNodes(hasText("Usala lo stesso")).fetchSemanticsNodes().isEmpty() }
        assertTrue(runBlocking { app.container.paintingRepository.lastSession(db.seededId) }!!.keepCut)
    }

    @Test
    fun siEliminaUnaFotoSoloDopoLaConferma() {
        (1..3).forEach { aggiungiFoto(it) }
        apriFoto()
        aspettaTesto("3 di 3")
        rule.onNodeWithText("Elimina").performClick()
        rule.onNodeWithText("La foto del 3 dicembre 2026", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Annulla").performClick()
        rule.onNodeWithText("3 di 3").assertIsDisplayed()

        rule.onNodeWithText("Elimina").performClick()
        rule.onNodeWithText("Elimina la foto").performClick()
        aspettaTesto("2 di 2")
        rule.waitUntil(15_000) { !File(app.filesDir, "paintings/${db.seededId}/20261203-100000-000.jpg").exists() }
        assertTrue(File(app.filesDir, "paintings/${db.seededId}/20261202-100000-000.jpg").exists())
    }

    /** Tolta anche l'ultima, il quadro torna come appena creato. */
    @Test
    fun siEliminaLUnicaFoto() {
        aggiungiFoto(1)
        apriFoto()
        aspettaTesto("1 di 1")
        rule.onNodeWithText("Elimina").performClick()
        rule.onNodeWithText("Elimina la foto").performClick()
        aspettaTesto("Non ci sono ancora foto di questo quadro.")
        assertTrue(runBlocking { app.container.paintingRepository.getPainting(db.seededId) }!!.referencePhotoPath == null)
    }

    @Test
    fun ilQuadroSiRinominaSiFinisceESiElimina() {
        (1..2).forEach { aggiungiFoto(it) }
        val folder = File(app.filesDir, "paintings/${db.seededId}")
        aspettaTesto("Girasoli")
        rule.onNodeWithContentDescription("Opzioni di Girasoli").performClick()
        rule.onNodeWithText("Rinomina").performClick()
        rule.onNode(hasSetTextAction()).performTextInput(" gialli")
        rule.onNodeWithText("Salva").performClick()
        aspettaTesto("Girasoli gialli")

        rule.onNodeWithContentDescription("Opzioni di Girasoli gialli").performClick()
        rule.onNodeWithText("Segna come finito").performClick()
        rule.onNodeWithText("Il quadro è finito").performClick()
        rule.waitUntil(15_000) { rule.onAllNodes(hasText("Finito · ", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Opzioni di Girasoli gialli").performClick()
        rule.onNodeWithText("Non è ancora finito").performClick()
        rule.waitUntil(15_000) { rule.onAllNodes(hasText("Finito · ", substring = true)).fetchSemanticsNodes().isEmpty() }

        rule.onNodeWithContentDescription("Opzioni di Girasoli gialli").performClick()
        rule.onNodeWithText("Elimina").performClick()
        rule.onNodeWithText("Sparirà per sempre insieme alle sue 2 foto.").assertIsDisplayed()
        rule.onNodeWithText("Annulla").performClick()
        assertTrue(folder.exists())
        rule.onNodeWithContentDescription("Opzioni di Girasoli gialli").performClick()
        rule.onNodeWithText("Elimina").performClick()
        rule.onNodeWithText("Elimina il quadro").performClick()
        rule.waitUntil(15_000) { rule.onAllNodes(hasText("Qui troverai", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        rule.waitUntil(15_000) { !folder.exists() }
    }

    /** Bordi non trovati (foto tutta rossa) → indicazione, correzione a mano, foto raddrizzata. */
    @Test
    fun siIndicanoIBordiAMano() {
        aggiungiFoto(1)
        app.container.requestAlignment()
        apriFoto()
        rule.waitUntil(15_000) { rule.onAllNodes(hasText("Non ho trovato i bordi", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Foto intera").assertIsNotEnabled()

        rule.onNodeWithText("Bordi della tela").performClick()
        aspettaTesto("Salva")
        rule.waitUntil(15_000) { rule.onAllNodes(hasTestTag("angoli")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("angoli").performTouchInput {
            down(percentOffset(0.2f, 0.25f)); moveBy(androidx.compose.ui.geometry.Offset(60f, 60f)); moveBy(androidx.compose.ui.geometry.Offset(20f, 20f)); up()
        }
        rule.onNodeWithText("Salva").performClick()

        rule.waitUntil(15_000) { runCatching { rule.onNodeWithText("Foto intera").assertIsEnabled() }.isSuccess }
        val corners = runBlocking { app.container.paintingRepository.getPainting(db.seededId) }!!.corners!!
        assertTrue("angolo spostato: $corners", corners.topLeftX > 0.151 && corners.bottomRightX == 0.85)
        rule.onNodeWithText("Foto intera").performClick()
        aspettaTesto("Solo la tela")
    }
}
