package com.fosterbarnes.rngesus

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private val OutcomeNudgeUp = 24.dp
private val WheelControlWidth = 180.dp
private const val FLASH_MAX_CHARS = 12

/** Decelerating gameshow tail: fast launch, long slow ride onto the result. */
private val SpinEasing = CubicBezierEasing(0.12f, 0f, 0.08f, 1f)

private fun shortLabel(text: String): String =
    if (text.length <= FLASH_MAX_CHARS) text else text.take(FLASH_MAX_CHARS - 1) + "…"

private data class WheelField(val id: Long, val text: String)

@Composable
fun SpinWheelScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val wager = rememberWagerSession()
    val busy = rememberBusyDefer()
    val playGap = rememberPlayGap()
    val history = SessionPlayHistory.wheel

    val saved = remember { WheelStorage.load(context) }
    var entries by remember { mutableStateOf(saved.entries) }
    var removedIndices by remember { mutableStateOf(saved.removedIndices) }
    var autoRemove by remember { mutableStateOf(saved.autoRemove) }

    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(saved.entries.size < WheelStorage.MIN_ENTRIES) }
    var animParams by remember { mutableStateOf(AnimStorage.load(context, AnimStorage.WHEEL)) }
    val rotation = remember { Animatable(0f) }
    var betIndex by remember { mutableIntStateOf(0) }
    var wheelTopRootPx by remember { mutableFloatStateOf(0f) }

    val activeEntries = remember(entries, removedIndices) {
        entries.filterIndexed { i, _ -> i !in removedIndices }
    }

    fun persist() {
        WheelStorage.save(context, WheelStorage.State(entries, removedIndices, autoRemove))
    }

    BackHandler {
        when {
            showSettings -> {
                showSettings = false
                animParams = AnimStorage.load(context, AnimStorage.WHEEL)
            }
            showHistory -> showHistory = false
            editing -> {
                if (entries.size >= WheelStorage.MIN_ENTRIES) editing = false
                else onBack()
            }
            else -> onBack()
        }
    }

    if (showSettings) {
        WheelSettingsScreen(onBack = {
            showSettings = false
            animParams = AnimStorage.load(context, AnimStorage.WHEEL)
        })
        return
    }
    if (showHistory) {
        PlayHistoryScreen(
            title = "Wheel History",
            entries = history.entries,
            emptyMessage = "No spins yet",
            onBack = { showHistory = false }
        )
        return
    }
    if (editing) {
        WheelEntriesEditor(
            initial = entries,
            canCancel = entries.size >= WheelStorage.MIN_ENTRIES,
            onCancel = { editing = false },
            onBack = onBack,
            onDone = { confirmed ->
                entries = confirmed
                removedIndices = emptySet()
                betIndex = 0
                persist()
                wager.resetScore()
                wager.clearOutcomes()
                editing = false
            }
        )
        return
    }

    suspend fun runSingleSpin(
        callOriginalIndex: Int?,
        scoreSession: Boolean,
        showOutcome: Boolean
    ): String? {
        val originals = entries.indices.filter { it !in removedIndices }
        if (originals.size < WheelStorage.MIN_ENTRIES) return null
        // Called option was removed mid-series (auto-remove) — abort best-of cleanly.
        if (scoreSession && callOriginalIndex != null && callOriginalIndex in removedIndices) {
            return null
        }
        val active = originals.map { entries[it] }
        val winningIndex = AppRng.random.nextInt(active.size)
        val winningOriginal = originals[winningIndex]
        val plan = WheelSpinAnim.plan(
            currentRotation = rotation.value,
            winningIndex = winningIndex,
            sliceCount = active.size,
            params = animParams,
            random = AppRng.random
        )
        if (plan.windbackMs > 0) {
            rotation.animateTo(
                plan.windbackTarget,
                tween(plan.windbackMs, easing = FastOutSlowInEasing)
            )
        }
        rotation.animateTo(plan.spinTarget, tween(plan.spinMs, easing = SpinEasing))
        if (plan.settleMs > 0) {
            rotation.animateTo(
                plan.restTarget,
                tween(plan.settleMs, easing = FastOutSlowInEasing)
            )
        }
        // Keep rotation bounded so long sessions never lose float precision.
        rotation.snapTo(((rotation.value % 360f) + 360f) % 360f)

        val result = active[winningIndex]
        val resultShort = shortLabel(result)
        if (autoRemove) {
            removedIndices = removedIndices + winningOriginal
            betIndex = 0
            persist()
        }
        if (scoreSession && callOriginalIndex != null) {
            val callLabel = shortLabel(entries[callOriginalIndex])
            val won = winningOriginal == callOriginalIndex
            wager.recordRound(
                won = won,
                showOutcome = showOutcome,
                resultLabel = resultShort,
                callLabel = callLabel
            )
            history.append(
                resultLabel = resultShort,
                callLabel = callLabel,
                won = won,
                scored = true
            )
        } else {
            wager.betOutcomeText = null
            history.append(resultLabel = resultShort)
        }
        return resultShort
    }

    fun spin() {
        if (activeEntries.size < WheelStorage.MIN_ENTRIES) return
        if (!busy.tryStart()) return
        val originals = entries.indices.filter { it !in removedIndices }
        val callOriginalIndex = originals.getOrNull(
            betIndex.coerceIn(originals.indices)
        )
        scope.launch {
            busy.during {
                wager.runSeriesOrSingle(
                    playRound = { score, show -> runSingleSpin(callOriginalIndex, score, show) },
                    flashResult = { text -> launch { wager.playFlashResult(text) } }
                )
            }
        }
    }

    val safeBetIndex = if (activeEntries.isEmpty()) 0 else betIndex.coerceIn(activeEntries.indices)
    val canSpin = activeEntries.size >= WheelStorage.MIN_ENTRIES

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MainBg)
            .statusBarsPadding()
            .onGloballyPositioned(playGap::onBoxPositioned)
    ) {
        PlayGapTapBox(gap = playGap, enabled = !busy.isBusy && canSpin, onTap = { spin() }) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(modifier = Modifier.offset(y = -OutcomeNudgeUp)) {
                    OutcomeSlot(wager)
                }
                Box(
                    modifier = Modifier.onGloballyPositioned { coords ->
                        wheelTopRootPx = coords.positionInRoot().y
                    }
                ) {
                    Wheel(
                        entries = activeEntries,
                        rotationDeg = rotation.value,
                        onClick = { if (!busy.isBusy && canSpin) spin() }
                    )
                }
                if (!canSpin) {
                    Spacer(modifier = Modifier.height(12.dp))
                    MonoText(
                        text = "Not enough options left. Restore results to spin.",
                        color = PurpIcon,
                        size = 13.sp,
                        align = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = X_MARGIN)
                    )
                }
            }
        }

        WagerSection(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .onGloballyPositioned(playGap::onWagerPositioned)
        ) {
            WheelBetBlock(
                betEnabled = wager.betEnabledUi,
                onBetEnabledChange = { busy.deferWager(wager) { onBetEnabledChange(it) } },
                entries = activeEntries,
                betIndex = safeBetIndex,
                onBetIndexDelta = { delta ->
                    if (activeEntries.isNotEmpty()) {
                        betIndex = (safeBetIndex + delta).mod(activeEntries.size)
                    }
                },
                betToggleEnabled = !wager.seriesRunning,
                controlsEnabled = !busy.isBusy,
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
                title = "Spin the Wheel",
                onBack = onBack,
                onHistory = { busy.run { showHistory = true } },
                onSettings = { busy.run { showSettings = true } }
            )
            WheelChromeRow(
                optionCount = activeEntries.size,
                autoRemove = autoRemove,
                hasRemoved = removedIndices.isNotEmpty(),
                interactive = !busy.isBusy,
                onEdit = { busy.run { editing = true } },
                onAutoRemoveChange = {
                    busy.run {
                        autoRemove = it
                        persist()
                    }
                },
                onRestore = {
                    busy.run {
                        removedIndices = emptySet()
                        persist()
                    }
                },
                modifier = Modifier.padding(horizontal = X_MARGIN)
            )
        }

        SeriesResultsIfExpanded(
            wager = wager,
            playGap = playGap,
            targetTopRootPx = wheelTopRootPx
        )
    }
}

