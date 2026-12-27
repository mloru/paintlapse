package it.mirkolorusso.paintlapse.ui.news

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import it.mirkolorusso.paintlapse.R
import it.mirkolorusso.paintlapse.news.Release
import it.mirkolorusso.paintlapse.news.sameDayReleases
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DAY = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ITALIAN)
private val DAY_AND_TIME = DateTimeFormatter.ofPattern("d MMMM yyyy, 'ore' HH:mm", Locale.ITALIAN)

/** Pagina «Cronologia aggiornamenti»: tutte le versioni, dalla più recente. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewsScreen(releases: List<Release>, onBack: () -> Unit) {
    val withTime = remember(releases) { sameDayReleases(releases) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.cronologia_titolo)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        val description = stringResource(R.string.indietro)
                        Text("←", Modifier.semantics { contentDescription = description }, style = MaterialTheme.typography.titleLarge)
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            items(releases, key = { it.code }) { ReleaseNotes(it, showTime = it in withTime) }
        }
    }
}

/** Le novità dell'ultimo aggiornamento, aperte dal banner. */
@Composable
fun NewsDialog(releases: List<Release>, onClose: () -> Unit) {
    val withTime = remember(releases) { sameDayReleases(releases) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.novita_avviso)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                releases.forEach { ReleaseNotes(it, showTime = it in withTime) }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.novita_chiudi)) } },
    )
}

@Composable
private fun ReleaseNotes(release: Release, showTime: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column {
            Text(
                stringResource(R.string.novita_versione, release.name),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text((if (showTime) DAY_AND_TIME else DAY).format(release.publishedAt), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        for (section in release.sections) {
            Text(section.title, style = MaterialTheme.typography.titleSmall)
            for (item in section.items) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("•", Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.bodyMedium)
                    Text(item, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
