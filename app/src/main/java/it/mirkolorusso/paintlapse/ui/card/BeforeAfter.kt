package it.mirkolorusso.paintlapse.ui.card

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import it.mirkolorusso.paintlapse.R
import it.mirkolorusso.paintlapse.photo.PixelSize
import it.mirkolorusso.paintlapse.photo.decodePhoto
import it.mirkolorusso.paintlapse.photo.swapsSides
import java.io.File

/** Il quadro com'è oggi, da solo. */
@Composable
fun CurrentPhoto(file: File, rotation: Int, modifier: Modifier = Modifier) {
    Frame(file, rotation, modifier) {
        val photo = rememberPhoto(file, rotation) ?: return@Frame
        Image(photo, stringResource(R.string.scheda_oggi), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

/**
 * Lo spazio della foto, già delle dimensioni giuste mentre si carica: se arrivasse dopo, i pulsanti sotto si sposterebbero
 * proprio mentre lei li tocca. Le proporzioni si leggono dall'inizio del file, senza decodificarlo.
 */
@Composable
private fun Frame(file: File, rotation: Int, modifier: Modifier, content: @Composable () -> Unit) {
    val ratio = remember(file, rotation) { ratioOf(file)?.let { if (swapsSides(rotation)) 1 / it else it } }
    if (ratio == null) {
        Text(stringResource(R.string.foto_illeggibile), style = MaterialTheme.typography.bodyLarge)
        return
    }
    Box(modifier.fillMaxWidth().aspectRatio(ratio).clip(CORNERS).background(MaterialTheme.colorScheme.surfaceVariant)) { content() }
}

/** Larghezza diviso altezza; null se il file manca o non è un'immagine. */
private fun ratioOf(file: File): Float? {
    val header = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, header)
    return if (header.outWidth > 0 && header.outHeight > 0) header.outWidth.toFloat() / header.outHeight else null
}

/**
 * Prima e ultima foto una sull'altra, divise da una linea da trascinare: a sinistra com'era, a destra com'è.
 * Combaciano perché sono raddrizzate tutte e due sulla stessa tela.
 */
@Composable
fun BeforeAfter(before: File, after: File, rotation: Int, modifier: Modifier = Modifier) {
    Frame(after, rotation, modifier) { Comparison(before, after, rotation) }
}

@Composable
private fun Comparison(before: File, after: File, rotation: Int) {
    val first = rememberPhoto(before, rotation) ?: return
    val last = rememberPhoto(after, rotation) ?: return
    var split by rememberSaveable { mutableFloatStateOf(0.5f) }
    val description = stringResource(R.string.scheda_confronto)
    Box(
        Modifier.fillMaxSize()
            .pointerInput(Unit) {
                // Solo in orizzontale: in verticale continua a scorrere la pagina.
                detectHorizontalDragGestures { change, amount ->
                    change.consume()
                    split = (split + amount / size.width).coerceIn(0f, 1f)
                }
            }
            // Per TalkBack è come un cursore: si regola anche senza trascinare.
            .semantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(split, 0f..1f)
                setProgress { target ->
                    split = target.coerceIn(0f, 1f)
                    true
                }
            }
            .testTag("prima-e-dopo"),
    ) {
        Image(last, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Image(
            first, null,
            Modifier.fillMaxSize().drawWithContent {
                val x = size.width * split
                clipRect(right = x) { this@drawWithContent.drawContent() }
                drawLine(Color.Black.copy(alpha = 0.35f), Offset(x, 0f), Offset(x, size.height), 5.dp.toPx())
                drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), 3.dp.toPx())
                drawCircle(Color.Black.copy(alpha = 0.35f), 15.dp.toPx(), Offset(x, size.height / 2))
                drawCircle(Color.White, 14.dp.toPx(), Offset(x, size.height / 2))
            },
            contentScale = ContentScale.Crop,
        )
        if (split > 0.25f) Label(R.string.scheda_prima, Modifier.align(Alignment.BottomStart))
        if (split < 0.75f) Label(R.string.scheda_dopo, Modifier.align(Alignment.BottomEnd))
    }
}

@Composable
private fun Label(text: Int, modifier: Modifier) {
    Text(
        stringResource(text),
        modifier.padding(8.dp).background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp)
            .clearAndSetSemantics {},
        color = Color.White,
        style = MaterialTheme.typography.labelLarge,
    )
}

private val CORNERS = RoundedCornerShape(12.dp)

/** Null finché carica, o se il file non si legge. */
@Composable
private fun rememberPhoto(file: File, rotation: Int): ImageBitmap? {
    val metrics = LocalResources.current.displayMetrics
    val limit = PixelSize(metrics.widthPixels, metrics.heightPixels)
    val photo by produceState<ImageBitmap?>(null, file, limit, rotation) { value = decodePhoto(file, limit, rotation) }
    return photo
}
