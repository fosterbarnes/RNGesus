package com.fosterbarnes.rngesus

import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Locked coin-flip physics. Numbers here define the feel — change only on purpose.
 *
 * Slider semantics:
 * - Speed is pure playback rate: same arc, same spins, same outcome — just faster/slower.
 * - Anticipation exaggerates spin count; above 100% it can also trigger a midair re-run
 *   (the coin holds at apex spinning, or re-launches itself from midair).
 * - Bounce: 100% = original land feel; toward 0% = slam (no hop); 100–200% adds
 *   extra ground hops that each re-roll heads/tails with a short flip.
 *
 * Flight is a chain of height hops (rise→peak→fall), then decaying flip-bounces.
 * Wacky tiers only change Z teeter (never a full horizontal spin).
 */
internal object CoinFlipAnim {

    const val MIN_FULL_SPINS = 1
    const val MAX_FULL_SPINS = 2
    const val FLIGHT_REF_MIN = 3
    const val FLIGHT_REF_MAX = 6
    const val MS_PER_FLIGHT_REF = 275f
    const val MIN_JUMP_HEIGHT_DP = 55f
    const val MAX_JUMP_HEIGHT_DP = 140f
    const val HIGH_WACKY_JUMP_SCALE = 1.3f
    /** Speed slider at 100% divides flight time by this (the original baseline). */
    const val SPEED_BASE = 1.2f

    /** Baseline first bounce height at 100% (original 0.22 → 0.08 pair). */
    private const val TAIL_BOUNCE_HEIGHT = 0.22f
    private const val TAIL_BOUNCE_DECAY = 0.36f
    /** Natural (non-flipping) land bounces at 100%: two hops. */
    private const val NATURAL_BOUNCE_COUNT = 2
    private const val NATURAL_BOUNCE_REF_MS = 110f
    /** Reference ms per extra flip-bounce above 100%. */
    private const val BOUNCE_FLIP_REF_MS = 200f
    private const val MAX_EXTRA_BOUNCE_HOPS = 5

    // Anticipation re-run: stay high in the air, then kick up again.
    private const val RERUN_DROP_MIN = 0.48f
    private const val RERUN_DROP_MAX = 0.72f
    private const val RERUN_PEAK_MIN = 0.95f
    private const val RERUN_PEAK_MAX = 1.28f
    // Apex hold is the rarer flavor; re-jumps are the default.
    private const val HOLD_CHANCE = 0.2f
    private const val HOLD_HEIGHT = 0.94f
    private const val HOLD_REF_MS_MIN = 400f
    private const val HOLD_REF_MS_MAX = 750f
    /** Extra midair launches at 200% anticipation (1 just above 100%). */
    private const val MAX_REJUMPS_AT_MAX = 3

    const val MILD_WACKY_CHANCE = 0.18f
    const val HIGH_WACKY_CHANCE = 0.05f

    enum class WackyTier { Normal, Mild, High }

    data class Wobble(val ampDegrees: Float, val cycles: Float)

    /** Rotation keyframe: [rotation] at [atMs] into the clip. */
    data class RotStep(val atMs: Int, val rotation: Float)

    /** One height segment: [h0] → [peak] → [h1]. No apex (peak ≤ endpoints) = accelerating drop. */
    private class Hop(val h0: Float, val peak: Float, val h1: Float, val refMs: Float)

    class Plan internal constructor(
        val isHeads: Boolean,
        val totalMs: Int,
        val jumpHeightDp: Float,
        val wobble: Wobble,
        val rotSteps: List<RotStep>,
        private val ends: FloatArray,
        private val h0s: FloatArray,
        private val peaks: FloatArray,
        private val h1s: FloatArray
    ) {
        /** Height (fraction of [jumpHeightDp]) at overall progress 0..1. */
        fun heightFraction(progress: Float): Float {
            var start = 0f
            for (i in ends.indices) {
                val end = ends[i]
                if (progress <= end) {
                    val u = ((progress - start) / (end - start)).coerceIn(0f, 1f)
                    return segHeight(u, h0s[i], peaks[i], h1s[i])
                }
                start = end
            }
            return 0f
        }

        private fun segHeight(u: Float, h0: Float, peak: Float, h1: Float): Float =
            if (peak > h0 && peak > h1) {
                (1f - u) * h0 + u * h1 + 4f * u * (1f - u) * (peak - (h0 + h1) / 2f)
            } else {
                h0 + (h1 - h0) * u * u
            }
    }

