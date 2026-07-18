package com.fosterbarnes.rngesus

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max
import kotlin.math.roundToInt

internal const val MIN_BEST_OF = 3
internal const val MAX_BEST_OF = 25
internal const val SERIES_ROUND_GAP_MS = 180L
internal const val RESULTS_GAP_MIN_PX = 8f
internal val X_MARGIN = 12.dp
internal val ResultsTableMargin = 20.dp
internal val ControlShape = RoundedCornerShape(10.dp)

private val SegmentWidth = 76.dp
private val ScoreGap = 28.dp
private val OutcomeSlotWidth = 280.dp
private val OutcomeSlotHeight = 96.dp
private val SlideSpec = tween<Float>(220, easing = FastOutSlowInEasing)
private val ColorSpec = tween<Color>(220, easing = FastOutSlowInEasing)

internal fun winsNeeded(bestOf: Int) = bestOf / 2 + 1

internal fun snapOddBestOf(value: Int): Int {
    val clamped = value.coerceIn(MIN_BEST_OF, MAX_BEST_OF)
    return if (clamped % 2 == 0) (clamped + 1).coerceAtMost(MAX_BEST_OF) else clamped
}

/** Root positions for the play gap between top chrome and the wager strip. */
class PlayGapState {
    var boxTopRootPx by mutableFloatStateOf(0f)
    var boxBottomRootPx by mutableFloatStateOf(0f)
    var topChromeBottomRootPx by mutableFloatStateOf(0f)
    var wagerTopRootPx by mutableFloatStateOf(0f)

    val gapTopPadPx: Float get() = max(0f, topChromeBottomRootPx - boxTopRootPx)
    val gapBottomPadPx: Float get() = max(0f, boxBottomRootPx - wagerTopRootPx)

    fun onBoxPositioned(coords: LayoutCoordinates) {
        boxTopRootPx = coords.positionInRoot().y
        boxBottomRootPx = coords.positionInRoot().y + coords.size.height
    }

    fun onChromePositioned(coords: LayoutCoordinates) {
        topChromeBottomRootPx = coords.positionInRoot().y + coords.size.height
    }

    fun onWagerPositioned(coords: LayoutCoordinates) {
        wagerTopRootPx = coords.positionInRoot().y
    }
}

@Composable
fun rememberPlayGap(): PlayGapState = remember { PlayGapState() }

@Composable
internal fun PlayGapTapBox(
    gap: PlayGapState,
    enabled: Boolean,
    onTap: () -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(
                top = with(density) { gap.gapTopPadPx.toDp() },
                bottom = with(density) { gap.gapBottomPadPx.toDp() }
            )
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    // Commit any in-progress text edit before flip/roll/generate.
                    focusManager.clearFocus()
                    onTap()
                }
            ),
        content = content
    )
}

@Composable
internal fun BoxScope.SeriesResultsOverlay(
    rounds: List<SeriesRound>,
    onHide: () -> Unit,
    gapTopPadPx: Float,
    resultsGapPx: Float,
    extraHeight: Dp = 0.dp
) {
    val density = LocalDensity.current
    val tableHeight = with(density) { resultsGapPx.toDp() } + extraHeight - ResultsTableMargin * 2
    SeriesResultsTable(
        rounds = rounds,
        onHide = onHide,
        modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .padding(horizontal = X_MARGIN)
            .padding(top = with(density) { gapTopPadPx.toDp() } + ResultsTableMargin)
            .height(tableHeight.coerceAtLeast(0.dp))
    )
}

/** Shared gap measure + overlay so coin/dice/number/wheel stay in sync. */
@Composable
internal fun BoxScope.SeriesResultsIfExpanded(
    wager: WagerSession,
    playGap: PlayGapState,
    targetTopRootPx: Float,
    extraHeight: Dp = 0.dp
) {
    val resultsGapPx = max(0f, targetTopRootPx - playGap.topChromeBottomRootPx)
    if (
        wager.seriesResultsExpanded &&
        wager.seriesRounds.isNotEmpty() &&
        resultsGapPx > RESULTS_GAP_MIN_PX
    ) {
        SeriesResultsOverlay(
            rounds = wager.seriesRounds,
            onHide = wager::toggleSeriesResults,
            gapTopPadPx = playGap.gapTopPadPx,
            resultsGapPx = resultsGapPx,
            extraHeight = extraHeight
        )
    }
}

