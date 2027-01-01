package it.mirkolorusso.paintlapse.ui.video

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import it.mirkolorusso.paintlapse.R
import it.mirkolorusso.paintlapse.video.Corrections
import kotlin.math.roundToInt

private val LEVELS = listOf(R.string.correzioni_no, R.string.correzioni_poco, R.string.correzioni_meta, R.string.correzioni_molto, R.string.correzioni_tutto)

/** Quanto applicare ogni correzione. Ogni cursore parte da «No»: non serve un interruttore a parte. */
@Composable
fun CorrectionsEditor(
    corrections: Corrections,
    /** Quante foto hanno livelli propri. */
    own: Int,
    onChange: (Corrections) -> Unit,
    onPhotos: () -> Unit,
    onPhotosReset: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LevelSlider(R.string.correzioni_ombre, R.string.correzioni_ombre_nota, corrections.shadows) { onChange(corrections.copy(shadows = it)) }
            LevelSlider(R.string.correzioni_colori, R.string.correzioni_colori_nota, corrections.colors) { onChange(corrections.copy(colors = it)) }
            LevelSlider(R.string.correzioni_riflessi, R.string.correzioni_riflessi_nota, corrections.glare) { onChange(corrections.copy(glare = it)) }
            LevelSlider(R.string.correzioni_luce, R.string.correzioni_luce_nota, corrections.light) { onChange(corrections.copy(light = it)) }
            LevelSlider(R.string.correzioni_zone, R.string.correzioni_zone_nota, corrections.zones) { onChange(corrections.copy(zones = it)) }
            TextButton(onClick = { onChange(Corrections()) }, enabled = corrections != Corrections()) { Text(stringResource(R.string.correzioni_ripristina)) }
            OutlinedButton(onClick = onPhotos, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.correzioni_foto_scegli)) }
            if (own > 0) {
                Text(pluralStringResource(R.plurals.correzioni_foto_quante, own, own), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onPhotosReset) { Text(stringResource(R.string.correzioni_foto_tutte)) }
            }
            Text(stringResource(R.string.correzioni_nota), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.data_fatto)) }
    }
}

@Composable
internal fun LevelSlider(@StringRes label: Int, @StringRes note: Int?, level: Int, idle: Boolean = false, onChange: (Int) -> Unit) {
    val name = stringResource(label)
    // [idle]: in questa foto la correzione non ha trovato niente, e va detto: muovere il cursore non cambia l'immagine.
    val value = stringResource(LEVELS[level]).let { if (idle) stringResource(R.string.correzioni_foto_niente, it) else it }
    // Come per il ritmo: la fonte di verità resta il ViewModel.
    val state = remember { SliderState(value = level.toFloat(), steps = Corrections.FULL - 1, trackRange = 0f..Corrections.FULL.toFloat()) }
    state.value = level.toFloat()
    Column(Modifier.padding(horizontal = 4.dp)) {
        // Il cursore porta già nome e valore: TalkBack non deve leggerli due volte.
        Text("$name: $value", Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.bodyLarge)
        if (note != null) Text(stringResource(note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(
            state = state,
            onValueChange = { onChange(it.roundToInt()) },
            modifier = Modifier.semantics {
                contentDescription = name
                stateDescription = value
            },
        )
    }
}
