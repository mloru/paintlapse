package it.mirkolorusso.paintlapse.navigation

import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import it.mirkolorusso.paintlapse.ui.camera.CameraScreen
import it.mirkolorusso.paintlapse.ui.paintings.PaintingListScreen
import it.mirkolorusso.paintlapse.ui.paintings.fakePaintings
import kotlinx.serialization.Serializable

@Serializable
data object PaintingList : NavKey

@Serializable
data class Camera(val paintingId: Long) : NavKey

@Composable
fun AppNavigation() {
    val backStack = rememberNavBackStack(PaintingList)

    NavDisplay(
        backStack = backStack,
        onBack = { if (backStack.size > 1) backStack.removeLastOrNull() },
        entryProvider = entryProvider {
            entry<PaintingList> {
                PaintingListScreen(
                    paintings = fakePaintings,
                    onPaintingClick = { id -> backStack.add(Camera(id)) },
                )
            }
            entry<Camera> { key -> CameraScreen(paintingId = key.paintingId) }
        },
    )
}
