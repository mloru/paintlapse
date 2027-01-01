package it.mirkolorusso.paintlapse.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import it.mirkolorusso.paintlapse.PaintLapseApp
import it.mirkolorusso.paintlapse.ui.backup.BackupScreen
import it.mirkolorusso.paintlapse.ui.backup.rememberBackupViewModel
import it.mirkolorusso.paintlapse.ui.camera.CameraScreen
import it.mirkolorusso.paintlapse.ui.card.PaintingCardScreen
import it.mirkolorusso.paintlapse.ui.card.rememberPaintingCardViewModel
import it.mirkolorusso.paintlapse.ui.canvas.CanvasScreen
import it.mirkolorusso.paintlapse.ui.canvas.rememberCanvasViewModel
import it.mirkolorusso.paintlapse.ui.news.NewsScreen
import it.mirkolorusso.paintlapse.ui.paintings.PaintingListScreen
import it.mirkolorusso.paintlapse.ui.paintings.rememberPaintingListViewModel
import it.mirkolorusso.paintlapse.ui.photos.PhotosScreen
import it.mirkolorusso.paintlapse.ui.photos.rememberPhotosViewModel
import it.mirkolorusso.paintlapse.ui.update.UpdateBanner
import it.mirkolorusso.paintlapse.ui.update.UpdateScreen
import it.mirkolorusso.paintlapse.ui.video.VideoScreen
import it.mirkolorusso.paintlapse.ui.video.rememberVideoViewModel
import kotlinx.serialization.Serializable

@Serializable
data object PaintingList : NavKey

@Serializable
data class Camera(val paintingId: Long) : NavKey

@Serializable
data class Photos(val paintingId: Long) : NavKey

@Serializable
data class Video(val paintingId: Long) : NavKey

/** Scheda del quadro. */
@Serializable
data class Card(val paintingId: Long) : NavKey

/** Correzione dei bordi della tela. */
@Serializable
data class Canvas(val paintingId: Long) : NavKey

@Serializable
data object Updates : NavKey

@Serializable
data object Backup : NavKey

/** Le novità di ogni versione. */
@Serializable
data object NewsPage : NavKey

