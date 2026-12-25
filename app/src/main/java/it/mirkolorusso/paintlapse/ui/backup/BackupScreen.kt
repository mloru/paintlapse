package it.mirkolorusso.paintlapse.ui.backup

import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import it.mirkolorusso.paintlapse.R
import it.mirkolorusso.paintlapse.ui.photos.photoDate
import java.time.Instant
import java.time.ZoneId

/** Dove si apre il selettore: di suo partirebbe dalla radice, che Android non permette di scegliere. È solo un suggerimento. */
private val DOCUMENTS: Uri = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Documents")

/** «Copia di sicurezza»: dove sta, quando è stata aggiornata, e il ripristino. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(
    uiState: BackupUiState,
    onFolderPicked: (Uri) -> Unit,
    onBackUpNow: () -> Unit,
    onRestore: () -> Unit,
    onDismissFound: () -> Unit,
    onBack: () -> Unit,
    zone: ZoneId = ZoneId.systemDefault(),
) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> uri?.let(onFolderPicked) }
    val folder = uiState.settings.folder
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.copia_titolo)) },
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
            Modifier.padding(innerPadding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.copia_spiegazione))
            if (uiState.busy) {
                Text(stringResource(R.string.copia_in_corso))
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            uiState.restored?.let {
                Text(pluralStringResource(R.plurals.copia_ripristinata, it.photos, it.photos))
                if (it.unreadable > 0) Text(pluralStringResource(R.plurals.copia_quadri_illeggibili, it.unreadable, it.unreadable), color = MaterialTheme.colorScheme.error)
                if (it.missing > 0) Text(pluralStringResource(R.plurals.copia_mancanti, it.missing, it.missing), color = MaterialTheme.colorScheme.error)
            }
            uiState.problem?.let { Text(stringResource(problemText(it)), color = MaterialTheme.colorScheme.error) }
            if (folder != null) {
                Text(stringResource(R.string.copia_cartella, folderLabel(folder)), style = MaterialTheme.typography.titleMedium)
                val lastAt = uiState.settings.lastAt
                Text(if (lastAt > 0) stringResource(R.string.copia_ultima, photoDate(Instant.ofEpochMilli(lastAt), zone)) else stringResource(R.string.copia_mai))
                if (uiState.settings.failed) Text(stringResource(R.string.copia_fallita), color = MaterialTheme.colorScheme.error)
                Button(onClick = onBackUpNow, enabled = !uiState.busy) { Text(stringResource(R.string.copia_adesso)) }
                OutlinedButton(onClick = { picker.launch(DOCUMENTS) }, enabled = !uiState.busy) { Text(stringResource(R.string.copia_cambia)) }
            } else {
                Button(onClick = { picker.launch(DOCUMENTS) }, enabled = !uiState.busy) { Text(stringResource(R.string.copia_scegli)) }
                Text(stringResource(R.string.copia_come_ripristinare), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    uiState.found?.let { found ->
        val copy = found.copy
        AlertDialog(
            onDismissRequest = onDismissFound,
            title = { Text(stringResource(R.string.copia_trovata_titolo)) },
            text = {
                Text(
                    stringResource(
                        R.string.copia_trovata_testo,
                        photoDate(Instant.ofEpochMilli(copy.writtenAt), zone),
                        copy.paintings.joinToString { it.title },
                        pluralStringResource(R.plurals.copia_foto, copy.photoCount, copy.photoCount),
                    ),
                )
            },
            confirmButton = { TextButton(onClick = onRestore) { Text(stringResource(R.string.copia_ripristina)) } },
            dismissButton = { TextButton(onClick = onDismissFound) { Text(stringResource(R.string.nuovo_quadro_annulla)) } },
        )
    }
}

private fun problemText(problem: BackupProblem): Int = when (problem) {
    BackupProblem.UNREADABLE -> R.string.copia_illeggibile
    BackupProblem.FOLDER_ERROR -> R.string.copia_errore_cartella
    BackupProblem.RESTORE_FAILED -> R.string.copia_errore_ripristino
}
