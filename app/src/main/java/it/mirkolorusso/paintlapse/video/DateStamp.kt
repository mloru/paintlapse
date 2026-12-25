package it.mirkolorusso.paintlapse.video

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class DateFormat(val pattern: String) { DATE("dd/MM/yyyy"), DATE_TIME("dd/MM/yyyy HH:mm") }

/** [family]: famiglie di caratteri già presenti in Android, niente file da aggiungere all'app. */
enum class DateFont(val family: String) { PLAIN("sans-serif"), SERIF("serif"), TYPEWRITER("monospace"), HANDWRITTEN("cursive") }

enum class DateStyle { NORMAL, BOLD, ITALIC }

enum class DateColor(val argb: Int) {
    WHITE(0xFFFFFFFF.toInt()), BLACK(0xFF1E1E1E.toInt()), YELLOW(0xFFFFD54F.toInt()), PINK(0xFFF57F86.toInt()), BLUE(0xFF1F5FA8.toInt())
}

enum class DatePosition { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT }

/** Aspetto della data scritta sulle foto del video. */
data class DateStamp(
    val enabled: Boolean = false,
    val format: DateFormat = DateFormat.DATE,
    val font: DateFont = DateFont.PLAIN,
    val style: DateStyle = DateStyle.NORMAL,
    val color: DateColor = DateColor.WHITE,
    val position: DatePosition = DatePosition.BOTTOM_RIGHT,
)

/** L'orologio della data è quello italiano, anche con il telefono in un altro fuso. */
private val ITALY = ZoneId.of("Europe/Rome")

fun DateFormat.text(takenAt: Instant): String = DateTimeFormatter.ofPattern(pattern, Locale.ITALY).withZone(ITALY).format(takenAt)

/** Tutto in proporzione all'immagine: la stessa funzione disegna l'anteprima sullo schermo e il video. */
private const val TEXT_SIZE = 0.05f
private const val MARGIN = 0.035f
private const val OUTLINE = 0.14f

/** Scrive [text] su un'immagine di [width] x [height] punti. Il contorno, chiaro o scuro, la fa leggere su qualsiasi colore. */
fun drawDate(canvas: Canvas, width: Float, height: Float, text: String, stamp: DateStamp) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(stamp.font.family, stamp.style.typeface())
        textSize = height * TEXT_SIZE
        strokeJoin = Paint.Join.ROUND
    }
    val margin = minOf(width, height) * MARGIN
    val room = width - 2 * margin
    val measured = paint.measureText(text) + paint.textSize * OUTLINE
    if (measured > room) paint.textSize *= room / measured
    val outline = paint.textSize * OUTLINE

    val x = when (stamp.position) {
        DatePosition.TOP_LEFT, DatePosition.BOTTOM_LEFT -> margin + outline / 2
        DatePosition.BOTTOM_CENTER -> width / 2
        DatePosition.TOP_RIGHT, DatePosition.BOTTOM_RIGHT -> width - margin - outline / 2
    }
    paint.textAlign = when (stamp.position) {
        DatePosition.TOP_LEFT, DatePosition.BOTTOM_LEFT -> Paint.Align.LEFT
        DatePosition.BOTTOM_CENTER -> Paint.Align.CENTER
        DatePosition.TOP_RIGHT, DatePosition.BOTTOM_RIGHT -> Paint.Align.RIGHT
    }
    val y = if (stamp.position.isTop) margin - paint.fontMetrics.ascent else height - margin - paint.fontMetrics.descent

    paint.style = Paint.Style.STROKE
    paint.strokeWidth = outline
    paint.color = if (Color.luminance(stamp.color.argb) > 0.3f) DateColor.BLACK.argb else DateColor.WHITE.argb
    canvas.drawText(text, x, y, paint)
    paint.style = Paint.Style.FILL
    paint.color = stamp.color.argb
    canvas.drawText(text, x, y, paint)
}

val DatePosition.isTop: Boolean get() = this == DatePosition.TOP_LEFT || this == DatePosition.TOP_RIGHT

fun DateStyle.typeface(): Int = when (this) {
    DateStyle.NORMAL -> Typeface.NORMAL
    DateStyle.BOLD -> Typeface.BOLD
    DateStyle.ITALIC -> Typeface.ITALIC
}
