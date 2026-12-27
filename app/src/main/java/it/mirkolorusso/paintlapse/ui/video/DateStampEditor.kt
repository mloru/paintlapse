package it.mirkolorusso.paintlapse.ui.video

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import it.mirkolorusso.paintlapse.R
import it.mirkolorusso.paintlapse.photo.PixelSize
import it.mirkolorusso.paintlapse.photo.decodePhoto
import it.mirkolorusso.paintlapse.video.DateFont
import it.mirkolorusso.paintlapse.video.DateFormat
import it.mirkolorusso.paintlapse.video.DatePosition
import it.mirkolorusso.paintlapse.video.DateStamp
import it.mirkolorusso.paintlapse.video.VideoPhoto
import it.mirkolorusso.paintlapse.video.drawDate
import it.mirkolorusso.paintlapse.video.text

private val PREVIEW = PixelSize(1080, 1080)

/** Aspetto della data: l'anteprima resta ferma in alto, le scelte scorrono sotto. */
@Composable
fun DateStampEditor(
    stamp: DateStamp, sample: VideoPhoto?, rotation: Int, onChange: (DateStamp) -> Unit, onDone: () -> Unit, modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(0.8f).fillMaxWidth(), contentAlignment = Alignment.Center) { DatePreview(sample, stamp, rotation) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Choices(R.string.data_formato, DateFormat.entries, stamp.format, DateFormat::label) { onChange(stamp.copy(format = it)) }
            Choices(R.string.data_posizione, DatePosition.entries, stamp.position, DatePosition::label) { onChange(stamp.copy(position = it)) }
            Colors(stamp, onChange)
            Choices(R.string.data_carattere, DateFont.entries, stamp.font, DateFont::label) { onChange(stamp.copy(font = it)) }
            Text(stringResource(R.string.data_stile), style = MaterialTheme.typography.titleSmall)
            // A differenza delle altre scelte, qui se ne può accendere più di una.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StyleChip(R.string.data_grassetto, stamp.bold) { onChange(stamp.copy(bold = it)) }
                StyleChip(R.string.data_corsivo, stamp.italic) { onChange(stamp.copy(italic = it)) }
                StyleChip(R.string.data_sottolineato, stamp.underline) { onChange(stamp.copy(underline = it)) }
            }
        }
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.data_fatto)) }
    }
}

private enum class OpenPicker { NONE, FILL, OUTLINE }

/** I selettori si aprono qui sotto e non in una finestra: l'anteprima resta visibile mentre si sceglie. */
@Composable
private fun Colors(stamp: DateStamp, onChange: (DateStamp) -> Unit) {
    var open by rememberSaveable { mutableStateOf(OpenPicker.NONE) }
    fun toggle(picker: OpenPicker) {
        open = if (open == picker) OpenPicker.NONE else picker
    }
    Text(stringResource(R.string.data_colore), style = MaterialTheme.typography.titleSmall)
    ColorRow(R.string.data_riempimento, stamp.fill) { toggle(OpenPicker.FILL) }
    if (open == OpenPicker.FILL) ColorPicker(stamp.fill, { onChange(stamp.copy(fill = it)) })
    Row(
        Modifier.fillMaxWidth().toggleable(stamp.outline, role = Role.Switch) { onChange(stamp.copy(outline = it)) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.data_bordo), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = stamp.outline, onCheckedChange = null)
    }
    if (stamp.outline) {
        ColorRow(R.string.data_colore_bordo, stamp.outlineColor) { toggle(OpenPicker.OUTLINE) }
        if (open == OpenPicker.OUTLINE) ColorPicker(stamp.outlineColor, { onChange(stamp.copy(outlineColor = it)) })
    }
}

@Composable
private fun ColorRow(label: Int, argb: Int, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Swatch(argb)
    }
}

@Composable
private fun StyleChip(label: Int, selected: Boolean, onChange: (Boolean) -> Unit) {
    FilterChip(selected = selected, onClick = { onChange(!selected) }, label = { Text(stringResource(label)) })
}

/** La data è disegnata dalla stessa funzione che la scrive nel video: quello che si vede qui è quello che esce. */
@Composable
fun DatePreview(sample: VideoPhoto?, stamp: DateStamp, rotation: Int) {
    val image by produceState<ImageBitmap?>(null, sample?.file, rotation) { value = sample?.let { decodePhoto(it.file, PREVIEW, rotation) } }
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
private fun <T> Choices(title: Int, options: List<T>, selected: T, label: (T) -> Int, onPick: (T) -> Unit) {
    Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (option in options) {
            FilterChip(
                selected = option == selected,
                onClick = { onPick(option) },
                label = { Text(stringResource(label(option))) },
            )
        }
    }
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

private fun DateFont.label() = when (this) {
    DateFont.PLAIN -> R.string.data_semplice
    DateFont.SERIF -> R.string.data_classico
    DateFont.TYPEWRITER -> R.string.data_macchina
    DateFont.HANDWRITTEN -> R.string.data_a_mano
}
