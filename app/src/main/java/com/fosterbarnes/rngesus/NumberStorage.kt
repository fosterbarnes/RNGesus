package com.fosterbarnes.rngesus

import android.content.Context
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.random.Random

/** Prefs for random number generator settings. */
object NumberStorage {
    private const val PREFS = "random_number"

    private const val KEY_FROM = "from"
    private const val KEY_TO = "to"
    private const val KEY_NO_REPEAT = "no_repeat"
    private const val KEY_DECIMALS = "decimal_places"

    const val DEFAULT_FROM = 1.0
    const val DEFAULT_TO = 10.0
    const val DECIMALS_MIN = 0
    const val DECIMALS_MAX = 6
    const val NO_REPEAT_POOL_MAX = 100_000L

    /**
     * Largest integer Double can represent with every consecutive integer exact (2^53).
     * Beyond this, From/To math collapses (pool size overflows to 1 → always draws `from`).
     */
    const val SAFE_INTEGER = 1L shl 53 // 9_007_199_254_740_992

    data class Config(
        val from: Double,
        val to: Double,
        val noRepeat: Boolean,
        val decimalPlaces: Int
    ) {
        val lo: Double get() = minOf(from, to)
        val hi: Double get() = maxOf(from, to)
        val step: Double get() = numberStep(decimalPlaces)
        val poolSize: Long get() = numberPoolSize(lo, hi, decimalPlaces)
        val midpoint: Double get() = (lo + hi) / 2.0
        val canNoRepeat: Boolean get() = poolSize <= NO_REPEAT_POOL_MAX
    }

    /** Max |From|/|To| for [decimalPlaces] so step multiples stay exact in Double. */
    fun maxAbsValue(decimalPlaces: Int): Double =
        SAFE_INTEGER.toDouble() * numberStep(decimalPlaces)

    fun clampValue(value: Double, decimalPlaces: Int): Double {
        val places = decimalPlaces.coerceIn(DECIMALS_MIN, DECIMALS_MAX)
        val max = maxAbsValue(places)
        val finite = if (value.isFinite()) value else if (value > 0.0) max else -max
        return quantizeNumber(finite.coerceIn(-max, max), places)
    }

    fun normalize(config: Config): Config {
        val places = config.decimalPlaces.coerceIn(DECIMALS_MIN, DECIMALS_MAX)
        val max = maxAbsValue(places)
        val lo = clampValue(minOf(config.from, config.to), places)
        var hi = clampValue(maxOf(config.from, config.to), places)
        // Index math uses Double; keep span within the safe integer window.
        if (hi - lo > max) hi = clampValue(lo + max, places)
        val pool = numberPoolSize(lo, hi, places)
        return Config(
            from = lo,
            to = hi,
            noRepeat = config.noRepeat && pool <= NO_REPEAT_POOL_MAX,
            decimalPlaces = places
        )
    }

    fun load(context: Context): Config {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val from = prefs.getString(KEY_FROM, null)?.toDoubleOrNull() ?: DEFAULT_FROM
        val to = prefs.getString(KEY_TO, null)?.toDoubleOrNull() ?: DEFAULT_TO
        return normalize(
            Config(
                from = from,
                to = to,
                noRepeat = prefs.getBoolean(KEY_NO_REPEAT, false),
                decimalPlaces = prefs.getInt(KEY_DECIMALS, 0)
            )
        )
    }

    fun save(context: Context, config: Config) {
        val normalized = normalize(config)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FROM, formatNumber(normalized.lo, normalized.decimalPlaces, grouped = false))
            .putString(KEY_TO, formatNumber(normalized.hi, normalized.decimalPlaces, grouped = false))
            .putBoolean(KEY_NO_REPEAT, normalized.noRepeat)
            .putInt(KEY_DECIMALS, normalized.decimalPlaces)
            .apply()
    }
}

internal fun numberStep(decimalPlaces: Int): Double =
    10.0.pow(-decimalPlaces.coerceIn(NumberStorage.DECIMALS_MIN, NumberStorage.DECIMALS_MAX))

internal fun numberPoolSize(lo: Double, hi: Double, decimalPlaces: Int): Long {
    val step = numberStep(decimalPlaces)
    if (step <= 0.0) return 1L
    val ratio = (hi - lo) / step
    if (!ratio.isFinite() || ratio < 0.0) return 1L
    // Cap before +1 so Long.MAX_VALUE + 1 cannot wrap to a pool of 1.
    val span = ratio.roundToLong().coerceIn(0L, NumberStorage.SAFE_INTEGER)
    return span + 1L
}

