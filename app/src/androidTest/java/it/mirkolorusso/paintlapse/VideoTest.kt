package it.mirkolorusso.paintlapse

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.provider.MediaStore
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import it.mirkolorusso.paintlapse.video.DateFont
import it.mirkolorusso.paintlapse.video.DateFormat
import it.mirkolorusso.paintlapse.video.DatePosition
import it.mirkolorusso.paintlapse.video.DateStamp
import it.mirkolorusso.paintlapse.video.DateStampStore
import it.mirkolorusso.paintlapse.video.Pace
import it.mirkolorusso.paintlapse.video.Timing
import it.mirkolorusso.paintlapse.video.TimingStore
import it.mirkolorusso.paintlapse.data.PhotoCorrections
import it.mirkolorusso.paintlapse.video.Corrections
import it.mirkolorusso.paintlapse.video.CorrectionsStore
import java.io.File
import java.time.Instant
import kotlinx.coroutines.runBlocking
import it.mirkolorusso.paintlapse.ui.video.VideoViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** Dalle foto al video pronto da condividere. Solo build debug. */
@RunWith(AndroidJUnit4::class)
class VideoTest {
    private val db = ResetAppDatabaseRule(seedTitle = "Girasoli")
    private val rule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val catena: RuleChain = RuleChain.outerRule(db).around(rule)

    private val app get() = rule.activity.application as PaintLapseApp
    private val videoDir get() = File(app.cacheDir, "video")

    private fun aggiungi(n: Int, allineata: Boolean = true, inAttesa: Boolean = false) {
        val path = "paintings/${db.seededId}/$n.jpg"
        val file = File(app.filesDir, path).also { it.parentFile!!.mkdirs() }
        val bitmap = Bitmap.createBitmap(1354, 1080, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(40 * n, 120, 200 - 40 * n)) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        runBlocking {
            app.container.paintingRepository.addSession(
                db.seededId, path, aeLocked = true, awbLocked = true, takenAt = Instant.ofEpochSecond(n.toLong()),
                alignedPath = path.takeIf { allineata && !inAttesa }, alignmentScore = if (inAttesa) null else if (allineata) 0.9 else 0.0,
            )
        }
    }

    private fun aspetta(testo: String, millis: Long = 15_000) =
        rule.waitUntil(millis) { rule.onAllNodes(hasText(testo, substring = true)).fetchSemanticsNodes().isNotEmpty() }

    private fun apriVideo() {
        aspetta("Foto")
        rule.onNodeWithText("Foto").performClick()
        aspetta("Video")
        rule.onNodeWithText("Video").performClick()
    }