@Composable
internal fun WagerSessionTail(wager: WagerSession, busy: BusyDefer) {
    Spacer(modifier = Modifier.size(12.dp))
    BestOfRow(
        count = wager.bestOfCountUi,
        onCountDelta = { delta ->
            busy.deferWager(wager) { onBestOfCountChange(bestOfCountUi + delta) }
        },
        enabled = wager.bestOfEnabledUi,
        onEnabledChange = { busy.deferWager(wager) { onBestOfEnabledChange(it) } },
        controlsEnabled = !wager.seriesRunning,
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(modifier = Modifier.size(12.dp))
    SessionScoreRow(
        wins = wager.sessionWins,
        losses = wager.sessionLosses,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
internal fun WagerSection(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(WagerBg)
            .drawWithContent {
                drawContent()
                val stroke = 1.dp.toPx()
                drawLine(
                    color = Border,
                    start = Offset(0f, stroke / 2f),
                    end = Offset(size.width, stroke / 2f),
                    strokeWidth = stroke
                )
            }
            .navigationBarsPadding()
            .padding(start = X_MARGIN, end = X_MARGIN, top = 12.dp, bottom = 12.dp)
    ) {
        MonoText(
            text = "Wager",
            color = Purp5,
            size = 18.sp,
            align = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp)
        )
        content()
    }
}

@Composable
internal fun MonoText(
    text: String,
    color: Color,
    size: TextUnit,
    modifier: Modifier = Modifier,
    align: TextAlign? = null,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE
) {
    Text(
        text = text,
        color = color,
        fontSize = size,
        // Default lineHeight ≈ fontSize, so wrapped bold mono lines overlap.
        lineHeight = size * 1.3f,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
        textAlign = align,
        softWrap = softWrap,
        maxLines = maxLines,
        overflow = TextOverflow.Clip,
        modifier = modifier
    )
}

@Composable
internal fun OutcomeSlot(wager: WagerSession) {
    val seriesWon = wager.seriesBannerWin
    val outcome = wager.betOutcomeText
    val flash = wager.flashResultText
    val expanded = wager.seriesResultsExpanded
    val canToggleResults = seriesWon != null && wager.seriesRounds.isNotEmpty() && !expanded
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(width = OutcomeSlotWidth, height = OutcomeSlotHeight)
            .then(
                if (canToggleResults) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = wager::toggleSeriesResults
                    )
                } else {
                    Modifier
                }
            )
    ) {
        when {
            // Keep slot size while expanded so the die does not jump; table overlays this area.
            expanded && seriesWon != null -> Unit
            seriesWon != null -> SeriesResultBanner(
                won = seriesWon,
                bestOf = wager.bestOfCount,
                alpha = wager.seriesBannerAlpha.value,
                scale = wager.seriesBannerScale.value,
                resultsHint = if (wager.seriesRounds.isEmpty()) null else "Tap to show results"
            )
            // Per-roll flash wins over single-bet YOU WIN/LOSE so the number always shows.
            flash != null -> MonoText(
                text = flash,
                color = PurpMain,
                size = 34.sp,
                modifier = Modifier.graphicsLayer {
                    alpha = wager.flashAlpha.value
                    scaleX = wager.flashScale.value
                    scaleY = wager.flashScale.value
                }
            )
            outcome != null -> MonoText(text = outcome, color = Purp5, size = 18.sp)
        }
    }
}

