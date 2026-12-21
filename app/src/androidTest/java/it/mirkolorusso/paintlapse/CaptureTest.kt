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
import it.mirkolorusso.paintlapse.photo.ShotFiles
import java.io.File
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

        // Conferma, poi la lista con il conteggio aggiornato.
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

    private fun androidx.compose.ui.test.junit4.ComposeTestRule.pulsanteScattaAttivo(): Boolean =
        runCatching { onNodeWithContentDescription("Scatta").assertIsEnabled() }.isSuccess
}
