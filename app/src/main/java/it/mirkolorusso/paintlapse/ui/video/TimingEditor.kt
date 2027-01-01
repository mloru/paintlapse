package it.mirkolorusso.paintlapse.ui.video

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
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
import it.mirkolorusso.paintlapse.video.Pace
import it.mirkolorusso.paintlapse.video.Timing
import it.mirkolorusso.paintlapse.video.Transition
import it.mirkolorusso.paintlapse.video.videoSeconds
import java.util.Locale
import kotlin.math.roundToInt

/** Ritmo del video. Accanto a ogni scelta c'è la durata che ne esce; i cursori compaiono solo con «Su misura». */
@Composable
fun TimingEditor(timing: Timing, transition: Transition, photos: Int, onChange: (Timing) -> Unit, onDone: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.selectableGroup()) {
                for (pace in Pace.entries) {
                    val choice = timing.copy(pace = pace)
                    val label = stringResource(R.string.ritmo_scelta, stringResource(pace.label()), durationText(photos, transition, choice))
                    RadioRow(label, timing.pace == pace, enabled = true) { onChange(choice) }
                }
            }
            if (timing.pace == Pace.CUSTOM) {
                TenthsSlider(R.string.ritmo_foto, timing.photo, Timing.PHOTO_RANGE) { onChange(timing.copy(photo = it)) }
                if (transition == Transition.DISSOLVE) {
                    TenthsSlider(R.string.ritmo_passaggio, timing.fade, Timing.FADE_RANGE) { onChange(timing.copy(fade = it)) }
                }
            }
            Text(stringResource(R.string.ritmo_nota), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.data_fatto)) }
    }
}

@Composable
internal fun durationText(photos: Int, transition: Transition, timing: Timing): String {
    val seconds = videoSeconds(photos, transition, timing)
    return if (seconds < 60) pluralStringResource(R.plurals.ritmo_secondi, seconds, seconds)
    else stringResource(R.string.ritmo_minuti, seconds / 60, seconds % 60)
}

@StringRes
internal fun Pace.label(): Int = when (this) {
    Pace.SLOW -> R.string.ritmo_lento
    Pace.NORMAL -> R.string.ritmo_normale
    Pace.FAST -> R.string.ritmo_veloce
    Pace.CUSTOM -> R.string.ritmo_su_misura
}

/** Cursore in decimi di secondo. */
@Composable
private fun TenthsSlider(@StringRes label: Int, tenths: Int, range: IntRange, onChange: (Int) -> Unit) {
    val name = stringResource(label)
    val value = stringResource(R.string.ritmo_valore, String.format(Locale.ITALIAN, "%.1f", tenths / 10.0))
    // Come per l'opacità: la fonte di verità resta il ViewModel.
    val state = remember { SliderState(value = tenths.toFloat(), steps = range.last - range.first - 1, trackRange = range.first.toFloat()..range.last.toFloat()) }
    state.value = tenths.toFloat()
    Column(Modifier.padding(horizontal = 4.dp)) {
        // Il cursore porta già nome e valore: TalkBack non deve leggerli due volte.
        Text("$name: $value", Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.bodyLarge)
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
