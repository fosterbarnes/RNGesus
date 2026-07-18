package com.fosterbarnes.rngesus

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private data class SliderHints(val left: String, val right: String)

private val Hints = mapOf(
    AnimStorage.Field.Speed to SliderHints("Slow", "Fast"),
    AnimStorage.Field.Anticipation to SliderHints("Less", "More"),
    AnimStorage.Field.Bounce to SliderHints("Less", "More")
)

/** The shared feel sliders. [onParamsChange] streams live drags; commits persist on release. */
@Composable
fun AnimSettingsSection(
    context: Context,
    screen: String,
    params: AnimStorage.Params,
    onParamsChange: (AnimStorage.Params) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        for (field in AnimStorage.Field.entries) {
            LabeledSlider(
                field = field,
                value = AnimStorage.get(params, field),
                onChange = { onParamsChange(AnimStorage.with(params, field, it)) },
                onCommit = { AnimStorage.set(context, screen, field, it) }
            )
            if (field != AnimStorage.Field.entries.last()) {
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun LabeledSlider(
    field: AnimStorage.Field,
    value: Float,
    onChange: (Float) -> Unit,
    onCommit: (Float) -> Unit
) {
    val hints = Hints.getValue(field)
    val percent = (value * 100f).roundToInt()
    // Commit must use the last drag sample — composition `value` can lag a frame behind.
    var latest by remember { mutableFloatStateOf(value) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ControlShape)
            .background(CardBg)
            .border(1.dp, Border, ControlShape)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MonoText(
                text = field.label,
                color = PurpMain,
                size = 16.sp,
                modifier = Modifier.weight(1f)
            )
            MonoText(text = "$percent%", color = Purp5, size = 14.sp)
        }
        Spacer(modifier = Modifier.height(4.dp))
        Slider(
            value = value,
            onValueChange = { raw ->
                val snapped = (raw * 100f).roundToInt().coerceIn(1, 200) / 100f
                latest = snapped
                onChange(snapped)
            },
            onValueChangeFinished = { onCommit(latest) },
            valueRange = field.min..field.max,
            colors = SliderDefaults.colors(
                thumbColor = Purp5,
                activeTrackColor = Purp,
                inactiveTrackColor = PurpDark
            )
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            MonoText(
                text = hints.left,
                color = PurpIcon,
                size = 12.sp,
                modifier = Modifier.weight(1f)
            )
            MonoText(text = hints.right, color = PurpIcon, size = 12.sp)
        }
    }
}