    @Test
    fun creaIlVideoECambiaTransizione() {
        videoDir.deleteRecursively()
        (1..3).forEach { aggiungi(it) }
        aggiungi(4, allineata = false)
        apriVideo()
        aspetta("Metto in fila 3 foto")
        rule.onNodeWithText("Stop-motion", substring = true).assertIsSelected()

        rule.onNodeWithText("Crea il video").performClick()
        aspetta("Condividi", 30_000)
        rule.waitUntil(15_000) { rule.onAllNodes(hasTestTag("video")).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(1, videoDir.listFiles()!!.size)

        // Nella galleria finisce una copia identica, leggibile dalle altre app.
        rule.onNodeWithText("Salva nella galleria").performClick()
        aspetta("Salvato nella galleria", 10_000)
        val video = videoDir.listFiles()!!.single()
        val resolver = app.contentResolver
        val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        resolver.query(
            collection, arrayOf(MediaStore.Video.Media._ID, MediaStore.Video.Media.RELATIVE_PATH, MediaStore.Video.Media.IS_PENDING),
            "${MediaStore.Video.Media.DISPLAY_NAME} = ?", arrayOf(video.name), null,
        )!!.use { cursor ->
            assertTrue("video assente dalla galleria", cursor.moveToFirst())
            assertEquals("Movies/PaintLapse/", cursor.getString(1))
            assertEquals(0, cursor.getInt(2))
            val uri = ContentUris.withAppendedId(collection, cursor.getLong(0))
            assertTrue(resolver.openInputStream(uri)!!.use { it.readBytes() }.contentEquals(video.readBytes()))
            resolver.delete(uri, null, null) // solo la copia creata da questo test
        }

        // Cambiando transizione il video pronto non vale più.
        rule.onNodeWithText("Dissolvenza", substring = true).performClick()
        aspetta("Crea il video")
    }

    @Test
    fun laDataSiScegliESiRicorda() {
        videoDir.deleteRecursively()
        (1..2).forEach { aggiungi(it) }
        apriVideo()
        aspetta("Data sulle foto")
        rule.onNodeWithText("Data sulle foto").assertIsOff()
        rule.onNodeWithText("Cambia aspetto", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Crea il video").performClick()
        aspetta("Condividi", 30_000)

        // Accesa: il video senza data non vale più, e al suo posto c'è l'anteprima.
        rule.onNodeWithText("Data sulle foto").performClick()
        aspetta("Crea il video")
        rule.waitUntil(15_000) { rule.onAllNodes(hasTestTag("anteprima-data")).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Cambia aspetto", substring = true).performClick()
        for (scelta in listOf("Giorno e ora", "In alto a destra", "A mano", "Grassetto", "Sottolineato")) {
            rule.onNodeWithText(scelta).performScrollTo().performClick()
            rule.onNodeWithText(scelta).assertIsSelected()
        }
        rule.onNodeWithText("Riempimento").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Giallo").performScrollTo().performClick()
        rule.onNodeWithText("Fatto").performClick()
        val attesa = DateStamp(
            true, DateFormat.DATE_TIME, DateFont.HANDWRITTEN, bold = true, underline = true, fill = 0xFFFFD54F.toInt(), position = DatePosition.TOP_RIGHT,
        )
        assertEquals(attesa, DateStampStore(app).load())

        rule.onNodeWithText("Crea il video").performClick()
        aspetta("Condividi", 30_000)
    }

    /** 4 foto: 1,2 secondi la prima, 2,5 l'ultima, e le due in mezzo secondo il ritmo. */
    @Test
    fun ilRitmoSiScegliESiRicorda() {
        videoDir.deleteRecursively()
        (1..4).forEach { aggiungi(it) }
        apriVideo()
        aspetta("Ritmo: Normale")
        rule.onNodeWithText("circa 5 secondi").assertExists()
        rule.onNodeWithText("Cambia ritmo").performClick()
        rule.onNodeWithText("Normale: circa 5 secondi").assertIsSelected()
        rule.onNodeWithContentDescription("Ogni foto resta ferma").assertDoesNotExist()

        rule.onNodeWithText("Su misura", substring = true).performClick()
        rule.onNodeWithContentDescription("Ogni dissolvenza dura").assertDoesNotExist() // in stop-motion non c'è
        rule.onNodeWithContentDescription("Ogni foto resta ferma").performSemanticsAction(SemanticsActions.SetProgress) { it(10f) }
        rule.onNodeWithText("Su misura: circa 6 secondi").assertIsSelected()
        assertEquals(Timing(Pace.CUSTOM, photo = 10), TimingStore(app).load())
        rule.onNodeWithText("Fatto").performClick()

        rule.onNodeWithText("Dissolvenza", substring = true).performClick()
        rule.onNodeWithText("Cambia ritmo").performClick()
        rule.onNodeWithContentDescription("Ogni dissolvenza dura").performSemanticsAction(SemanticsActions.SetProgress) { it(8f) }
        assertEquals(Timing(Pace.CUSTOM, photo = 10, fade = 8), TimingStore(app).load())
        rule.onNodeWithText("Fatto").performClick()
        rule.onNodeWithText("Stop-motion", substring = true).performClick()

        // Il file dura quanto promesso.
        rule.onNodeWithText("Crea il video").performClick()
        aspetta("Condividi", 30_000)
        val millis = MediaMetadataRetriever().use {
            it.setDataSource(videoDir.listFiles()!!.single().path)
            it.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
        }
        assertTrue("durata $millis ms", millis in 5_500..5_900)
    }

    /** Accesa finché lei non la spegne, e di nuovo accesa la volta dopo. */
    @Test
    fun laLuceUniformeSiTogliePerQuestoVideo() {
        (1..2).forEach { aggiungi(it) }
        apriVideo()
        aspetta("Uniforma la luce")
        rule.onNodeWithText("Uniforma la luce", substring = true).assertIsOn()
        rule.onNodeWithText("Crea il video").performClick()
        aspetta("Condividi", 30_000)

        rule.onNodeWithText("Uniforma la luce", substring = true).performClick()
        aspetta("Crea il video")
        rule.onNodeWithText("Uniforma la luce", substring = true).assertIsOff()
        rule.onNodeWithText("Crea il video").performClick()
        aspetta("Condividi", 30_000)

        rule.onNodeWithContentDescription("Indietro").performClick()
        aspetta("Video")
        rule.onNodeWithText("Video").performClick()
        aspetta("Uniforma la luce")
        rule.onNodeWithText("Uniforma la luce", substring = true).assertIsOn()
    }

    /** Ogni cursore va da «No» a «Tutto» e si ricorda; i video di livelli diversi si distinguono dal nome. */
    @Test
    fun leCorrezioniSiRegolanoESiRicordano() {
        videoDir.deleteRecursively()
        (1..3).forEach { aggiungi(it) }
        apriVideo()
        aspetta("Correzioni: consigliate")
        rule.onNodeWithText("Crea il video").performClick()
        aspetta("Condividi", 30_000)

        rule.onNodeWithText("Regola").performClick()
        rule.onNodeWithText("Torna ai valori consigliati").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithContentDescription("Ombre").performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        rule.onNodeWithContentDescription("Riflessi").performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(2f) }
        assertEquals(Corrections(shadows = 0, glare = 2), CorrectionsStore(app).load())
        rule.onNodeWithContentDescription("Zone scure").performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(3f) }
        assertEquals(Corrections(shadows = 0, glare = 2, zones = 3), CorrectionsStore(app).load())
        rule.onNodeWithText("Fatto").performClick()
        aspetta("Correzioni: su misura")
        rule.onNodeWithText("Crea il video").performClick()
        aspetta("Condividi", 30_000)
        val names = videoDir.listFiles()!!.map { it.name }
        assertEquals(names.toString(), 2, names.size)
        assertEquals(names.toString(), 1, names.count { "-ombre0-colori4-riflessi2-luce4-zone3-" in it })

        // Senza uniformare la luce non c'è niente da regolare.
        rule.onNodeWithText("Uniforma la luce", substring = true).performClick()
        rule.onNodeWithText("Regola").assertDoesNotExist()
        rule.onNodeWithText("Uniforma la luce", substring = true).performClick()
        rule.onNodeWithText("Regola").performClick()
        rule.onNodeWithText("Torna ai valori consigliati").performScrollTo().performClick()
        assertEquals(Corrections(), CorrectionsStore(app).load())
    }

    /** Ogni foto può avere i suoi livelli: si vedono, si cambiano anche dopo aver fatto un video, e restano con il quadro. */
    @Test
    fun leCorrezioniSiScelgonoFotoPerFoto() {
        videoDir.deleteRecursively()
        (1..3).forEach { aggiungi(it) }
        val repo = app.container.paintingRepository
        fun livelli() = runBlocking { repo.getSessions(db.seededId) }.map { it.corrections }
        fun cursore(nome: String, valore: Float) = rule.onNodeWithContentDescription(nome).performSemanticsAction(SemanticsActions.SetProgress) { it(valore) }
        fun valore(nome: String, atteso: String) = rule.waitUntil(5_000) {
            val config = rule.onNodeWithContentDescription(nome).fetchSemanticsNode().config
            config[SemanticsProperties.StateDescription].startsWith(atteso)
        }
        fun anteprima() = rule.waitUntil(30_000) { rule.onAllNodes(hasTestTag("anteprima-correzioni")).fetchSemanticsNodes().isNotEmpty() }
        apriVideo()
        aspetta("Regola")
        rule.onNodeWithText("Regola").performClick()
        rule.onNodeWithContentDescription("Colori").performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(3f) }
        rule.onNodeWithText("Scegli foto per foto").performScrollTo().performClick()
        anteprima()
        rule.onNodeWithText("1 di 3").assertExists()
        rule.onNodeWithText("Come le altre foto").assertExists()
        rule.onNodeWithText("Successiva").performClick()
        anteprima()
        valore("Colori", "Molto") // parte dai livelli generali
        cursore("Riflessi", 1f)
        aspetta("Livelli solo per questa foto")
        assertEquals(listOf(null, PhotoCorrections(4, 3, 1), null), livelli())
        rule.onNodeWithText("Successiva").performClick()
        aspetta("Come le altre foto") // le altre non cambiano
        rule.onNodeWithText("Fatto").performClick()
        rule.onNodeWithText("1 foto ha livelli suoi", substring = true).performScrollTo().assertExists()
        rule.onNodeWithText("Fatto").performClick()
        aspetta("Correzioni: su misura")
        rule.onNodeWithText("Crea il video").performClick()
        aspetta("Condividi", 30_000)
        assertTrue("-singole1-" in videoDir.listFiles()!!.single().name)

        // Per un altro video si rivedono e si cambiano: quello pronto non vale più.
        rule.onNodeWithText("Regola").performClick()
        rule.onNodeWithText("Scegli foto per foto").performScrollTo().performClick()
        rule.onNodeWithText("Successiva").performClick()
        valore("Riflessi", "Poco")
        cursore("Ombre", 0f)
        valore("Ombre", "No")
        assertEquals(PhotoCorrections(0, 3, 1), livelli()[1])
        rule.onNodeWithText("Rimetti come le altre").performClick()
        aspetta("Come le altre foto")
        assertEquals(listOf(null, null, null), livelli())
        cursore("Ombre", 2f)
        aspetta("Livelli solo per questa foto")
        rule.onNodeWithText("Fatto").performClick()
        rule.onNodeWithText("Rimetti tutte le foto uguali").performScrollTo().performClick()
        rule.waitUntil(5_000) { livelli().all { it == null } }
        rule.onNodeWithText("Fatto").performClick()
        aspetta("Crea il video")
    }

