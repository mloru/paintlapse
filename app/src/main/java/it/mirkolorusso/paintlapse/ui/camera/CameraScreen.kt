package it.mirkolorusso.paintlapse.ui.camera

import android.content.Intent
import android.provider.Settings
import androidx.camera.compose.CameraXViewfinder
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.net.toUri
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import it.mirkolorusso.paintlapse.R
import it.mirkolorusso.paintlapse.ui.theme.PaintLapseTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraScreen(paintingId: Long, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val permission = rememberCameraPermission()

    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.camera_titolo, paintingId)) }) },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
            if (permission.state == CameraPermissionState.GRANTED) {
                CameraPreview()
            }
            CameraPermissionMessage(
                state = permission.state,
                onRetry = permission.request,
                onOpenSettings = {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()),
                    )
                },
            )
        }
    }
}

/** Anteprima 4:3 intera (bande nere ai lati se serve): mostra esattamente ciò che verrà scattato. */
@Composable
private fun CameraPreview(viewModel: CameraViewModel = viewModel()) {
    val context = LocalContext.current
    // Il LifecycleOwner della voce di navigazione: uscendo la coroutine viene cancellata e la camera si libera.
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(lifecycleOwner) {
        viewModel.bindToCamera(context.applicationContext, lifecycleOwner)
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        val request = uiState.surfaceRequest
        if (request != null) {
            CameraXViewfinder(
                surfaceRequest = request,
                contentScale = ContentScale.Fit,
                alignment = Alignment.Center,
                modifier = Modifier.fillMaxSize().testTag("anteprima"),
            )
        }
        if (uiState.unavailable) {
            Text(stringResource(R.string.camera_non_disponibile), color = Color.White)
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CameraScreenPreview() {
    PaintLapseTheme { CameraScreen(paintingId = 2) }
}
