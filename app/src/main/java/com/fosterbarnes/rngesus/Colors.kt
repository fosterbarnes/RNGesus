package com.fosterbarnes.rngesus

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.math.max
import kotlin.math.min

/** Default theme base — accent roles are HSL offsets from this; backgrounds stay fixed. */
val ThemeBaseDefault = Color(0xFFAC98C7)

private val DefaultMainBg = Color(0xFF121417)
private val DefaultCardBg = Color(0xFF252A30)
private val DefaultWagerBg = Color(0xFF1A1720)
private val DefaultPurp = Color(0xFF7D64A0)
private val DefaultPurpIcon = Color(0xFF9C89B0)
private val DefaultPurp5 = Color(0xFFDCD2E6)
private val DefaultPurpDark = Color(0xFF5E4B79)

data class AppTheme(
    val mainBg: Color,
    val cardBg: Color,
    val wagerBg: Color,
    val purp: Color,
    val purpIcon: Color,
    val purpMain: Color,
    val purp5: Color,
    val purpDark: Color,
    val border: Color
) {
    companion object {
        val Default = AppTheme(
            mainBg = DefaultMainBg,
            cardBg = DefaultCardBg,
            wagerBg = DefaultWagerBg,
            purp = DefaultPurp,
            purpIcon = DefaultPurpIcon,
            purpMain = ThemeBaseDefault,
            purp5 = DefaultPurp5,
            purpDark = DefaultPurpDark,
            border = DefaultPurpDark
        )

        fun fromBase(base: Color): AppTheme {
            val opaque = base.copy(alpha = 1f)
            if (opaque.toArgb() == ThemeBaseDefault.toArgb()) return Default
            val b = opaque.toHsl()
            return AppTheme(
                mainBg = DefaultMainBg,
                cardBg = DefaultCardBg,
                wagerBg = DefaultWagerBg,
                purp = applyOffset(b, PurpOff),
                purpIcon = applyOffset(b, PurpIconOff),
                purpMain = opaque,
                purp5 = applyOffset(b, Purp5Off),
                purpDark = applyOffset(b, PurpDarkOff),
                border = applyOffset(b, PurpDarkOff)
            )
        }
    }
}

object ThemeState {
    var palette by mutableStateOf(AppTheme.Default)
        private set

    private var loaded = false

    fun ensureLoaded(context: Context) {
        if (loaded) return
        loaded = true
        palette = AppTheme.fromBase(ThemeStorage.loadBase(context))
    }

    fun setBase(context: Context, base: Color) {
        val theme = AppTheme.fromBase(base)
        palette = theme
        ThemeStorage.saveBase(context, theme.purpMain)
    }

    fun reset(context: Context) {
        setBase(context, ThemeBaseDefault)
    }
}

val MainBg get() = ThemeState.palette.mainBg
val CardBg get() = ThemeState.palette.cardBg
val WagerBg get() = ThemeState.palette.wagerBg
val Purp get() = ThemeState.palette.purp
val PurpIcon get() = ThemeState.palette.purpIcon
val PurpMain get() = ThemeState.palette.purpMain
val Purp5 get() = ThemeState.palette.purp5
val PurpDark get() = ThemeState.palette.purpDark
val Border get() = ThemeState.palette.border

fun formatThemeHex(color: Color): String =
    String.format("#%06X", color.toArgb() and 0xFFFFFF)

/** Accepts `#ac98c7` or `ac98c7` (exactly 6 hex digits). */
fun parseThemeHex(raw: String): Color? {
    val s = raw.trim().removePrefix("#")
    if (s.length != 6) return null
    if (!s.all { it in "0123456789abcdefABCDEF" }) return null
    val rgb = s.toLong(16)
    return Color(0xFF000000L or rgb)
}

private data class Hsl(val h: Float, val s: Float, val l: Float)
private data class HslOffset(val dH: Float, val dS: Float, val dL: Float)

private val BaseHsl = ThemeBaseDefault.toHsl()
private val PurpOff = offset(BaseHsl, DefaultPurp.toHsl())
private val PurpIconOff = offset(BaseHsl, DefaultPurpIcon.toHsl())
private val Purp5Off = offset(BaseHsl, DefaultPurp5.toHsl())
private val PurpDarkOff = offset(BaseHsl, DefaultPurpDark.toHsl())

private fun offset(base: Hsl, role: Hsl) =
    HslOffset(dH = role.h - base.h, dS = role.s - base.s, dL = role.l - base.l)

private fun applyOffset(base: Hsl, off: HslOffset): Color =
    hslToColor(base.h + off.dH, base.s + off.dS, base.l + off.dL)

private fun Color.toHsl(): Hsl {
    val r = red
    val g = green
    val b = blue
    val maxC = max(r, max(g, b))
    val minC = min(r, min(g, b))
    val l = (maxC + minC) / 2f
    if (maxC == minC) return Hsl(0f, 0f, l)
    val d = maxC - minC
    val s = if (l > 0.5f) d / (2f - maxC - minC) else d / (maxC + minC)
    val h = when (maxC) {
        r -> ((g - b) / d + if (g < b) 6f else 0f)
        g -> ((b - r) / d + 2f)
        else -> ((r - g) / d + 4f)
    } * 60f
    return Hsl(h, s, l)
}

private fun hslToColor(h: Float, s: Float, l: Float): Color {
    val hh = ((h % 360f) + 360f) % 360f
    val ss = s.coerceIn(0f, 1f)
    val ll = l.coerceIn(0f, 1f)
    if (ss < 1e-6f) return Color(ll, ll, ll)
    val q = if (ll < 0.5f) ll * (1f + ss) else ll + ss - ll * ss
    val p = 2f * ll - q
    val hk = hh / 360f
    fun hue2rgb(t0: Float): Float {
        var t = t0
        if (t < 0f) t += 1f
        if (t > 1f) t -= 1f
        return when {
            t < 1f / 6f -> p + (q - p) * 6f * t
            t < 0.5f -> q
            t < 2f / 3f -> p + (q - p) * (2f / 3f - t) * 6f
            else -> p
        }
    }
    return Color(hue2rgb(hk + 1f / 3f), hue2rgb(hk), hue2rgb(hk - 1f / 3f))
}
