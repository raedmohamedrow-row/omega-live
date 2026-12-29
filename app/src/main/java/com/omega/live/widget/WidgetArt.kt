package com.omega.live.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import com.omega.live.R
import com.omega.live.graph
import com.omega.live.theme.ThemeConfig
import com.omega.live.wallpaper.withAlpha
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.min

/** The phone's state at one moment, for drawing. */
class ArtData(
    val now: LocalDateTime,
    val city: City,
    val battery: Int,
    val charging: Boolean,
    val storageUsed: Long,
    val storageTotal: Long,
    val saver: Boolean,
    val words: String,
    val habits: HabitState,
    val is24: Boolean = true,
) {
    companion object {
        fun read(context: Context): ArtData {
            val graph = context.graph
            val battery = context.getSystemService(BatteryManager::class.java)
            val disk = StatFs(Environment.getDataDirectory().path)
            return ArtData(
                now = LocalDateTime.now(),
                city = graph.city.state.value,
                battery = battery?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100) ?: 0,
                charging = battery?.isCharging == true,
                storageUsed = disk.totalBytes - disk.availableBytes,
                storageTotal = disk.totalBytes,
                saver = context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true,
                words = graph.note.text.value,
                habits = graph.habits.state.value,
                is24 = android.text.format.DateFormat.is24HourFormat(context),
            )
        }
    }
}

private val GREGORIAN = listOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")
private val HIJRI = listOf("محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة", "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة")
private const val LIGHT = 0xFFFFFFFF.toInt()
private val DAYS = listOf("الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد")

/**
 * Draws the lettering widgets. The app shows the same drawing as a preview, so what you pick is what you get.
 * Sizes are in dp: the caller scales the canvas.
 */
