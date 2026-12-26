package it.mirkolorusso.paintlapse

import android.Manifest
import android.graphics.BitmapFactory
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import it.mirkolorusso.paintlapse.align.PhotoSet
import it.mirkolorusso.paintlapse.photo.ShotFiles
import java.io.File
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** Scatto vero con la fotocamera virtuale dell'emulatore (`virtualscene`). Solo build debug, vedi [ResetAppDatabaseRule]. */
@RunWith(AndroidJUnit4::class)
class CaptureTest {
    private val db = ResetAppDatabaseRule(seedTitle = "Girasoli")
    private val permesso: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.CAMERA)
    private val rule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val catena: RuleChain = RuleChain.outerRule(db).around(permesso).around(rule)

    private val app get() = rule.activity.application as PaintLapseApp

    @Test
    fun scatta_torna_alla_lista_con_una_sessione_e_la_foto_salvata() {
        rule.onNodeWithText("Girasoli").performClick()
        rule.waitUntil(10_000) { rule.pulsanteScattaAttivo() }

        rule.onNodeWithContentDescription("Scatta").performClick()

        // La scena virtuale non contiene una tela: l'app lo dice, si chiude l'avviso e si esce. (Se trovasse un rettangolo, tornerebbe da sola.)
        rule.waitUntil(20_000) {
            rule.onAllNodes(hasText("Non trovo i bordi", substring = true) or hasText("1 sessione", substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
        if (rule.onAllNodes(hasText("Rifai la foto")).fetchSemanticsNodes().isNotEmpty()) {
            rule.onNodeWithText("Rifai la foto").performClick()
            rule.waitUntil(15_000) { rule.pulsanteScattaAttivo() }
            rule.activity.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        }

        // Poi la lista con il conteggio aggiornato.
        rule.waitUntil(15_000) { rule.onAllNodes(hasText("1 sessione", substring = true)).fetchSemanticsNodes().isNotEmpty() }

        val id = db.seededId
        val painting = runBlocking { app.container.paintingRepository.getPainting(id) }!!
        val session = runBlocking { app.container.paintingRepository.lastSession(id) }!!
        assertEquals("il primo scatto è il riferimento", session.originalPath, painting.referencePhotoPath)

        val file = File(app.filesDir, session.originalPath)
        assertTrue(file.isFile)
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, opts)
        assertTrue("lato lungo ≤ 2000, trovato ${opts.outWidth}x${opts.outHeight}", maxOf(opts.outWidth, opts.outHeight) <= 2000)
        assertTrue(opts.outWidth > 0)

        val leftovers = File(app.filesDir, "paintings/$id").listFiles().orEmpty().filter { it.extension == "tmp" }
        assertTrue("nessun .tmp rimasto: $leftovers", leftovers.isEmpty())
        assertTrue(File(app.cacheDir, ShotFiles.CACHE_DIR).listFiles().orEmpty().isEmpty())
        assertNotNull(session.takenAt)
        // Camera posteriore dell'emulatore: nessun blocco dichiarato → ramo normalizzazione, registrato nella sessione e nella diagnostica.
        assertFalse(session.aeLocked)
        assertFalse(session.awbLocked)
        val diagnostics = app.container.cameraDiagnosticsStore.record.value
        assertEquals(false, diagnostics.aeLockAvailable)
        assertEquals(false, diagnostics.awbLockAvailable)
        assertTrue(diagnostics.lastShotAt > 0)
        assertFalse(diagnostics.lastAeLocked)
    }

    /**
     * Prima, oltre i 12 secondi l'app tornava alla lista senza dire nulla. Sul Pixel il controllo arriva a 7 secondi: un telefono
     * più lento, come l'A25, può superarli.
     * Qui la coda è tenuta ferma a mano per più tempo: l'avviso deve arrivare lo stesso.
     */
    @Test
    fun se_il_controllo_e_lento_l_avviso_arriva_comunque() {
        val source = PhotoSet.painting().first()
        val path = "paintings/${db.seededId}/primo.jpg"
        source.copyTo(File(app.filesDir, path).also { it.parentFile!!.mkdirs() })
        runBlocking {
            app.container.paintingRepository.addSession(db.seededId, path, aeLocked = true, awbLocked = true, takenAt = Instant.EPOCH)
            app.container.alignmentProcessor.processPending()
        }
        rule.onNodeWithText("Girasoli").performClick()
        rule.waitUntil(10_000) { rule.pulsanteScattaAttivo() }
        runBlocking {
            app.container.alignmentProcessor.whilePaused {
                rule.onNodeWithContentDescription("Scatta").performClick()
                rule.waitUntil(25_000) { rule.onAllNodes(hasText("Non aspettare")).fetchSemanticsNodes().isNotEmpty() }
                Thread.sleep(6_000) // oltre i vecchi 12 secondi
                rule.onNodeWithText("la sto raddrizzando", substring = true).assertExists()
            }
        }
        rule.waitUntil(25_000) { rule.onAllNodes(hasText("Questa foto non si allinea")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Rifai la foto").performClick()
        rule.waitUntil(15_000) { rule.pulsanteScattaAttivo() }
    }

    /** Quadro già avviato con una foto vera; lo scatto nella scena virtuale non può sovrapporsi: l'app propone di rifarlo. */
    @Test
    fun scatto_che_non_si_allinea_propone_di_rifarlo() {
        val source = PhotoSet.painting().first()
        val path = "paintings/${db.seededId}/primo.jpg"
        source.copyTo(File(app.filesDir, path).also { it.parentFile!!.mkdirs() })
        runBlocking {
            app.container.paintingRepository.addSession(db.seededId, path, aeLocked = true, awbLocked = true, takenAt = Instant.EPOCH)
            app.container.alignmentProcessor.processPending()
        }
        rule.onNodeWithText("Girasoli").performClick()
        rule.waitUntil(10_000) { rule.pulsanteScattaAttivo() }
        rule.onNodeWithContentDescription("Scatta").performClick()
        rule.waitUntil(25_000) { rule.onAllNodes(hasText("Questa foto non si allinea")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Va bene così").performClick()
        rule.waitUntil(10_000) { rule.onAllNodes(hasText("2 sessioni", substring = true)).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun androidx.compose.ui.test.junit4.ComposeTestRule.pulsanteScattaAttivo(): Boolean =
        runCatching { onNodeWithContentDescription("Scatta").assertIsEnabled() }.isSuccess
}
