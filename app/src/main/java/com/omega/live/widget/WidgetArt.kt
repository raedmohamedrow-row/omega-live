package com.omega.live.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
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
import java.time.LocalDateTime
import java.time.ZoneId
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
    fun card(canvas: Canvas, w: Float, h: Float, theme: ThemeConfig, palette: ThemeConfig.Palette) {
        val alpha = theme.widget.backgroundAlpha
        if (alpha == 0f) return
        val radius = min(theme.shape.widget, h / 2)
        paint.reset()
        paint.isAntiAlias = true
        paint.shader = LinearGradient(0f, 0f, w * 0.6f, h, withAlpha(palette.surface, alpha), withAlpha(palette.surface, alpha * 0.78f), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(0f, 0f, w, h, radius, radius, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.1f
        paint.shader = LinearGradient(0f, 0f, w * 0.35f, h, withAlpha(palette.onSurface, 0.42f), withAlpha(palette.onSurface, 0.05f), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(0.6f, 0.6f, w - 0.6f, h - 0.6f, radius, radius, paint)
    }

    private enum class At { START, CENTER, END }

    /** Text that fills [box] as far as it can. Returns the size it ended up with. */
    private fun text(
        canvas: Canvas, value: String, fontId: Int?, box: RectF, color: Int, at: At = At.CENTER,
        fade: Boolean = false, spacing: Float = 0f, max: Float = 200f,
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
        if (fade) {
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

    fun draw(canvas: Canvas, design: ArtDesign, w: Float, h: Float, theme: ThemeConfig, dark: Boolean, data: ArtData) {
        val p = theme.palette(dark)
        card(canvas, w, h, theme, p)
        val pad = min(h * 0.13f, 18f)
        val inner = RectF(pad * 1.3f, pad, w - pad * 1.3f, h - pad)
        when (design) {
            ArtDesign.PRAYER -> prayer(canvas, inner, p, data)
            ArtDesign.PRAYER_BAR -> prayerBar(canvas, w, h, min(theme.shape.widget, h / 2), inner, p, data)
            ArtDesign.VERSE -> verse(canvas, inner, p, data)
            ArtDesign.DAY -> text(canvas, DAYS[data.now.dayOfWeek.value - 1], R.font.rakkas, inner, p.primary, fade = true)
            ArtDesign.DATE_PAIR -> datePair(canvas, inner, p, data)
            ArtDesign.DATE_WIDE -> {
                val month = data.now.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH).uppercase(Locale.ENGLISH)
                text(canvas, "${data.now.dayOfMonth} $month", R.font.syncopate, inner, p.primary, spacing = 0.12f)
            }
            ArtDesign.DAY_WIDE -> {
                val day = data.now.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH).uppercase(Locale.ENGLISH)
                text(canvas, day, R.font.bebas, inner, p.primary, fade = true, spacing = 0.10f)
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
                text(canvas, "%d:%02d".format(Locale.ENGLISH, hour, data.now.minute), clock, inner, p.primary)
            }
        }
    }

    private fun isArabic() = context.resources.configuration.locales[0].language == "ar"

    private fun prayer(canvas: Canvas, box: RectF, p: ThemeConfig.Palette, data: ArtData) {
        val arabic = isArabic()
        val local = data.now.atZone(ZoneId.systemDefault()).withZoneSameInstant(ZoneId.of(data.city.zone)).toLocalDateTime()
        val next = PrayerTimes.next(local, data.city)
        val times = PrayerTimes.of(next.at.toLocalDate(), data.city)
        val split = box.top + box.height() * 0.56f
        text(canvas, next.prayer.arabic, R.font.ruqaa, RectF(box.centerX(), box.top, box.right, split), p.primary, At.END, fade = true, max = 54f)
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

    private fun prayerBar(canvas: Canvas, w: Float, h: Float, radius: Float, box: RectF, p: ThemeConfig.Palette, data: ArtData) {
        val local = data.now.atZone(ZoneId.systemDefault()).withZoneSameInstant(ZoneId.of(data.city.zone)).toLocalDateTime()
        val next = PrayerTimes.next(local, data.city)
        // The capsule fills up from the right while the next prayer comes closer.
        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(RectF(1f, 1f, w - 1f, h - 1f), radius, radius, Path.Direction.CW) })
        paint.reset()
        paint.color = withAlpha(p.primary, 0.26f)
        canvas.drawRect(w * (1f - PrayerTimes.progress(local, data.city)), 0f, w, h, paint)
        canvas.restore()
        text(canvas, next.prayer.arabic, R.font.ruqaa, RectF(box.centerX(), box.top, box.right, box.bottom), p.primary, At.END, fade = true, max = 46f)
        text(canvas, next.at.toLocalTime().toString(), null, RectF(box.left, box.centerY(), box.centerX(), box.bottom), p.onSurfaceMuted, At.START, max = 18f)
    }

    private fun verse(canvas: Canvas, box: RectF, p: ThemeConfig.Palette, data: ArtData) {
        // A new verse every hour, and with every tap. The step of 31 mixes the suras.
        val hour = data.now.toLocalDate().toEpochDay() * 24 + data.now.hour
        val verse = VERSES[((hour + data.habits.verse) * 31).mod(VERSES.size)]
        val lines = halves(verse.text, 46)
        val tall = box.height() * 0.70f / lines.size
        lines.forEachIndexed { index, line ->
            text(canvas, line, R.font.quran, RectF(box.left, box.top + index * tall, box.right, box.top + (index + 1) * tall), p.primary, max = 34f)
        }
        text(canvas, "سورة ${verse.sura} - ${verse.number}", R.font.kufi, RectF(box.left, box.top + box.height() * 0.74f, box.right, box.bottom), p.onSurfaceMuted, max = 15f)
    }

    private fun datePair(canvas: Canvas, box: RectF, p: ThemeConfig.Palette, data: ArtData) {
        val hijri = Hijri.of(data.now.toLocalDate())
        val gap = 14f
        date(canvas, RectF(box.centerX() + gap, box.top, box.right, box.bottom), p, data.now.dayOfMonth, GREGORIAN[data.now.monthValue - 1])
        date(canvas, RectF(box.left, box.top, box.centerX() - gap, box.bottom), p, hijri.day, HIJRI[hijri.month - 1])
        paint.reset()
        paint.color = withAlpha(p.onSurface, 0.22f)
        canvas.drawRect(box.centerX() - 0.5f, box.top + box.height() * 0.2f, box.centerX() + 0.5f, box.bottom - box.height() * 0.2f, paint)
    }

    private fun date(canvas: Canvas, box: RectF, p: ThemeConfig.Palette, day: Int, month: String) {
        val split = box.right - box.width() * 0.32f
        text(canvas, day.toString(), R.font.bebas, RectF(split, box.top, box.right, box.bottom), p.primary, At.END, fade = true, max = 46f)
        text(canvas, month, R.font.ruqaa, RectF(box.left, box.top, split - 4, box.bottom), p.onSurface, At.END, max = 34f)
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
        text(canvas, greeting, R.font.ruqaa, RectF(box.left, box.top, box.right, box.top + h * 0.62f), p.primary, fade = true, max = 58f)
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
        val stroke = side * 0.085f
        val ring = RectF(box.centerX() - side / 2 + stroke / 2, box.centerY() - side / 2 + stroke / 2, box.centerX() + side / 2 - stroke / 2, box.centerY() + side / 2 - stroke / 2)
        paint.reset()
        paint.isAntiAlias = true
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = stroke
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = withAlpha(p.onSurface, 0.14f)
        canvas.drawArc(ring, 0f, 360f, false, paint)
        val share = (data.habits.steps / data.habits.stepGoal.toFloat()).coerceIn(0f, 1f)
        if (share > 0f) {
            paint.color = p.primary
            canvas.drawArc(ring, -90f, 360f * share, false, paint)
        }
        val hole = side * 0.30f
        text(canvas, "%,d".format(Locale.ENGLISH, data.habits.steps), null, RectF(box.centerX() - hole, box.centerY() - hole * 0.62f, box.centerX() + hole, box.centerY() + hole * 0.30f), p.onSurface, max = 30f)
        text(canvas, context.getString(R.string.steps), R.font.kufi.takeIf { isArabic() }, RectF(box.centerX() - hole, box.centerY() + hole * 0.32f, box.centerX() + hole, box.centerY() + hole * 0.82f), p.onSurfaceMuted, max = 13f)
    }

    private fun beads(canvas: Canvas, box: RectF, p: ThemeConfig.Palette, data: ArtData) {
        val (phrase, count) = beadPhrase(data.habits.beads)
        val h = box.height()
        text(canvas, phrase, R.font.ruqaa, RectF(box.left, box.top, box.right, box.top + h * 0.42f), p.primary, fade = true, max = 34f)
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
        val font = if (arabic) R.font.ruqaa else R.font.poiret
        val lines = halves(value, 18)
        val tall = box.height() / lines.size
        lines.forEachIndexed { index, line ->
            text(canvas, line, font, RectF(box.left, box.top + index * tall, box.right, box.top + (index + 1) * tall), if (index == 0) p.primary else p.onSurfaceMuted, max = 44f)
        }
    }
}

/** Every lettering widget, with the shape it has in the app's list. */
enum class ArtDesign(val columns: Int, val rows: Int, val clock: Int? = null) {
    PRAYER(4, 2), PRAYER_BAR(4, 1), VERSE(4, 2), DAY(4, 2), DATE_PAIR(4, 1), DATE_WIDE(4, 1), DAY_WIDE(4, 2),
    CLOCK_RETRO(4, 2, R.font.orbitron),
    CLOCK_NEON(4, 2, R.font.monoton),
    CLOCK_TALL(4, 2, R.font.bebas),
    CLOCK_DECO(4, 2, R.font.limelight),
    GREETING(4, 2), WATER(2, 2), STEPS(2, 2), BEADS(2, 2), CALENDAR(4, 2), SYSTEM(4, 2), BATTERY_BAR(4, 1), WORDS(4, 2),
}
