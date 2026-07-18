package com.fosterbarnes.rngesus

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private val OutcomeNudgeUp = 48.dp

@Composable
fun CoinFlipScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val wager = rememberWagerSession()
    val busy = rememberBusyDefer()
    val playGap = rememberPlayGap()
    val history = SessionPlayHistory.coin

    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var facesVersion by remember { mutableIntStateOf(0) }
    var animParams by remember { mutableStateOf(AnimStorage.load(context, AnimStorage.COIN)) }
    val rotation = remember { Animatable(0f) }
    val jump = remember { Animatable(0f) }
    var betIsHeads by remember { mutableStateOf(true) }
    var jumpHeightPx by remember {
        mutableFloatStateOf(with(density) { CoinFlipAnim.MAX_JUMP_HEIGHT_DP.dp.toPx() })
    }
    var flipPlan by remember { mutableStateOf<CoinFlipAnim.Plan?>(null) }
    var coinTopRootPx by remember { mutableFloatStateOf(0f) }
    val (headsBitmap, tailsBitmap) = rememberCoinFaceBitmaps(facesVersion)

    BackHandler {
        when {
            showSettings -> {
                showSettings = false
                facesVersion++
                animParams = AnimStorage.load(context, AnimStorage.COIN)
            }
            showHistory -> showHistory = false
            else -> onBack()
        }
    }

    if (showSettings) {
        CoinFlipSettingsScreen(onBack = {
            showSettings = false
            facesVersion++
            animParams = AnimStorage.load(context, AnimStorage.COIN)
        })
        return
    }
    if (showHistory) {
        PlayHistoryScreen(
            title = "Coin Flip History",
            entries = history.entries,
            emptyMessage = "No flips yet",
            onBack = { showHistory = false }
        )
        return
    }

    suspend fun runSingleFlip(callHeads: Boolean, scoreSession: Boolean, showOutcome: Boolean): String {
        val plan = CoinFlipAnim.plan(
            currentRotation = rotation.value,
            params = animParams,
            random = AppRng.random
        )
        flipPlan = plan
        jumpHeightPx = with(density) { plan.jumpHeightDp.dp.toPx() }

        coroutineScope {
            launch {
                rotation.animateTo(
                    targetValue = plan.rotSteps.last().rotation,
                    animationSpec = keyframes {
                        durationMillis = plan.totalMs
                        for (step in plan.rotSteps) {
                            step.rotation at step.atMs using LinearEasing
                        }
                    }
                )
            }
            jump.snapTo(0f)
            jump.animateTo(1f, tween(plan.totalMs, easing = LinearEasing))
        }

        val label = if (plan.isHeads) "Heads" else "Tails"
        val callLabel = if (callHeads) "Heads" else "Tails"
        val won = plan.isHeads == callHeads
        if (scoreSession) {
            wager.recordRound(won, showOutcome, resultLabel = label, callLabel = callLabel)
            history.append(resultLabel = label, callLabel = callLabel, won = won, scored = true)
        } else {
            wager.betOutcomeText = null
            history.append(resultLabel = label)
        }
        return label
    }

    fun flip() {
        if (!busy.tryStart()) return
        val callHeads = betIsHeads
        scope.launch {
            busy.during {
                try {
                    wager.runSeriesOrSingle(
                        playRound = { score, show -> runSingleFlip(callHeads, score, show) },
                        flashResult = { text -> launch { wager.playFlashResult(text) } }
                    )
                } finally {
                    flipPlan = null
                    jump.snapTo(0f)
                }
            }
        }
    }

    val jumpT = jump.value
    val activePlan = flipPlan

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MainBg)
            .statusBarsPadding()
            .onGloballyPositioned(playGap::onBoxPositioned)
    ) {
        PlayGapTapBox(gap = playGap, enabled = !busy.isBusy, onTap = { flip() }) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(modifier = Modifier.offset(y = -OutcomeNudgeUp)) {
                    OutcomeSlot(wager)
                }
                Box(
                    modifier = Modifier.onGloballyPositioned { coords ->
                        coinTopRootPx = coords.positionInRoot().y
                    }
                ) {
                    Coin(
                        rotationDegrees = rotation.value,
                        zRotationDegrees = activePlan
                            ?.let { CoinFlipAnim.wobbleZDegrees(jumpT, it.wobble) } ?: 0f,
                        jumpFraction = activePlan?.heightFraction(jumpT) ?: 0f,
                        maxJumpHeightPx = jumpHeightPx,
                        headsBitmap = headsBitmap,
                        tailsBitmap = tailsBitmap,
                        onClick = { flip() }
                    )
                }
            }
        }

        WagerSection(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .onGloballyPositioned(playGap::onWagerPositioned)
        ) {
            BetRow(
                leftLabel = "Heads",
                rightLabel = "Tails",
                betLeft = betIsHeads,
                onBetSideChange = { betIsHeads = it },
                betEnabled = wager.betEnabledUi,
                onBetEnabledChange = { busy.deferWager(wager) { onBetEnabledChange(it) } },
                betToggleEnabled = !wager.seriesRunning,
                modifier = Modifier.fillMaxWidth()
            )
            WagerSessionTail(wager, busy)
        }
        ScreenHeader(
            title = "Flip a Coin",
            onBack = onBack,
            onHistory = { busy.run { showHistory = true } },
            onSettings = { busy.run { showSettings = true } },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .onGloballyPositioned(playGap::onChromePositioned)
        )

        SeriesResultsIfExpanded(
            wager = wager,
            playGap = playGap,
            targetTopRootPx = coinTopRootPx
        )
    }
}
