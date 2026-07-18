package com.fosterbarnes.rngesus

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.random.Random

// Keeps OutcomeSlot above the number without shifting the number off gap-center.
private val OutcomeAboveResult = 80.dp

@Composable
fun RandomNumberScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val wager = rememberWagerSession()
    val busy = rememberBusyDefer()
    val playGap = rememberPlayGap()
    val history = SessionPlayHistory.number

    val focusManager = LocalFocusManager.current
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var config by remember { mutableStateOf(NumberStorage.load(context)) }
    var animParams by remember { mutableStateOf(AnimStorage.load(context, AnimStorage.NUMBER)) }
    var usedIndices by remember { mutableStateOf(linkedSetOf<Long>()) }
    var displayText by remember { mutableStateOf("—") }
    var betIsHigh by remember { mutableStateOf(true) }
    var betExactMode by remember { mutableStateOf(true) }
    var betExactValue by remember {
        mutableStateOf(quantizeNumber(config.lo, config.decimalPlaces))
    }
    var resultTopRootPx by remember { mutableFloatStateOf(0f) }

    val resultAlpha = remember { Animatable(1f) }
    val resultScale = remember { Animatable(1f) }

    fun persist(next: NumberStorage.Config) {
        if (busy.isBusy) return
        val normalized = NumberStorage.normalize(next)
        val rangeChanged =
            normalized.lo != config.lo ||
                normalized.hi != config.hi ||
                normalized.decimalPlaces != config.decimalPlaces
        val noRepeatToggled = normalized.noRepeat != config.noRepeat
        if (rangeChanged || noRepeatToggled) {
            usedIndices = linkedSetOf()
        }
        config = normalized
        NumberStorage.save(context, normalized)
        betExactValue = betExactValue.coerceIn(normalized.lo, normalized.hi).let {
            quantizeNumber(it, normalized.decimalPlaces)
        }
        if (rangeChanged) {
            wager.resetScore()
            wager.clearOutcomes()
        }
    }

    BackHandler {
        when {
            showSettings -> {
                showSettings = false
                persist(NumberStorage.load(context))
                animParams = AnimStorage.load(context, AnimStorage.NUMBER)
            }
            showHistory -> showHistory = false
            else -> onBack()
        }
    }

    if (showSettings) {
        RandomNumberSettingsScreen(onBack = {
            showSettings = false
            persist(NumberStorage.load(context))
            animParams = AnimStorage.load(context, AnimStorage.NUMBER)
        })
        return
    }
    if (showHistory) {
        PlayHistoryScreen(
            title = "Random Number History",
            entries = history.entries,
            emptyMessage = "No numbers yet",
            onBack = { showHistory = false }
        )
        return
    }

    suspend fun playResultPopIn() {
        resultAlpha.snapTo(0f)
        resultScale.snapTo(WagerAnim.SCALE_FROM)
        coroutineScope {
            launch {
                resultAlpha.animateTo(
                    1f,
                    tween(WagerAnim.FLASH_FADE_IN_MS, easing = FastOutSlowInEasing)
                )
            }
            launch {
                resultScale.animateTo(
                    WagerAnim.FLASH_SCALE_PEAK,
                    tween(WagerAnim.FLASH_SCALE_IN_MS, easing = FastOutSlowInEasing)
                )
            }
        }
        resultScale.animateTo(
            1f,
            tween(WagerAnim.BANNER_SETTLE_MS, easing = FastOutSlowInEasing)
        )
    }

    /** Fast ticks → slow crawl, then land on [finalLabel] with a soft (or bouncy) settle. */
    suspend fun playNumberRoll(
        finalValue: Double,
        finalLabel: String,
        activeConfig: NumberStorage.Config,
        params: AnimStorage.Params
    ) {
        val plan = NumberRollAnim.plan(params)
        val random = Random.Default
        resultAlpha.snapTo(1f)
        resultScale.snapTo(1f)
        for (delayMs in plan.delaysMs) {
            displayText = formatNumberWrap(
                NumberRollAnim.spinValue(activeConfig, avoid = finalValue, random = random),
                activeConfig.decimalPlaces
            )
            delay(delayMs.toLong())
        }
        displayText = finalLabel
        resultScale.snapTo(WagerAnim.FLASH_SCALE_PEAK)
        val settle = NumberRollAnim.settleTargets(params.bounce)
        if (settle.isEmpty()) {
            resultScale.animateTo(1f, tween(WagerAnim.BANNER_SETTLE_MS, easing = FastOutSlowInEasing))
        } else {
            for (target in settle) {
                resultScale.animateTo(target, tween(90, easing = FastOutSlowInEasing))
            }
        }
    }

    suspend fun runSingleGenerate(
        exactMode: Boolean,
        exactValue: Double,
        callHigh: Boolean,
        scoreSession: Boolean,
        showOutcome: Boolean,
        activeConfig: NumberStorage.Config = config,
        activeParams: AnimStorage.Params = animParams
    ): String? {
        val result = drawOne(activeConfig, usedIndices, AppRng.random) ?: run {
            displayText = "Done"
            playResultPopIn()
            return null
        }
        if (activeConfig.noRepeat) usedIndices = LinkedHashSet(usedIndices)

        val label = formatNumberWrap(result, activeConfig.decimalPlaces)
        playNumberRoll(result, label, activeConfig, activeParams)
        val resultLabel = formatNumber(result, activeConfig.decimalPlaces)
        if (scoreSession) {
            val callLabel = if (exactMode) {
                formatNumber(exactValue, activeConfig.decimalPlaces)
            } else if (callHigh) {
                "HIGH"
            } else {
                "LOW"
            }
            val won = numberBetWins(result, activeConfig, exactMode, exactValue, callHigh)
            wager.recordRound(
                won = won,
                showOutcome = showOutcome,
                resultLabel = resultLabel,
                callLabel = callLabel
            )
            history.append(resultLabel = resultLabel, callLabel = callLabel, won = won, scored = true)
        } else {
            wager.betOutcomeText = null
            history.append(resultLabel = resultLabel)
        }
        return label
    }

    fun generate() {
        // Blur first so From/To (and exact bet) commit typed values before we snapshot.
        focusManager.clearFocus()
        if (!busy.tryStart()) return
        val exactMode = betExactMode
        val exactValue = betExactValue
        val callHigh = betIsHigh
        val activeConfig = config
        val activeParams = animParams
        val flashResults = wager.betEnabled || wager.bestOfEnabled
        scope.launch {
            busy.during {
                wager.runSeriesOrSingle(
                    playRound = { score, show ->
                        runSingleGenerate(
                            exactMode,
                            exactValue,
                            callHigh,
                            score,
                            show,
                            activeConfig,
                            activeParams
                        )
                    },
                    flashResult = { text ->
                        if (flashResults) launch { wager.playFlashResult(text) }
                    }
                )
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MainBg)
            .statusBarsPadding()
            .onGloballyPositioned(playGap::onBoxPositioned)
    ) {
        PlayGapTapBox(gap = playGap, enabled = !busy.isBusy, onTap = { generate() }) {
            Box(modifier = Modifier.offset(y = -OutcomeAboveResult)) {
                OutcomeSlot(wager)
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        resultTopRootPx = coords.positionInRoot().y
                    }
                    .padding(horizontal = 24.dp, vertical = 16.dp)
            ) {
                val resultSize = when {
                    displayText.length > 22 -> 28.sp
                    displayText.length > 12 -> 36.sp
                    else -> 56.sp
                }
                MonoText(
                    text = displayText,
                    color = Purp5,
                    size = resultSize,
                    align = TextAlign.Center,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = resultAlpha.value
                            // Scale X only — Y scale collapses multi-line gap during the pop.
                            scaleX = resultScale.value
                        }
                )
                if (config.noRepeat) {
                    Spacer(modifier = Modifier.height(10.dp))
                    MonoText(
                        text = "${formatCount(usedIndices.size.toLong())} / ${formatCount(config.poolSize)}",
                        color = PurpIcon,
                        size = 14.sp
                    )
                }
            }
        }

        WagerSection(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .onGloballyPositioned(playGap::onWagerPositioned)
        ) {
            NumberBetBlock(
                betEnabled = wager.betEnabledUi,
                onBetEnabledChange = { busy.deferWager(wager) { onBetEnabledChange(it) } },
                betIsHigh = betIsHigh,
                exactMode = betExactMode,
                exactValue = betExactValue,
                config = config,
                onHighLow = {
                    betExactMode = false
                    betIsHigh = it
                },
                onExactDelta = { delta ->
                    betExactMode = true
                    betExactValue = quantizeNumber(
                        (betExactValue + delta * config.step).coerceIn(config.lo, config.hi),
                        config.decimalPlaces
                    )
                },
                onExactChange = {
                    betExactMode = true
                    betExactValue = quantizeNumber(
                        it.coerceIn(config.lo, config.hi),
                        config.decimalPlaces
                    )
                },
                betToggleEnabled = !wager.seriesRunning,
                modifier = Modifier.fillMaxWidth()
            )
            WagerSessionTail(wager, busy)
        }

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .onGloballyPositioned(playGap::onChromePositioned)
        ) {
            ScreenHeader(
                title = "Random Number",
                onBack = onBack,
                onHistory = { busy.run { showHistory = true } },
                onSettings = { busy.run { showSettings = true } }
            )
            NumberParamsBlock(
                config = config,
                interactive = !busy.isBusy,
                onConfigChange = { persist(it) },
                modifier = Modifier.padding(horizontal = X_MARGIN)
            )
        }

        SeriesResultsIfExpanded(
            wager = wager,
            playGap = playGap,
            targetTopRootPx = resultTopRootPx
        )
    }
}

