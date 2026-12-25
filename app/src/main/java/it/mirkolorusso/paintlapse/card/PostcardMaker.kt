package it.mirkolorusso.paintlapse.card

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import it.mirkolorusso.paintlapse.photo.PixelSize
import it.mirkolorusso.paintlapse.photo.fitWithin
import it.mirkolorusso.paintlapse.photo.rotated
import it.mirkolorusso.paintlapse.video.videoName
import java.io.File
import java.io.IOException
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Quello che finisce sulla cartolina. */
data class Postcard(val title: String, val dates: String, val photo: File, val colors: List<ColorShare>, val rotation: Int = 0)

private const val WIDTH = 1080
private const val MARGIN = 60
private const val INNER = WIDTH - 2 * MARGIN
private const val MAX_PHOTO_HEIGHT = 1300
private const val PILL_HEIGHT = 52f
private const val PILL_MIN = 20f
private const val PILL_GAP = 8f

private val PAPER = Color.rgb(250, 247, 242)
private val INK = Color.rgb(60, 52, 46)
private val SOFT_INK = Color.rgb(125, 115, 106)

/** Come per i video: WhatsApp potrebbe leggere ancora quella di prima. */
private val KEEP: Duration = Duration.ofDays(1)

/** Disegna la cartolina di un quadro: foto, titolo, date e colori. Sta in cache, si può sempre rifare. */
class PostcardMaker(private val dir: File) {
    suspend fun make(card: Postcard): File = withContext(Dispatchers.Default) {
        val image = draw(card)
        dir.mkdirs()
        val now = System.currentTimeMillis()
        dir.listFiles { f -> f.lastModified() < now - KEEP.toMillis() }?.forEach { it.delete() }
        val target = File(dir, "${videoName(card.title)}-$now.jpg")
        val written = try {
            target.outputStream().use { image.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        } catch (e: IOException) {
            target.delete()
            throw e
        }
        if (!written) {
            target.delete()
            throw IOException("cartolina non scritta")
        }
        target
    }

    private fun draw(card: Postcard): Bitmap {
        val photo = decode(card.photo) { fitWithin(it, PixelSize(INNER, MAX_PHOTO_HEIGHT).rotated(card.rotation)) }.rotated(card.rotation)
        val title = text(card.title, 60f, INK, Typeface.create(Typeface.SERIF, Typeface.BOLD), maxLines = 2)
        val dates = text(card.dates, 34f, SOFT_INK, Typeface.SANS_SERIF, maxLines = 1)
        val pills = if (card.colors.isEmpty()) 0f else PILL_HEIGHT + 40
        val height = MARGIN + photo.height + 40 + title.height + 12 + dates.height + pills + MARGIN

        val result = Bitmap.createBitmap(WIDTH, height.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(PAPER)
        canvas.drawBitmap(photo, (WIDTH - photo.width) / 2f, MARGIN.toFloat(), Paint(Paint.FILTER_BITMAP_FLAG))
        canvas.translate(MARGIN.toFloat(), MARGIN + photo.height + 40f)
        title.draw(canvas)
        canvas.translate(0f, title.height + 12f)
        dates.draw(canvas)
        canvas.translate(0f, dates.height + 40f)
        drawPills(canvas, card.colors)
        return result
    }

    private fun drawPills(canvas: Canvas, colors: List<ColorShare>) {
        if (colors.isEmpty()) return
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        // Un filo di contorno: senza, una pastiglia bianca sparirebbe sulla carta.
        val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            color = Color.argb(60, 0, 0, 0)
        }
        var x = 0f
        for ((i, width) in pillWidths(colors.map { it.share }, INNER - PILL_GAP * (colors.size - 1), PILL_MIN).withIndex()) {
            val pill = RectF(x, 0f, x + width, PILL_HEIGHT)
            val radius = minOf(width, PILL_HEIGHT) / 2
            canvas.drawRoundRect(pill, radius, radius, fill.apply { color = colors[i].argb })
            canvas.drawRoundRect(pill, radius, radius, outline)
            x += width + PILL_GAP
        }
    }

    private fun text(value: String, size: Float, ink: Int, font: Typeface, maxLines: Int): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            color = ink
            typeface = font
        }
        return StaticLayout.Builder.obtain(value, 0, value.length, paint, INNER)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END).build()
    }
}
