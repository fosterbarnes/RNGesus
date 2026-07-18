package com.fosterbarnes.rngesus

import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Emergent 3D die roll — the result is not chosen up front.
 *
 * A random throw (height, spin axis, spin speed) tumbles freely through
 * restitution bounces; every impact kicks the spin axis and does a short
 * re-roll tumble. When the energy dies, the die tips flat onto whichever
 * face is closest to up, and *that* face is the result. Nothing steers
 * toward a number.
 *
 * Slider semantics:
 * - Speed is pure playback rate: identical tumble and outcome, just faster/slower.
 * - Anticipation exaggerates the tumble rate; above 100% it can inject a midair
 *   re-throw (a fresh full-height hop mid-flight, re-running the bounce cycle).
 * - Bounce: 100% = original restitution land; toward 0% = slam (throw only);
 *   100–200% adds extra ground hops that each short-roll enough to re-roll the face.
 */
internal object DiceRollAnim {

    // —— SPEED ——
    /** Overall playback: lower = faster roll. */
    const val BASE_DURATION_MS = 1250
    /** Extra ms added per bounce arc (more bounces → longer roll). */
    const val MS_PER_BOUNCE = 240
    /** Initial tumble rate (deg/sec), randomized between min/max. */
    const val SPIN_DEG_PER_SEC_MIN = 620f
    const val SPIN_DEG_PER_SEC_MAX = 1200f

    // —— ACCEL / DAMPING ——
    /** Spin speed multiplier after each ground hit (<1 = slows down). */
    const val SPIN_DAMP_PER_BOUNCE = 0.68f
    /** How hard each bounce kicks the spin axis off (0 = no kick, ~1 = strong). */
    const val AXIS_KICK = 0.85f
    /** Last share of the roll spent tipping flat (higher = softer settle). */
    const val SETTLE_FRACTION = 0.16f

    // —— BOUNCE ——
    /** First throw height range (dp). */
    const val THROW_HEIGHT_MIN_DP = 110f
    const val THROW_HEIGHT_MAX_DP = 190f
    /** Velocity restitution; bounce height scales as this squared. ~0.3 soft, ~0.7 lively. */
    const val RESTITUTION = 0.52f
    /** Stop adding bounce arcs once peak height falls below this (fraction of first hop). */
    const val MIN_BOUNCE_PEAK = 0.07f
    private const val MAX_EXTRA_BOUNCE_HOPS = 5
    /** Minimum tumble (degrees) on an extra ground bounce above 100%. */
    private const val SHORT_ROLL_DEG_MIN = 120f
    private const val SHORT_ROLL_DEG_SPAN = 220f

    // Anticipation midair re-throw: fresh hop height range (fraction of the first throw).
    private const val RETHROW_PEAK_MIN = 0.85f
    private const val RETHROW_PEAK_MAX = 1.1f

    class Plan private constructor(
        val totalMs: Int,
        val jumpHeightDp: Float,
        val finalOrientation: Mat3,
        val resultValue: Int,
        private val arcs: List<Arc>
    ) {
        fun heightFraction(progress: Float): Float {
            val p = progress.coerceIn(0f, 1f)
            for (arc in arcs) {
                if (p <= arc.end) {
                    val u = ((p - arc.start) / (arc.end - arc.start)).coerceIn(0f, 1f)
                    return arc.peak * 4f * u * (1f - u)
                }
            }
            return 0f
        }

        fun orientationAt(progress: Float): Mat3 {
            val p = progress.coerceIn(0f, 1f)
            val last = arcs.last()
            for (arc in arcs) {
                if (p <= arc.end || arc === last) {
                    val u = ((p - arc.start) / (arc.end - arc.start)).coerceIn(0f, 1f)
                    val amount = if (arc.decelerate) {
                        // Friction settle: still moving early, eases onto the face.
                        1f - (1f - u) * (1f - u) * (1f - u)
                    } else {
                        u
                    }
                    return Mat3.axisAngle(arc.axis, arc.degrees * amount) * arc.orient0
                }
            }
            return last.let { Mat3.axisAngle(it.axis, it.degrees) * it.orient0 }
        }

        private class Arc(
            val start: Float,
            val end: Float,
            val peak: Float,
            val orient0: Mat3,
            val axis: Vec3,
            val degrees: Float,
            val decelerate: Boolean
        )

        companion object {
            fun create(
                base: Mat3,
                mesh: DieMesh,
                jumpHeightDp: Float,
                totalMs: Int,
                spinRefMs: Int,
                peaks: FloatArray,
                anticipation: Float,
                extraHopCount: Int,
                random: Random
            ): Plan {
                val weights = FloatArray(peaks.size) { sqrt(peaks[it].coerceAtLeast(0.001f)) }
                val weightSum = weights.sum()
                val flightEnd = 1f - SETTLE_FRACTION
                val firstExtraIndex = (peaks.size - extraHopCount).coerceAtLeast(1)
                var cursor = 0f
                var orient = base
                var spinDegPerSec =
                    (SPIN_DEG_PER_SEC_MIN +
                        random.nextFloat() * (SPIN_DEG_PER_SEC_MAX - SPIN_DEG_PER_SEC_MIN)) *
                        anticipation
                var axis = randomAxis(random)

                val arcs = ArrayList<Arc>(peaks.size + 1)
                for (i in peaks.indices) {
                    val start = cursor
                    val end = if (i == peaks.lastIndex) {
                        flightEnd
                    } else {
                        cursor + (weights[i] / weightSum) * flightEnd
                    }
                    // Degrees come from the unscaled duration so Speed replays the same
                    // tumble faster/slower instead of adding or removing rotation.
                    val durationMs = ((end - start) * spinRefMs).coerceAtLeast(1f)
                    var degrees = spinDegPerSec * (durationMs / 1000f)
                    // Extra hops above 100% bounce get a short re-roll tumble.
                    if (i >= firstExtraIndex) {
                        degrees = kotlin.math.max(
                            degrees,
                            SHORT_ROLL_DEG_MIN + random.nextFloat() * SHORT_ROLL_DEG_SPAN
                        )
                    }
                    arcs.add(
                        Arc(
                            start = start,
                            end = end,
                            peak = peaks[i],
                            orient0 = orient,
                            axis = axis,
                            degrees = degrees,
                            decelerate = false
                        )
                    )
                    orient = Mat3.axisAngle(axis, degrees) * orient
                    spinDegPerSec *= SPIN_DAMP_PER_BOUNCE
                    axis = kickAxis(axis, random)
                    cursor = end
                }

                // Whichever face ended up closest to up wins; tip it flat.
                val upFace = mesh.faces.maxBy { (orient * it.normal).y }
                val (settleAxis, settleDeg) = tipUpright(orient * upFace.normal)
                arcs.add(
                    Arc(
                        start = flightEnd,
                        end = 1f,
                        peak = 0f,
                        orient0 = orient,
                        axis = settleAxis,
                        degrees = settleDeg,
                        decelerate = true
                    )
                )

                return Plan(
                    totalMs = totalMs,
                    jumpHeightDp = jumpHeightDp,
                    finalOrientation = Mat3.axisAngle(settleAxis, settleDeg) * orient,
                    resultValue = upFace.value,
                    arcs = arcs
                )
            }

            /** Shortest rotation taking [normal] to world up. */
            private fun tipUpright(normal: Vec3): Pair<Vec3, Float> {
                val up = Vec3(0f, 1f, 0f)
                val axis = normal.cross(up)
                if (axis.length() < 1e-5f) return Vec3(1f, 0f, 0f) to 0f
                val degrees = Math.toDegrees(
                    kotlin.math.acos(normal.dot(up).coerceIn(-1f, 1f).toDouble())
                ).toFloat()
                return axis.normalized() to degrees
            }
        }
    }

