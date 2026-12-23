package it.mirkolorusso.paintlapse.ui.video

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.widget.VideoView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import it.mirkolorusso.paintlapse.R
import it.mirkolorusso.paintlapse.video.Transition
import java.io.File
import kotlin.math.roundToInt

/** Crea, guarda e condivide il timelapse di un quadro. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoScreen(uiState: VideoUiState, onChoose: (Transition) -> Unit, onCreate: () -> Unit, onSave: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val progress = uiState.progress
    KeepScreenOn(progress != null)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.video_titolo)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        val description = stringResource(R.string.indietro)
                        Text("←", Modifier.semantics { contentDescription = description }, style = MaterialTheme.typography.titleLarge)
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val photos = uiState.photos ?: return@Column
            if (photos < 2) {
                Text(stringResource(R.string.video_poche_foto), style = MaterialTheme.typography.bodyLarge)
                return@Column
            }
            Column(Modifier.selectableGroup()) {
                TransitionRow(R.string.video_stop_motion, uiState.transition == Transition.STOP_MOTION, progress == null) { onChoose(Transition.STOP_MOTION) }
                TransitionRow(R.string.video_dissolvenza, uiState.transition == Transition.DISSOLVE, progress == null) { onChoose(Transition.DISSOLVE) }
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val video = uiState.video
                when {
                    progress != null -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.video_in_corso, "${(progress * 100).roundToInt()}%"))
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    }
                    uiState.failed -> Text(stringResource(R.string.video_errore), textAlign = TextAlign.Center)
                    video != null -> key(video) { Player(video) }
                    else -> Text(stringResource(R.string.video_guida, photos), textAlign = TextAlign.Center)
                }
            }
            val ready = uiState.video
            if (ready != null) {
                OutlinedButton(
                    onClick = onSave,
                    enabled = uiState.gallery == GallerySave.IDLE || uiState.gallery == GallerySave.FAILED,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(uiState.gallery.label()))
                }
            }
            Button(
                onClick = { if (ready != null) share(context, ready) else onCreate() },
                enabled = progress == null,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(if (ready != null) R.string.video_condividi else R.string.video_crea))
            }
        }
    }
}

private fun GallerySave.label(): Int = when (this) {
    GallerySave.IDLE -> R.string.video_salva
    GallerySave.SAVING -> R.string.video_salvataggio
    GallerySave.SAVED -> R.string.video_salvato
    GallerySave.FAILED -> R.string.video_salva_errore
}

@Composable
private fun TransitionRow(label: Int, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
    }
}

/** Anteprima in ciclo, senza audio. `VideoView` è una vista classica di Android: `AndroidView` la ospita dentro Compose. */
@Composable
private fun Player(video: File) {
    AndroidView(
        factory = { context ->
            VideoView(context).apply {
                // Non deve fermare la musica che lei sta ascoltando.
                setAudioFocusRequest(android.media.AudioManager.AUDIOFOCUS_NONE)
                setOnPreparedListener {
                    it.isLooping = true
                    start()
                }
                setVideoPath(video.path)
            }
        },
        onRelease = { it.stopPlayback() },
        modifier = Modifier.testTag("video"),
    )
}

/** Con lo schermo spento il sistema può congelare l'app a metà montaggio. */
@Composable
private fun KeepScreenOn(on: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, on) {
        view.keepScreenOn = on
        onDispose { view.keepScreenOn = false }
    }
}

/** Foglio di condivisione di Android: l'app scelta riceve un permesso temporaneo di lettura solo su questo file. */
private fun share(context: Context, video: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.video", video)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "video/mp4"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, null))
}
