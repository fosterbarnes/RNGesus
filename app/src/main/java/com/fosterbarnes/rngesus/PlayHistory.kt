package com.fosterbarnes.rngesus

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** One completed play for the in-memory history page (clears on process death). */
data class PlayHistoryEntry(
    val round: Int,
    val resultLabel: String,
    val callLabel: String? = null,
    /** When [scored]: true=W, false=L, null=TIE. Ignored when not scored. */
    val won: Boolean? = null,
    val scored: Boolean = false
)

/** Session-scoped history log — survives leaving a screen; clears when the process dies. */
class PlayHistoryLog {
    var entries by mutableStateOf<List<PlayHistoryEntry>>(emptyList())
        private set

    fun append(
        resultLabel: String,
        callLabel: String? = null,
        won: Boolean? = null,
        scored: Boolean = false
    ) {
        val round = (entries.lastOrNull()?.round ?: 0) + 1
        val next = entries + PlayHistoryEntry(
            round = round,
            resultLabel = resultLabel,
            callLabel = callLabel,
            won = won,
            scored = scored
        )
        entries = if (next.size <= MAX_ENTRIES) next else next.takeLast(MAX_ENTRIES)
    }

    companion object {
        const val MAX_ENTRIES = 100
    }
}

/** Per-game history for the current app process. */
object SessionPlayHistory {
    val coin = PlayHistoryLog()
    val dice = PlayHistoryLog()
    val number = PlayHistoryLog()
    val wheel = PlayHistoryLog()
}

@Composable
fun PlayHistoryScreen(
    title: String,
    entries: List<PlayHistoryEntry>,
    emptyMessage: String,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MainBg)
            .statusBarsPadding()
    ) {
        ScreenHeader(title = title, onBack = onBack)
        if (entries.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = X_MARGIN)
            ) {
                MonoText(text = emptyMessage, color = PurpIcon, size = 14.sp)
            }
        } else {
            PlayHistoryTable(
                entries = entries,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = X_MARGIN)
                    .padding(bottom = 16.dp)
            )
        }
    }
}

@Composable
private fun PlayHistoryTable(
    entries: List<PlayHistoryEntry>,
    modifier: Modifier = Modifier
) {
    val shape = ControlShape
    Box(
        modifier = modifier
            .clip(shape)
            .background(CardBg)
            .border(1.dp, Border, shape)
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            Spacer(modifier = Modifier.width(28.dp))
            HistoryColRule()
            Spacer(modifier = Modifier.weight(1f))
            HistoryColRule()
            Spacer(modifier = Modifier.weight(1f))
            HistoryColRule()
            Spacer(modifier = Modifier.width(28.dp))
        }
        Column(modifier = Modifier.fillMaxSize()) {
            Spacer(modifier = Modifier.height(8.dp))
            HistoryRow(
                colRound = "",
                colBet = "Bet",
                colOutcome = "Result",
                colWinLoss = "",
                color = PurpIcon,
                size = 12.sp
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
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                items(entries, key = { it.round }) { entry ->
                    val (wl, color) = historyOutcome(entry)
                    HistoryRow(
                        colRound = entry.round.toString(),
                        colBet = entry.callLabel.orEmpty(),
                        colOutcome = entry.resultLabel,
                        colWinLoss = wl,
                        color = color,
                        size = 14.sp
                    )
                }
            }
        }
    }
}

private fun historyOutcome(entry: PlayHistoryEntry): Pair<String, Color> {
    if (!entry.scored) return "" to PurpMain
    return when (entry.won) {
        true -> "W" to Purp5
        false -> "L" to PurpMain
        null -> "T" to PurpIcon
    }
}

@Composable
private fun HistoryRow(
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
private fun HistoryColRule() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .fillMaxHeight()
            .background(Border)
    )
}