class WidgetArt(private val context: Context) {
    private val fonts = HashMap<Int, Typeface>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)

    private fun font(id: Int) = fonts.getOrPut(id) { context.resources.getFont(id) }

    /** The card with a thin bright rim, like the edge of a sheet of glass. */
    private fun card(canvas: Canvas, w: Float, h: Float, theme: ThemeConfig, palette: ThemeConfig.Palette, backdrop: Bitmap?) {
        val alpha = theme.widget.backgroundAlpha
        if (alpha == 0f) return
        val radius = min(theme.shape.widget, h / 2)
        paint.reset()
        paint.isAntiAlias = true
        paint.shader = LinearGradient(0f, 0f, w * 0.6f, h, withAlpha(palette.surface, alpha), withAlpha(palette.surface, alpha * 0.78f), Shader.TileMode.CLAMP)
        if (backdrop == null) {
            canvas.drawRoundRect(0f, 0f, w, h, radius, radius, paint)
        } else {
            // The part of the picture with the shape of the widget, from its middle.
            canvas.save()
            canvas.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, w, h), radius, radius, Path.Direction.CW) })
            val scale = maxOf(w / backdrop.width, h / backdrop.height)
            val place = Matrix()
            place.setScale(scale, scale)
            place.postTranslate((w - backdrop.width * scale) / 2, (h - backdrop.height * scale) / 2)
            paint.shader = null
            paint.isFilterBitmap = true
            paint.alpha = (alpha * 255).toInt()
            canvas.drawBitmap(backdrop, place, paint)
            canvas.restore()
            paint.reset()
            paint.isAntiAlias = true
        }
        // Light falls on the glass from the top left, and leaves a faint second edge on the other side.
        paint.shader = LinearGradient(0f, 0f, w * 0.25f, h, withAlpha(LIGHT, 0.17f), withAlpha(LIGHT, 0f), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(0f, 0f, w, h, radius, radius, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.2f
        paint.shader = LinearGradient(
            0f, 0f, w, h, intArrayOf(withAlpha(LIGHT, 0.62f), withAlpha(LIGHT, 0.10f), withAlpha(LIGHT, 0.04f), withAlpha(LIGHT, 0.30f)),
            floatArrayOf(0f, 0.35f, 0.7f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(0.6f, 0.6f, w - 0.6f, h - 0.6f, radius, radius, paint)
    }

    private enum class At { START, CENTER, END }

    /** The choices for the widget that is being drawn. */
    private var style = WidgetStyle()

    /** The main text of a widget: the user's font, ink and size apply to it. */
    private fun hero(
        canvas: Canvas, value: String, font: ArtFont, box: RectF, color: Int, at: At = At.CENTER,
        ink: Ink = Ink.SOLID, spacing: Float = 0f, max: Float = 200f,
    ) {
        val chosen = style.font?.takeIf { it.arabic == font.arabic } ?: font
        text(canvas, value, chosen.id, scaled(box), color, at, spacing = spacing, max = max * style.scale, ink = style.ink ?: ink)
    }

    private fun scaled(box: RectF): RectF {
        val dx = box.width() * (1 - style.scale) / 2
        val dy = box.height() * (1 - style.scale) / 2
        return if (style.scale >= 1f) box else RectF(box.left + dx, box.top + dy, box.right - dx, box.bottom - dy)
    }

    /**
     * An Arabic word in the style of a calligrapher: a long curved stroke between two of its letters, and pale vowel signs
     * around it. [number] sits on the stroke. Other fonts than Naskh have no such stroke, so they show the plain word.
     */
    private fun lettering(
        canvas: Canvas, word: String, box: RectF, color: Int, at: At = At.CENTER, ink: Ink = Ink.SOLID, max: Float = 200f,
        stretch: Float = 1.9f, number: String? = null,
    ) {
        val font = style.font?.takeIf { it.arabic } ?: ArtFont.NASKH
        if (font != ArtFont.NASKH) {
            if (number == null) return hero(canvas, plainWord(word), font, box, color, at, ink, max = max)
            val split = box.right - box.width() * 0.34f
            text(canvas, number, R.font.bebas, RectF(split, box.top, box.right, box.bottom), color, At.END, ink = Ink.GRADIENT, max = max)
            return hero(canvas, plainWord(word), font, RectF(box.left, box.top, split - 6, box.bottom), color, At.END, ink, max)
        }
        val swash = style.swash || number != null
        val (first, second) = if (swash) halvesOf(word) else word.replace("|", "") to ""
        paint.reset()
        paint.typeface = font(font.id)
        paint.textSize = 100f
        val right = paint.measureText(withoutMarks(first)) / 100
        val left = if (swash) paint.measureText(withoutMarks(second)) / 100 else 0f
        val shortest = if (number != null) 1.35f else if (swash) 0.35f else 0f
        // Letters with signs above and below need about 1.75 times the font size.
        val size = min(min(max * style.scale, box.height() / 1.75f * style.scale), box.width() / (right + left + shortest))
        val gap = if (swash) ((box.width() - (right + left) * size) * 0.92f).coerceIn(shortest * size, maxOf(stretch, shortest) * size) else 0f
        val whole = (right + left) * size + gap
        val start = when (at) { At.START -> box.left + whole; At.CENTER -> box.centerX() + whole / 2; At.END -> box.right }
        val y = box.centerY() + size * 0.27f
        val chosen = style.ink ?: ink

        fun ready(tint: Int, fade: Boolean) {
            paint.reset()
            paint.isAntiAlias = true
            paint.typeface = font(font.id)
            paint.textSize = size
            paint.textAlign = Paint.Align.RIGHT
            paint.color = tint
            if (fade) paint.shader = LinearGradient(0f, y - size * 0.9f, 0f, y + size * 0.35f, tint, withAlpha(tint, 0.42f), Shader.TileMode.CLAMP)
            if (chosen == Ink.OUTLINE) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = (size * 0.022f).coerceAtLeast(0.8f)
            }
        }
        val leftEdge = start - right * size - gap
        if (style.marks) {
            // The signs come first in a pale color. The letters then cover their own pale copies.
            ready(withAlpha(color, if (chosen == Ink.OUTLINE) 0f else 0.55f), false)
            canvas.drawText(first, start, y, paint)
            if (swash) canvas.drawText(second, leftEdge, y, paint)
        }
        ready(color, chosen == Ink.GRADIENT)
        canvas.drawText(withoutMarks(first), start, y, paint)
        if (swash) {
            canvas.drawText(withoutMarks(second), leftEdge, y, paint)
            val from = start - right * size + size * 0.03f
            val to = leftEdge - size * 0.03f
            val dip = min(gap * 0.16f, size * 0.26f)
            val stroke = Path()
            stroke.moveTo(from, y - size * 0.088f)
            stroke.cubicTo(from - gap * 0.30f, y - size * 0.088f + dip, to + gap * 0.30f, y - size * 0.088f + dip, to, y - size * 0.088f)
            stroke.lineTo(to, y + size * 0.010f)
            stroke.cubicTo(to + gap * 0.30f, y + size * 0.010f + dip, from - gap * 0.30f, y + size * 0.010f + dip, from, y + size * 0.010f)
            stroke.close()
            canvas.drawPath(stroke, paint)
            if (number != null) {
                val base = y + dip * 0.55f - size * 0.10f
                val place = RectF(to + gap * 0.12f, base - size * 1.02f, from - gap * 0.12f, base)
                text(canvas, number, R.font.bebas, place, color, ink = Ink.GRADIENT, max = size * 1.05f)
            } else if (style.marks && gap > size * 0.8f) {
                // Two small signs over the ends of the stroke, as calligraphers fill empty places.
                paint.reset()
                paint.isAntiAlias = true
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = size * 0.028f
                paint.color = withAlpha(color, 0.5f)
                for (x in listOf(from - gap * 0.22f, to + gap * 0.22f)) {
                    val sign = Path()
                    val top = y - size * 0.52f
                    sign.moveTo(x - size * 0.055f, top)
                    sign.lineTo(x, top + size * 0.13f)
                    sign.lineTo(x + size * 0.075f, top - size * 0.03f)
                    canvas.drawPath(sign, paint)
                }
            }
        }
    }

    /** Text that fills [box] as far as it can. Returns the size it ended up with. */
    private fun text(
        canvas: Canvas, value: String, fontId: Int?, box: RectF, color: Int, at: At = At.CENTER,
        fade: Boolean = false, spacing: Float = 0f, max: Float = 200f, ink: Ink = if (fade) Ink.GRADIENT else Ink.SOLID,
    ): Float {
        paint.reset()
        paint.isAntiAlias = true
        paint.typeface = fontId?.let(::font) ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        paint.letterSpacing = spacing
        paint.textSize = 100f
        val metrics = paint.fontMetrics
        val tall = metrics.descent - metrics.ascent
        val size = min(max, 100f * min(box.width() / paint.measureText(value).coerceAtLeast(1f), box.height() / tall))
        paint.textSize = size
        paint.textAlign = when (at) { At.START -> Paint.Align.LEFT; At.CENTER -> Paint.Align.CENTER; At.END -> Paint.Align.RIGHT }
        val x = when (at) { At.START -> box.left; At.CENTER -> box.centerX(); At.END -> box.right }
        val fitted = paint.fontMetrics
        val y = box.centerY() - (fitted.ascent + fitted.descent) / 2
        if (ink == Ink.OUTLINE) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = (size * 0.022f).coerceAtLeast(0.8f)
            paint.color = color
        } else if (ink == Ink.GRADIENT) {
            paint.shader = LinearGradient(0f, y + fitted.ascent * 0.75f, 0f, y + fitted.descent * 0.4f, color, withAlpha(color, 0.45f), Shader.TileMode.CLAMP)
        } else {
            paint.color = color
        }
        canvas.drawText(value, x, y, paint)
        return size
    }

    private fun bar(canvas: Canvas, left: Float, y: Float, right: Float, height: Float, share: Float, color: Int, segments: Int = 1) {
        paint.reset()
        paint.isAntiAlias = true
        val gap = if (segments > 1) 2.2f else 0f
        val one = (right - left - gap * (segments - 1)) / segments
        for (i in 0 until segments) {
            val x = left + i * (one + gap)
            paint.color = withAlpha(color, 0.25f)
            canvas.drawRoundRect(x, y, x + one, y + height, height / 2, height / 2, paint)
            val filled = (share * segments - i).coerceIn(0f, 1f)
            if (filled <= 0f || segments > 1 && filled < 0.5f) continue
            paint.color = color
            canvas.drawRoundRect(x, y, x + one * if (segments > 1) 1f else filled, y + height, height / 2, height / 2, paint)
        }
    }

    /** Draws a widget. [theme] already has the style's colors. [still] adds the countdown, which on a real widget runs on top. */
    fun draw(
        canvas: Canvas, design: ArtDesign, w: Float, h: Float, theme: ThemeConfig, dark: Boolean, data: ArtData,
        style: WidgetStyle = WidgetStyle(), backdrop: Bitmap? = null, still: Boolean = false,
    ) {
        this.style = style
        val p = theme.palette(dark)
        card(canvas, w, h, theme, p, backdrop)
        val pad = min(h * 0.13f, 18f)
        val inner = RectF(pad * 1.3f, pad, w - pad * 1.3f, h - pad)
        when (design) {
            ArtDesign.PRAYER -> prayer(canvas, inner, p, data, still)
            ArtDesign.PRAYER_RING -> prayerRing(canvas, RectF(pad, pad, w - pad, h - pad), p, data, still)
            ArtDesign.PRAYER_BAR -> prayerBar(canvas, w, h, min(theme.shape.widget, h / 2), inner, p, data, still)
            ArtDesign.VERSE -> verse(canvas, inner, p, data)
            ArtDesign.DAY -> {
                val line = if (style.date) inner.height() * 0.24f else 0f
                lettering(canvas, DAY_LETTERS[data.now.dayOfWeek.value - 1], RectF(inner.left, inner.top, inner.right, inner.bottom - line), p.primary)
                if (style.date) text(canvas, bannerTexts(data.now.toLocalDate(), style.hijri).first(), null, RectF(inner.left, inner.bottom - line, inner.right, inner.bottom), p.onSurfaceMuted, max = 15f)
            }
            ArtDesign.MONTH_ART -> {
                val (day, word) = dayAndMonth(data)
                lettering(canvas, word, inner, p.primary, number = day.toString())
            }
            ArtDesign.DATE_SQUARE -> dateSquare(canvas, w, h, min(theme.shape.widget, h / 2), inner, p, data)
            ArtDesign.YEAR -> year(canvas, inner, p, data)
            ArtDesign.DATE_BANNER -> {
                val texts = bannerTexts(data.now.toLocalDate(), style.hijri)
                text(canvas, texts[style.format.mod(texts.size)], null, scaled(inner), p.onSurface, max = 21f * style.scale)
            }
            ArtDesign.DATE_PAIR -> datePair(canvas, inner, p, data)
            ArtDesign.DATE_WIDE -> {
                val month = data.now.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH).uppercase(Locale.ENGLISH)
                hero(canvas, "${data.now.dayOfMonth} $month", ArtFont.SYNCOPATE, inner, p.primary, spacing = 0.12f)
            }
            ArtDesign.DAY_WIDE -> {
                val day = data.now.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH).uppercase(Locale.ENGLISH)
                hero(canvas, day, ArtFont.BEBAS, inner, p.primary, ink = Ink.GRADIENT, spacing = 0.10f)
            }
            ArtDesign.SYSTEM -> system(canvas, inner, p, data)
            ArtDesign.BATTERY_BAR -> {
                val line = RectF(inner.left, inner.top, inner.right, inner.top + inner.height() * 0.55f)
                val label = if (data.charging) R.string.charging else R.string.widget_battery_name
                text(canvas, context.getString(label), R.font.kufi.takeIf { isArabic() }, line, p.onSurface, At.START, max = 15f)
                text(canvas, "${data.battery}%", null, line, p.primary, At.END, max = 16f)
                bar(canvas, inner.left, inner.bottom - inner.height() * 0.28f, inner.right, 5f, data.battery / 100f, p.primary, segments = 10)
            }
            ArtDesign.CALENDAR -> calendar(canvas, inner, p, data)
            ArtDesign.GREETING -> greeting(canvas, inner, p, data)
            ArtDesign.WATER -> water(canvas, w, h, inner, p, data, theme)
            ArtDesign.STEPS -> steps(canvas, inner, p, data)
            ArtDesign.BEADS -> beads(canvas, inner, p, data)
            ArtDesign.WORDS -> words(canvas, inner, p, data)
            else -> design.clock?.let { clock ->
                val hour = if (data.is24) data.now.hour else (data.now.hour + 11) % 12 + 1
                hero(canvas, "%d:%02d".format(Locale.ENGLISH, hour, data.now.minute), clock, inner, p.primary)
            }
        }
    }

    private fun isArabic() = context.resources.configuration.locales[0].language == "ar"

    private fun prayer(canvas: Canvas, box: RectF, p: ThemeConfig.Palette, data: ArtData, still: Boolean) {
        val arabic = isArabic()
        val local = data.now.atZone(ZoneId.systemDefault()).withZoneSameInstant(ZoneId.of(data.city.zone)).toLocalDateTime()
        val next = PrayerTimes.next(local, data.city)
        val times = PrayerTimes.of(next.at.toLocalDate(), data.city)
        val split = box.top + box.height() * 0.56f
        lettering(canvas, PRAYER_LETTERS.getValue(next.prayer), RectF(box.centerX() - box.width() * 0.08f, box.top - 6, box.right, split + 4), p.primary, At.END, max = 46f, stretch = 1.1f)
        if (still) text(canvas, left(local, next), null, RectF(box.left, box.top + box.height() * 0.18f, box.centerX() - box.width() * 0.1f, box.top + box.height() * 0.42f), p.onSurface, At.START, max = 22f)
        text(canvas, if (arabic) data.city.arabic else data.city.english, null, RectF(box.left, box.top, box.centerX(), box.top + box.height() * 0.16f), p.onSurfaceMuted, At.START, max = 12f)
        val step = box.width() / 5
        Prayer.entries.forEachIndexed { index, prayer ->
            // Arabic reads from the right, so Fajr comes first on that side.
            val place = if (arabic) 4 - index else index
            val cell = RectF(box.left + place * step, split + box.height() * 0.06f, box.left + (place + 1) * step, box.bottom)
            val active = prayer == next.prayer
            if (active) {
                paint.reset()
                paint.isAntiAlias = true
                paint.color = withAlpha(p.primary, 0.18f)
                canvas.drawRoundRect(cell.left + 2, cell.top, cell.right - 2, cell.bottom, 10f, 10f, paint)
            }
            val middle = cell.centerY()
            text(canvas, if (arabic) prayer.arabic else prayer.english, R.font.kufi.takeIf { arabic }, RectF(cell.left + 4, cell.top + 2, cell.right - 4, middle), if (active) p.primary else p.onSurfaceMuted, max = 12f)
            text(canvas, times.getValue(prayer).toString(), null, RectF(cell.left + 4, middle, cell.right - 4, cell.bottom - 2), p.onSurface, max = 14f)
        }
    }

    private fun prayerBar(canvas: Canvas, w: Float, h: Float, radius: Float, box: RectF, p: ThemeConfig.Palette, data: ArtData, still: Boolean) {
        val local = data.now.atZone(ZoneId.systemDefault()).withZoneSameInstant(ZoneId.of(data.city.zone)).toLocalDateTime()
        val next = PrayerTimes.next(local, data.city)
        // The capsule fills up from the right while the next prayer comes closer.
        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(RectF(1f, 1f, w - 1f, h - 1f), radius, radius, Path.Direction.CW) })
        paint.reset()
        paint.color = withAlpha(p.primary, 0.26f)
        canvas.drawRect(w * (1f - PrayerTimes.progress(local, data.city)), 0f, w, h, paint)
        canvas.restore()
        lettering(canvas, PRAYER_LETTERS.getValue(next.prayer), RectF(box.left + box.width() * 0.36f, box.top - 6, box.right, box.bottom + 6), p.primary, At.END, max = 40f, stretch = 1.1f)
        if (still) text(canvas, left(local, next), null, RectF(box.left, box.top, box.left + box.width() * 0.34f, box.centerY()), p.onSurface, At.START, max = 20f)
        text(canvas, next.at.toLocalTime().toString(), null, RectF(box.left, box.centerY(), box.centerX(), box.bottom), p.onSurfaceMuted, At.START, max = 18f)
    }

    private fun left(now: LocalDateTime, next: NextPrayer): String {
        val seconds = java.time.Duration.between(now, next.at).seconds
        return "%d:%02d:%02d".format(Locale.ENGLISH, seconds / 3600, seconds / 60 % 60, seconds % 60)
    }

    /** The next prayer inside a ring that closes as its time comes. */
    private fun prayerRing(canvas: Canvas, box: RectF, p: ThemeConfig.Palette, data: ArtData, still: Boolean) {
        val local = data.now.atZone(ZoneId.systemDefault()).withZoneSameInstant(ZoneId.of(data.city.zone)).toLocalDateTime()
        val next = PrayerTimes.next(local, data.city)
        val side = min(box.width(), box.height())
        ring(canvas, box, side, side * 0.055f, PrayerTimes.progress(local, data.city), p.primary, p.onSurface)
        fun part(from: Float, to: Float, wide: Float) =
            RectF(box.centerX() - side * wide, box.centerY() + side * from, box.centerX() + side * wide, box.centerY() + side * to)
        if (still) text(canvas, left(local, next), null, part(-0.28f, -0.14f, 0.26f), p.onSurface, max = 18f)
        lettering(canvas, PRAYER_LETTERS.getValue(next.prayer), part(-0.18f, 0.20f, 0.33f), p.primary, max = 34f, stretch = 0.6f)
        text(canvas, next.at.toLocalTime().toString(), null, part(0.17f, 0.31f, 0.22f), p.onSurfaceMuted, max = 17f)
    }

    private fun ring(canvas: Canvas, box: RectF, side: Float, stroke: Float, share: Float, color: Int, base: Int) {
        val r = side / 2 - stroke / 2
        val circle = RectF(box.centerX() - r, box.centerY() - r, box.centerX() + r, box.centerY() + r)
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = stroke
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = withAlpha(base, 0.14f)
        canvas.drawArc(circle, 0f, 360f, false, paint)
        if (share <= 0f) return
        paint.color = color
        canvas.drawArc(circle, -90f, 360f * share.coerceAtMost(1f), false, paint)
    }

    private fun dayAndMonth(data: ArtData): Pair<Int, String> {
        val hijri = Hijri.of(data.now.toLocalDate())
        return if (style.hijri) hijri.day to HIJRI_LETTERS[hijri.month - 1] else data.now.dayOfMonth to GREGORIAN_LETTERS[data.now.monthValue - 1]
    }

    /** The month over a pale number that fills the whole card. */
    private fun dateSquare(canvas: Canvas, w: Float, h: Float, radius: Float, box: RectF, p: ThemeConfig.Palette, data: ArtData) {
        val (day, word) = dayAndMonth(data)
        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(RectF(1f, 1f, w - 1f, h - 1f), radius, radius, Path.Direction.CW) })
        text(canvas, day.toString(), R.font.bebas, RectF(-w * 0.04f, -h * 0.16f, w * 1.04f, h * 1.22f), withAlpha(p.onSurface, 0.13f), max = 400f)
        canvas.restore()
        val middle = RectF(box.left, box.centerY() - box.height() * 0.27f, box.right, box.centerY() + box.height() * 0.27f)
        if (style.hijri || style.font?.arabic == true) lettering(canvas, word, middle, p.primary, stretch = 0.8f)
        else {
            val month = data.now.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).uppercase(Locale.ENGLISH)
            hero(canvas, month, ArtFont.BODONI, middle, p.primary, spacing = 0.34f, max = 44f)
        }
    }

    /** Every day of the year as a dot. The days that have passed are bright, and today is the largest. */
    private fun year(canvas: Canvas, box: RectF, p: ThemeConfig.Palette, data: ArtData) {
        val day = data.now.toLocalDate()
        val total = day.lengthOfYear()
        val line = box.height() * 0.24f
        val left = total - day.dayOfYear
        val head = RectF(box.left, box.top, box.right, box.top + line)
        val arabic = isArabic()
        text(canvas, "${day.year}", R.font.bebas, head, p.primary, if (arabic) At.END else At.START, max = 26f)
        val note = if (left == 0) "${day.year + 1}" else context.getString(R.string.days_to_year, left, day.year + 1)
        text(canvas, note, null, RectF(box.left + box.width() * 0.3f, box.top, box.right - if (arabic) box.width() * 0.3f else 0f, head.bottom).let { if (arabic) RectF(box.left, it.top, it.right, it.bottom) else it }, p.onSurfaceMuted, if (arabic) At.START else At.END, max = 13f)
        val grid = RectF(box.left, head.bottom + box.height() * 0.06f, box.right, box.bottom)
        var rows = 1
        while (grid.width() / ((total + rows - 1) / rows) < grid.height() / rows) rows++
        rows = (rows - 1).coerceAtLeast(1)
        val columns = (total + rows - 1) / rows
        val stepX = grid.width() / columns
        val stepY = grid.height() / rows
        for (i in 0 until total) {
            val column = if (arabic) columns - 1 - i / rows else i / rows
            paint.reset()
            paint.isAntiAlias = true
            val today = i + 1 == day.dayOfYear
            paint.color = when { today -> p.primary; i + 1 < day.dayOfYear -> withAlpha(p.onSurface, 0.80f); else -> withAlpha(p.onSurface, 0.20f) }
            canvas.drawCircle(grid.left + stepX * (column + 0.5f), grid.top + stepY * (i % rows + 0.5f), min(stepX, stepY) * if (today) 0.50f else 0.30f, paint)
        }
    }

    private fun verse(canvas: Canvas, box: RectF, p: ThemeConfig.Palette, data: ArtData) {
        // The step of 31 mixes the suras.
        val local = data.now.atZone(ZoneId.systemDefault()).withZoneSameInstant(ZoneId.of(data.city.zone)).toLocalDateTime()
        val verse = VERSES[((verseTurn(local, data.city, style.every) + data.habits.verse) * 31).mod(VERSES.size)]
        val lines = verseLines(verse.text, 46).toMutableList()
        lines[0] = "\uFD3F " + lines.first()
        lines[lines.lastIndex] = lines.last() + " \uFD3E"
        val deep = if (style.source) 0.70f else 1f
        val tall = box.height() * deep / lines.size
        lines.forEachIndexed { index, line ->
            text(
                canvas, line, R.font.quran, scaled(RectF(box.left, box.top + index * tall, box.right, box.top + (index + 1) * tall)), p.primary,
                max = 34f * style.scale, ink = style.ink ?: Ink.SOLID,
            )
        }
        if (!style.source) return
        // The name of the sura, and the number of the verse in a small rosette on its left.
        val row = RectF(box.left, box.top + box.height() * 0.74f, box.right, box.bottom)
        val name = "سُورَةُ ${verse.sura}"
        paint.reset()
        paint.typeface = font(R.font.quran)
        paint.textSize = 100f
        val size = min(17f, row.height() * 0.62f)
        val wide = paint.measureText(name) * size / 100
        val r = row.height() * 0.40f
        val shift = r + 5
        text(canvas, name, R.font.quran, RectF(row.centerX() - wide / 2 + shift, row.top, row.centerX() + wide / 2 + shift + 1, row.bottom), p.onSurfaceMuted, max = size)
        val x = row.centerX() - wide / 2 + shift - r - 8
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.STROKE
        paint.color = p.onSurfaceMuted
        paint.strokeWidth = 0.9f
        val rosette = Path()
        for (i in 0..96) {
            val angle = i / 96f * 2 * Math.PI.toFloat()
            val reach = r * (0.93f + 0.07f * kotlin.math.cos(angle * 8))
            val px = x + kotlin.math.cos(angle) * reach
            val py = row.centerY() + kotlin.math.sin(angle) * reach
            if (i == 0) rosette.moveTo(px, py) else rosette.lineTo(px, py)
        }
        rosette.close()
        canvas.drawPath(rosette, paint)
        text(canvas, verse.number.toString(), null, RectF(x - r * 0.62f, row.centerY() - r * 0.62f, x + r * 0.62f, row.centerY() + r * 0.62f), p.onSurfaceMuted, max = 10f)
    }

    private fun datePair(canvas: Canvas, box: RectF, p: ThemeConfig.Palette, data: ArtData) {
        val hijri = Hijri.of(data.now.toLocalDate())
        val gap = 14f
        date(canvas, RectF(box.centerX() + gap, box.top, box.right, box.bottom), p, data.now.dayOfMonth, GREGORIAN_LETTERS[data.now.monthValue - 1])
        date(canvas, RectF(box.left, box.top, box.centerX() - gap, box.bottom), p, hijri.day, HIJRI_LETTERS[hijri.month - 1])
        paint.reset()
        paint.color = withAlpha(p.onSurface, 0.22f)
        canvas.drawRect(box.centerX() - 0.5f, box.top + box.height() * 0.2f, box.centerX() + 0.5f, box.bottom - box.height() * 0.2f, paint)
    }

    private fun date(canvas: Canvas, box: RectF, p: ThemeConfig.Palette, day: Int, month: String) {
        val split = box.right - box.width() * 0.32f
        text(canvas, day.toString(), R.font.bebas, RectF(split, box.top, box.right, box.bottom), p.primary, At.END, fade = true, max = 46f)
        lettering(canvas, month, RectF(box.left, box.top - 8, split - 2, box.bottom + 8), p.primary, At.END, max = 30f, stretch = 0.7f)
    }

    private fun system(canvas: Canvas, box: RectF, p: ThemeConfig.Palette, data: ArtData) {
        val arabic = isArabic()
        val middle = box.centerX()
        val row = box.height() * 0.36f
        fun cell(left: Float, right: Float, top: Float, label: Int, value: String, share: Float?, segments: Int = 1) {
            val line = RectF(left, top, right, top + row * 0.52f)
            text(canvas, context.getString(label), null, RectF(line.left, line.top, line.centerX() + line.width() * 0.12f, line.bottom), p.onSurfaceMuted, if (arabic) At.START else At.START, max = 13f)
            text(canvas, value, null, RectF(line.centerX() + line.width() * 0.12f, line.top, line.right, line.bottom), p.onSurface, At.END, max = 14f)
            bar(canvas, left, top + row * 0.66f, right, 4f, share ?: 0f, p.primary, segments)
        }
        val gap = 12f
        val used = data.storageUsed.toFloat() / data.storageTotal
        cell(box.left, middle - gap, box.top, R.string.widget_battery_name, "${data.battery}%", data.battery / 100f, 10)
        cell(middle + gap, box.right, box.top, R.string.storage, "${(used * 100).toInt()}%", used)
        val saver = context.getString(if (data.saver) R.string.on else R.string.off)
        cell(box.left, middle - gap, box.top + row * 1.12f, R.string.power_saver, saver, if (data.saver) 1f else 0f)
        val free = (data.storageTotal - data.storageUsed) / 1_000_000_000
        cell(middle + gap, box.right, box.top + row * 1.12f, R.string.free_space, "$free GB", 1 - used)
        text(canvas, "${Build.MODEL} · Android ${Build.VERSION.RELEASE}", null, RectF(box.left, box.bottom - box.height() * 0.17f, box.right, box.bottom), p.onSurfaceMuted, At.END, max = 11f)
    }

    /** Today in large on one side, the month on the other. */
    private fun calendar(canvas: Canvas, box: RectF, p: ThemeConfig.Palette, data: ArtData) {
        val today = data.now.toLocalDate()
        val locale = context.resources.configuration.locales[0]
        val hijri = Hijri.of(today)
        val split = box.left + box.width() * 0.33f
        val h = box.height()
        val side = RectF(box.left, box.top, split - 10, box.bottom)
        fun part(from: Float, to: Float) = RectF(side.left, box.top + h * from, side.right, box.top + h * to)
        text(canvas, today.month.getDisplayName(TextStyle.SHORT, locale), null, part(0.02f, 0.20f), p.onSurface, max = 15f)
        text(canvas, today.dayOfMonth.toString(), null, part(0.18f, 0.62f), p.primary, fade = true, max = 60f)
        text(canvas, today.dayOfWeek.getDisplayName(TextStyle.SHORT, locale), null, part(0.62f, 0.80f), p.onSurfaceMuted, max = 14f)
        text(canvas, "${hijri.day} ${HIJRI[hijri.month - 1]}", R.font.kufi, part(0.80f, 1f), p.onSurface, max = 12f)
        paint.reset()
        paint.color = withAlpha(p.onSurface, 0.18f)
        canvas.drawRect(split - 0.5f, box.top, split + 0.5f, box.bottom, paint)

        val first = WeekFields.of(locale).firstDayOfWeek
        val weeks = monthGrid(today, first)
        val left = split + 10
        val cellW = (box.right - left) / 7
        val cellH = h / (weeks.size + 1)
        val mirrored = isArabic()
        fun cell(column: Int, row: Int): RectF {
            val x = left + (if (mirrored) 6 - column else column) * cellW
            return RectF(x + 1, box.top + row * cellH + 1, x + cellW - 1, box.top + (row + 1) * cellH - 1)
        }
        for (column in 0..6) text(canvas, first.plus(column.toLong()).getDisplayName(TextStyle.NARROW, locale), null, cell(column, 0), p.onSurfaceMuted, max = 12f)
        weeks.forEachIndexed { row, week ->
            week.forEachIndexed { column, day ->
                if (day != null) {
                    val place = cell(column, row + 1)
                    if (day == today.dayOfMonth) {
                        paint.reset()
                        paint.isAntiAlias = true
                        paint.color = p.primary
                        val r = min(place.width(), place.height()) / 2 + 1
                        canvas.drawCircle(place.centerX(), place.centerY(), r, paint)
                    }
                    text(canvas, day.toString(), null, place, if (day == today.dayOfMonth) p.onPrimary else p.onSurface, max = 13f)
                }
            }
        }
    }

    /** Two lines when one would be too small to read. */
    private fun halves(value: String, limit: Int): List<String> {
        val words = value.split(' ')
        if (value.length <= limit || words.size < 2) return listOf(value)
        val cut = (1 until words.size).minBy { kotlin.math.abs(words.take(it).joinToString(" ").length - value.length / 2) }
        return listOf(words.take(cut).joinToString(" "), words.drop(cut).joinToString(" "))
    }

    private fun greeting(canvas: Canvas, box: RectF, p: ThemeConfig.Palette, data: ArtData) {
        val greeting = when (data.now.hour) {
            in 4..11 -> "صباح الخير"
            in 12..16 -> "نهارك سعيد"
            in 17..21 -> "مساء الخير"
            else -> "ليلة هادئة"
        }
        val hijri = Hijri.of(data.now.toLocalDate())
        val h = box.height()
        hero(canvas, greeting, ArtFont.RUQAA, RectF(box.left, box.top, box.right, box.top + h * 0.62f), p.primary, ink = Ink.GRADIENT, max = 58f)
        val line = "${DAYS[data.now.dayOfWeek.value - 1]} ${data.now.dayOfMonth} ${GREGORIAN[data.now.monthValue - 1]}"
        text(canvas, line, R.font.kufi, RectF(box.left, box.top + h * 0.64f, box.right, box.top + h * 0.84f), p.onSurface, max = 17f)
        text(canvas, "${hijri.day} ${HIJRI[hijri.month - 1]} ${hijri.year}", R.font.kufi, RectF(box.left, box.top + h * 0.84f, box.right, box.bottom), p.onSurfaceMuted, max = 13f)
    }

    /** The card itself fills up like a glass of water. */
    private fun water(canvas: Canvas, w: Float, h: Float, box: RectF, p: ThemeConfig.Palette, data: ArtData, theme: ThemeConfig) {
        val share = (data.habits.water / data.habits.waterGoal.toFloat()).coerceIn(0f, 1f)
        val radius = min(theme.shape.widget, h / 2)
        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(RectF(1f, 1f, w - 1f, h - 1f), radius, radius, Path.Direction.CW) })
        for ((layer, alpha) in listOf(0.35f, 0.60f).withIndex()) {
            val level = h * (1.02f - 0.92f * share)
            val wave = Path()
            wave.moveTo(0f, h)
            for (i in 0..40) {
                val t = i / 40f
                val swing = kotlin.math.sin((t * 1.4f + layer * 0.45f) * 2 * Math.PI.toFloat()) * h * 0.028f
                wave.lineTo(t * w, level + swing + layer * h * 0.02f)
            }
            wave.lineTo(w, h)
            wave.close()
            paint.reset()
            paint.isAntiAlias = true
            paint.shader = LinearGradient(0f, level, 0f, h, withAlpha(0xFF6FD3FF.toInt(), alpha), withAlpha(0xFF1C7FE0.toInt(), alpha), Shader.TileMode.CLAMP)
            canvas.drawPath(wave, paint)
        }
        canvas.restore()
        val white = p.onSurface
        text(canvas, "${data.habits.water}/${data.habits.waterGoal}", null, RectF(box.left, box.top + box.height() * 0.18f, box.right, box.top + box.height() * 0.66f), white, max = 40f)
        text(canvas, context.getString(R.string.cups_of_water), R.font.kufi.takeIf { isArabic() }, RectF(box.left, box.top + box.height() * 0.68f, box.right, box.top + box.height() * 0.86f), white, max = 13f)
    }

    private fun steps(canvas: Canvas, box: RectF, p: ThemeConfig.Palette, data: ArtData) {
        val side = min(box.width(), box.height())
        ring(canvas, box, side, side * 0.085f, data.habits.steps / data.habits.stepGoal.toFloat(), p.primary, p.onSurface)
        val hole = side * 0.30f
        text(canvas, "%,d".format(Locale.ENGLISH, data.habits.steps), null, RectF(box.centerX() - hole, box.centerY() - hole * 0.62f, box.centerX() + hole, box.centerY() + hole * 0.30f), p.onSurface, max = 30f)
        text(canvas, context.getString(R.string.steps), R.font.kufi.takeIf { isArabic() }, RectF(box.centerX() - hole, box.centerY() + hole * 0.32f, box.centerX() + hole, box.centerY() + hole * 0.82f), p.onSurfaceMuted, max = 13f)
    }

    private fun beads(canvas: Canvas, box: RectF, p: ThemeConfig.Palette, data: ArtData) {
        val (phrase, count) = beadPhrase(data.habits.beads)
        val h = box.height()
        hero(canvas, phrase, ArtFont.RUQAA, RectF(box.left, box.top, box.right, box.top + h * 0.42f), p.primary, ink = Ink.GRADIENT, max = 34f)
        text(canvas, count.toString(), null, RectF(box.left, box.top + h * 0.42f, box.right, box.top + h * 0.80f), p.onSurface, max = 40f)
        // Eleven beads on a string: each one stands for three.
        val step = box.width() / 11
        for (i in 0 until 11) {
            paint.reset()
            paint.isAntiAlias = true
            paint.color = if (count >= (i + 1) * 3) p.primary else withAlpha(p.onSurface, 0.22f)
            canvas.drawCircle(box.left + step * (i + 0.5f), box.bottom - h * 0.07f, min(step * 0.36f, 5f), paint)
        }
    }

    private fun words(canvas: Canvas, box: RectF, p: ThemeConfig.Palette, data: ArtData) {
        val value = data.words.ifEmpty { context.getString(R.string.words_empty) }.replace('\n', ' ')
        val arabic = value.any { it in '\u0600'..'\u06FF' }
        val font = if (arabic) ArtFont.RUQAA else ArtFont.POIRET
        val lines = halves(value, 18)
        val tall = box.height() / lines.size
        lines.forEachIndexed { index, line ->
            hero(canvas, line, font, RectF(box.left, box.top + index * tall, box.right, box.top + (index + 1) * tall), if (index == 0) p.primary else p.onSurfaceMuted, max = 44f)
        }
    }
}

