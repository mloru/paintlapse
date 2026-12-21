package it.mirkolorusso.paintlapse.ui.camera

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import it.mirkolorusso.paintlapse.R
import it.mirkolorusso.paintlapse.ui.theme.PaintLapseTheme

/** Stato del permesso CAMERA dal punto di vista dell'interfaccia. */
enum class CameraPermissionState {
    GRANTED,

    /** Non ancora chiesto in questa schermata. */
    NOT_ASKED,

    /** Negato, ma Android lascia chiedere ancora. */
    DENIED,

    /** Negato per sempre: il sistema non mostra più il dialogo, serve passare dalle impostazioni. */
    PERMANENTLY_DENIED,
}

/** Stato corrente del permesso e l'azione che lo richiede. */
class CameraPermission(val state: CameraPermissionState, val request: () -> Unit)

/**
 * Chiede il permesso CAMERA una sola volta all'apertura (il flag è salvato: la rotazione non lo ripete)
 * e lo ricontrolla ogni volta che la schermata torna in primo piano (ad esempio dalle impostazioni).
 * Sta nella UI e non nel ViewModel perché servono l'Activity e `shouldShowRequestPermissionRationale`.
 */
@Composable
fun rememberCameraPermission(): CameraPermission {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var asked by rememberSaveable { mutableStateOf(false) }
    var state by remember { mutableStateOf(readState(context, activity, asked)) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        state = readState(context, activity, asked = true)
    }

    LifecycleResumeEffect(Unit) {
        state = readState(context, activity, asked)
        onPauseOrDispose { }
    }

    LaunchedEffect(Unit) {
        if (!asked && state == CameraPermissionState.NOT_ASKED) {
            asked = true
            launcher.launch(Manifest.permission.CAMERA)
        }
    }

    val request = remember(launcher) { { launcher.launch(Manifest.permission.CAMERA) } }
    return CameraPermission(state, request)
}

private fun readState(context: Context, activity: Activity?, asked: Boolean): CameraPermissionState = when {
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED -> CameraPermissionState.GRANTED
    !asked -> CameraPermissionState.NOT_ASKED
    activity?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == true ->
        CameraPermissionState.DENIED
    else -> CameraPermissionState.PERMANENTLY_DENIED
}

/** Spiega il permesso negato. Senza stato proprio: riceve lo stato e le azioni (state hoisting). */
@Composable
fun CameraPermissionMessage(
    state: CameraPermissionState,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state != CameraPermissionState.DENIED && state != CameraPermissionState.PERMANENTLY_DENIED) return
    Column(
        modifier = modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (state == CameraPermissionState.DENIED) {
            Text(
                stringResource(R.string.camera_permesso_negato),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
            Button(onClick = onRetry) { Text(stringResource(R.string.camera_riprova)) }
        } else {
            Text(
                stringResource(R.string.camera_permesso_negato_sempre),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
            Button(onClick = onOpenSettings) { Text(stringResource(R.string.camera_apri_impostazioni)) }
            TextButton(onClick = onRetry) { Text(stringResource(R.string.camera_riprova)) }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CameraPermissionMessageDeniedPreview() {
    PaintLapseTheme { CameraPermissionMessage(CameraPermissionState.DENIED, {}, {}) }
}

@Preview(showBackground = true)
@Composable
private fun CameraPermissionMessagePermanentPreview() {
    PaintLapseTheme { CameraPermissionMessage(CameraPermissionState.PERMANENTLY_DENIED, {}, {}) }
}
