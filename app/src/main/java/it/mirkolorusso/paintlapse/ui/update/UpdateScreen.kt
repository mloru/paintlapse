package it.mirkolorusso.paintlapse.ui.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.mirkolorusso.paintlapse.R
import it.mirkolorusso.paintlapse.update.UpdateState
import java.text.DateFormat
import java.util.Date

/** Schermata «Aggiornamenti»: versione, ultimo controllo, esito (anche se il banner è stato chiuso) e pulsanti. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateScreen(onBack: () -> Unit, modifier: Modifier = Modifier, vm: UpdateViewModel = rememberUpdateViewModel()) {
    val ui by vm.uiState.collectAsStateWithLifecycle()
    val onAction = UpdateActionHandler(vm, ui)
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.update_titolo)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        val descrizione = stringResource(R.string.indietro)
                        Text("←", Modifier.semantics { contentDescription = descrizione }, style = MaterialTheme.typography.titleLarge)
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            Modifier.padding(innerPadding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.update_versione_installata, ui.installed.name))
            if (!ui.enabled) {
                Text(stringResource(R.string.update_disattivati))
                CameraLine(ui.cameraLine)
                return@Column
            }
            val last = if (ui.lastCheckAt > 0) {
                DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ui.lastCheckAt))
            } else {
                stringResource(R.string.update_mai)
            }
            Text(stringResource(R.string.update_ultimo_controllo, last))
            Text(busyText(ui.busyState) ?: ui.message.resolve(), style = MaterialTheme.typography.bodyLarge)
            val busy = ui.busyState != null
            ui.message.action?.takeIf { !busy }?.let { action ->
                Button(onClick = { onAction(action) }) { Text(stringResource(action.label)) }
            }
            OutlinedButton(onClick = vm::checkNow, enabled = !busy) { Text(stringResource(R.string.update_controlla_ora)) }
            CameraLine(ui.cameraLine)
        }
    }
}

/** Una riga discreta per chi sviluppa: il ramo della fotocamera (lei non ha motivo di aprire questa schermata). */
@Composable
private fun CameraLine(line: UpdateMessage) {
    Text(line.resolve(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun busyText(state: UpdateState?): String? = when (state) {
    UpdateState.Checking -> stringResource(R.string.update_in_corso_controllo)
    is UpdateState.Downloading -> stringResource(R.string.update_in_corso_download, state.percent)
    UpdateState.Installing -> stringResource(R.string.update_in_corso_installazione)
    else -> null
}
