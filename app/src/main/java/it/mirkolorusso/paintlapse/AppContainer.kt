package it.mirkolorusso.paintlapse

import android.content.Context
import it.mirkolorusso.paintlapse.align.AlignmentProcessor
import it.mirkolorusso.paintlapse.align.AttemptCounter
import it.mirkolorusso.paintlapse.align.enqueueAlignment
import it.mirkolorusso.paintlapse.backup.BackupManager
import it.mirkolorusso.paintlapse.backup.BackupStore
import it.mirkolorusso.paintlapse.backup.enqueueBackup
import it.mirkolorusso.paintlapse.camera.CameraDiagnosticsStore
import it.mirkolorusso.paintlapse.card.PostcardMaker
import it.mirkolorusso.paintlapse.data.AlignmentStatus
import it.mirkolorusso.paintlapse.data.AppDatabase
import it.mirkolorusso.paintlapse.data.PaintingRepository
import it.mirkolorusso.paintlapse.data.alignmentStatus
import it.mirkolorusso.paintlapse.data.isPending
import it.mirkolorusso.paintlapse.news.News
import it.mirkolorusso.paintlapse.photo.PhotoInspector
import it.mirkolorusso.paintlapse.photo.ShotFiles
import it.mirkolorusso.paintlapse.photo.ShotSaver
import it.mirkolorusso.paintlapse.ui.backup.BackupViewModel
import it.mirkolorusso.paintlapse.ui.camera.OverlaySettingsStore
import it.mirkolorusso.paintlapse.update.ApkInspector
import it.mirkolorusso.paintlapse.update.Downloader
import it.mirkolorusso.paintlapse.update.OfferedVersion
import it.mirkolorusso.paintlapse.update.UpdateCoordinator
import it.mirkolorusso.paintlapse.update.UpdateInstaller
import it.mirkolorusso.paintlapse.update.UpdateManager
import it.mirkolorusso.paintlapse.update.UpdateStore
import it.mirkolorusso.paintlapse.update.recordFor
import it.mirkolorusso.paintlapse.video.ColorMatcher
import it.mirkolorusso.paintlapse.video.CorrectionsStore
import it.mirkolorusso.paintlapse.video.DateStampStore
import it.mirkolorusso.paintlapse.video.GlareRemover
import it.mirkolorusso.paintlapse.video.ShadowRemover
import it.mirkolorusso.paintlapse.video.TimingStore
import it.mirkolorusso.paintlapse.video.TrueLight
import it.mirkolorusso.paintlapse.video.VideoGallery
import it.mirkolorusso.paintlapse.video.VideoMaker
import it.mirkolorusso.paintlapse.video.ZoneLeveler
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val BACKUP_DELAY_MILLIS = 5_000L

/**
 * Dependency injection a mano: qui si costruiscono gli oggetti condivisi dell'app.
 * Paragone PHP: il service container di Laravel, ma scritto esplicitamente e senza magia.
 */
class AppContainer(context: Context, private val isAppInForeground: () -> Boolean = { false }) {
    private val appContext = context.applicationContext

    /** Scope applicativo: vive quanto il processo, un errore in una coroutine non ferma le altre. */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: AppDatabase by lazy { AppDatabase.build(appContext) }

    val paintingRepository: PaintingRepository by lazy {
        PaintingRepository(
            database,
            onFilesDiscarded = { paths -> paths.forEach { File(appContext.filesDir, it).delete() } },
            onPaintingDeleted = { id -> File(appContext.filesDir, ShotFiles.paintingDir(id)).deleteRecursively() },
        )
    }

    val cameraDiagnosticsStore: CameraDiagnosticsStore by lazy { CameraDiagnosticsStore(appContext) }

    val overlaySettingsStore: OverlaySettingsStore by lazy { OverlaySettingsStore(appContext) }

    val shotSaver: ShotSaver by lazy {
        ShotSaver(appContext.filesDir, appContext.cacheDir, paintingRepository, appScope, onSaved = ::requestAlignment)
    }

    val alignmentProcessor: AlignmentProcessor by lazy {
        AlignmentProcessor(appContext.filesDir, paintingRepository, AttemptCounter(appContext))
    }

    val videoGallery: VideoGallery by lazy { VideoGallery(appContext) }

    val trueLight: TrueLight by lazy { TrueLight(File(appContext.cacheDir, "luce")) }

    val photoInspector: PhotoInspector by lazy { PhotoInspector(appContext.filesDir, paintingRepository, trueLight) }

    val videoMaker: VideoMaker by lazy {
        val cache = appContext.cacheDir
        VideoMaker(File(cache, "video"), ShadowRemover(File(cache, "ombre")), ColorMatcher(File(cache, "colori")), GlareRemover(File(cache, "riflessi")), trueLight, ZoneLeveler(File(cache, "zone")))
    }