/** The ways to write a date in the banner. */
fun bannerTexts(day: LocalDate, hijri: Boolean): List<String> {
    if (hijri) {
        val date = Hijri.of(day)
        val month = HIJRI[date.month - 1]
        return listOf(
            "${DAYS[day.dayOfWeek.value - 1]} ${date.day} $month ${date.year}", "${date.day} $month ${date.year}",
            "${date.day} $month", "${date.year}/${date.month}/${date.day}",
        )
    }
    fun format(pattern: String) = day.format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH))
    return listOf(
        format("EEE, MMMM d, yyyy"), format("d MMMM yyyy"), "${DAYS[day.dayOfWeek.value - 1]} ${day.dayOfMonth} ${GREGORIAN[day.monthValue - 1]} ${day.year}",
        format("EEEE d MMMM"), format("dd/MM/yyyy"),
    )
}

/** What the editor offers for a design, next to the background. */
enum class Extra { ARABIC, LATIN, INK, CALENDAR, FORMAT, RHYTHM, SOURCE, DATE, CITY }

/** Every lettering widget, with the shape it has in the app's list. */
enum class ArtDesign(val columns: Int, val rows: Int, val clock: ArtFont? = null, val extras: Set<Extra> = emptySet()) {
    PRAYER(4, 2, extras = setOf(Extra.CITY, Extra.ARABIC, Extra.INK)),
    PRAYER_BAR(4, 1, extras = setOf(Extra.CITY, Extra.ARABIC, Extra.INK)),
    PRAYER_RING(2, 2, extras = setOf(Extra.CITY, Extra.ARABIC, Extra.INK)),
    VERSE(4, 2, extras = setOf(Extra.RHYTHM, Extra.CITY, Extra.SOURCE, Extra.INK)),
    DAY(4, 2, extras = setOf(Extra.ARABIC, Extra.INK, Extra.DATE, Extra.CALENDAR)),
    MONTH_ART(4, 2, extras = setOf(Extra.CALENDAR, Extra.ARABIC, Extra.INK)),
    DATE_SQUARE(2, 2, extras = setOf(Extra.CALENDAR, Extra.LATIN, Extra.INK)),
    YEAR(4, 2),
    DATE_BANNER(4, 1, extras = setOf(Extra.CALENDAR, Extra.FORMAT)),
    DATE_PAIR(4, 1, extras = setOf(Extra.ARABIC, Extra.INK)),
    DATE_WIDE(4, 1, extras = setOf(Extra.LATIN, Extra.INK)),
    DAY_WIDE(4, 2, extras = setOf(Extra.LATIN, Extra.INK)),
    CLOCK_RETRO(4, 2, ArtFont.ORBITRON, setOf(Extra.LATIN, Extra.INK)),
    CLOCK_NEON(4, 2, ArtFont.MONOTON, setOf(Extra.LATIN, Extra.INK)),
    CLOCK_TALL(4, 2, ArtFont.BEBAS, setOf(Extra.LATIN, Extra.INK)),
    CLOCK_DECO(4, 2, ArtFont.LIMELIGHT, setOf(Extra.LATIN, Extra.INK)),
    GREETING(4, 2, extras = setOf(Extra.ARABIC, Extra.INK)), WATER(2, 2), STEPS(2, 2),
    BEADS(2, 2, extras = setOf(Extra.ARABIC, Extra.INK)),
    CALENDAR(4, 2), SYSTEM(4, 2), BATTERY_BAR(4, 1), WORDS(4, 2, extras = setOf(Extra.INK)),
}