    /** La preparazione dura secondi: cambiare foto o livello nel frattempo non deve farla ripartire da capo. */
    @Test
    fun laPreparazioneNonRicomincia() {
        (1..4).forEach { aggiungi(it) }
        val c = app.container
        val vm = VideoViewModel(
            db.seededId, c.paintingRepository, c.videoMaker, c.videoGallery, c.dateStampStore, c.timingStore, c.correctionsStore, c.trueLight, app.filesDir, flowOf(false),
        )
        val progress = mutableListOf<Float>()
        runBlocking {
            withTimeout(60_000) {
                vm.uiState.first { it.photos == 4 }
                vm.showPhoto(0)
                vm.uiState.first { (it.preview?.progress ?: 0f) > 0.2f }.also { progress += it.preview!!.progress!! }
                vm.showPhoto(1)
                vm.changePhotoCorrections(vm.uiState.value.shots[1].id, PhotoCorrections(1, 1, 1))
                val done = vm.uiState.onEach { s -> s.preview?.progress?.let { progress += it } }.first { it.preview?.image != null }
                assertEquals(1, done.preview!!.index)
            }
        }
        assertEquals("tornata indietro: $progress", progress.sorted(), progress)
    }

    /** Il colore si prende da un selettore libero, separato per riempimento e bordo; il bordo si può togliere. */
    @Test
    fun coloriLiberiEBordoFacoltativo() {
        (1..2).forEach { aggiungi(it) }
        apriVideo()
        aspetta("Data sulle foto")
        rule.onNodeWithText("Data sulle foto").performClick()
        rule.onNodeWithText("Cambia aspetto", substring = true).performClick()
        fun saved() = DateStampStore(app).load()

        rule.onNodeWithText("Riempimento").performScrollTo().performClick()
        // Angolo in alto a destra del riquadro: il colore pieno. Con la tinta a zero è rosso.
        rule.onNodeWithTag("tinta").performScrollTo().performTouchInput { click(Offset(1f, centerY)) }
        rule.onNodeWithTag("sfumature").performScrollTo().performTouchInput { click(Offset(width - 1f, 1f)) }
        rule.waitForIdle()
        val fill = saved().fill
        assertTrue("rosso: ${Integer.toHexString(fill)}", Color.red(fill) > 240 && Color.green(fill) < 20 && Color.blue(fill) < 20)
        // Trascinando dentro il riquadro la pagina non scorre e il colore segue il dito, fino al nero in basso.
        rule.onNodeWithTag("sfumature").performTouchInput { swipe(Offset(width - 1f, 1f), Offset(width - 1f, height - 1f)) }
        rule.waitForIdle()
        assertTrue(Color.red(saved().fill) < 20)

        rule.onNodeWithText("Colore del bordo").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Rosa").performScrollTo().performClick()
        assertEquals(0xFFF57F86.toInt(), saved().outlineColor)
        rule.onNodeWithText("Bordo").performScrollTo().performClick()
        rule.onNodeWithText("Colore del bordo").assertDoesNotExist()
        assertEquals(false, saved().outline)
        assertEquals("spento, il suo colore si ricorda", 0xFFF57F86.toInt(), saved().outlineColor)
    }