@Composable
private fun RandomNumberSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var config by remember { mutableStateOf(NumberStorage.load(context)) }
    var animParams by remember { mutableStateOf(AnimStorage.load(context, AnimStorage.NUMBER)) }

    fun persist(next: NumberStorage.Config) {
        val normalized = NumberStorage.normalize(next)
        config = normalized
        NumberStorage.save(context, normalized)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MainBg)
            .statusBarsPadding()
    ) {
        ScreenHeader(title = "Random Number Settings", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = X_MARGIN)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                MonoText(text = "Decimals", color = PurpMain, size = 16.sp)
                Spacer(modifier = Modifier.weight(1f))
                IntStepper(
                    label = config.decimalPlaces.toString(),
                    onDecrement = {
                        persist(
                            config.copy(
                                decimalPlaces = (config.decimalPlaces - 1)
                                    .coerceAtLeast(NumberStorage.DECIMALS_MIN)
                            )
                        )
                    },
                    onIncrement = {
                        persist(
                            config.copy(
                                decimalPlaces = (config.decimalPlaces + 1)
                                    .coerceAtMost(NumberStorage.DECIMALS_MAX)
                            )
                        )
                    },
                    width = 152.dp
                )
            }
            Spacer(modifier = Modifier.height(28.dp))
            MonoText(text = "Animation", color = Purp5, size = 16.sp)
            Spacer(modifier = Modifier.height(12.dp))
            AnimSettingsSection(
                context = context,
                screen = AnimStorage.NUMBER,
                params = animParams,
                onParamsChange = { animParams = it }
            )
        }
    }
}

