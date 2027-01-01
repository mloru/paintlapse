package it.mirkolorusso.paintlapse.ui.video

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import it.mirkolorusso.paintlapse.R
import it.mirkolorusso.paintlapse.data.PhotoCorrections
import it.mirkolorusso.paintlapse.video.Corrections
import it.mirkolorusso.paintlapse.video.DateFormat
import it.mirkolorusso.paintlapse.video.VideoPhoto
import it.mirkolorusso.paintlapse.video.text
import kotlin.math.roundToInt

/**
 * Una foto alla volta, come uscirà nel video, con i suoi livelli. Finché non se ne tocca uno la foto segue i [general].
 * [onShow] dice quale foto preparare, null quando si esce. [onChange] con null rimette la foto come le altre.
 */
@Composable
fun PhotoCorrectionsEditor(
    shots: List<VideoPhoto>,
    general: Corrections,
    preview: PhotoPreview?,
    onShow: (Int?) -> Unit,
    onChange: (Long, PhotoCorrections?) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    val index = page.coerceIn(shots.indices)
    val shot = shots[index]
    val levels = general.of(shot)
    LaunchedEffect(index) { onShow(index) }
    DisposableEffect(Unit) { onDispose { onShow(null) } }
    fun set(changed: Corrections) = onChange(shot.id, PhotoCorrections(changed.shadows, changed.colors, changed.glare))

    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Preview(preview?.takeIf { it.index == index }, shot.takenAt.let(DateFormat.DATE::text)) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { page = index - 1 }, enabled = index > 0) { Text(stringResource(R.string.foto_precedente)) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.foto_posizione, index + 1, shots.size), style = MaterialTheme.typography.bodyMedium)
                Text(DateFormat.DATE.text(shot.takenAt), style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = { page = index + 1 }, enabled = index < shots.lastIndex) { Text(stringResource(R.string.foto_successiva)) }
        }
        val idle = preview?.takeIf { it.index == index }?.idle.orEmpty()
        LevelSlider(R.string.correzioni_ombre, null, levels.shadows, idle = Correction.SHADOWS in idle) { set(levels.copy(shadows = it)) }
        LevelSlider(R.string.correzioni_colori, null, levels.colors, idle = Correction.COLORS in idle) { set(levels.copy(colors = it)) }
        LevelSlider(R.string.correzioni_riflessi, null, levels.glare, idle = Correction.GLARE in idle) { set(levels.copy(glare = it)) }
        // Altezza fissa: quando compare il pulsante i cursori non devono spostarsi sotto il dito.
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            val own = shot.corrections != null
            Text(stringResource(if (own) R.string.correzioni_foto_sue else R.string.correzioni_foto_come_le_altre), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            if (own) TextButton(onClick = { onChange(shot.id, null) }) { Text(stringResource(R.string.correzioni_foto_ripristina)) }
        }
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.data_fatto)) }
    }
}

@Composable
private fun Preview(preview: PhotoPreview?, date: String) {
    val image = preview?.image
    val progress = preview?.progress
    when {
        preview?.failed == true -> Text(stringResource(R.string.correzioni_foto_errore), textAlign = TextAlign.Center)
        // Cambiando un livello resta la foto di prima finché non è pronta quella nuova: niente sfarfallio.
        image != null -> Image(image, contentDescription = stringResource(R.string.foto_descrizione, date), modifier = Modifier.fillMaxSize().testTag("anteprima-correzioni"))
        progress != null -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.correzioni_foto_preparo, "${(progress * 100).roundToInt()}%"), textAlign = TextAlign.Center)
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        }
        else -> CircularProgressIndicator()
    }
}
