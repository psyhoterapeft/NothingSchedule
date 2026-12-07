package ru.romas.nothingschedule

import android.graphics.Typeface
import android.icu.text.BreakIterator
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight

internal object AlekseyTypography {
    private val colors = intArrayOf(
        0xFF7E7932.toInt(), 0xFF966282.toInt(), 0xFFA88C26.toInt(),
        0xFFAD553B.toInt(), 0xFF725675.toInt()
    )
    private val families = arrayOf("serif", "monospace", "sans-serif", "serif", "monospace")
    private val composeFamilies = arrayOf(
        FontFamily.Serif, FontFamily.Monospace, FontFamily.SansSerif, FontFamily.Serif, FontFamily.Monospace
    )

    fun annotated(value: String) = buildAnnotatedString {
        append(value)
        eachGlyph(value) { start, end, style ->
            addStyle(SpanStyle(
                color = colors[style].composeColor(),
                fontFamily = composeFamilies[style],
                fontWeight = if (style == 0 || style == 3) FontWeight.Black else FontWeight.Normal,
                fontStyle = if (style == 1 || style == 3) FontStyle.Italic else FontStyle.Normal
            ), start, end)
        }
    }

    fun styled(value: String): CharSequence = SpannableString(value).apply {
        eachGlyph(value) { start, end, style ->
            setSpan(ForegroundColorSpan(colors[style]), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(TypefaceSpan(families[style]), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            val face = when (style) {
                0 -> Typeface.BOLD
                1 -> Typeface.ITALIC
                3 -> Typeface.BOLD_ITALIC
                else -> Typeface.NORMAL
            }
            setSpan(StyleSpan(face), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private inline fun eachGlyph(value: String, styleGlyph: (Int, Int, Int) -> Unit) {
        val boundaries = BreakIterator.getCharacterInstance().apply { setText(value) }
        var start = boundaries.first()
        var end = boundaries.next()
        var index = 0
        while (end != BreakIterator.DONE) {
            if (!value[start].isWhitespace()) styleGlyph(start, end, index++ % colors.size)
            start = end
            end = boundaries.next()
        }
    }
}