@Composable
private fun SeriesResultBanner(
    won: Boolean,
    bestOf: Int,
    alpha: Float,
    scale: Float,
    resultsHint: String?
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.graphicsLayer {
            this.alpha = alpha
            scaleX = scale
            scaleY = scale
        }
    ) {
        MonoText(text = "Best of $bestOf", color = PurpIcon, size = 14.sp)
        Spacer(modifier = Modifier.size(4.dp))
        MonoText(
            text = if (won) "YOU WIN" else "YOU LOSE",
            color = if (won) Purp5 else PurpMain,
            size = 34.sp
        )
        if (resultsHint != null) {
            Spacer(modifier = Modifier.size(2.dp))
            MonoText(text = resultsHint, color = PurpIcon, size = 12.sp)
        }
    }
}

@Composable
internal fun SeriesResultsTable(
    rounds: List<SeriesRound>,
    onHide: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = ControlShape
    fun Modifier.hideOnTap(): Modifier = pointerInput(onHide) {
        detectTapGestures(onTap = { onHide() })
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(shape)
            .background(CardBg)
            .border(1.dp, Border, shape)
    ) {
        // Vertical rules: full height, aligned to column gutters.
        Row(modifier = Modifier.fillMaxSize()) {
            Spacer(modifier = Modifier.width(28.dp))
            SeriesColRule()
            Spacer(modifier = Modifier.weight(1f))
            SeriesColRule()
            Spacer(modifier = Modifier.weight(1f))
            SeriesColRule()
            Spacer(modifier = Modifier.width(28.dp))
        }
        Column(modifier = Modifier.fillMaxSize()) {
            Spacer(modifier = Modifier.height(8.dp))
            SeriesResultsRow(
                colRound = "",
                colBet = "Bet",
                colOutcome = "Result",
                colWinLoss = "",
                color = PurpIcon,
                size = 12.sp,
                modifier = Modifier.hideOnTap()
            )
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Border)
            )
            Spacer(modifier = Modifier.height(4.dp))
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .hideOnTap(),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                items(rounds, key = { it.round }) { round ->
                    val (wl, color) = when (round.won) {
                        true -> "W" to Purp5
                        false -> "L" to PurpMain
                        null -> "T" to PurpIcon
                    }
                    SeriesResultsRow(
                        colRound = round.round.toString(),
                        colBet = round.callLabel,
                        colOutcome = round.resultLabel,
                        colWinLoss = wl,
                        color = color,
                        size = 14.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun SeriesResultsRow(
    colRound: String,
    colBet: String,
    colOutcome: String,
    colWinLoss: String,
    color: Color,
    size: TextUnit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.width(28.dp)
        ) {
            MonoText(text = colRound, color = color, size = size, align = TextAlign.Center)
        }
        Spacer(modifier = Modifier.width(1.dp))
        MonoText(
            text = colBet,
            color = color,
            size = size,
            align = TextAlign.Start,
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp)
        )
        Spacer(modifier = Modifier.width(1.dp))
        MonoText(
            text = colOutcome,
            color = color,
            size = size,
            align = TextAlign.Start,
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp)
        )
        Spacer(modifier = Modifier.width(1.dp))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.width(28.dp)
        ) {
            MonoText(text = colWinLoss, color = color, size = size, align = TextAlign.Center)
        }
    }
}

@Composable
private fun SeriesColRule() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .fillMaxHeight()
            .background(Border)
    )
}

@Composable
internal fun BestOfRow(
    count: Int,
    onCountDelta: (Int) -> Unit,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    controlsEnabled: Boolean = true
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        FeatureToggle(
            label = "Best of",
            enabled = enabled,
            onEnabledChange = onEnabledChange,
            interactive = controlsEnabled
        )
        Spacer(modifier = Modifier.weight(1f))
        IntStepper(
            label = count.toString(),
            onDecrement = { onCountDelta(-2) },
            onIncrement = { onCountDelta(2) },
            interactive = controlsEnabled
        )
    }
}

@Composable
internal fun FeatureToggle(
    label: String,
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    interactive: Boolean = true
) {
    val focusManager = LocalFocusManager.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
            checked = enabled,
            onCheckedChange = {
                focusManager.clearFocus()
                onEnabledChange(it)
            },
            enabled = interactive,
            colors = CheckboxDefaults.colors(
                checkedColor = Purp,
                uncheckedColor = Purp5,
                checkmarkColor = Purp5
            )
        )
        MonoText(text = label, color = PurpMain, size = 16.sp)
    }
}

