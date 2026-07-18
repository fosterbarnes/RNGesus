package com.fosterbarnes.rngesus

import android.content.Context
import androidx.compose.ui.graphics.Color

/** Persists the single theme base hex. Missing / invalid → [ThemeBaseDefault]. */
object ThemeStorage {
    private const val PREFS = "theme_settings"
    private const val KEY_BASE = "base_hex"

    fun loadBase(context: Context): Color {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_BASE, null)
            ?: return ThemeBaseDefault
        return parseThemeHex(raw) ?: ThemeBaseDefault
    }

    fun saveBase(context: Context, base: Color) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_BASE, formatThemeHex(base))
            .apply()
    }
}