@Composable
private fun NumberParamsBlock(
    config: NumberStorage.Config,
    onConfigChange: (NumberStorage.Config) -> Unit,
    modifier: Modifier = Modifier,
    interactive: Boolean = true
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            MonoText(text = "From", color = PurpMain, size = 14.sp)
            Spacer(modifier = Modifier.width(8.dp))
            CompactRangeField(
                value = config.from,
                decimalPlaces = config.decimalPlaces,
                interactive = interactive,
                onCommit = { next ->
                    onConfigChange(config.copy(from = next, to = maxOf(config.to, next)))
                },
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            MonoText(text = "to", color = PurpMain, size = 14.sp)
            Spacer(modifier = Modifier.width(8.dp))
            CompactRangeField(
                value = config.to,
                decimalPlaces = config.decimalPlaces,
                interactive = interactive,
                onCommit = { next ->
                    onConfigChange(config.copy(from = minOf(config.from, next), to = next))
                },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        FeatureToggle(
            label = "No repeat",
            enabled = config.noRepeat,
            onEnabledChange = { onConfigChange(config.copy(noRepeat = it)) },
            interactive = interactive && config.canNoRepeat
        )
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun CompactRangeField(
    value: Double,
    decimalPlaces: Int,
    onCommit: (Double) -> Unit,
    modifier: Modifier = Modifier,
    interactive: Boolean = true
) {
    val focusManager = LocalFocusManager.current
    val step = numberStep(decimalPlaces)
    var text by remember(value, decimalPlaces) { mutableStateOf(formatNumber(value, decimalPlaces)) }

    fun commit() {
        val parsed = parseNumber(text)
        if (parsed != null) {
            val clamped = NumberStorage.clampValue(parsed, decimalPlaces)
            text = formatNumber(clamped, decimalPlaces)
            onCommit(clamped)
        } else {
            text = formatNumber(value, decimalPlaces)
        }
    }

    fun stepBy(delta: Int) {
        if (!interactive) return
        // Prefer in-progress typed text so +/- doesn't ignore an uncommitted edit.
        val base = parseNumber(text)?.let { NumberStorage.clampValue(it, decimalPlaces) } ?: value
        val next = NumberStorage.clampValue(base + delta * step, decimalPlaces)
        text = formatNumber(next, decimalPlaces)
        onCommit(next)
        focusManager.clearFocus()
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(ControlShape)
            .background(CardBg)
            .border(1.dp, Border, ControlShape)
    ) {
        MonoText(
            text = "−",
            color = Purp5,
            size = 18.sp,
            align = TextAlign.Center,
            modifier = Modifier
                .weight(1f)
                .clickable(
                    enabled = interactive,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { stepBy(-1) }
                )
                .padding(vertical = 8.dp)
        )
        NumericField(
            buffer = text,
            committed = formatNumber(value, decimalPlaces),
            onBufferChange = { text = it },
            onFocusGained = { text = formatNumber(value, decimalPlaces) },
            onCommit = { commit() },
            isAllowed = { it.isDigit() || it == '-' || it == '.' },
            // digits + grouping commas + sign + optional decimal point + decimal places
            maxLength = run {
                val digits = NumberStorage.SAFE_INTEGER.toString().length
                digits + (digits - 1) / 3 + decimalPlaces + 2
            },
            keyboardType = KeyboardType.Decimal,
            interactive = interactive,
            modifier = Modifier.weight(1.2f)
        )
        MonoText(
            text = "+",
            color = Purp5,
            size = 18.sp,
            align = TextAlign.Center,
            modifier = Modifier
                .weight(1f)
                .clickable(
                    enabled = interactive,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { stepBy(1) }
                )
                .padding(vertical = 8.dp)
        )
    }
}
