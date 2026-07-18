package com.fosterbarnes.rngesus

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class SeriesRound(
    val round: Int,
    val resultLabel: String,
    val callLabel: String,
    /** true=W, false=L, null=TIE (no score credit). */
    val won: Boolean?
)

internal object WagerAnim {
    const val SCALE_FROM = 0.72f
    const val FLASH_SCALE_PEAK = 1.08f
    const val BANNER_SCALE_PEAK = 1.14f
    const val FLASH_FADE_IN_MS = 220
    const val FLASH_SCALE_IN_MS = 320
    const val FLASH_HOLD_BET_ON_MS = 220L
    const val FLASH_HOLD_BET_OFF_MS = 720L
    const val FLASH_FADE_OUT_MS = 280
    const val FLASH_SHRINK_OUT_MS = 320
    const val BANNER_FADE_IN_MS = 160
    const val BANNER_SCALE_IN_MS = 220
    const val BANNER_SETTLE_MS = 140
}

/** Shared best-of / bet session state for coin and dice screens. */
class WagerSession {
    /** Committed values — used by the in-progress flip/roll/series. */
    var betEnabled by mutableStateOf(false)
        private set
    var bestOfEnabled by mutableStateOf(false)
        private set
    var bestOfCount by mutableIntStateOf(5)
        private set

    /** What the controls show; may lead committed state while an action runs. */
    var betEnabledUi by mutableStateOf(false)
        private set
    var bestOfEnabledUi by mutableStateOf(false)
        private set
    var bestOfCountUi by mutableIntStateOf(5)
        private set

    var sessionWins by mutableIntStateOf(0)
    var sessionLosses by mutableIntStateOf(0)
    var betOutcomeText by mutableStateOf<String?>(null)
    var seriesBannerWin by mutableStateOf<Boolean?>(null)
    var seriesRounds by mutableStateOf<List<SeriesRound>>(emptyList())
    var seriesResultsExpanded by mutableStateOf(false)
    /** True while a best-of series is mid-run (lock Best-of controls). */
    var seriesRunning by mutableStateOf(false)
        private set
    /** Per-round result shown in the YOU WIN slot (best-of); independent of the next roll. */
    var flashResultText by mutableStateOf<String?>(null)
    val seriesBannerAlpha = Animatable(0f)
    val seriesBannerScale = Animatable(1f)
    val flashAlpha = Animatable(0f)
    val flashScale = Animatable(1f)
    private var flashGeneration = 0

    fun resetScore() {
        sessionWins = 0
        sessionLosses = 0
    }

    fun clearOutcomes() {
        betOutcomeText = null
        seriesBannerWin = null
        seriesRounds = emptyList()
        seriesResultsExpanded = false
        clearFlash()
    }

    /** Updates control visuals; commit with [applyWagerUi] (via [BusyDefer.deferWager] when busy). */
    fun onBestOfCountChange(value: Int) {
        bestOfCountUi = snapOddBestOf(value)
    }

    fun onBestOfEnabledChange(enabled: Boolean) {
        bestOfEnabledUi = enabled
        if (enabled) betEnabledUi = true
    }

    fun onBetEnabledChange(enabled: Boolean) {
        if (seriesRunning && !enabled) return
        betEnabledUi = enabled
        if (!enabled) bestOfEnabledUi = false
    }

    /** Pushes UI wager choices into committed state + side effects. */
    fun applyWagerUi() {
        val prevBet = betEnabled
        val prevBest = bestOfEnabled
        val prevCount = bestOfCount
        betEnabled = betEnabledUi
        bestOfEnabled = bestOfEnabledUi
        bestOfCount = bestOfCountUi
        when {
            bestOfEnabled != prevBest -> {
                resetScore()
                clearOutcomes()
            }
            !betEnabled && prevBet -> {
                resetScore()
                clearOutcomes()
            }
            bestOfCount != prevCount && bestOfEnabled -> resetScore()
        }
    }

    fun recordRound(
        won: Boolean?,
        showOutcome: Boolean,
        resultLabel: String? = null,
        callLabel: String? = null
    ) {
        when (won) {
            true -> sessionWins++
            false -> sessionLosses++
            null -> Unit
        }
        betOutcomeText = when {
            !showOutcome -> null
            won == true -> "YOU WIN"
            won == false -> "YOU LOSE"
            else -> "TIE"
        }
        if (bestOfEnabled && resultLabel != null && callLabel != null) {
            seriesRounds = seriesRounds + SeriesRound(
                round = seriesRounds.size + 1,
                resultLabel = resultLabel,
                callLabel = callLabel,
                won = won
            )
        }
    }

    fun toggleSeriesResults() {
        if (seriesBannerWin == null || seriesRounds.isEmpty()) return
        seriesResultsExpanded = !seriesResultsExpanded
    }

    fun clearFlash() {
        flashGeneration++
        flashResultText = null
    }

