package it.mirkolorusso.paintlapse.ui.camera

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import it.mirkolorusso.paintlapse.R
import it.mirkolorusso.paintlapse.ui.theme.PaintLapseTheme

/** Segnaposto: la vera anteprima CameraX arriva nell'unità 03. */
@Composable
fun CameraScreen(paintingId: Long, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(stringResource(R.string.camera_segnaposto, paintingId))
    }
}

@Preview(showBackground = true)
@Composable
private fun CameraScreenPreview() {
    PaintLapseTheme { CameraScreen(paintingId = 2) }
}