@Composable
fun AppNavigation() {
    val backStack = rememberNavBackStack(PaintingList)
    val news = (LocalContext.current.applicationContext as PaintLapseApp).container.news

    NavDisplay(
        backStack = backStack,
        // Il ViewModel di una voce vive quanto la voce nel back stack: regge la rotazione, sparisce col back.
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        onBack = { if (backStack.size > 1) backStack.removeLastOrNull() },
        entryProvider = entryProvider {
            entry<PaintingList> {
                val vm = rememberPaintingListViewModel()
                val uiState by vm.uiState.collectAsStateWithLifecycle()
                val cameraToOpen by vm.openCamera.collectAsStateWithLifecycle()
                val backup by vm.backupSettings.collectAsStateWithLifecycle()
                val createFailed by vm.createFailed.collectAsStateWithLifecycle()
                // Quadro appena creato: si apre la sua camera e l'evento si consuma, così una rotazione non lo ripete.
                // La chiave è l'id: un secondo quadro riavvia l'effetto anche se il primo è già stato consumato.
                LaunchedEffect(cameraToOpen) {
                    cameraToOpen?.let { id ->
                        backStack.add(Camera(id))
                        vm.onCameraOpened()
                    }
                }
                PaintingListScreen(
                    uiState = uiState,
                    onPaintingClick = { id -> backStack.add(Camera(id)) },
                    onPhotosClick = { id -> backStack.add(Photos(id)) },
                    onCreatePainting = vm::create,
                    onRename = vm::rename,
                    onSetFinished = vm::setFinished,
                    onDelete = vm.deletePainting,
                    onOpenUpdates = { backStack.add(Updates) },
                    onCardClick = { id -> backStack.add(Card(id)) },
                    onOpenNews = { backStack.add(NewsPage) },
                    onOpenBackup = { backStack.add(Backup) },
                    bottomBar = { UpdateBanner() },
                    createFailed = createFailed,
                    backupFailed = backup.failed,
                    onCreateErrorShown = vm::onCreateFailedShown,
                )
            }
            entry<Camera> { key ->
                CameraScreen(
                    paintingId = key.paintingId,
                    // Dopo lo scatto si torna alla lista, che mostra «N sessioni».
                    onShotSaved = { if (backStack.size > 1) backStack.removeLastOrNull() },
                    // Al posto della camera, non sopra: chiusi i bordi si torna alla lista.
                    onEditCanvas = { backStack[backStack.lastIndex] = Canvas(key.paintingId) },
                )
            }
            entry<Photos> { key ->
                val vm = rememberPhotosViewModel(key.paintingId)
                val uiState by vm.uiState.collectAsStateWithLifecycle()
                PhotosScreen(
                    uiState,
                    onBack = { if (backStack.size > 1) backStack.removeLastOrNull() },
                    onEditCanvas = { backStack.add(Canvas(key.paintingId)) },
                    onKeepCut = vm.keepCutShot,
                    onDelete = vm.deletePhoto,
                    onVideo = { backStack.add(Video(key.paintingId)) },
                    onRotate = vm::rotate,
                )
            }
            entry<Card> { key ->
                val vm = rememberPaintingCardViewModel(key.paintingId)
                val uiState by vm.uiState.collectAsStateWithLifecycle()
                PaintingCardScreen(
                    uiState,
                    onBack = { if (backStack.size > 1) backStack.removeLastOrNull() },
                    onPhotos = { backStack.add(Photos(key.paintingId)) },
                    onVideo = { backStack.add(Video(key.paintingId)) },
                    onShoot = { backStack.add(Camera(key.paintingId)) },
                    onSaveDetails = vm::saveDetails,
                    onMakePostcard = vm::makePostcard,
                    onPostcardShared = vm::onPostcardShared,
                )
            }
            entry<Canvas> { key ->
                val vm = rememberCanvasViewModel(key.paintingId)
                val uiState by vm.uiState.collectAsStateWithLifecycle()
                CanvasScreen(uiState, onMove = vm::moveCorner, onSave = vm::save, onClose = { if (backStack.size > 1) backStack.removeLastOrNull() })
            }
            entry<Video> { key ->
                val vm = rememberVideoViewModel(key.paintingId)
                val uiState by vm.uiState.collectAsStateWithLifecycle()
                VideoScreen(
                    uiState,
                    onChoose = vm::choose,
                    onStampChange = vm::changeStamp,
                    onTimingChange = vm::changeTiming,
                    onLightChange = vm::changeLight,
                    onCorrectionsChange = vm::changeCorrections,
                    onPhotoShow = vm::showPhoto,
                    onPhotoCorrectionsChange = vm::changePhotoCorrections,
                    onPhotoCorrectionsReset = vm::resetPhotoCorrections,
                    onCreate = vm::create,
                    onSave = vm::saveToGallery,
                    onRotate = vm::rotate,
                    onBack = { if (backStack.size > 1) backStack.removeLastOrNull() },
                )
            }
            entry<Backup> {
                val vm = rememberBackupViewModel()
                val uiState by vm.uiState.collectAsStateWithLifecycle()
                BackupScreen(
                    uiState,
                    onFolderPicked = vm::onFolderPicked,
                    onBackUpNow = vm::backUpNow,
                    onRestore = vm::restore,
                    onDismissFound = vm::dismissFound,
                    onBack = { if (backStack.size > 1) backStack.removeLastOrNull() },
                )
            }
            entry<NewsPage> { NewsScreen(news.all, onBack = { if (backStack.size > 1) backStack.removeLastOrNull() }) }
            entry<Updates> { UpdateScreen(onBack = { backStack.removeLastOrNull() }) }
        },
    )
}
