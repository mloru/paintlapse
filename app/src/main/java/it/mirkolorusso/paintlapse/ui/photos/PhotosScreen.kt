package it.mirkolorusso.paintlapse.ui.photos

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import it.mirkolorusso.paintlapse.R
import it.mirkolorusso.paintlapse.photo.PixelSize
import it.mirkolorusso.paintlapse.photo.decodePhoto
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

private val FORMATO_DATA = DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", Locale.ITALIAN)

/** Es. «22 dicembre 2026, 23:47», nel fuso orario del telefono. */
fun photoDate(takenAt: Instant, zone: ZoneId): String = FORMATO_DATA.format(takenAt.atZone(zone))

/** Le foto di un quadro, una per pagina: si apre sulla più recente e si scorre indietro nel tempo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotosScreen(uiState: PhotosUiState, onBack: () -> Unit, zone: ZoneId = ZoneId.systemDefault()) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(uiState.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        val descrizione = stringResource(R.string.indietro)
                        Text("←", Modifier.semantics { contentDescription = descrizione }, style = MaterialTheme.typography.titleLarge)
                    }
                },
            )
        },
    ) { innerPadding ->
        val photos = uiState.photos
        when {
            photos == null -> Box(Modifier.fillMaxSize()) // pochi millisecondi: una scritta lampeggerebbe
            photos.isEmpty() -> Message(stringResource(R.string.foto_nessuna), Modifier.padding(innerPadding))
            else -> PhotoPager(photos, zone, Modifier.padding(innerPadding))
        }
    }
}

@Composable
private fun PhotoPager(photos: List<PhotoItem>, zone: ZoneId, modifier: Modifier = Modifier) {
    // Lo stato del pager è «saveable»: la pagina resta la stessa dopo una rotazione.
    val pager = rememberPagerState(initialPage = photos.lastIndex) { photos.size }
    val scope = rememberCoroutineScope()
    val current = pager.currentPage.coerceIn(photos.indices)
    Column(modifier.fillMaxSize()) {
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), key = { photos[it].sessionId }) { page ->
            PhotoPage(photos[page], stringResource(R.string.foto_descrizione, photoDate(photos[page].takenAt, zone)))
        }
        Text(
            photoDate(photos[current].takenAt, zone),
            Modifier.fillMaxWidth().padding(top = 12.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge,
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = { scope.launch { pager.animateScrollToPage(current - 1) } }, enabled = current > 0) {
                Text(stringResource(R.string.foto_precedente))
            }
            Text(stringResource(R.string.foto_posizione, current + 1, photos.size), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { scope.launch { pager.animateScrollToPage(current + 1) } }, enabled = current < photos.lastIndex) {
                Text(stringResource(R.string.foto_successiva))
            }
        }
    }
}

private sealed interface PhotoLoad {
    data object Loading : PhotoLoad
    data object Failed : PhotoLoad
    data class Ready(val bitmap: ImageBitmap) : PhotoLoad
}

/** Il pager compone solo le pagine visibili: in memoria restano una o due foto, non tutte. */
@Composable
private fun PhotoPage(photo: PhotoItem, description: String) {
    val metrics = LocalResources.current.displayMetrics
    val limit = PixelSize(metrics.widthPixels, metrics.heightPixels)
    val load by produceState<PhotoLoad>(PhotoLoad.Loading, photo.file, limit) {
        value = decodePhoto(photo.file, limit)?.let(PhotoLoad::Ready) ?: PhotoLoad.Failed
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when (val l = load) {
            PhotoLoad.Loading -> CircularProgressIndicator()
            PhotoLoad.Failed -> Message(stringResource(R.string.foto_illeggibile))
            is PhotoLoad.Ready -> Image(l.bitmap, contentDescription = description, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun Message(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
    }
}
