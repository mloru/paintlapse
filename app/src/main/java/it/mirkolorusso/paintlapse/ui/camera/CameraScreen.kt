package it.mirkolorusso.paintlapse.ui.camera

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import it.mirkolorusso.paintlapse.R
import it.mirkolorusso.paintlapse.ui.theme.PaintLapseTheme

@Composable
fun CameraScreen(paintingId: Long, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val permission = rememberCameraPermission()

    Box(modifier = modifier.fillMaxSize()) {
        Text(
            stringResource(R.string.camera_titolo, paintingId),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.align(Alignment.TopCenter).padding(16.dp),
        )
        CameraPermissionMessage(
            state = permission.state,
            onRetry = permission.request,
            onOpenSettings = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()),
                )
            },
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun CameraScreenPreview() {
    PaintLapseTheme { CameraScreen(paintingId = 2) }
}