@Composable
private fun WheelChromeRow(
    optionCount: Int,
    autoRemove: Boolean,
    hasRemoved: Boolean,
    interactive: Boolean,
    onEdit: () -> Unit,
    onAutoRemoveChange: (Boolean) -> Unit,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            MonoText(text = "$optionCount options", color = PurpMain, size = 14.sp)
            Spacer(modifier = Modifier.weight(1f))
            if (hasRemoved) {
                WheelChip(label = "Restore", onClick = onRestore, interactive = interactive)
                Spacer(modifier = Modifier.width(8.dp))
            }
            WheelChip(label = "Edit", onClick = onEdit, interactive = interactive)
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            FeatureToggle(
                label = "Remove results",
                enabled = autoRemove,
                onEnabledChange = onAutoRemoveChange,
                interactive = interactive
            )
        }
    }
}

@Composable
private fun WheelChip(
    label: String,
    onClick: () -> Unit,
    interactive: Boolean = true
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(ControlShape)
            .background(CardBg)
            .border(1.dp, Border, ControlShape)
            .clickable(
                enabled = interactive,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        MonoText(text = label, color = Purp5, size = 14.sp)
    }
}

@Composable
private fun WheelBetBlock(
    betEnabled: Boolean,
    onBetEnabledChange: (Boolean) -> Unit,
    entries: List<String>,
    betIndex: Int,
    onBetIndexDelta: (Int) -> Unit,
    modifier: Modifier = Modifier,
    betToggleEnabled: Boolean = true,
    controlsEnabled: Boolean = true
) {
    val borderColor by animateColorAsState(
        targetValue = if (betEnabled) Purp5 else Border,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "wheelBetBorder"
    )
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        FeatureToggle(
            label = "Bet",
            enabled = betEnabled,
            onEnabledChange = onBetEnabledChange,
            interactive = betToggleEnabled
        )
        Spacer(modifier = Modifier.weight(1f))
        IntStepper(
            label = entries.getOrNull(betIndex)?.let { shortLabel(it) } ?: "-",
            onDecrement = { onBetIndexDelta(-1) },
            onIncrement = { onBetIndexDelta(1) },
            width = WheelControlWidth,
            borderColor = borderColor,
            centerWeight = 2.4f,
            interactive = controlsEnabled
        )
    }
}