@Composable
internal fun IntStepper(
    label: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    width: Dp = 152.dp,
    borderColor: Color = Border,
    centerWeight: Float = 1f,
    center: (@Composable () -> Unit)? = null,
    interactive: Boolean = true
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .width(width)
            .clip(ControlShape)
            .background(CardBg)
            .border(1.dp, borderColor, ControlShape)
    ) {
        StepButton(label = "−", onClick = onDecrement, interactive = interactive)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.weight(centerWeight)
        ) {
            if (center != null) center()
            else MonoText(text = label, color = PurpMain, size = 14.sp, align = TextAlign.Center)
        }
        StepButton(label = "+", onClick = onIncrement, interactive = interactive)
    }
}

@Composable
private fun RowScope.StepButton(
    label: String,
    onClick: () -> Unit,
    interactive: Boolean
) {
    MonoText(
        text = label,
        color = Purp5,
        size = 18.sp,
        align = TextAlign.Center,
        modifier = Modifier
            .weight(1f)
            .clickable(
                enabled = interactive,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 8.dp)
    )
}

/**
 * Shared numeric entry field. Uses [TextFieldValue] so the caret survives character
 * filtering and mid-string edits (the plain String field drops/jumps the cursor).
 * The parent owns [buffer] (so steppers can read/write the in-progress text); this
 * composable owns focus + selection and commits once on blur or IME Done.
 */
@Composable
internal fun NumericField(
    buffer: String,
    committed: String,
    onBufferChange: (String) -> Unit,
    onFocusGained: () -> Unit,
    onCommit: () -> Unit,
    isAllowed: (Char) -> Boolean,
    keyboardType: KeyboardType,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    maxLength: Int? = null,
    onTap: (() -> Unit)? = null
) {
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    var selection by remember { mutableStateOf(TextRange.Zero) }

    val fieldValue = if (focused) {
        TextFieldValue(
            text = buffer,
            selection = TextRange(
                selection.start.coerceIn(0, buffer.length),
                selection.end.coerceIn(0, buffer.length)
            )
        )
    } else {
        TextFieldValue(committed)
    }

    BasicTextField(
        value = fieldValue,
        onValueChange = { new ->
            if (!interactive) return@BasicTextField
            var filtered = new.text.filter(isAllowed)
            if (maxLength != null && filtered.length > maxLength) filtered = filtered.take(maxLength)
            val dropped = new.text.length - filtered.length
            selection = TextRange(
                (new.selection.start - dropped).coerceIn(0, filtered.length),
                (new.selection.end - dropped).coerceIn(0, filtered.length)
            )
            onBufferChange(filtered)
        },
        singleLine = true,
        enabled = interactive,
        textStyle = TextStyle(
            color = PurpMain,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            textAlign = TextAlign.Center
        ),
        cursorBrush = SolidColor(Purp5),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .onFocusChanged { state ->
                if (!interactive) return@onFocusChanged
                if (state.isFocused) {
                    if (!focused) {
                        focused = true
                        onFocusGained()
                        // Select the whole value on focus so a keystroke replaces it.
                        selection = TextRange(0, committed.length)
                    }
                } else if (focused) {
                    focused = false
                    onCommit()
                }
            }
            .then(
                if (onTap != null) {
                    Modifier.clickable(
                        enabled = interactive,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onTap
                    )
                } else Modifier
            ),
        decorationBox = { inner ->
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) { inner() }
        }
    )
}