    /** Una scelta sconosciuta (salvata da un'altra versione) non deve far cadere l'app. */
    @Test
    fun sceltaSconosciutaTornaQuellaIniziale() {
        app.getSharedPreferences(DateStampStore.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().putString("carattere", "GOTICO").commit()
        assertEquals(DateStamp(), DateStampStore(app).load())
    }

    /** Un video fatto adesso perderebbe in silenzio le foto ancora in lavorazione, spesso proprio l'ultima. */
    @Test
    fun conFotoInLavorazioneSiAspetta() {
        (1..2).forEach { aggiungi(it) }
        runBlocking {
            app.container.alignmentProcessor.whilePaused {
                (3..4).forEach { aggiungi(it, inAttesa = true) }
                app.container.requestAlignment()
                apriVideo()
                aspetta("Sto ancora sistemando 2 foto")
                rule.onNodeWithText("Crea il video").assertIsNotEnabled()
            }
        }
        // Finita la lavorazione si riaccende da solo.
        rule.waitUntil(20_000) { rule.onAllNodes(hasText("Sto ancora sistemando", substring = true)).fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithText("Crea il video").assertIsEnabled().performClick()
        aspetta("Condividi", 30_000)
    }

    /** Nessuna lavorazione in corso: una foto rimasta indietro per un guasto non deve impedire il video per sempre. */
    @Test
    fun unaFotoRimastaIndietroNonBloccaIlVideo() {
        (1..2).forEach { aggiungi(it) }
        aggiungi(3, inAttesa = true)
        apriVideo()
        aspetta("Crea il video")
        rule.waitUntil(15_000) { rule.onAllNodes(hasText("Crea il video") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun conUnaFotoSpiegaCosaManca() {
        aggiungi(1)
        apriVideo()
        aspetta("servono almeno due foto")
        rule.onNodeWithText("Crea il video").assertDoesNotExist()
    }

    /** Si condividono solo i video: le foto e il resto dei dati non sono raggiungibili. */
    @Test
    fun ilProviderEsponeSoloIVideo() {
        val authority = "${app.packageName}.video"
        val video = File(videoDir.apply { mkdirs() }, "x.mp4")
        assertTrue(FileProvider.getUriForFile(app, authority, video).toString().startsWith("content://$authority/"))
        assertThrows(IllegalArgumentException::class.java) { FileProvider.getUriForFile(app, authority, File(app.filesDir, "paintings/1/1.jpg")) }
        assertThrows(IllegalArgumentException::class.java) { FileProvider.getUriForFile(app, authority, File(app.cacheDir, "update/a.apk")) }
    }
}