internal fun numberAtIndex(lo: Double, index: Long, decimalPlaces: Int): Double {
    val step = numberStep(decimalPlaces)
    val raw = lo + index * step
    return quantizeNumber(raw, decimalPlaces)
}

internal fun quantizeNumber(value: Double, decimalPlaces: Int): Double {
    val step = numberStep(decimalPlaces)
    return (value / step).roundToLong() * step
}

internal fun formatNumber(value: Double, decimalPlaces: Int, grouped: Boolean = true): String {
    val places = decimalPlaces.coerceIn(NumberStorage.DECIMALS_MIN, NumberStorage.DECIMALS_MAX)
    val raw = if (places == 0) {
        value.roundToLong().toString()
    } else {
        String.format(Locale.US, "%.${places}f", value)
    }
    return if (grouped) groupThousands(raw) else raw
}

/** Parses user/input text; strips grouping commas. */
internal fun parseNumber(text: String): Double? =
    text.replace(",", "").toDoubleOrNull()

internal fun formatCount(value: Long, grouped: Boolean = true): String {
    val raw = value.toString()
    return if (grouped) groupThousands(raw) else raw
}

/** Inserts ',' every three digits in the integer part (US-style). */
private fun groupThousands(raw: String): String {
    val neg = raw.startsWith("-")
    val body = if (neg) raw.drop(1) else raw
    val dot = body.indexOf('.')
    val intPart = if (dot >= 0) body.take(dot) else body
    val frac = if (dot >= 0) body.substring(dot) else ""
    if (intPart.length <= 3) return raw
    val grouped = buildString(intPart.length + intPart.length / 3) {
        val offset = intPart.length % 3
        if (offset > 0) append(intPart, 0, offset)
        var i = offset
        while (i < intPart.length) {
            if (isNotEmpty()) append(',')
            append(intPart, i, i + 3)
            i += 3
        }
    }
    return buildString(grouped.length + frac.length + 1) {
        if (neg) append('-')
        append(grouped)
        append(frac)
    }
}

/** Prefer soft-wrap after commas so multi-line results don't split mid-group. */
internal fun formatNumberWrap(value: Double, decimalPlaces: Int): String =
    formatNumber(value, decimalPlaces).replace(",", ",\u200B")

/** Picks one value. With no-repeat, draws without replacement into [usedIndices]. */
internal fun drawOne(
    config: NumberStorage.Config,
    usedIndices: MutableSet<Long>,
    random: Random = Random.Default
): Double? {
    val pool = config.poolSize
    if (config.noRepeat && usedIndices.size.toLong() >= pool) return null
    val index = if (config.noRepeat) {
        pickUnusedIndex(pool, usedIndices, random) ?: return null
    } else {
        if (pool <= 1L) 0L else random.nextLong(pool)
    }
    return numberAtIndex(config.lo, index, config.decimalPlaces)
}

private fun pickUnusedIndex(
    pool: Long,
    used: MutableSet<Long>,
    random: Random
): Long? {
    if (used.size.toLong() >= pool) return null
    val remaining = pool - used.size

    // Small pools (or few left): build the unused list and pick.
    if (pool <= 50_000L && (remaining <= 4_096L || used.size.toLong() * 2L >= pool)) {
        val leftover = ArrayList<Long>(remaining.toInt())
        var i = 0L
        while (i < pool) {
            if (i !in used) leftover += i
            i++
        }
        if (leftover.isEmpty()) return null
        val pick = leftover[random.nextInt(leftover.size)]
        used += pick
        return pick
    }

    // Large pools: rejection sampling while plenty remain.
    repeat(128) {
        val candidate = if (pool <= 1L) 0L else random.nextLong(pool)
        if (used.add(candidate)) return candidate
    }

    // Last resort linear scan (only practical for moderate pools).
    if (pool <= 200_000L) {
        var i = 0L
        while (i < pool) {
            if (used.add(i)) return i
            i++
        }
    }
    return null
}

internal fun numberBetWins(
    result: Double,
    config: NumberStorage.Config,
    exactMode: Boolean,
    exactValue: Double,
    betIsHigh: Boolean
): Boolean {
    val places = config.decimalPlaces
    val quantized = quantizeNumber(result, places)
    return when {
        exactMode -> quantized == quantizeNumber(exactValue, places)
        else -> (quantized > config.midpoint) == betIsHigh
    }
}
