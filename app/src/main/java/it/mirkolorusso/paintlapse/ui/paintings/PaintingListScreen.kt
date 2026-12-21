package it.mirkolorusso.paintlapse.ui.paintings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import it.mirkolorusso.paintlapse.R
import it.mirkolorusso.paintlapse.ui.theme.PaintLapseTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaintingListScreen(
    paintings: List<PaintingSummary>,
    onPaintingClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.lista_titolo)) }) },
    ) { innerPadding ->
        LazyColumn(contentPadding = innerPadding) {
            items(paintings, key = { it.id }) { painting ->
                ListItem(
                    headlineContent = { Text(painting.title) },
                    supportingContent = {
                        Text(pluralStringResource(
                                R.plurals.quadro_sessioni,
                                painting.sessions,
                                painting.sessions,
                            ))
                    },
                    modifier = Modifier.clickable { onPaintingClick(painting.id) },
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun PaintingListScreenPreview() {
    PaintLapseTheme {
        PaintingListScreen(paintings = fakePaintings, onPaintingClick = {})
    }
}
