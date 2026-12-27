package it.mirkolorusso.paintlapse.ui.camera

import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.mirkolorusso.paintlapse.align.Quad
import it.mirkolorusso.paintlapse.snap.FRAME_ASPECT
import it.mirkolorusso.paintlapse.snap.SnapState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filter

private val SnappedColor = Color(0xFF7CE38B)

private val TAP = VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)

/** Con `USAGE_TOUCH` il colpetto seguirebbe la vibrazione al tocco, che spesso è spenta. */
private val TAP_USAGE = VibrationAttributes.createForUsage(VibrationAttributes.USAGE_MEDIA)

/**
 * Contorno della tela sopra l'anteprima, e tratteggiato quello da raggiungere: la tela com'era nella foto precedente. Sottile mentre si cerca la posizione; al posto giusto diventa spesso, si ferma e il telefono
 * dà un colpetto, anche se la vibrazione al tocco è spenta nelle impostazioni (deciso da Mirko, 27/12/2026).
 */
@Composable
fun SnapOutline(states: StateFlow<SnapState>, modifier: Modifier = Modifier) {
    val state by states.collectAsStateWithLifecycle()
    val vibrator = LocalContext.current.getSystemService(Vibrator::class.java)
    // Sul flusso e non sullo stato letto dalla UI: è un evento, e una ricomposizione non deve ripeterlo.
    LaunchedEffect(states) {
        states.filter { it.justSnapped }.collect { vibrator.vibrate(TAP, TAP_USAGE) }
    }
    if (state.outline == null && state.target == null) return
    Canvas(modifier.fillMaxSize().testTag("contorno").semantics { selected = state.snapped }) {
        // Stesso rettangolo dell'anteprima: 3:4, tutta visibile, in alto al centro.
        val side = minOf(size.width / FRAME_ASPECT.toFloat(), size.height)
        val left = (size.width - side * FRAME_ASPECT.toFloat()) / 2
        fun path(quad: Quad) = Path().apply {
            quad.points.map { Offset(left + it.x.toFloat() * side, it.y.toFloat() * side) }.forEachIndexed { i, p ->
                if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
            }
            close()
        }
        state.target?.takeIf { !state.snapped }?.let { target ->
            val dashes = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 8.dp.toPx()))
            drawPath(path(target), Color.Black.copy(alpha = 0.5f), style = Stroke(5.dp.toPx(), pathEffect = dashes))
            drawPath(path(target), SnappedColor, style = Stroke(3.dp.toPx(), pathEffect = dashes))
        }
        val outline = path(state.outline ?: return@Canvas)
        val width = if (state.snapped) 5.dp.toPx() else 2.dp.toPx()
        // Bordo scuro sotto: si vede sia sulla tela bianca sia su un muro scuro.
        drawPath(outline, Color.Black.copy(alpha = 0.5f), style = Stroke(width + 2.dp.toPx(), join = StrokeJoin.Round))
        drawPath(outline, if (state.snapped) SnappedColor else Color.White, style = Stroke(width, join = StrokeJoin.Round))
    }
}