    /**
     * Individual result in the YOU WIN slot: grow (slower than banner, no settle) + fade in,
     * hold, then fade out. Bet off: longer hold, and shrink while fading.
     * Safe to launch without awaiting — next roll is not blocked.
     */
    suspend fun playFlashResult(text: String) {
        val gen = ++flashGeneration
        val betOff = !betEnabled
        flashResultText = text
        flashAlpha.stop()
        flashScale.stop()
        playPopIn(
            alpha = flashAlpha,
            scale = flashScale,
            peakScale = WagerAnim.FLASH_SCALE_PEAK,
            fadeInMs = WagerAnim.FLASH_FADE_IN_MS,
            scaleInMs = WagerAnim.FLASH_SCALE_IN_MS
        )
        if (gen != flashGeneration) return
        delay(if (betOff) WagerAnim.FLASH_HOLD_BET_OFF_MS else WagerAnim.FLASH_HOLD_BET_ON_MS)
        if (gen != flashGeneration) return
        if (betOff) {
            coroutineScope {
                launch {
                    flashAlpha.animateTo(
                        0f,
                        tween(WagerAnim.FLASH_SHRINK_OUT_MS, easing = FastOutSlowInEasing)
                    )
                }
                launch {
                    flashScale.animateTo(
                        WagerAnim.SCALE_FROM,
                        tween(WagerAnim.FLASH_SHRINK_OUT_MS, easing = FastOutSlowInEasing)
                    )
                }
            }
        } else {
            flashAlpha.animateTo(
                0f,
                tween(WagerAnim.FLASH_FADE_OUT_MS, easing = FastOutSlowInEasing)
            )
        }
        if (gen == flashGeneration) flashResultText = null
    }

    suspend fun playSeriesBanner(won: Boolean) {
        clearFlash()
        flashAlpha.stop()
        flashScale.stop()
        seriesBannerWin = won
        playPopIn(
            alpha = seriesBannerAlpha,
            scale = seriesBannerScale,
            peakScale = WagerAnim.BANNER_SCALE_PEAK,
            fadeInMs = WagerAnim.BANNER_FADE_IN_MS,
            scaleInMs = WagerAnim.BANNER_SCALE_IN_MS,
            settleToOneMs = WagerAnim.BANNER_SETTLE_MS
        )
    }

    /**
     * Runs a best-of series or a single round.
     * [playRound] returns the per-round result label to flash in the outcome slot (null = no flash;
     * null during best-of also aborts the series, e.g. exhausted no-repeat pool).
     * [flashResult] should launch [playFlashResult] without awaiting so rolls are not gated on fade-out.
     * [playRound] receives (scoreSession, showPerRoundOutcome); it should call [recordRound] when scoring.
     */
    suspend fun runSeriesOrSingle(
        playRound: suspend (scoreSession: Boolean, showPerRoundOutcome: Boolean) -> String?,
        flashResult: (String) -> Unit
    ) {
        clearOutcomes()
        if (bestOfEnabled) {
            seriesRunning = true
            try {
                val seriesLength = bestOfCount
                val needed = winsNeeded(seriesLength)
                resetScore()
                while (sessionWins < needed && sessionLosses < needed) {
                    val flash = playRound(true, false) ?: break
                    flashResult(flash)
                    if (sessionWins < needed && sessionLosses < needed) {
                        delay(SERIES_ROUND_GAP_MS)
                    }
                }
                if (sessionWins > 0 || sessionLosses > 0) {
                    playSeriesBanner(won = sessionWins >= needed)
                }
            } finally {
                seriesRunning = false
            }
        } else {
            val wagerActive = betEnabled
            val flash = playRound(wagerActive, wagerActive)
            if (flash != null) flashResult(flash)
        }
    }

    private suspend fun playPopIn(
        alpha: Animatable<Float, AnimationVector1D>,
        scale: Animatable<Float, AnimationVector1D>,
        peakScale: Float,
        fadeInMs: Int,
        scaleInMs: Int,
        settleToOneMs: Int? = null
    ) {
        alpha.snapTo(0f)
        scale.snapTo(WagerAnim.SCALE_FROM)
        coroutineScope {
            launch {
                alpha.animateTo(1f, tween(fadeInMs, easing = FastOutSlowInEasing))
            }
            launch {
                scale.animateTo(peakScale, tween(scaleInMs, easing = FastOutSlowInEasing))
            }
        }
        if (settleToOneMs != null) {
            scale.animateTo(1f, tween(settleToOneMs, easing = FastOutSlowInEasing))
        }
    }
}

/**
 * Queues work while an action (flip/roll/generate) is running.
 * Use for deferred commits after optimistic UI updates.
 */
class BusyDefer {
    var isBusy by mutableStateOf(false)
        private set
    private val pending = ArrayDeque<() -> Unit>()

    /** Sets busy immediately so a second tap cannot race past [isBusy] before [during]. */
    fun tryStart(): Boolean {
        if (isBusy) return false
        isBusy = true
        return true
    }

    fun run(block: () -> Unit) {
        if (!isBusy) {
            block()
            return
        }
        // Coalesce duplicate commits (e.g. repeated applyWagerUi)
        if (pending.any { it === block }) return
        pending.addLast(block)
    }

    /** Update UI now; [commit] runs immediately when idle, otherwise after [during] finishes. */
    fun optimistic(update: () -> Unit, commit: () -> Unit) {
        update()
        run(commit)
    }

    fun deferWager(wager: WagerSession, update: WagerSession.() -> Unit) =
        optimistic({ wager.update() }, wager::applyWagerUi)

    /** Assumes [tryStart] already set busy; clears busy and drains pending when done. */
    suspend fun during(block: suspend () -> Unit) {
        try {
            block()
        } finally {
            isBusy = false
            while (pending.isNotEmpty()) {
                pending.removeFirst().invoke()
            }
        }
    }
}

@Composable
fun rememberWagerSession(): WagerSession = remember { WagerSession() }

@Composable
fun rememberBusyDefer(): BusyDefer = remember { BusyDefer() }