@Composable
internal fun BetRow(
    leftLabel: String,
    rightLabel: String,
    betLeft: Boolean,
    onBetSideChange: (Boolean) -> Unit,
    betEnabled: Boolean,
    onBetEnabledChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    betToggleEnabled: Boolean = true,
    controlsEnabled: Boolean = true
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        FeatureToggle(
            label = "Bet",
            enabled = betEnabled,
            onEnabledChange = onBetEnabledChange,
            interactive = betToggleEnabled
        )
        Spacer(modifier = Modifier.weight(1f))
        SlidingSegmented(
            leftLabel = leftLabel,
            rightLabel = rightLabel,
            leftSelected = betLeft,
            highlight = betEnabled,
            emphasize = false,
            segmentWidth = SegmentWidth,
            onSelectLeft = { onBetSideChange(true) },
            onSelectRight = { onBetSideChange(false) },
            interactive = controlsEnabled
        )
    }
}

@Composable
internal fun DiceBetBlock(
    betEnabled: Boolean,
    onBetEnabledChange: (Boolean) -> Unit,
    betIsHigh: Boolean,
    exactMode: Boolean,
    exactValue: Int,
    onHighLow: (high: Boolean) -> Unit,
    onExactDelta: (Int) -> Unit,
    modifier: Modifier = Modifier,
    betToggleEnabled: Boolean = true,
    controlsEnabled: Boolean = true
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        FeatureToggle(
            label = "Bet",
            enabled = betEnabled,
            onEnabledChange = onBetEnabledChange,
            interactive = betToggleEnabled
        )
        Spacer(modifier = Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            val highLowActive = betEnabled && !exactMode
            val exactActive = betEnabled && exactMode
            val borderColor by animateColorAsState(
                targetValue = if (exactActive) Purp5 else Border,
                animationSpec = ColorSpec,
                label = "exactFaceBorder"
            )
            IntStepper(
                label = exactValue.toString(),
                onDecrement = { onExactDelta(-1) },
                onIncrement = { onExactDelta(1) },
                borderColor = borderColor,
                interactive = controlsEnabled
            )
            Spacer(modifier = Modifier.size(8.dp))
            SlidingSegmented(
                leftLabel = "High",
                rightLabel = "Low",
                leftSelected = betIsHigh,
                highlight = highLowActive,
                emphasize = highLowActive,
                segmentWidth = SegmentWidth,
                onSelectLeft = { onHighLow(true) },
                onSelectRight = { onHighLow(false) },
                interactive = controlsEnabled
            )
        }
    }
}

@Composable
internal fun NumberBetBlock(
    betEnabled: Boolean,
    onBetEnabledChange: (Boolean) -> Unit,
    betIsHigh: Boolean,
    exactMode: Boolean,
    exactValue: Double,
    config: NumberStorage.Config,
    onHighLow: (high: Boolean) -> Unit,
    onExactDelta: (Int) -> Unit,
    onExactChange: (Double) -> Unit,
    modifier: Modifier = Modifier,
    betToggleEnabled: Boolean = true
) {
    val focusManager = LocalFocusManager.current
    val places = config.decimalPlaces
    var text by remember(places) { mutableStateOf(formatNumber(exactValue, places)) }
    val highLowActive = betEnabled && !exactMode
    val exactActive = betEnabled && exactMode
    val borderColor by animateColorAsState(
        targetValue = if (exactActive) Purp5 else Border,
        animationSpec = ColorSpec,
        label = "numberExactBorder"
    )

    fun commitText() {
        val parsed = parseNumber(text)
        if (parsed != null) {
            val clamped = quantizeNumber(parsed.coerceIn(config.lo, config.hi), places)
            text = formatNumber(clamped, places)
            onExactChange(clamped)
        } else {
            text = formatNumber(exactValue, places)
        }
    }

    fun stepExact(delta: Int) {
        focusManager.clearFocus()
        onExactDelta(delta)
    }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        FeatureToggle(
            label = "Bet",
            enabled = betEnabled,
            onEnabledChange = onBetEnabledChange,
            interactive = betToggleEnabled
        )
        Spacer(modifier = Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            IntStepper(
                label = formatNumber(exactValue, places),
                onDecrement = { stepExact(-1) },
                onIncrement = { stepExact(1) },
                borderColor = borderColor,
                centerWeight = 1.2f,
                center = {
                    NumericField(
                        buffer = text,
                        committed = formatNumber(exactValue, places),
                        onBufferChange = { raw ->
                            text = raw
                            parseNumber(raw)?.let { n ->
                                if (n in config.lo..config.hi) onExactChange(quantizeNumber(n, places))
                            }
                        },
                        onFocusGained = { text = formatNumber(exactValue, places) },
                        onCommit = { commitText() },
                        isAllowed = { it.isDigit() || it == '-' || it == '.' },
                        keyboardType = KeyboardType.Decimal
                    )
                }
            )
            Spacer(modifier = Modifier.size(8.dp))
            SlidingSegmented(
                leftLabel = "High",
                rightLabel = "Low",
                leftSelected = betIsHigh,
                highlight = highLowActive,
                emphasize = highLowActive,
                segmentWidth = SegmentWidth,
                onSelectLeft = {
                    focusManager.clearFocus()
                    onHighLow(true)
                },
                onSelectRight = {
                    focusManager.clearFocus()
                    onHighLow(false)
                }
            )
        }
    }
}

