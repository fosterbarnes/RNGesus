package com.fosterbarnes.rngesus

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private const val PRESET_DIE_LOW = 6
private const val PRESET_DIE_HIGH = 20
private val DieControlWidth = 112.dp
private val DieSegmentWidth = 56.dp
/** Empty canvas above the visible cube; used so the results table centers on the die face. */
private val DieFaceTopInset = 24.dp
/** Banner sits low in the gap above the die; nudge YOU WIN/LOSE up without moving the die/table. */
private val OutcomeNudgeUp = 65.dp

/** true/false win, null = TIE (odd sides, middle face, HIGH/LOW only). */
private fun dieBetOutcome(
    result: Int,
    sides: Int,
    exactMode: Boolean,
    exactValue: Int,
    betIsHigh: Boolean
): Boolean? = when {
    exactMode -> result == exactValue
    sides % 2 == 1 && result == (sides + 1) / 2 -> null
    else -> (result > sides / 2) == betIsHigh
}

@Composable
fun DiceRollScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val wager = rememberWagerSession()
    val busy = rememberBusyDefer()
    val playGap = rememberPlayGap()
    val history = SessionPlayHistory.dice

    val saved = remember { DiceStorage.load(context) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var animParams by remember { mutableStateOf(AnimStorage.load(context, AnimStorage.DICE)) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var sides by remember { mutableIntStateOf(saved.sides) }
    var shapeSeed by remember { mutableIntStateOf(saved.shapeSeed) }
    val mesh = remember(sides, shapeSeed) { dieMesh(sides, shapeSeed) }
    var baseOrientation by remember(sides, shapeSeed) {
        mutableStateOf(orientationFor(mesh, sides))
    }
    var rollPlan by remember { mutableStateOf<DiceRollAnim.Plan?>(null) }
    val progress = remember { Animatable(0f) }
    var betIsHigh by remember { mutableStateOf(true) }
    var betExactMode by remember { mutableStateOf(true) }
    var betExactValue by remember { mutableIntStateOf(1) }
    var jumpHeightPx by remember {
        mutableFloatStateOf(with(density) { DiceRollAnim.THROW_HEIGHT_MAX_DP.dp.toPx() })
    }
    var dieTopRootPx by remember { mutableFloatStateOf(0f) }

    fun persistDie(nextSides: Int, nextSeed: Int) {
        sides = nextSides
        shapeSeed = nextSeed
        DiceStorage.save(context, DiceStorage.State(nextSides, nextSeed))
    }

    suspend fun runSingleRoll(
        exactMode: Boolean,
        exactValue: Int,
        callHigh: Boolean,
        scoreSession: Boolean,
        showOutcome: Boolean
    ): String {
        val plan = DiceRollAnim.plan(
            base = baseOrientation,
            mesh = mesh,
            params = animParams,
            random = AppRng.random
        )
        jumpHeightPx = with(density) { plan.jumpHeightDp.dp.toPx() }
        rollPlan = plan
        progress.snapTo(0f)
        progress.animateTo(1f, tween(plan.totalMs, easing = LinearEasing))
        baseOrientation = plan.finalOrientation
        rollPlan = null
        progress.snapTo(0f)
        val label = plan.resultValue.toString()
        if (scoreSession) {
            val callLabel = if (exactMode) exactValue.toString() else if (callHigh) "HIGH" else "LOW"
            val won = dieBetOutcome(plan.resultValue, sides, exactMode, exactValue, callHigh)
            wager.recordRound(
                won = won,
                showOutcome = showOutcome,
                resultLabel = label,
                callLabel = callLabel
            )
            history.append(resultLabel = label, callLabel = callLabel, won = won, scored = true)
        } else {
            wager.betOutcomeText = null
            history.append(resultLabel = label)
        }
        return label
    }

    fun roll() {
        if (!busy.tryStart()) return
        val callHigh = betIsHigh
        val exactMode = betExactMode
        val exactValue = betExactValue
        scope.launch {
            busy.during {
                try {
                    wager.runSeriesOrSingle(
                        playRound = { score, show ->
                            runSingleRoll(exactMode, exactValue, callHigh, score, show)
                        },
                        flashResult = { text -> launch { wager.playFlashResult(text) } }
                    )
                } finally {
                    rollPlan = null
                    progress.snapTo(0f)
                }
            }
        }
    }

    fun resetSession() {
        wager.resetScore()
        wager.clearOutcomes()
    }

    BackHandler {
        when {
            showSettings -> {
                showSettings = false
                animParams = AnimStorage.load(context, AnimStorage.DICE)
            }
            showHistory -> showHistory = false
            else -> onBack()
        }
    }

    if (showSettings) {
        DiceSettingsScreen(onBack = {
            showSettings = false
            animParams = AnimStorage.load(context, AnimStorage.DICE)
        })
        return
    }
    if (showHistory) {
        PlayHistoryScreen(
            title = "Dice History",
            entries = history.entries,
            emptyMessage = "No rolls yet",
            onBack = { showHistory = false }
        )
        return
    }

    val plan = rollPlan
    val t = progress.value
    val orientation = plan?.orientationAt(t) ?: baseOrientation
    val jumpFraction = plan?.heightFraction(t) ?: 0f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MainBg)
            .statusBarsPadding()
            .onGloballyPositioned(playGap::onBoxPositioned)
    ) {
        PlayGapTapBox(gap = playGap, enabled = !busy.isBusy, onTap = { roll() }) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(modifier = Modifier.offset(y = -OutcomeNudgeUp)) {
                    OutcomeSlot(wager)
                }
                Box(
                    modifier = Modifier.onGloballyPositioned { coords ->
                        dieTopRootPx = coords.positionInRoot().y
                    }
                ) {
                    Die(
                        mesh = mesh,
                        orientation = orientation,
                        jumpFraction = jumpFraction,
                        maxJumpHeightPx = jumpHeightPx,
                        onClick = { roll() }
                    )
                }
            }
        }

        WagerSection(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .onGloballyPositioned(playGap::onWagerPositioned)
        ) {
            DiceBetBlock(
                betEnabled = wager.betEnabledUi,
                onBetEnabledChange = { busy.deferWager(wager) { onBetEnabledChange(it) } },
                betIsHigh = betIsHigh,
                exactMode = betExactMode,
                exactValue = betExactValue,
                onHighLow = {
                    betExactMode = false
                    betIsHigh = it
                },
                onExactDelta = { delta ->
                    betExactMode = true
                    betExactValue = (betExactValue + delta).coerceIn(1, sides)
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
                title = "Roll the Dice",
                onBack = onBack,
                onHistory = { busy.run { showHistory = true } },
                onSettings = { busy.run { showSettings = true } }
            )
            DieTypeRow(
                sides = sides,
                interactive = !busy.isBusy,
                onSidesChange = {
                    val next = it.coerceIn(MIN_DIE_SIDES, MAX_DIE_SIDES)
                    persistDie(next, 0)
                    betExactValue = betExactValue.coerceIn(1, next)
                    resetSession()
                },
                onRandomizeShape = {
                    val seed = AppRng.random.nextInt().let { if (it == 0) 1 else it }
                    persistDie(sides, seed)
                    resetSession()
                },
                modifier = Modifier.padding(horizontal = X_MARGIN)
            )
        }

        SeriesResultsIfExpanded(
            wager = wager,
            playGap = playGap,
            targetTopRootPx = dieTopRootPx,
            extraHeight = DieFaceTopInset
        )
    }
}

