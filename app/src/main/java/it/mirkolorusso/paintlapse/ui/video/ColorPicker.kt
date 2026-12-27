package it.mirkolorusso.paintlapse.ui.video

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import it.mirkolorusso.paintlapse.R

/** Colori pronti, per non dover cercare a mano i più comuni. */
private val READY = listOf(
    0xFFFFFFFF.toInt() to R.string.data_bianco,
    0xFF1E1E1E.toInt() to R.string.data_nero,
    0xFFFFD54F.toInt() to R.string.data_giallo,
    0xFFF57F86.toInt() to R.string.data_rosa,
    0xFF1F5FA8.toInt() to R.string.data_blu,
)

/** Tinta 0..360, quanto è acceso e quanto è luminoso 0..1. */
private data class Hsv(val hue: Float, val saturation: Float, val value: Float) {
    val argb get() = android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, value))
}

private fun hsvOf(argb: Int) = FloatArray(3).also { android.graphics.Color.colorToHSV(argb, it) }.let { (h, s, v) -> Hsv(h, s, v) }

/** Sceglie un colore qualsiasi: la barra dà la tinta, il riquadro le sue sfumature, i cerchi i colori pronti. */
@Composable
fun ColorPicker(color: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    // Lo stato resta qui: dal nero o dal grigio non si potrebbe risalire alla tinta, e la barra salterebbe sul rosso.
    var picked by remember { mutableStateOf(hsvOf(color)) }
    fun pick(next: Hsv) {
        picked = next
        onChange(next.argb)
    }
    val hue = Color.hsv(picked.hue.coerceIn(0f, 360f), 1f, 1f)
    val shades = stringResource(R.string.data_sfumature)
    val hues = stringResource(R.string.data_tinta)
    Column(modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Canvas(
            // Il tocco prima del ritaglio: gli angoli arrotondati devono rispondere, lì ci sono il bianco e il colore pieno.
            Modifier.fillMaxWidth().height(150.dp).touch { x, y -> pick(picked.copy(saturation = x, value = 1 - y)) }
                .semantics { contentDescription = shades }.testTag("sfumature").clip(RoundedCornerShape(8.dp)),
        ) {
            drawRect(Brush.horizontalGradient(listOf(Color.White, hue)))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            marker(Offset(size.width * picked.saturation, size.height * (1 - picked.value)), Color(picked.argb))
        }
        Canvas(
            Modifier.fillMaxWidth().height(32.dp).touch { x, _ -> pick(picked.copy(hue = x * 360)) }
                // Con TalkBack la tinta si regola come un cursore.
                .semantics {
                    contentDescription = hues
                    progressBarRangeInfo = ProgressBarRangeInfo(picked.hue, 0f..360f)
                    setProgress {
                        pick(picked.copy(hue = it.coerceIn(0f, 360f)))
                        true
                    }
                }
                .testTag("tinta").clip(CircleShape),
        ) {
            drawRect(Brush.horizontalGradient(List(7) { Color.hsv(it * 60f, 1f, 1f) }))
            marker(Offset(size.width * picked.hue / 360, size.height / 2), hue)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for ((argb, name) in READY) {
                val description = stringResource(name)
                Box(
                    Modifier.clip(CircleShape).clickable(role = Role.Button) { picked = hsvOf(argb); onChange(argb) }
                        .semantics { contentDescription = description }.padding(6.dp),
                ) { Swatch(argb, 36) }
            }
        }
    }
}

/** Cerchietto del colore indicato. */
@Composable
fun Swatch(argb: Int, size: Int = 28) {
    Box(Modifier.size(size.dp).background(Color(argb), CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
}

private fun DrawScope.marker(at: Offset, fill: Color) {
    val radius = 11.dp.toPx()
    // Sempre tutto visibile, anche con il colore scelto su un bordo.
    val center = Offset(at.x.coerceIn(radius, size.width - radius), at.y.coerceIn(radius, size.height - radius))
    drawCircle(fill, radius, center)
    drawCircle(Color.Black.copy(alpha = 0.5f), radius, center, style = Stroke(4.dp.toPx()))
    drawCircle(Color.White, radius, center, style = Stroke(2.5.dp.toPx()))
}

/**
 * Tocco e trascinamento, in frazioni 0..1 della larghezza e dell'altezza. Il gesto si «consuma» dal primo istante: altrimenti
 * muovendo il dito in verticale scorrerebbe la pagina.
 */
@Composable
private fun Modifier.touch(onTouch: (Float, Float) -> Unit): Modifier {
    val current by rememberUpdatedState(onTouch)
    return pointerInput(Unit) {
        fun send(at: Offset) = current((at.x / size.width).coerceIn(0f, 1f), (at.y / size.height).coerceIn(0f, 1f))
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            send(down.position)
            drag(down.id) {
                it.consume()
                send(it.position)
            }
        }
    }
}
