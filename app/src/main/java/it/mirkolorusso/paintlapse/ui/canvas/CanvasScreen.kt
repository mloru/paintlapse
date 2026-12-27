package it.mirkolorusso.paintlapse.ui.canvas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import it.mirkolorusso.paintlapse.R
import it.mirkolorusso.paintlapse.align.Point2
import it.mirkolorusso.paintlapse.align.Quad
import kotlin.math.roundToInt

private val EdgeColor = Color(0xFF00E676)
private val InvalidColor = Color(0xFFFF5252)

/** La foto di riferimento con i quattro angoli della tela da trascinare. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CanvasScreen(uiState: CanvasUiState, onMove: (Int, Double, Double) -> Unit, onSave: () -> Unit, onClose: () -> Unit) {
    LaunchedEffect(uiState.saved) { if (uiState.saved) onClose() }
    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.tela_titolo)) }) }) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            Text(
                stringResource(R.string.tela_guida),
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val photo = uiState.photo
                when {
                    photo != null -> CornerEditor(photo, uiState.quad, uiState.valid, onMove)
                    uiState.unreadable -> Text(stringResource(R.string.foto_illeggibile), textAlign = TextAlign.Center)
                    else -> CircularProgressIndicator()
                }
            }
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onClose) { Text(stringResource(R.string.tela_annulla)) }
                Button(onClick = onSave, enabled = uiState.photo != null && uiState.valid && !uiState.saving) {
                    Text(stringResource(R.string.tela_salva))
                }
            }
        }
    }
}

@Composable
private fun CornerEditor(photo: ImageBitmap, quad: Quad, valid: Boolean, onMove: (Int, Double, Double) -> Unit) {
    var dragged by remember { mutableIntStateOf(-1) }
    // Il blocco di pointerInput vive a lungo: senza rememberUpdatedState vedrebbe gli angoli di quando è partito.
    val currentQuad by rememberUpdatedState(quad)
    val currentOnMove by rememberUpdatedState(onMove)
    Canvas(
        Modifier.fillMaxSize().padding(12.dp).testTag("angoli").pointerInput(photo) {
            val area = photoArea(photo, Size(size.width.toFloat(), size.height.toFloat()))
            detectDragGestures(
                // Si prende l'angolo più vicino, ovunque si tocchi: il dito può stare di lato e non coprirlo.
                onDragStart = { start ->
                    dragged = currentQuad.points.indices.minBy { (currentQuad.points[it].on(area) - start).getDistanceSquared() }
                },
                onDragEnd = { dragged = -1 },
                onDragCancel = { dragged = -1 },
            ) { change, amount ->
                change.consume()
                currentOnMove(dragged, amount.x.toDouble() / area.width, amount.y.toDouble() / area.height)
            }
        },
    ) {
        val area = photoArea(photo, size)
        drawImage(
            photo,
            dstOffset = IntOffset(area.left.roundToInt(), area.top.roundToInt()),
            dstSize = IntSize(area.width.roundToInt(), area.height.roundToInt()),
        )
        val color = if (valid) EdgeColor else InvalidColor
        val points = quad.points.map { it.on(area) }
        points.indices.forEach { drawLine(color, points[it], points[(it + 1) % 4], 2.dp.toPx()) }
        points.forEach { drawCircle(color, 11.dp.toPx(), it, style = Stroke(3.dp.toPx())) }
        if (dragged >= 0) magnifier(photo, quad.points[dragged], points[dragged], color)
    }
}

/** Lente: il dettaglio attorno all'angolo, nell'angolo dello schermo opposto al dito. */
private fun DrawScope.magnifier(photo: ImageBitmap, corner: Point2, onScreen: Offset, color: Color) {
    val radius = 64.dp.toPx()
    val center = Offset(if (onScreen.x < size.width / 2) size.width - radius else radius, if (onScreen.y < size.height / 2) size.height - radius else radius)
    val half = photo.width / 14
    val x = (corner.x * photo.width).roundToInt()
    val y = (corner.y * photo.height).roundToInt()
    val zoom = radius / half
    clipPath(Path().apply { addOval(Rect(center, radius)) }) {
        drawRect(Color.Black, center - Offset(radius, radius), Size(radius * 2, radius * 2))
        // Solo la parte che esiste: vicino al bordo della foto il ritaglio uscirebbe dall'immagine.
        val left = (x - half).coerceAtLeast(0)
        val top = (y - half).coerceAtLeast(0)
        val width = (x + half).coerceAtMost(photo.width) - left
        val height = (y + half).coerceAtMost(photo.height) - top
        drawImage(
            photo, IntOffset(left, top), IntSize(width, height),
            IntOffset((center.x + (left - x) * zoom).roundToInt(), (center.y + (top - y) * zoom).roundToInt()),
            IntSize((width * zoom).roundToInt(), (height * zoom).roundToInt()),
        )
        drawLine(color, center - Offset(radius, 0f), center + Offset(radius, 0f), 1.dp.toPx())
        drawLine(color, center - Offset(0f, radius), center + Offset(0f, radius), 1.dp.toPx())
    }
    drawCircle(color, radius, center, style = Stroke(2.dp.toPx()))
}

private fun Point2.on(area: Rect) = Offset(area.left + (x * area.width).toFloat(), area.top + (y * area.height).toFloat())

/** Rettangolo occupato dalla foto intera, centrata. */
private fun photoArea(photo: ImageBitmap, available: Size): Rect {
    val k = minOf(available.width / photo.width, available.height / photo.height)
    val size = Size(photo.width * k, photo.height * k)
    return Rect(Offset((available.width - size.width) / 2, (available.height - size.height) / 2), size)
}
