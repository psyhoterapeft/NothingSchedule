package ru.romas.nothingschedule

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import kotlin.math.pow

object ThemeCatalog {
    // IDs are persisted separately for the app and each widget. Never reuse 4 and 5.
    @JvmField val IDS = intArrayOf(0, 1, 2, 3, 6, 7)
    class Labels(vararg values: String) {
        private val entries = IDS.toList().zip(values.toList()).toMap()
        operator fun get(id: Int) = entries.getValue(normalize(id))
    }
    private const val MIKHAIL = 6
    private const val ALEKSEY = 7
    @JvmField val KEYS = Labels("nothing", "expressive", "light", "dark", "mikhail", "aleksey")
    @JvmField val NAMES = Labels("Nothing OS", "Material 3 Expressive", "Classic Light", "Classic Dark", "МИХАИЛ", "АЛЕКСЕЙ")
    @JvmField val DESCRIPTIONS = Labels("Монохром и точечные часы", "Цвета системы и выразительные формы",
        "Светлая таблица расписания", "Тёмная лента занятий", "Графитовые панели и серебристые акценты",
        "Грязные цвета и буквы вразнобой")
    private val DIGITS = arrayOf("111/101/101/101/111", "010/110/010/010/111", "111/001/111/100/111",
        "111/001/111/001/111", "101/101/111/001/001", "111/100/111/001/111", "111/100/111/101/111",
        "111/001/010/010/010", "111/101/111/101/111", "111/101/111/001/111")
    @JvmStatic fun normalize(index: Int) = if (index in IDS) index else 0
    @JvmStatic fun get(context: Context, index: Int) = Theme(context, normalize(index))

    class Theme(@JvmField val context: Context, @JvmField val index: Int) {
        @JvmField val app = color("app")
        @JvmField val bg = color("bg")
        @JvmField val panel = color("panel")
        @JvmField val chip = color("chip")
        @JvmField val text = color("text")
        @JvmField val muted = color("muted")
        @JvmField val accent = color("accent")
        @JvmField val active = color("active")
        @JvmField val line = color("line")
        @JvmField val light = index == 2 || index == 1 &&
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_YES
        @JvmField val onAccent = if (luminance(accent) > 0.179) 0xFF101416.toInt() else Color.WHITE
        @JvmField val corner = when(index) { 1 -> 31f; 2 -> 12f; 3 -> 16f; MIKHAIL -> 20f; ALEKSEY -> 6f; else -> 24f }
        @JvmField val headline = Typeface.create(when(index) { 1 -> "sans-serif-black"; else -> "sans-serif" }, Typeface.BOLD)
        @JvmField val numeric = Typeface.create(when { index == 0 -> "monospace"; else -> "sans-serif-medium" }, Typeface.NORMAL)
        fun isMikhail() = index == MIKHAIL
        fun isAleksey() = index == ALEKSEY
        fun res(type: String, role: String) = context.resources.getIdentifier(KEYS[index] + "_" + role, type, context.packageName)
        private fun color(role: String) = context.getColor(res("color", role))
        fun surface(fill: Int, radius: Float, stroke: Boolean): GradientDrawable {
            val drawable = GradientDrawable()
            drawable.setColor(fill)
            if (stroke) drawable.setStroke(maxOf(1, dp(context, 1f)), line)
            drawable.cornerRadius = dp(context, radius).toFloat()
            return drawable
        }
        fun hero(): GradientDrawable {
            if (isMikhail() || isAleksey()) return GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(panel,bg)).apply {
                cornerRadius = dp(context,corner).toFloat()
                setStroke(maxOf(1, dp(context,1f)),line)
            }
            if (index == 1) {
                val card = surface(panel, 30f, false)
                val round = dp(context,34f).toFloat()
                val folded = dp(context,10f).toFloat()
                card.cornerRadii = floatArrayOf(round,round,round,round,folded,folded,round,round)
                return card
            }
            if (index == 2) return surface(bg, 10f, true)
            if (index == 3) return GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(panel,bg)).apply {
                cornerRadius = dp(context,17f).toFloat()
            }
            return surface(if (index == 1) panel else bg, corner, index == 2 || index == 3)
        }
    }

    @JvmStatic fun dp(context: Context, value: Float) = Math.round(context.resources.displayMetrics.density * value)
    private fun luminance(color: Int) = 0.2126 * channel(Color.red(color)) + 0.7152 * channel(Color.green(color)) + 0.0722 * channel(Color.blue(color))
    private fun channel(value: Int): Double {
        val s = value / 255.0
        return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }
    @JvmStatic fun clock(time: String, color: Int): Bitmap {
        val value = if (time.matches(Regex("[0-9]{2}:[0-9]{2}"))) time else "--:--"
        val bitmap = Bitmap.createBitmap(170, 50, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        var x = 0
        for (ch in value) {
            val rows = (when(ch) { ':' -> "0/1/0/1/0"; '-' -> "000/000/111/000/000"; else -> DIGITS[ch - '0'] }).split("/")
            for (y in rows.indices) for (col in rows[y].indices) {
                if (rows[y][col] == '1') canvas.drawCircle((x + col*10+5).toFloat(), (y*10+5).toFloat(), 3.7f, paint)
            }
            x += (rows[0].length + 1) * 10
        }
        return bitmap
    }
}