    val postcardMaker: PostcardMaker by lazy { PostcardMaker(File(appContext.cacheDir, "cartoline")) }

    val dateStampStore: DateStampStore by lazy { DateStampStore(appContext) }
    val timingStore: TimingStore by lazy { TimingStore(appContext) }
    val correctionsStore: CorrectionsStore by lazy { CorrectionsStore(appContext) }

    /** Da chiamare dopo ogni scatto, dopo una correzione dei bordi e all'avvio (scatti fatti prima di questa versione). */
    fun requestAlignment() = enqueueAlignment(appContext)

    /** «Tienila così» su una foto tagliata. */
    fun keepCutShot(sessionId: Long) {
        appScope.launch {
            paintingRepository.keepCut(sessionId)
            requestAlignment()
        }
    }

    /**
     * «Rifai la foto» dopo un avviso di qualità: [oldId] si elimina solo quando [newId] è a posto, così non si resta mai senza.
     * Se la nuova non si allinea restano tutte e due. Il `Job` finisce quando si sa com'è andata.
     */
    fun replacePhoto(oldId: Long, newId: Long): Job = appScope.launch {
        val new = paintingRepository.observeSession(newId).first { it == null || !it.isPending }
        if (new?.alignmentStatus != AlignmentStatus.ALIGNED) return@launch
        paintingRepository.deleteSession(oldId)
        requestAlignment()
    }

    /** Fuori dal ViewModel: uscendo subito dalla schermata l'eliminazione arriva comunque in fondo. */
    fun deletePhoto(sessionId: Long) {
        appScope.launch {
            paintingRepository.deleteSession(sessionId)
            requestAlignment()
        }
    }

    /** Come [deletePhoto]: non dipende dalla schermata. */
    fun deletePainting(paintingId: Long) {
        appScope.launch(Dispatchers.IO) { paintingRepository.deletePainting(paintingId) }
    }

    val backupStore: BackupStore by lazy { BackupStore(appContext) }

    val backupManager: BackupManager by lazy { BackupManager(appContext.filesDir, paintingRepository) }

    fun backupViewModel() =
        BackupViewModel(appContext, backupManager, backupStore, appScope, { enqueueBackup(appContext) }, ::requestAlignment)

    /**
     * Copia dopo ogni modifica e all'avvio, se lei ha scelto una cartella. Si osserva il database, così nessuna funzione deve
     * ricordarsi di chiederla; l'attesa riunisce le modifiche ravvicinate (uno scatto ne fa più d'una).
     */
    @OptIn(FlowPreview::class)
    fun watchForBackup() {
        appScope.launch {
            database.invalidationTracker.createFlow("painting", "session").debounce(BACKUP_DELAY_MILLIS).collect {
                if (backupStore.settings.value.folder != null) enqueueBackup(appContext)
            }
        }
    }

    /** All'avvio: in coda solo se c'è davvero qualcosa da fare. */
    fun resumeAlignment() {
        appScope.launch { if (paintingRepository.paintingsToAlign().isNotEmpty()) requestAlignment() }
    }

    /** Pulizia dei temporanei degli scatti interrotti, fuori dal thread principale. */
    fun cleanUpShots() {
        appScope.launch(Dispatchers.IO) { shotSaver.cleanUp() }
    }

    val news: News by lazy { News(appContext) }

    val updateStore: UpdateStore by lazy { UpdateStore(appContext) }

    val updateManager: UpdateManager by lazy {
        UpdateManager(
            manifestUrl = BuildConfig.UPDATE_MANIFEST_URL,
            workDir = File(appContext.cacheDir, "update"),
            downloader = Downloader(),
            inspector = ApkInspector(appContext),
            installer = UpdateInstaller(appContext),
            // Unico punto in cui si registra un esito: fine giro e esiti tardivi del sistema.
            onOutcome = { state ->
                updateStore.update { previous -> recordFor(state, System.currentTimeMillis(), previous, installedVersionCode()) ?: previous }
            },
            onNewVersion = { m -> updateStore.update { it.copy(offered = OfferedVersion(m.versionCode, m.versionName, m.changelogText)) } },
        )
    }

    private fun installedVersionCode(): Long = appContext.packageManager.getPackageInfo(appContext.packageName, 0).longVersionCode

    val updateCoordinator: UpdateCoordinator by lazy {
        UpdateCoordinator(
            context = appContext,
            manager = updateManager,
            store = updateStore,
            enabled = BuildConfig.UPDATE_MANIFEST_URL.isNotBlank(),
            scope = appScope,
            isAppInForeground = isAppInForeground,
        )
    }
}