@Composable
internal fun SessionScoreRow(
    wins: Int,
    losses: Int,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier.fillMaxWidth()
    ) {
        MonoText(text = "W: $wins", color = PurpMain, size = 16.sp)
        Spacer(modifier = Modifier.size(ScoreGap))
        MonoText(text = "L: $losses", color = PurpMain, size = 16.sp)
    }
}

@Composable
internal fun SlidingSegmented(
    leftLabel: String,
    rightLabel: String,
    leftSelected: Boolean,
    highlight: Boolean,
    emphasize: Boolean,
    segmentWidth: Dp,
    onSelectLeft: () -> Unit,
    onSelectRight: () -> Unit,
    modifier: Modifier = Modifier,
    interactive: Boolean = true
) {
    val density = LocalDensity.current
    var widthPx by remember { mutableIntStateOf(0) }
    var heightPx by remember { mutableIntStateOf(0) }
    val progress by animateFloatAsState(
        targetValue = if (leftSelected) 0f else 1f,
        animationSpec = SlideSpec,
        label = "segmentSlide"
    )
    val borderColor by animateColorAsState(
        targetValue = if (emphasize) Purp5 else Border,
        animationSpec = ColorSpec,
        label = "segmentBorder"
    )

    Box(
        modifier = modifier
            .clip(ControlShape)
            .background(CardBg)
            .border(1.dp, borderColor, ControlShape)
    ) {
        if (highlight && widthPx > 0 && heightPx > 0) {
            val segmentWidthPx = widthPx / 2f
            Box(
                modifier = Modifier
                    .offset { IntOffset((progress * segmentWidthPx).roundToInt(), 0) }
                    .size(
                        width = with(density) { segmentWidthPx.toDp() },
                        height = with(density) { heightPx.toDp() }
                    )
                    .background(PurpDark)
            )
        }

        Row(
            modifier = Modifier.onSizeChanged {
                widthPx = it.width
                heightPx = it.height
            }
        ) {
            SegmentLabel(
                label = leftLabel,
                selected = highlight && leftSelected,
                width = segmentWidth,
                onClick = onSelectLeft,
                interactive = interactive
            )
            SegmentLabel(
                label = rightLabel,
                selected = highlight && !leftSelected,
                width = segmentWidth,
                onClick = onSelectRight,
                interactive = interactive
            )
        }
    }
}

@Composable
private fun SegmentLabel(
    label: String,
    selected: Boolean,
    width: Dp,
    onClick: () -> Unit,
    interactive: Boolean = true
) {
    val textColor by animateColorAsState(
        targetValue = if (selected) Purp5 else PurpIcon,
        animationSpec = ColorSpec,
        label = "segmentColor"
    )
    MonoText(
        text = label,
        color = textColor,
        size = 14.sp,
        align = TextAlign.Center,
        modifier = Modifier
            .width(width)
            .clickable(
                enabled = interactive,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 8.dp)
    )
}