@Composable
private fun DieTypeRow(
    sides: Int,
    onSidesChange: (Int) -> Unit,
    onRandomizeShape: () -> Unit,
    modifier: Modifier = Modifier,
    interactive: Boolean = true
) {
    var customSelected by remember {
        mutableStateOf(sides != PRESET_DIE_LOW && sides != PRESET_DIE_HIGH)
    }
    val shuffleShape = RoundedCornerShape(8.dp)

    Box(modifier = modifier.fillMaxWidth()) {
        SlidingSegmented(
            leftLabel = "D$PRESET_DIE_LOW",
            rightLabel = "D$PRESET_DIE_HIGH",
            leftSelected = sides != PRESET_DIE_HIGH,
            highlight = !customSelected,
            emphasize = !customSelected,
            segmentWidth = DieSegmentWidth,
            onSelectLeft = {
                customSelected = false
                onSidesChange(PRESET_DIE_LOW)
            },
            onSelectRight = {
                customSelected = false
                onSidesChange(PRESET_DIE_HIGH)
            },
            interactive = interactive,
            modifier = Modifier.align(Alignment.CenterStart)
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.Center)
                .size(36.dp)
                .clip(shuffleShape)
                .background(CardBg)
                .border(1.dp, if (customSelected) Purp5 else Border, shuffleShape)
                .clickable(enabled = interactive) {
                    customSelected = true
                    onRandomizeShape()
                }
        ) {
            Image(
                painter = painterResource(R.drawable.shuffle_icon),
                contentDescription = "Randomize shape",
                colorFilter = ColorFilter.tint(if (customSelected) Purp5 else PurpIcon),
                modifier = Modifier.size(18.dp)
            )
        }
        Box(modifier = Modifier.align(Alignment.CenterEnd)) {
            DieCustomStepper(
                sides = sides,
                selected = customSelected,
                interactive = interactive,
                onSelect = { customSelected = true },
                onSidesChange = {
                    customSelected = true
                    onSidesChange(it.coerceIn(MIN_DIE_SIDES, MAX_DIE_SIDES))
                }
            )
        }
    }
}

@Composable
private fun DieCustomStepper(
    sides: Int,
    selected: Boolean,
    onSelect: () -> Unit,
    onSidesChange: (Int) -> Unit,
    interactive: Boolean = true
) {
    val focusManager = LocalFocusManager.current
    var text by remember { mutableStateOf(sides.toString()) }
    val borderColor by animateColorAsState(
        targetValue = if (selected) Purp5 else Border,
        animationSpec = tween(220),
        label = "dieCustomBorder"
    )

    fun commitText() {
        val parsed = text.toIntOrNull()
        if (parsed != null) {
            val clamped = parsed.coerceIn(MIN_DIE_SIDES, MAX_DIE_SIDES)
            text = clamped.toString()
            onSidesChange(clamped)
        } else {
            text = sides.toString()
        }
    }

    fun step(delta: Int) {
        if (!interactive) return
        val next = (sides + delta).coerceIn(MIN_DIE_SIDES, MAX_DIE_SIDES)
        text = next.toString()
        onSelect()
        onSidesChange(next)
        focusManager.clearFocus()
    }

    IntStepper(
        label = sides.toString(),
        onDecrement = { step(-1) },
        onIncrement = { step(1) },
        width = DieControlWidth,
        borderColor = borderColor,
        centerWeight = 1.2f,
        interactive = interactive,
        center = {
            NumericField(
                buffer = text,
                committed = sides.toString(),
                onBufferChange = { raw ->
                    onSelect()
                    text = raw
                    raw.toIntOrNull()?.let { n ->
                        if (n in MIN_DIE_SIDES..MAX_DIE_SIDES) onSidesChange(n)
                    }
                },
                onFocusGained = {
                    onSelect()
                    text = sides.toString()
                },
                onCommit = { commitText() },
                isAllowed = { it.isDigit() },
                keyboardType = KeyboardType.Number,
                interactive = interactive,
                maxLength = 2,
                onTap = onSelect
            )
        }
    )
}