    fun plan(
        base: Mat3,
        mesh: DieMesh,
        params: AnimStorage.Params,
        random: Random = Random.Default
    ): Plan {
        // ≤100%: slam→original restitution. >100%: keep normal land + extra short-roll hops.
        val landFeel = params.bounce.coerceIn(0f, AnimStorage.DEFAULT)
        val extraT = ((params.bounce - AnimStorage.DEFAULT) /
            (AnimStorage.MAX - AnimStorage.DEFAULT)).coerceIn(0f, 1f)
        val restitution = if (landFeel >= AnimStorage.DEFAULT) {
            RESTITUTION
        } else {
            (RESTITUTION * landFeel).coerceAtLeast(0.02f)
        }
        val jumpHeightDp = THROW_HEIGHT_MIN_DP +
            random.nextFloat() * (THROW_HEIGHT_MAX_DP - THROW_HEIGHT_MIN_DP)
        val reThrowPeak = if (random.nextFloat() < AnimStorage.reRunChance(params.anticipation)) {
            RETHROW_PEAK_MIN + random.nextFloat() * (RETHROW_PEAK_MAX - RETHROW_PEAK_MIN)
        } else {
            0f
        }
        val extraHops = (extraT * MAX_EXTRA_BOUNCE_HOPS).roundToInt()
            .coerceIn(0, MAX_EXTRA_BOUNCE_HOPS)
        val peaks = bouncePeaks(restitution, MIN_BOUNCE_PEAK, reThrowPeak, extraHops)
        val refMs = BASE_DURATION_MS + peaks.size * MS_PER_BOUNCE
        return Plan.create(
            base = base,
            mesh = mesh,
            jumpHeightDp = jumpHeightDp,
            totalMs = (refMs / params.speed).toInt(),
            spinRefMs = refMs,
            peaks = peaks,
            anticipation = params.anticipation,
            extraHopCount = extraHops,
            random = random
        )
    }

    /**
     * Successive bounce peaks: 1, e², e⁴, … until below [minPeak]. A [reThrowPeak] > 0
     * injects a fresh midair hop. [extraHops] pads more decaying hops (bounce > 100%).
     */
    fun bouncePeaks(
        restitution: Float,
        minPeak: Float,
        reThrowPeak: Float = 0f,
        extraHops: Int = 0
    ): FloatArray {
        val e2 = restitution * restitution
        val list = ArrayList<Float>(8)
        list.add(1f)
        var peak = if (reThrowPeak > 0f) {
            list.add(reThrowPeak)
            reThrowPeak * e2
        } else {
            e2
        }
        while (peak >= minPeak) {
            list.add(peak)
            peak *= e2
        }
        repeat(extraHops) {
            val last = list.last()
            list.add((last * 0.55f).coerceAtLeast(minPeak * 0.8f))
        }
        return list.toFloatArray()
    }

    fun randomAxis(random: Random = Random.Default): Vec3 {
        while (true) {
            val v = Vec3(
                random.nextFloat() * 2f - 1f,
                random.nextFloat() * 2f - 1f,
                random.nextFloat() * 2f - 1f
            )
            val len = v.length()
            if (len in 0.25f..1f) return v * (1f / len)
        }
    }

    /** Off-center bounce impulse: nudge the spin axis, keep it unit length. */
    fun kickAxis(current: Vec3, random: Random): Vec3 {
        val kick = randomAxis(random)
        val mixed = Vec3(
            current.x + kick.x * AXIS_KICK,
            current.y + kick.y * AXIS_KICK,
            current.z + kick.z * AXIS_KICK
        )
        val len = mixed.length()
        return if (len < 1e-4f) kick else mixed * (1f / len)
    }
}
