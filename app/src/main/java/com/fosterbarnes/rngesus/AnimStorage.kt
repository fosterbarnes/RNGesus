package com.fosterbarnes.rngesus

import android.content.Context
import android.content.SharedPreferences

/**
 * Shared "feel" sliders for every RNG screen, as normalized multipliers (1.0 = original tuning).
 * Speed is pure playback rate (same animation, faster/slower). Anticipation exaggerates spins
 * and can trigger a midair "go again". Bounce: 100% = normal land, toward 0% = slam,
 * above 100% = extra re-roll hops.
 */
object AnimStorage {
    private const val PREFS = "anim_settings"

    /** 1%–200%; 100% ([DEFAULT]) sits at the slider midpoint. */
    const val MIN = 0.01f
    const val MAX = 2f
    const val DEFAULT = 1f

    const val COIN = "coin"
    const val DICE = "dice"
    const val NUMBER = "number"
    const val WHEEL = "wheel"

    /** Re-run odds at max anticipation; scales linearly from 0 at 100%. */
    private const val RERUN_CHANCE_MAX = 0.9f

    data class Params(
        val speed: Float = DEFAULT,
        val anticipation: Float = DEFAULT,
        val bounce: Float = DEFAULT
    )

    enum class Field(val key: String, val label: String, val min: Float, val max: Float, val default: Float) {
        Speed("speed", "Speed", MIN, MAX, DEFAULT),
        Anticipation("anticipation", "Anticipation", MIN, MAX, DEFAULT),
        Bounce("bounce", "Bounce", MIN, MAX, DEFAULT)
    }

    fun get(params: Params, field: Field): Float = when (field) {
        Field.Speed -> params.speed
        Field.Anticipation -> params.anticipation
        Field.Bounce -> params.bounce
    }

    fun with(params: Params, field: Field, value: Float): Params {
        val v = value.coerceIn(field.min, field.max)
        return when (field) {
            Field.Speed -> params.copy(speed = v)
            Field.Anticipation -> params.copy(anticipation = v)
            Field.Bounce -> params.copy(bounce = v)
        }
    }

    /** Chance the animation "goes again" midair: 0 at ≤100% anticipation, up to [RERUN_CHANCE_MAX]. */
    fun reRunChance(anticipation: Float): Float =
        ((anticipation - DEFAULT) / (MAX - DEFAULT)).coerceIn(0f, 1f) * RERUN_CHANCE_MAX

    fun load(context: Context, screen: String): Params {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        migrateLegacyCoinSpeed(context, prefs, screen)
        fun read(field: Field) =
            prefs.getFloat("${screen}_${field.key}", field.default).coerceIn(field.min, field.max)
        return Params(
            speed = read(Field.Speed),
            anticipation = read(Field.Anticipation),
            bounce = read(Field.Bounce)
        )
    }

    fun set(context: Context, screen: String, field: Field, value: Float) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putFloat("${screen}_${field.key}", value.coerceIn(field.min, field.max))
            .apply()
    }

    // The old coin speed lived in "coin_flip"/"animation_speed" (0.4..1.6, where 1.2 == 100%).
    private const val LEGACY_COIN_PREFS = "coin_flip"
    private const val LEGACY_COIN_SPEED = "animation_speed"
    private const val LEGACY_COIN_BASE = 1.2f

    private fun migrateLegacyCoinSpeed(context: Context, prefs: SharedPreferences, screen: String) {
        if (screen != COIN) return
        val key = "${COIN}_${Field.Speed.key}"
        if (prefs.contains(key)) return
        val legacy = context.getSharedPreferences(LEGACY_COIN_PREFS, Context.MODE_PRIVATE)
        if (!legacy.contains(LEGACY_COIN_SPEED)) return
        val old = legacy.getFloat(LEGACY_COIN_SPEED, LEGACY_COIN_BASE)
        prefs.edit().putFloat(key, (old / LEGACY_COIN_BASE).coerceIn(MIN, MAX)).apply()
    }
}
