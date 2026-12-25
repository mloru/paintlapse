package it.mirkolorusso.paintlapse.ui.video

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import it.mirkolorusso.paintlapse.R
import it.mirkolorusso.paintlapse.photo.PixelSize
import it.mirkolorusso.paintlapse.photo.decodePhoto
import it.mirkolorusso.paintlapse.video.DateColor
import it.mirkolorusso.paintlapse.video.DateFont
import it.mirkolorusso.paintlapse.video.DateFormat
import it.mirkolorusso.paintlapse.video.DatePosition
import it.mirkolorusso.paintlapse.video.DateStamp
import it.mirkolorusso.paintlapse.video.DateStyle
import it.mirkolorusso.paintlapse.video.VideoPhoto
import it.mirkolorusso.paintlapse.video.drawDate
import it.mirkolorusso.paintlapse.video.text

private val PREVIEW = PixelSize(1080, 1080)

/** Aspetto della data: l'anteprima resta ferma in alto, le scelte scorrono sotto. */
@Composable
fun DateStampEditor(stamp: DateStamp, sample: VideoPhoto?, onChange: (DateStamp) -> Unit, onDone: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(0.8f).fillMaxWidth(), contentAlignment = Alignment.Center) { DatePreview(sample, stamp) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Choices(R.string.data_formato, DateFormat.entries, stamp.format, DateFormat::label) { onChange(stamp.copy(format = it)) }
            Choices(R.string.data_posizione, DatePosition.entries, stamp.position, DatePosition::label) { onChange(stamp.copy(position = it)) }
            Choices(R.string.data_colore, DateColor.entries, stamp.color, DateColor::label, { Swatch(it) }) { onChange(stamp.copy(color = it)) }
            Choices(R.string.data_carattere, DateFont.entries, stamp.font, DateFont::label) { onChange(stamp.copy(font = it)) }
            Choices(R.string.data_stile, DateStyle.entries, stamp.style, DateStyle::label) { onChange(stamp.copy(style = it)) }
        }
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.data_fatto)) }
    }
}

/** La data è disegnata dalla stessa funzione che la scrive nel video: quello che si vede qui è quello che esce. */
@Composable
fun DatePreview(sample: VideoPhoto?, stamp: DateStamp) {
    val image by produceState<ImageBitmap?>(null, sample?.file) { value = sample?.let { decodePhoto(it.file, PREVIEW) } }
    val photo = image ?: return
    val takenAt = sample?.takenAt ?: return
    Image(
        photo,
        contentDescription = stringResource(R.string.data_anteprima),
        modifier = Modifier.testTag("anteprima-data").drawWithContent {
            drawContent()
            if (stamp.enabled) drawIntoCanvas { drawDate(it.nativeCanvas, size.width, size.height, stamp.format.text(takenAt), stamp) }
        },
    )
}

@Composable
private fun <T> Choices(title: Int, options: List<T>, selected: T, label: (T) -> Int, icon: (@Composable (T) -> Unit)? = null, onPick: (T) -> Unit) {
    Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (option in options) {
            FilterChip(
                selected = option == selected,
                onClick = { onPick(option) },
                label = { Text(stringResource(label(option))) },
                leadingIcon = icon?.let { { it(option) } },
            )
        }
    }
}

@Composable
private fun Swatch(color: DateColor) {
    Box(Modifier.size(16.dp).background(Color(color.argb), CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
}

private fun DateFormat.label() = when (this) {
    DateFormat.DATE -> R.string.data_solo_giorno
    DateFormat.DATE_TIME -> R.string.data_giorno_ora
}

private fun DatePosition.label() = when (this) {
    DatePosition.TOP_LEFT -> R.string.data_alto_sinistra
    DatePosition.TOP_RIGHT -> R.string.data_alto_destra
    DatePosition.BOTTOM_LEFT -> R.string.data_basso_sinistra
    DatePosition.BOTTOM_CENTER -> R.string.data_basso_centro
    DatePosition.BOTTOM_RIGHT -> R.string.data_basso_destra
}

private fun DateColor.label() = when (this) {
    DateColor.WHITE -> R.string.data_bianco
    DateColor.BLACK -> R.string.data_nero
    DateColor.YELLOW -> R.string.data_giallo
    DateColor.PINK -> R.string.data_rosa
    DateColor.BLUE -> R.string.data_blu
}

private fun DateFont.label() = when (this) {
    DateFont.PLAIN -> R.string.data_semplice
    DateFont.SERIF -> R.string.data_classico
    DateFont.TYPEWRITER -> R.string.data_macchina
    DateFont.HANDWRITTEN -> R.string.data_a_mano
}

private fun DateStyle.label() = when (this) {
    DateStyle.NORMAL -> R.string.data_normale
    DateStyle.BOLD -> R.string.data_grassetto
    DateStyle.ITALIC -> R.string.data_corsivo
}
