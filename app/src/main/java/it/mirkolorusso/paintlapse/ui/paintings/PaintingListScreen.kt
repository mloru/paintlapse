package it.mirkolorusso.paintlapse.ui.paintings

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import it.mirkolorusso.paintlapse.R
import it.mirkolorusso.paintlapse.ui.theme.PaintLapseTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaintingListScreen(
    paintings: List<PaintingSummary>,
    onPaintingClick: (Long) -> Unit,
    onOpenUpdates: () -> Unit,
    modifier: Modifier = Modifier,
    bottomBar: @Composable () -> Unit = {},
) {
    Scaffold(
        modifier = modifier,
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
    ) { innerPadding ->
        LazyColumn(contentPadding = innerPadding) {
            items(paintings, key = { it.id }) { painting ->
                ListItem(
                    onClick = { onPaintingClick(painting.id) },
                    supportingContent = {
                        Text(pluralStringResource(
                                R.plurals.quadro_sessioni,
                                painting.sessions,
                                painting.sessions,
                            ))
                    },
                ) { Text(painting.title) }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun PaintingListScreenPreview() {
    PaintLapseTheme {
        PaintingListScreen(paintings = fakePaintings, onPaintingClick = {}, onOpenUpdates = {})
    }
}
