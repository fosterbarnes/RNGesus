package com.fosterbarnes.rngesus

import android.content.Context

/** Prefs for die face count and shape seed. */
object DiceStorage {
    private const val PREFS = "dice_roll"
    private const val KEY_SIDES = "sides"
    private const val KEY_SHAPE_SEED = "shape_seed"

    const val DEFAULT_SIDES = 6

    data class State(
        val sides: Int = DEFAULT_SIDES,
        val shapeSeed: Int = 0
    )

    fun load(context: Context): State {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val sides = prefs.getInt(KEY_SIDES, DEFAULT_SIDES)
            .coerceIn(MIN_DIE_SIDES, MAX_DIE_SIDES)
        return State(
            sides = sides,
            shapeSeed = prefs.getInt(KEY_SHAPE_SEED, 0)
        )
    }

    fun save(context: Context, state: State) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_SIDES, state.sides.coerceIn(MIN_DIE_SIDES, MAX_DIE_SIDES))
            .putInt(KEY_SHAPE_SEED, state.shapeSeed)
            .apply()
    }
}
