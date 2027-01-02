package com.aether.x.core.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import com.aether.x.R
import com.aether.x.core.locale.str
import com.aether.x.core.monitor.GameSession
import com.aether.x.ui.theme.AetherPalette
import java.util.Locale
import kotlin.math.roundToInt

/** Menggambar ringkasan satu sesi sebagai gambar 4:5. Ukurannya tetap, tidak tergantung layar HP. */
class SessionCardRenderer(context: Context, private val palette: AetherPalette) {

    private val resources = context.resources
    private val regular = font(context, R.font.suisse_intl_regular, Typeface.DEFAULT)
    private val medium = font(context, R.font.suisse_intl_medium, Typeface.DEFAULT_BOLD)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val image = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    fun render(session: GameSession, icon: Bitmap?, date: String, duration: String): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(palette.bg.toArgb())
        drawHeader(canvas, session, icon, date, duration)
        drawFps(canvas, session)
        drawChart(canvas, session)
        drawStats(canvas, session)
        drawFooter(canvas)
        return bitmap
    }

    private fun drawHeader(canvas: Canvas, session: GameSession, icon: Bitmap?, date: String, duration: String) {
        BitmapFactory.decodeResource(resources, R.drawable.logo)?.let {
            // Logo aslinya putih polos, jadi diwarnai agar terlihat juga di tema terang.
            val tinted = Paint(image).apply {
                colorFilter = PorterDuffColorFilter(palette.textPrimary.toArgb(), PorterDuff.Mode.SRC_IN)
            }
            canvas.drawBitmap(it, null, RectF(LEFT, 64f, LEFT + 64f, 128f), tinted)
        }
        canvas.text("AetherX", LEFT + 84f, 110f, 40f, palette.textPrimary, medium)
        canvas.text(date, RIGHT, 110f, 30f, palette.textSecondary, regular, align = Paint.Align.RIGHT)

        var textX = LEFT
        if (icon != null) {
            val box = RectF(LEFT, 184f, LEFT + 144f, 328f)
            val clip = Path().apply { addRoundRect(box, 36f, 36f, Path.Direction.CW) }
            canvas.save()
            canvas.clipPath(clip)
            canvas.drawBitmap(icon, null, box, image)
            canvas.restore()
            textX = box.right + 32f
        }
        canvas.text(session.gameName, textX, 250f, 56f, palette.textPrimary, medium, RIGHT - textX)
        canvas.text(str(R.string.session_card_duration, duration), textX, 304f, 34f, palette.textSecondary, regular, RIGHT - textX)
    }

    private fun drawFps(canvas: Canvas, session: GameSession) {
        canvas.panel(LEFT, 376f, RIGHT, 616f)
        val average = session.averageFps
        val color = if (average != null && average < 30) palette.danger else palette.accent
        canvas.text(str(R.string.game_monitor_fps_rata_rata), LEFT + 40f, 434f, 30f, palette.textSecondary, regular, 400f)
        canvas.text(value(average), LEFT + 36f, 576f, 150f, color, medium)
        listOf(
            str(R.string.game_monitor_fps_terendah) to session.minFps,
            str(R.string.game_monitor_fps_tertinggi) to session.maxFps,
        ).forEachIndexed { index, (label, fps) ->
            val x = 540f + index * 230f
            canvas.text(label, x, 496f, 28f, palette.textSecondary, regular, 210f)
            canvas.text(value(fps), x, 570f, 64f, palette.textPrimary, medium, 210f)
        }
    }

    private fun drawChart(canvas: Canvas, session: GameSession) {
        canvas.panel(LEFT, 640f, RIGHT, 970f)
        // Riwayat hanya menyimpan titik grafik terakhir, jadi sesi panjang diberi keterangan rentangnya.
        val first = session.samples.firstOrNull()?.timestampMs ?: session.startedAtMs
        val last = session.samples.lastOrNull()?.timestampMs ?: first
        val minutes = ((last - first) / 60_000f).roundToInt()
        val title = if (first - session.startedAtMs > 60_000L && minutes > 0) {
            str(R.string.session_card_chart_recent, minutes)
        } else {
            str(R.string.session_card_chart)
        }
        canvas.text(title, LEFT + 40f, 698f, 30f, palette.textSecondary, regular, 856f)

        val points = session.samples.mapNotNull { it.fps?.toFloat() }
        if (points.size < 2) {
            canvas.text(
                str(R.string.game_monitor_sampel_tambahan_diperlukan_untuk_membent),
                LEFT + 40f, 840f, 30f, palette.textMuted, regular, 856f,
            )
            return
        }
        val ceiling = maxOf(60f, points.max())
        val area = RectF(LEFT + 110f, 738f, RIGHT - 40f, 926f)
        fill.shader = null
        fill.color = palette.stroke.toArgb()
        listOf(0f, 0.5f, 1f).forEach { fraction ->
            val y = area.bottom - area.height() * fraction
            canvas.drawRect(area.left, y - 1f, area.right, y + 1f, fill)
            canvas.text(
                (ceiling * fraction).roundToInt().toString(), area.left - 18f, y + 9f, 26f,
                palette.textMuted, regular, align = Paint.Align.RIGHT,
            )
        }
        val line = Path()
        points.forEachIndexed { index, fps ->
            val x = area.left + area.width() * index / (points.size - 1)
            val y = area.bottom - area.height() * (fps / ceiling)
            if (index == 0) line.moveTo(x, y) else line.lineTo(x, y)
        }
        val under = Path(line).apply {
            lineTo(area.right, area.bottom)
            lineTo(area.left, area.bottom)
            close()
        }
        fill.shader = LinearGradient(
            0f, area.top, 0f, area.bottom,
            palette.accent.copy(alpha = 0.35f).toArgb(), palette.accent.copy(alpha = 0f).toArgb(), Shader.TileMode.CLAMP,
        )
        canvas.drawPath(under, fill)
        fill.shader = null
        canvas.drawPath(
            line,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 5f
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
                color = palette.accent.toArgb()
            },
        )
    }

    private fun drawStats(canvas: Canvas, session: GameSession) {
        val ram = session.averageRamUsedMb?.let { String.format(Locale.getDefault(), "%.1f GB", it / 1024f) } ?: "—"
        val cells = listOf(
            str(R.string.session_card_max_temp) to value(session.maxTemperatureC?.roundToInt(), "°C"),
            str(R.string.game_monitor_cpu_rata_rata) to value(session.averageCpuPercent, "%"),
            str(R.string.game_monitor_gpu_rata_rata) to value(session.averageGpuPercent, "%"),
            str(R.string.session_card_avg_ram) to ram,
        )
        val gap = 20f
        val width = (RIGHT - LEFT - gap * (cells.size - 1)) / cells.size
        cells.forEachIndexed { index, (label, text) ->
            val x = LEFT + index * (width + gap)
            canvas.panel(x, 994f, x + width, 1174f)
            canvas.text(label, x + 24f, 1052f, 26f, palette.textSecondary, regular, width - 40f)
            canvas.text(text, x + 24f, 1126f, 48f, palette.textPrimary, medium, width - 40f)
        }
    }

    private fun drawFooter(canvas: Canvas) {
        canvas.text(str(R.string.session_card_footer), LEFT, 1262f, 30f, palette.accent, medium, 520f)
        canvas.text(Build.MODEL, RIGHT, 1262f, 30f, palette.textSecondary, regular, 380f, Paint.Align.RIGHT)
    }

    private fun Canvas.panel(left: Float, top: Float, right: Float, bottom: Float) {
        fill.shader = null
        fill.color = palette.surfaceAlt.toArgb()
        drawRoundRect(left, top, right, bottom, 36f, 36f, fill)
    }

    private fun Canvas.text(
        value: String,
        x: Float,
        baseline: Float,
        size: Float,
        color: Color,
        typeface: Typeface,
        maxWidth: Float = Float.MAX_VALUE,
        align: Paint.Align = Paint.Align.LEFT,
    ) {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color.toArgb()
            this.typeface = typeface
            textAlign = align
        }
        val shown = TextUtils.ellipsize(value, paint, maxWidth, TextUtils.TruncateAt.END).toString()
        drawText(shown, x, baseline, paint)
    }

    private fun value(number: Int?, suffix: String = ""): String = number?.let { "$it$suffix" } ?: "—"

    private fun font(context: Context, id: Int, fallback: Typeface): Typeface =
        runCatching { ResourcesCompat.getFont(context, id) }.getOrNull() ?: fallback

    private companion object {
        const val WIDTH = 1080
        const val HEIGHT = 1350
        const val LEFT = 72f
        const val RIGHT = 1008f
    }
}