    fun sampleTier(random: Random = Random.Default): WackyTier {
        val roll = random.nextFloat()
        return when {
            roll < HIGH_WACKY_CHANCE -> WackyTier.High
            roll < HIGH_WACKY_CHANCE + MILD_WACKY_CHANCE -> WackyTier.Mild
            else -> WackyTier.Normal
        }
    }

    fun sampleWobble(tier: WackyTier, random: Random = Random.Default): Wobble = when (tier) {
        WackyTier.High -> Wobble(
            ampDegrees = 22f + random.nextFloat() * 14f,
            cycles = 6f + random.nextFloat() * 3f
        )
        WackyTier.Mild -> Wobble(
            ampDegrees = 10f + random.nextFloat() * 6f,
            cycles = 3.5f + random.nextFloat() * 1.5f
        )
        WackyTier.Normal -> Wobble(
            ampDegrees = random.nextFloat() * 5f,
            cycles = 2f + random.nextFloat()
        )
    }

    fun plan(
        currentRotation: Float,
        params: AnimStorage.Params,
        tier: WackyTier = sampleTier(),
        random: Random = Random.Default
    ): Plan {
        val extraSpins = if (tier == WackyTier.High) random.nextInt(0, 2) else 0
        val flightRef = random.nextInt(FLIGHT_REF_MIN, FLIGHT_REF_MAX + 1)
        val baseRefMs = flightRef * MS_PER_FLIGHT_REF
        val throwT = (flightRef - FLIGHT_REF_MIN).toFloat() /
            (FLIGHT_REF_MAX - FLIGHT_REF_MIN).toFloat()
        val jumpScale = if (tier == WackyTier.High) HIGH_WACKY_JUMP_SCALE else 1f
        val jumpHeightDp = (MIN_JUMP_HEIGHT_DP +
            throwT * (MAX_JUMP_HEIGHT_DP - MIN_JUMP_HEIGHT_DP)) * jumpScale
        val baseSpins = random.nextInt(MIN_FULL_SPINS, MAX_FULL_SPINS + 1) + extraSpins
        var fullSpins = (baseSpins * params.anticipation).roundToInt().coerceAtLeast(1)

        // High anticipation: chance the coin "goes again" midair — prefer chained
        // re-jumps that keep it airborne; apex hold is the rarer flavor.
        val flightHops = ArrayList<Hop>(6)
        val reChance = AnimStorage.reRunChance(params.anticipation)
        if (reChance <= 0f || random.nextFloat() >= reChance) {
            flightHops.add(Hop(0f, 1f, 0f, baseRefMs))
        } else if (random.nextFloat() < HOLD_CHANCE) {
            val holdRefMs = HOLD_REF_MS_MIN +
                random.nextFloat() * (HOLD_REF_MS_MAX - HOLD_REF_MS_MIN)
            flightHops.add(Hop(0f, 1f, HOLD_HEIGHT, baseRefMs * 0.5f))
            flightHops.add(Hop(HOLD_HEIGHT, 1f, HOLD_HEIGHT, holdRefMs))
            flightHops.add(Hop(HOLD_HEIGHT, HOLD_HEIGHT, 0f, baseRefMs * 0.5f))
            fullSpins += random.nextInt(1, 3)
        } else {
            val maxReJumps = 1 + (
                (params.anticipation - AnimStorage.DEFAULT) /
                    (AnimStorage.MAX - AnimStorage.DEFAULT) * MAX_REJUMPS_AT_MAX
                ).roundToInt().coerceIn(1, MAX_REJUMPS_AT_MAX)
            var from = 0f
            var peak = 1f
            var jump = 0
            while (true) {
                val chainAgain = jump < maxReJumps &&
                    (jump == 0 || random.nextFloat() < reChance * (1f - 0.15f * jump))
                val to = if (chainAgain) {
                    RERUN_DROP_MIN + random.nextFloat() * (RERUN_DROP_MAX - RERUN_DROP_MIN)
                } else {
                    0f
                }
                val refMs = if (jump == 0) {
                    baseRefMs * 0.72f
                } else {
                    random.nextInt(FLIGHT_REF_MIN, FLIGHT_REF_MAX + 1) * MS_PER_FLIGHT_REF
                }
                flightHops.add(Hop(from, peak, to, refMs))
                if (jump > 0) {
                    fullSpins += (random.nextInt(MIN_FULL_SPINS, MAX_FULL_SPINS + 1) *
                        params.anticipation).roundToInt().coerceAtLeast(1)
                } else if (to > 0f) {
                    fullSpins += random.nextInt(1, 3)
                }
                if (to <= 0f) break
                from = to
                peak = RERUN_PEAK_MIN +
                    random.nextFloat() * (RERUN_PEAK_MAX - RERUN_PEAK_MIN)
                jump++
            }
        }

        // Bounce bands: ≤100% = slam→original height-only land; >100% = extra re-roll flips.
        val landFeel = params.bounce.coerceIn(0f, AnimStorage.DEFAULT)
        val extraT = ((params.bounce - AnimStorage.DEFAULT) /
            (AnimStorage.MAX - AnimStorage.DEFAULT)).coerceIn(0f, 1f)

        data class LandHop(val hop: Hop, val reRoll: Boolean)

        val landHops = ArrayList<LandHop>(NATURAL_BOUNCE_COUNT + MAX_EXTRA_BOUNCE_HOPS)
        if (landFeel > 0.02f) {
            val naturalN = (NATURAL_BOUNCE_COUNT * landFeel).roundToInt()
                .coerceIn(1, NATURAL_BOUNCE_COUNT)
            val first = TAIL_BOUNCE_HEIGHT * landFeel
            for (i in 0 until naturalN) {
                landHops.add(
                    LandHop(
                        Hop(0f, first * TAIL_BOUNCE_DECAY.pow(i), 0f, NATURAL_BOUNCE_REF_MS),
                        reRoll = false
                    )
                )
            }
        }
        val extraN = (extraT * MAX_EXTRA_BOUNCE_HOPS).roundToInt()
            .coerceIn(0, MAX_EXTRA_BOUNCE_HOPS)
        for (i in 0 until extraN) {
            val peak = TAIL_BOUNCE_HEIGHT * (0.85f - 0.1f * i).coerceAtLeast(0.08f)
            landHops.add(
                LandHop(
                    Hop(0f, peak, 0f, BOUNCE_FLIP_REF_MS * (1f - 0.06f * i)),
                    reRoll = true
                )
            )
        }

        val bounceHops = landHops.map { it.hop }
        val flightRefMs = flightHops.sumOf { it.refMs.toDouble() }.toFloat()
        val bounceRefMs = bounceHops.sumOf { it.refMs.toDouble() }.toFloat()
        val totalRefMs = (flightRefMs + bounceRefMs).coerceAtLeast(1f)
        val speedDiv = SPEED_BASE * params.speed
        val flightMs = (flightRefMs / speedDiv).toInt().coerceAtLeast(1)
        val totalMs = (totalRefMs / speedDiv).toInt().coerceAtLeast(flightMs)

        // Flight locks a face; natural land hops keep it; only extra hops re-roll.
        var rot = currentRotation
        val rotSteps = ArrayList<RotStep>(2 + extraN)
        rotSteps.add(RotStep(0, rot))

        var faceHeads = random.nextBoolean()
        rot = rotateToFace(rot, faceHeads, fullSpins * 2)
        rotSteps.add(RotStep(flightMs, rot))

        var bounceMsCursor = flightMs
        var flipped = false
        for (i in landHops.indices) {
            val land = landHops[i]
            bounceMsCursor += (land.hop.refMs / speedDiv).toInt().coerceAtLeast(1)
            if (i == landHops.lastIndex) bounceMsCursor = totalMs
            if (land.reRoll) {
                faceHeads = random.nextBoolean()
                rot = rotateToFace(rot, faceHeads, random.nextInt(1, 3))
                rotSteps.add(RotStep(bounceMsCursor.coerceAtMost(totalMs), rot))
                flipped = true
            }
        }
        if (!flipped && landHops.isNotEmpty()) {
            rotSteps.add(RotStep(totalMs, rot))
        }

        val flightEnd = if (landHops.isEmpty()) 1f else flightRefMs / totalRefMs
        val (ends, h0s, peaks, h1s) = buildSegments(flightHops, bounceHops, flightEnd)

        return Plan(
            isHeads = faceHeads,
            totalMs = totalMs,
            jumpHeightDp = jumpHeightDp,
            wobble = sampleWobble(tier, random),
            rotSteps = rotSteps,
            ends = ends,
            h0s = h0s,
            peaks = peaks,
            h1s = h1s
        )
    }

