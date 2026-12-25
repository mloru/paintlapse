package it.mirkolorusso.paintlapse.ui.card

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import it.mirkolorusso.paintlapse.R
import it.mirkolorusso.paintlapse.card.ColorShare
import it.mirkolorusso.paintlapse.card.pillWidths
import it.mirkolorusso.paintlapse.ui.shareFile
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DAY = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ITALIAN)

internal val SHORT_DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ITALIAN)

private fun Instant.day(zone: ZoneId) = DAY.format(atZone(zone))

/** Le date sulla cartolina: «3 dicembre 2026 – 10 gennaio 2027», o una sola se coincidono o se il quadro è in corso. */
internal fun postcardDates(startedAt: Instant, finishedAt: Instant?, zone: ZoneId): String =
    listOfNotNull(startedAt.day(zone), finishedAt?.day(zone)).distinct().joinToString(" – ")

/** La storia di un quadro in una pagina: prima e dopo, date, sessioni, colori, video e cartolina. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaintingCardScreen(
    uiState: PaintingCardUiState,
    onBack: () -> Unit,
    onPhotos: () -> Unit,
    onVideo: () -> Unit,
    onShoot: () -> Unit,
    onSaveDetails: (PaintingDetails, ZoneId) -> Unit,
    onMakePostcard: (dates: String) -> Unit,
    onPostcardShared: () -> Unit,
    zone: ZoneId = ZoneId.systemDefault(),
) {
    val context = LocalContext.current
    LaunchedEffect(uiState.postcard) {
        uiState.postcard?.let {
            shareFile(context, it, "image/jpeg")
            onPostcardShared()
        }
    }
    var editing by rememberSaveable { mutableStateOf(false) }
    var linkFailed by rememberSaveable { mutableStateOf(false) }
    if (editing && uiState.startedAt != null) {
        val details = PaintingDetails(
            uiState.startedAt.atZone(zone).toLocalDate(), uiState.finishedAt?.atZone(zone)?.toLocalDate(), uiState.purchasedOn, uiState.link,
        )
        DetailsDialog(
            details,
            onSave = {
                editing = false
                onSaveDetails(it, zone)
            },
            onDismiss = { editing = false },
        )
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(uiState.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        val description = stringResource(R.string.indietro)
                        Text("←", Modifier.semantics { contentDescription = description }, style = MaterialTheme.typography.titleLarge)
                    }
                },
            )
        },
    ) { innerPadding ->
        val startedAt = uiState.startedAt
        if (!uiState.loaded || startedAt == null) return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when {
                uiState.after == null -> Text(stringResource(R.string.scheda_senza_foto), style = MaterialTheme.typography.bodyLarge)
                uiState.before == null -> CurrentPhoto(uiState.after, uiState.rotation)
                else -> BeforeAfter(uiState.before, uiState.after, uiState.rotation)
            }
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    uiState.purchasedOn?.let { Text(stringResource(R.string.scheda_comprato, DAY.format(it)), style = MaterialTheme.typography.bodyLarge) }
                    Text(stringResource(R.string.scheda_iniziato, startedAt.day(zone)), style = MaterialTheme.typography.bodyLarge)
                    uiState.finishedAt?.let { Text(stringResource(R.string.scheda_finito, it.day(zone)), style = MaterialTheme.typography.bodyLarge) }
                    Text(pluralStringResource(R.plurals.quadro_sessioni, uiState.sessions, uiState.sessions), style = MaterialTheme.typography.bodyLarge)
                }
                TextButton(onClick = { editing = true }) { Text(stringResource(R.string.scheda_modifica)) }
            }
            uiState.link?.let { link ->
                TextButton(onClick = { linkFailed = !openLink(context, link) }) { Text(stringResource(R.string.scheda_apri_link)) }
                if (linkFailed) Text(stringResource(R.string.scheda_link_errore), color = MaterialTheme.colorScheme.error)
            }
            if (uiState.colors.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.scheda_colori), style = MaterialTheme.typography.titleMedium)
                    ColorPills(uiState.colors)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (uiState.sessions > 0) {
                    OutlinedButton(onClick = onPhotos, Modifier.weight(1f)) { Text(stringResource(R.string.quadro_foto), maxLines = 1) }
                    OutlinedButton(onClick = onVideo, Modifier.weight(1f)) { Text(stringResource(R.string.foto_video), maxLines = 1) }
                }
                OutlinedButton(onClick = onShoot, Modifier.weight(1.5f)) { Text(stringResource(R.string.scheda_nuova_foto), maxLines = 1) }
            }
            if (uiState.after != null) {
                Button(
                    onClick = { onMakePostcard(postcardDates(startedAt, uiState.finishedAt, zone)) },
                    enabled = !uiState.makingPostcard,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(if (uiState.makingPostcard) R.string.scheda_cartolina_in_corso else R.string.scheda_cartolina))
                }
                if (uiState.postcardFailed) Text(stringResource(R.string.scheda_cartolina_errore), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** Apre il browser del telefono: è lui ad andare su internet, non l'app. False se non c'è. */
private fun openLink(context: Context, link: String): Boolean = try {
    context.startActivity(Intent(Intent.ACTION_VIEW, link.toUri()))
    true
} catch (_: ActivityNotFoundException) {
    false
}

/** Una pastiglia per colore, larga quanto quel colore occupa nel quadro. */
@Composable
private fun ColorPills(colors: List<ColorShare>) {
    val description = pluralStringResource(R.plurals.scheda_colori_descrizione, colors.size, colors.size)
    val gap = 4.dp
    BoxWithConstraints(Modifier.fillMaxWidth().semantics { contentDescription = description }.testTag("colori")) {
        val widths = pillWidths(colors.map { it.share }, (maxWidth - gap * (colors.size - 1)).value, 10f)
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            colors.forEachIndexed { i, color ->
                val shape = RoundedCornerShape(50)
                Box(
                    Modifier.width(widths[i].dp).height(28.dp).background(Color(color.argb), shape)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
                )
            }
        }
    }
}
