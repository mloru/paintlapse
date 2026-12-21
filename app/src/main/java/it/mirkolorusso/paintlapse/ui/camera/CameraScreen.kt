package it.mirkolorusso.paintlapse.ui.camera

import android.app.Activity
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.provider.Settings
import androidx.camera.compose.CameraXViewfinder
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface as MaterialSurface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.mirkolorusso.paintlapse.R
import it.mirkolorusso.paintlapse.photo.ShotError
import kotlinx.coroutines.delay

/** Per quanto la conferma «Foto salvata» resta sull'anteprima prima di tornare alla lista. */
private const val CONFIRMATION_MILLIS = 1_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraScreen(
    paintingId: Long,
    onShotSaved: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CameraViewModel = rememberCameraViewModel(paintingId),
) {
    val context = LocalContext.current
    val permission = rememberCameraPermission()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHost = remember { SnackbarHostState() }

    LockPortrait()

    // Messaggio dell'errore: il testo si risolve qui (serve il Context), poi l'errore si consuma nel ViewModel.
    val error = uiState.error
    val errorText = error?.let { stringResource(it.messageRes()) }
    LaunchedEffect(error) {
        if (errorText != null) {
            snackbarHost.showSnackbar(errorText)
            viewModel.onErrorShown()
        }
    }

    // Conferma breve, poi la lista (che mostra «N sessioni»). Se la schermata esce prima, l'effetto si annulla.
    LaunchedEffect(uiState.saved) {
        if (uiState.saved) {
            delay(CONFIRMATION_MILLIS)
            onShotSaved()
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(uiState.title.orEmpty()) }) },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
            if (permission.state == CameraPermissionState.GRANTED) {
                CameraPreview(viewModel, uiState)
            }
            // In alto e non in basso (posto di Scaffold): non deve coprire il pulsante, serve per riprovare subito.
            SnackbarHost(snackbarHost, Modifier.align(Alignment.TopCenter))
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

/**
 * Blocca in verticale l'Activity finché questa schermata è in composizione, poi ripristina il valore di prima
 * (la lista resta libera di ruotare). Paragone PHP: un `try/finally` che imposta e rimette un'impostazione globale.
 * Così tutte le foto di un quadro hanno lo stesso orientamento rispetto al telefono e non si ruota durante lo scatto.
 */
@Composable
private fun LockPortrait() {
    val context = LocalContext.current
    DisposableEffect(context) {
        val activity = context.findActivity() ?: return@DisposableEffect onDispose { }
        // Il valore da ripristinare viene dal manifest, non da `activity.requestedOrientation`: dopo la morte del processo
        // il sistema conserva l'ultimo valore richiesto e il nuovo processo leggerebbe «verticale» (e lo ripristinerebbe).
        val previous = activity.packageManager.getActivityInfo(activity.componentName, 0).screenOrientation
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        onDispose { activity.requestedOrientation = previous }
    }
}

/** Il `Context` di Compose può essere un wrapper (tema, ecc.): si risale fino all'Activity. */
private tailrec fun android.content.Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Anteprima 4:3 intera (bande nere ai lati se serve): mostra esattamente ciò che verrà scattato. */
@Composable
private fun CameraPreview(viewModel: CameraViewModel, uiState: CameraUiState) {
    val context = LocalContext.current
    // Il LifecycleOwner della voce di navigazione: uscendo la coroutine viene cancellata e la camera si libera.
    val lifecycleOwner = LocalLifecycleOwner.current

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
        } else {
            ShutterButton(
                saving = uiState.saving,
                enabled = uiState.cameraReady && !uiState.saving && !uiState.saved,
                onClick = viewModel::capture,
                modifier = Modifier.align(Alignment.BottomCenter).padding(24.dp),
            )
        }
        if (uiState.saved) {
            MaterialSurface(
                color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.align(Alignment.Center),
            ) {
                Text(
                    stringResource(R.string.camera_foto_salvata),
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

/** Pulsante dello scatto: cerchio bianco da 80 dp con anello; durante il salvataggio mostra l'avanzamento. */
@Composable
private fun ShutterButton(saving: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.camera_scatta)
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.White,
            contentColor = Color.Black,
            disabledContainerColor = Color.White.copy(alpha = 0.5f),
            disabledContentColor = Color.Black,
        ),
        modifier = modifier.size(80.dp).semantics { contentDescription = description },
    ) {
        if (saving) {
            CircularProgressIndicator(modifier = Modifier.size(36.dp), color = Color.Black)
        } else {
            Box(Modifier.size(60.dp).border(3.dp, Color.Black, CircleShape))
        }
    }
}

private fun ShotError.messageRes(): Int = when (this) {
    ShotError.CameraClosed -> R.string.camera_errore_chiusa
    ShotError.CaptureFailed -> R.string.camera_errore_scatto
    ShotError.LowStorage -> R.string.camera_errore_spazio
    ShotError.PaintingMissing -> R.string.camera_errore_quadro
    ShotError.SaveFailed -> R.string.camera_errore_salvataggio
}