    /** Spin [current] onto heads/tails with at least [minHalfTurns] half-revolutions. */
    private fun rotateToFace(current: Float, heads: Boolean, minHalfTurns: Int): Float {
        val desired = if (heads) 0f else 180f
        val currentNorm = ((current % 360f) + 360f) % 360f
        var total = ((currentNorm - desired) + 360f) % 360f
        val minDeg = minHalfTurns.coerceAtLeast(0) * 180f
        while (total < minDeg) total += 360f
        if (total < 1f) total = 360f // always show some motion when asked to land
        return current - total
    }

    private data class Segments(
        val ends: FloatArray,
        val h0s: FloatArray,
        val peaks: FloatArray,
        val h1s: FloatArray
    )

    /** Flight hops fill 0 → [flightEnd]; bounce hops fill the rest. */
    private fun buildSegments(
        flight: List<Hop>,
        bounce: List<Hop>,
        flightEnd: Float
    ): Segments {
        val flightRef = flight.sumOf { it.refMs.toDouble() }.toFloat().coerceAtLeast(1e-4f)
        val bounceRef = bounce.sumOf { it.refMs.toDouble() }.toFloat().coerceAtLeast(1e-4f)
        val n = flight.size + bounce.size
        val ends = FloatArray(n)
        val h0s = FloatArray(n)
        val peaks = FloatArray(n)
        val h1s = FloatArray(n)

        var cursor = 0f
        for (i in flight.indices) {
            cursor += (flight[i].refMs / flightRef) * flightEnd
            ends[i] = if (i == flight.lastIndex) flightEnd else cursor
            h0s[i] = flight[i].h0
            peaks[i] = flight[i].peak
            h1s[i] = flight[i].h1
        }
        if (bounce.isEmpty()) return Segments(ends, h0s, peaks, h1s)

        cursor = flightEnd
        for (i in bounce.indices) {
            cursor += (bounce[i].refMs / bounceRef) * (1f - flightEnd)
            ends[flight.size + i] = if (i == bounce.lastIndex) 1f else cursor
            h0s[flight.size + i] = bounce[i].h0
            peaks[flight.size + i] = bounce[i].peak
            h1s[flight.size + i] = bounce[i].h1
        }
        return Segments(ends, h0s, peaks, h1s)
    }

    /** Decaying Z teeter; never a full horizontal spin. */
    fun wobbleZDegrees(progress: Float, wobble: Wobble): Float =
        wobble.ampDegrees *
            sin(progress * wobble.cycles * 2f * Math.PI.toFloat()) *
            (1f - progress)
}
