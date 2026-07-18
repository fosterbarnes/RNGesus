package com.fosterbarnes.rngesus

import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Gameshow wheel spin planner. The wheel winds back slightly, launches in a
 * random direction (up or down, 50/50) through several full revolutions,
 * decelerates onto the winning slice, and (with bounce) overshoots a touch
 * before settling back.
 *
 * Slider semantics match the other screens: Speed = playback rate only,
 * Anticipation = wind-back size + extra revolutions, Bounce = overshoot/settle.
 */
internal object WheelSpinAnim {

    private const val MIN_TURNS = 3
    private const val MAX_TURNS = 5
    private const val WINDBACK_MIN_DEG = 12f
    private const val WINDBACK_MAX_DEG = 40f
    private const val WINDBACK_REF_MS = 320f
    private const val SPIN_REF_MS_BASE = 3800f
    private const val SPIN_REF_MS_PER_TURN = 480f
    private const val SETTLE_REF_MS = 420f
    /** Land somewhere inside the slice, never dead-center every time. */
    private const val LAND_FRAC_MIN = 0.2f
    private const val LAND_FRAC_MAX = 0.6f
    /** Max overshoot as a fraction of the room left in the slice past the landing point. */
    private const val OVERSHOOT_ROOM_FRAC = 0.8f

    class Plan(
        val winningIndex: Int,
        val windbackTarget: Float,
        val windbackMs: Int,
        val spinTarget: Float,
        val spinMs: Int,
        val restTarget: Float,
        val settleMs: Int
    ) {
        val totalMs: Int get() = windbackMs + spinMs + settleMs
    }

    fun plan(
        currentRotation: Float,
        winningIndex: Int,
        sliceCount: Int,
        params: AnimStorage.Params,
        random: Random = Random.Default
    ): Plan {
        val slice = 360f / sliceCount
        val landFrac = LAND_FRAC_MIN + random.nextFloat() * (LAND_FRAC_MAX - LAND_FRAC_MIN)
        // +1 = bands scroll up, -1 = bands scroll down.
        val dir = if (random.nextBoolean()) 1f else -1f

        val windDeg = (WINDBACK_MIN_DEG +
            random.nextFloat() * (WINDBACK_MAX_DEG - WINDBACK_MIN_DEG)) * params.anticipation
        val windbackTarget = currentRotation - dir * windDeg

        val baseTurns = random.nextInt(MIN_TURNS, MAX_TURNS + 1)
        val turns = (baseTurns * params.anticipation).roundToInt().coerceAtLeast(2)

        // Rest so the pointer sits at (winningIndex + landFrac) slices into the wheel:
        // rotation ≡ -(index + landFrac) * slice (mod 360), approached in [dir].
        val desired = -(winningIndex + landFrac) * slice
        val cwDelta = (((desired - windbackTarget) % 360f) + 360f) % 360f
        val travelDelta = if (dir > 0f) {
            cwDelta
        } else if (cwDelta == 0f) {
            0f
        } else {
            360f - cwDelta
        }
        val restTarget = windbackTarget + dir * (turns * 360f + travelDelta)

        // Overshoot stays within the winning slice so the settle-back reads honestly.
        val bounceT = ((params.bounce - AnimStorage.MIN) /
            (AnimStorage.MAX - AnimStorage.MIN)).coerceIn(0f, 1f)
        val room = (1f - landFrac) * slice * OVERSHOOT_ROOM_FRAC
        val overshoot = room * bounceT * (0.5f + random.nextFloat() * 0.5f)

        val speedDiv = params.speed.coerceAtLeast(AnimStorage.MIN)
        val windbackMs = if (windDeg < 1f) 0 else (WINDBACK_REF_MS / speedDiv).roundToInt()
        val spinRefMs = SPIN_REF_MS_BASE + turns * SPIN_REF_MS_PER_TURN
        val spinMs = (spinRefMs / speedDiv).roundToInt().coerceAtLeast(1)
        val settleMs = if (overshoot < 0.5f) 0 else (SETTLE_REF_MS / speedDiv).roundToInt()

        return Plan(
            winningIndex = winningIndex,
            windbackTarget = windbackTarget,
            windbackMs = windbackMs,
            spinTarget = restTarget + dir * overshoot,
            spinMs = spinMs,
            restTarget = restTarget,
            settleMs = settleMs
        )
    }
}
