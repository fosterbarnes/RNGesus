package com.fosterbarnes.rngesus

import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Odometer-style number roll: ticks through decoy values, fast at first, then slows into the result.
 * Tweak DELAY_* / DECEL_POWER / TICK_* for feel.
 */
internal object NumberRollAnim {

    const val TICK_MIN = 14
    const val TICK_MAX = 20
    /** Gap after the first (fastest) tick. */
    const val DELAY_START_MS = 24
    /** Gap before the last decoy (slowest). */
    const val DELAY_END_MS = 170
    /** >1 = more time spent crawling at the end. */
    const val DECEL_POWER = 2.4f

    data class Plan(val delaysMs: IntArray) {
        val tickCount: Int get() = delaysMs.size
    }

    fun plan(params: AnimStorage.Params, random: Random = Random.Default): Plan {
        // Anticipation adds decoy ticks and can re-run the whole crawl; speed only
        // shortens every gap (same ticks, played faster).
        fun run(): IntArray {
            val ticks = (random.nextInt(TICK_MIN, TICK_MAX + 1) * params.anticipation)
                .roundToInt().coerceAtLeast(2)
            return IntArray(ticks) { i ->
                val t = if (ticks == 1) 1f else i.toFloat() / (ticks - 1)
                val eased = t.pow(DECEL_POWER)
                ((DELAY_START_MS + (DELAY_END_MS - DELAY_START_MS) * eased) / params.speed)
                    .toInt().coerceAtLeast(1)
            }
        }
        var delays = run()
        if (random.nextFloat() < AnimStorage.reRunChance(params.anticipation)) {
            delays += run()
        }
        return Plan(delays)
    }

    /**
     * Scale targets for the result's settle after it snaps to the peak. Empty = plain settle
     * (default feel ≤100% bounce). Above that the number rebounds: more bounce, more bumps.
     */
    fun settleTargets(bounce: Float): FloatArray {
        if (bounce <= 1.001f) return FloatArray(0)
        val bumps = bounce.roundToInt().coerceIn(1, 4)
        var amp = 0.06f * bounce
        val out = ArrayList<Float>(bumps * 2 + 1)
        repeat(bumps) {
            out.add(1f - amp)
            out.add(1f + amp * 0.5f)
            amp *= 0.5f
        }
        out.add(1f)
        return out.toFloatArray()
    }

    /** Random in-range value for a spin tick; skips [avoid] when the pool has more than one. */
    fun spinValue(
        config: NumberStorage.Config,
        avoid: Double? = null,
        random: Random = Random.Default
    ): Double {
        val pool = config.poolSize
        if (pool <= 1L) return config.lo
        repeat(12) {
            val index = random.nextLong(pool)
            val value = numberAtIndex(config.lo, index, config.decimalPlaces)
            if (avoid == null || value != avoid) return value
        }
        return numberAtIndex(config.lo, random.nextLong(pool), config.decimalPlaces)
    }
}
