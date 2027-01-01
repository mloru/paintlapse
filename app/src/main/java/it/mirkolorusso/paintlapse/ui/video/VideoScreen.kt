package it.mirkolorusso.paintlapse.ui.video

import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import it.mirkolorusso.paintlapse.R
import it.mirkolorusso.paintlapse.data.PhotoCorrections
import it.mirkolorusso.paintlapse.ui.shareFile
import it.mirkolorusso.paintlapse.video.Corrections
import it.mirkolorusso.paintlapse.video.DateStamp
import it.mirkolorusso.paintlapse.video.Timing
import it.mirkolorusso.paintlapse.video.Transition
import java.io.File
import kotlin.math.roundToInt

/** Le pagine di scelta che si aprono dentro questa schermata. */
private enum class Editor(val title: Int) { DATE(R.string.data_titolo), TIMING(R.string.ritmo_titolo), CORRECTIONS(R.string.correzioni_titolo), PHOTOS(R.string.correzioni_foto_titolo) }

/** Crea, guarda e condivide il timelapse di un quadro. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoScreen(
    uiState: VideoUiState,
    onChoose: (Transition) -> Unit,
    onStampChange: (DateStamp) -> Unit,
    onTimingChange: (Timing) -> Unit,
    onLightChange: (Boolean) -> Unit,
    onCorrectionsChange: (Corrections) -> Unit,
    onPhotoShow: (Int?) -> Unit,
    onPhotoCorrectionsChange: (Long, PhotoCorrections?) -> Unit,
    onPhotoCorrectionsReset: () -> Unit,
    onCreate: () -> Unit,
    onSave: () -> Unit,
    onRotate: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val progress = uiState.progress
    var editor by rememberSaveable { mutableStateOf<Editor?>(null) }
    fun up() { editor = if (editor == Editor.PHOTOS) Editor.CORRECTIONS else null }
    BackHandler(enabled = editor != null) { up() }
    KeepScreenOn(progress != null || uiState.preview?.progress != null)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(editor?.title ?: R.string.video_titolo)) },
                navigationIcon = {
                    IconButton(onClick = { if (editor != null) up() else onBack() }) {
                        val description = stringResource(R.string.indietro)
                        Text("←", Modifier.semantics { contentDescription = description }, style = MaterialTheme.typography.titleLarge)
                    }
                },
                actions = {
                    if ((uiState.photos ?: 0) >= 2 && (editor == null || editor == Editor.DATE)) TextButton(onClick = onRotate, enabled = progress == null) { Text(stringResource(R.string.foto_ruota)) }
                },
            )
        },
    ) { innerPadding ->
        val page = Modifier.fillMaxSize().padding(innerPadding).padding(16.dp)
        val photos = uiState.photos ?: return@Scaffold
        if (editor == Editor.DATE) {
            DateStampEditor(uiState.stamp, uiState.sample, uiState.rotation, onStampChange, onDone = { editor = null }, modifier = page)
            return@Scaffold
        }
        if (editor == Editor.TIMING && photos >= 2) {
            TimingEditor(uiState.timing, uiState.transition, photos, onTimingChange, onDone = { editor = null }, modifier = page)
            return@Scaffold
        }
        if (editor == Editor.CORRECTIONS) {
            CorrectionsEditor(
                uiState.corrections, own = uiState.shots.count { it.corrections != null }, onCorrectionsChange,
                onPhotos = { editor = Editor.PHOTOS }, onPhotosReset = onPhotoCorrectionsReset, onDone = { editor = null }, modifier = page,
            )
            return@Scaffold
        }
        if (editor == Editor.PHOTOS && photos >= 2) {
            PhotoCorrectionsEditor(uiState.shots, uiState.corrections, uiState.preview, onPhotoShow, onPhotoCorrectionsChange, onDone = { up() }, modifier = page)
            return@Scaffold
        }
        Column(page, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (photos < 2) {
                Text(
                    if (uiState.waiting > 0) waitingText(uiState.waiting) else stringResource(R.string.video_poche_foto),
                    style = MaterialTheme.typography.bodyLarge,
                )
                return@Column
            }
            Column(Modifier.selectableGroup()) {
                RadioRow(stringResource(R.string.video_stop_motion), uiState.transition == Transition.STOP_MOTION, progress == null) { onChoose(Transition.STOP_MOTION) }
                RadioRow(stringResource(R.string.video_dissolvenza), uiState.transition == Transition.DISSOLVE, progress == null) { onChoose(Transition.DISSOLVE) }
            }
            TimingRow(uiState.timing, uiState.transition, photos, enabled = progress == null, onEdit = { editor = Editor.TIMING })
            // A video pronto la spiegazione non serve più, e lo spazio va al video.
            SwitchRow(R.string.video_luce, uiState.evenLight, enabled = progress == null, onLightChange, note = R.string.video_luce_nota.takeIf { uiState.video == null })
            if (uiState.evenLight) CorrectionsRow(uiState.corrections == Corrections() && uiState.shots.all { it.corrections == null }, enabled = progress == null, onEdit = { editor = Editor.CORRECTIONS })
            DateRow(uiState.stamp, enabled = progress == null, onStampChange, onEdit = { editor = Editor.DATE })
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val video = uiState.video
                when {
                    progress != null -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.video_in_corso, "${(progress * 100).roundToInt()}%"))
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    }
                    uiState.failed -> Text(stringResource(R.string.video_errore), textAlign = TextAlign.Center)
                    video != null -> key(video) { Player(video) }
                    // Anche senza data: si vede da che parte è girato il quadro.
                    else -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (!uiState.stamp.enabled && uiState.waiting == 0) Text(stringResource(R.string.video_guida, photos), textAlign = TextAlign.Center)
                        Box(Modifier.weight(1f, fill = false)) { DatePreview(uiState.sample, uiState.stamp, uiState.rotation) }
                    }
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
            if (ready == null && uiState.waiting > 0) Text(waitingText(uiState.waiting), Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            Button(
                onClick = { if (ready != null) shareFile(context, ready, "video/mp4") else onCreate() },
                enabled = progress == null && (ready != null || uiState.waiting == 0),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(if (ready != null) R.string.video_condividi else R.string.video_crea))
            }
        }
    }
}

@Composable
private fun waitingText(photos: Int) = pluralStringResource(R.plurals.video_attesa, photos, photos)

private fun GallerySave.label(): Int = when (this) {
    GallerySave.IDLE -> R.string.video_salva
    GallerySave.SAVING -> R.string.video_salvataggio
    GallerySave.SAVED -> R.string.video_salvato
    GallerySave.FAILED -> R.string.video_salva_errore
}

@Composable
internal fun RadioRow(label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun TimingRow(timing: Timing, transition: Transition, photos: Int, enabled: Boolean, onEdit: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.ritmo_attuale, stringResource(timing.pace.label())), style = MaterialTheme.typography.bodyLarge)
            Text(durationText(photos, transition, timing), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(onClick = onEdit, enabled = enabled) { Text(stringResource(R.string.ritmo_cambia)) }
    }
}

@Composable
private fun CorrectionsRow(recommended: Boolean, enabled: Boolean, onEdit: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val which = if (recommended) R.string.correzioni_consigliate else R.string.correzioni_su_misura
        Text(stringResource(which), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        TextButton(onClick = onEdit, enabled = enabled) { Text(stringResource(R.string.correzioni_regola)) }
    }
}

@Composable
private fun SwitchRow(label: Int, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit, note: Int? = null) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
            if (note != null) Text(stringResource(note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun DateRow(stamp: DateStamp, enabled: Boolean, onChange: (DateStamp) -> Unit, onEdit: () -> Unit) {
    Column {
        SwitchRow(R.string.data_sulle_foto, stamp.enabled, enabled, { onChange(stamp.copy(enabled = it)) })
        if (stamp.enabled) TextButton(onClick = onEdit, enabled = enabled) { Text(stringResource(R.string.data_cambia)) }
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
