package it.mirkolorusso.paintlapse.navigation

import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.NavKey
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import it.mirkolorusso.paintlapse.ui.camera.CameraScreen
import it.mirkolorusso.paintlapse.ui.paintings.PaintingListScreen
import it.mirkolorusso.paintlapse.ui.paintings.fakePaintings
import it.mirkolorusso.paintlapse.ui.update.UpdateBanner
import it.mirkolorusso.paintlapse.ui.update.UpdateScreen
import kotlinx.serialization.Serializable

@Serializable
data object PaintingList : NavKey

@Serializable
data class Camera(val paintingId: Long) : NavKey

@Serializable
data object Updates : NavKey

@Composable
fun AppNavigation() {
    val backStack = rememberNavBackStack(PaintingList)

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
                PaintingListScreen(
                    paintings = fakePaintings,
                    onPaintingClick = { id -> backStack.add(Camera(id)) },
                    onOpenUpdates = { backStack.add(Updates) },
                    bottomBar = { UpdateBanner() },
                )
            }
            entry<Camera> { key -> CameraScreen(paintingId = key.paintingId) }
            entry<Updates> { UpdateScreen(onBack = { backStack.removeLastOrNull() }) }
        },
    )
}
