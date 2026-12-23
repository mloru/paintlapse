package it.mirkolorusso.paintlapse.ui.paintings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import it.mirkolorusso.paintlapse.R
import it.mirkolorusso.paintlapse.data.PaintingOverview
import it.mirkolorusso.paintlapse.data.PaintingStatus
import it.mirkolorusso.paintlapse.ui.theme.PaintLapseTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** L'interfaccia è solo in italiano: le date seguono l'italiano anche se il telefono è impostato diversamente. */
private val ITALIANO = Locale.ITALIAN

/** Data del quadro nel fuso orario del telefono, es. «3 dic 2026». */
private fun Instant.toListDate(zone: ZoneId): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(ITALIANO).format(atZone(zone))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaintingListScreen(
    uiState: PaintingListUiState,
    onPaintingClick: (Long) -> Unit,
    onOpenUpdates: () -> Unit,
    /** Riceve il testo scritto (anche vuoto) e il titolo predefinito da usare se è vuoto. */
    onCreatePainting: (input: String, fallbackTitle: String) -> Unit,
    modifier: Modifier = Modifier,
    bottomBar: @Composable () -> Unit = {},
    /** La creazione dell'ultimo quadro è fallita: si mostra un messaggio e poi si chiama [onCreateErrorShown]. */
    createFailed: Boolean = false,
    onCreateErrorShown: () -> Unit = {},
    /** «Foto» su una riga: le foto già scattate di quel quadro. */
    onPhotosClick: (Long) -> Unit = {},
    today: LocalDate = LocalDate.now(),
    zone: ZoneId = ZoneId.systemDefault(),
) {
    // rememberSaveable: il dialog aperto sopravvive a rotazione e morte del processo.
    var dialogOpen by rememberSaveable { mutableStateOf(false) }
    val defaultTitle = stringResource(
        R.string.quadro_titolo_predefinito,
        today.format(DateTimeFormatter.ofPattern("d MMMM", ITALIANO)),
    )

    val snackbarHost = remember { SnackbarHostState() }
    val createErrorText = stringResource(R.string.lista_errore_creazione)
    LaunchedEffect(createFailed) {
        if (createFailed) {
            snackbarHost.showSnackbar(createErrorText)
            onCreateErrorShown()
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHost) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.lista_titolo)) },
                actions = {
                    var menuOpen by remember { mutableStateOf(false) }
                    IconButton(onClick = { menuOpen = true }) {
                        // Glifo testuale: evita la dipendenza material-icons per una sola icona.
                        val descrizione = stringResource(R.string.menu_altre_opzioni)
                        Text("⋮", Modifier.semantics { contentDescription = descrizione }, style = MaterialTheme.typography.titleLarge)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.menu_aggiornamenti)) },
                            onClick = {
                                menuOpen = false
                                onOpenUpdates()
                            },
                        )
                    }
                },
            )
        },
        bottomBar = bottomBar,
        floatingActionButton = {
            // Il Text interno non arriva a uiautomator (nodo cliccabile senza testo): la descrizione sul pulsante
            // lo rende trovabile da script e da TalkBack, che con una contentDescription legge quella e ignora il testo interno.
            val newPaintingLabel = stringResource(R.string.nuovo_quadro)
            ExtendedFloatingActionButton(
                onClick = { dialogOpen = true },
                modifier = Modifier.semantics { contentDescription = newPaintingLabel },
                // Decorativo: TalkBack legge solo «Nuovo quadro».
                icon = { Text("+", Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge) },
                text = { Text(stringResource(R.string.nuovo_quadro)) },
            )
        },
    ) { innerPadding ->
        when (uiState) {
            // Vuoto di proposito: dura pochi millisecondi, una scritta lampeggerebbe.
            PaintingListUiState.Loading -> Box(Modifier.fillMaxSize().padding(innerPadding))
            is PaintingListUiState.Loaded ->
                if (uiState.paintings.isEmpty()) {
                    CenteredMessage(stringResource(R.string.lista_vuota), Modifier.padding(innerPadding))
                } else {
                    LazyColumn(contentPadding = innerPadding) {
                        items(uiState.paintings, key = { it.id }) { painting ->
                            PaintingRow(
                                painting,
                                zone,
                                onClick = { onPaintingClick(painting.id) },
                                onPhotosClick = { onPhotosClick(painting.id) },
                            )
                        }
                        // Spazio in fondo: il pulsante non copre l'ultima riga.
                        item { Spacer(Modifier.height(88.dp)) }
                    }
                }
        }
    }

    if (dialogOpen) {
        NewPaintingDialog(
            defaultTitle = defaultTitle,
            onConfirm = { input ->
                dialogOpen = false
                onCreatePainting(input, defaultTitle)
            },
            onDismiss = { dialogOpen = false },
        )
    }
}

@Composable
private fun CenteredMessage(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun PaintingRow(painting: PaintingOverview, zone: ZoneId, onClick: () -> Unit, onPhotosClick: () -> Unit) {
    ListItem(
        onClick = onClick,
        supportingContent = {
            Text(
                stringResource(
                    R.string.quadro_riga,
                    painting.startedAt.toListDate(zone),
                    pluralStringResource(R.plurals.quadro_sessioni, painting.sessionCount, painting.sessionCount),
                ),
            )
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (painting.status == PaintingStatus.FINISHED) Text(stringResource(R.string.quadro_finito))
                if (painting.sessionCount > 0) {
                    TextButton(onClick = onPhotosClick) { Text(stringResource(R.string.quadro_foto)) }
                }
            }
        },
    ) { Text(painting.title) }
}

@Preview(showBackground = true)
@Composable
private fun PaintingListScreenPreview() {
    val esempi = listOf(
        PaintingOverview(1, "Girasoli", Instant.parse("2026-12-03T10:00:00Z"), PaintingStatus.IN_PROGRESS, 12),
        PaintingOverview(2, "Faro al tramonto", Instant.parse("2026-10-01T10:00:00Z"), PaintingStatus.FINISHED, 5),
    )
    PaintLapseTheme {
        PaintingListScreen(PaintingListUiState.Loaded(esempi), onPaintingClick = {}, onOpenUpdates = {}, onCreatePainting = { _, _ -> })
    }
}

@Preview(showBackground = true)
@Composable
private fun PaintingListScreenEmptyPreview() {
    PaintLapseTheme {
        PaintingListScreen(PaintingListUiState.Loaded(emptyList()), onPaintingClick = {}, onOpenUpdates = {}, onCreatePainting = { _, _ -> })
    }
}