@Composable
private fun WheelEntriesEditor(
    initial: List<String>,
    canCancel: Boolean,
    onCancel: () -> Unit,
    onBack: () -> Unit,
    onDone: (List<String>) -> Unit
) {
    var nextId by remember { mutableLongStateOf(initial.size.toLong()) }
    val fields = remember {
        val seed = if (initial.isEmpty()) listOf("", "") else initial
        seed.mapIndexed { i, text -> WheelField(i.toLong(), text) }.toMutableStateList()
    }
    val confirmed = fields.map { it.text.trim() }.filter { it.isNotBlank() }
    val canConfirm = confirmed.size >= WheelStorage.MIN_ENTRIES

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MainBg)
            .statusBarsPadding()
    ) {
        ScreenHeader(
            title = "Wheel Options",
            onBack = { if (canCancel) onCancel() else onBack() }
        )
        MonoText(
            text = "Add ${WheelStorage.MIN_ENTRIES}-${WheelStorage.MAX_ENTRIES} options for the wheel",
            color = PurpIcon,
            size = 13.sp,
            modifier = Modifier.padding(horizontal = X_MARGIN)
        )
        Spacer(modifier = Modifier.height(12.dp))
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = X_MARGIN)
        ) {
            items(
                count = fields.size,
                key = { fields[it].id }
            ) { index ->
                val field = fields[index]
                WheelEntryRow(
                    index = index,
                    value = field.text,
                    onValueChange = { fields[index] = field.copy(text = WheelStorage.clampLabel(it)) },
                    canRemove = fields.size > WheelStorage.MIN_ENTRIES,
                    onRemove = { fields.removeAt(index) }
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            item {
                if (fields.size < WheelStorage.MAX_ENTRIES) {
                    WheelChip(
                        label = "+ Add option",
                        onClick = {
                            fields.add(WheelField(nextId, ""))
                            nextId++
                        }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = X_MARGIN, vertical = 12.dp)
        ) {
            WheelChip(
                label = "Clear all",
                onClick = {
                    fields.clear()
                    fields.add(WheelField(nextId++, ""))
                    fields.add(WheelField(nextId++, ""))
                }
            )
            Spacer(modifier = Modifier.weight(1f))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(ControlShape)
                    .background(if (canConfirm) PurpDark else CardBg)
                    .border(1.dp, if (canConfirm) Purp5 else Border, ControlShape)
                    .clickable(
                        enabled = canConfirm,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onDone(confirmed.map(WheelStorage::clampLabel).take(WheelStorage.MAX_ENTRIES)) }
                    )
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                MonoText(
                    text = "Done",
                    color = if (canConfirm) Purp5 else PurpIcon,
                    size = 16.sp
                )
            }
        }
    }
}

@Composable
private fun WheelEntryRow(
    index: Int,
    value: String,
    onValueChange: (String) -> Unit,
    canRemove: Boolean,
    onRemove: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.width(28.dp)) {
            MonoText(text = "${index + 1}", color = PurpIcon, size = 14.sp)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .clip(ControlShape)
                .background(CardBg)
                .border(1.dp, Border, ControlShape)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = PurpMain,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                ),
                cursorBrush = SolidColor(Purp5),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (canRemove) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(ControlShape)
                    .background(CardBg)
                    .border(1.dp, Border, ControlShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onRemove
                    )
            ) {
                MonoText(text = "×", color = PurpMain, size = 16.sp)
            }
        }
    }
}
