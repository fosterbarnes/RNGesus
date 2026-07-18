package com.fosterbarnes.rngesus

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.skydoves.colorpicker.compose.BrightnessSlider
import com.github.skydoves.colorpicker.compose.HsvColorPicker
import com.github.skydoves.colorpicker.compose.rememberColorPickerController

@Composable
fun MainSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val controller = rememberColorPickerController()
    var hexText by remember { mutableStateOf(formatThemeHex(PurpMain)) }

    fun applyBase(color: Color, syncPicker: Boolean) {
        ThemeState.setBase(context, color)
        hexText = formatThemeHex(ThemeState.palette.purpMain)
        if (syncPicker) controller.selectByColor(ThemeState.palette.purpMain, fromUser = false)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MainBg)
            .statusBarsPadding()
    ) {
        ScreenHeader(title = "Settings", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = X_MARGIN)
                .padding(bottom = 24.dp)
        ) {
            MonoText(text = "Color", color = Purp5, size = 16.sp)
            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ControlShape)
                    .background(CardBg)
                    .border(1.dp, Border, ControlShape)
                    .padding(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(PurpMain)
                            .border(1.dp, Border, RoundedCornerShape(8.dp))
                    )
                    Spacer(modifier = Modifier.size(12.dp))
                    BasicTextField(
                        value = hexText,
                        onValueChange = { raw ->
                            val filtered = raw.filter { ch ->
                                ch == '#' || ch in "0123456789abcdefABCDEF"
                            }.take(7)
                            hexText = filtered
                            parseThemeHex(filtered)?.let { applyBase(it, syncPicker = true) }
                        },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = PurpMain,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        ),
                        cursorBrush = SolidColor(Purp5),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Characters,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { focusManager.clearFocus() }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 8.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                HsvColorPicker(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    controller = controller,
                    initialColor = PurpMain,
                    onColorChanged = { envelope ->
                        if (envelope.fromUser) {
                            applyBase(envelope.color, syncPicker = false)
                        }
                    }
                )

                Spacer(modifier = Modifier.height(12.dp))

                BrightnessSlider(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp),
                    controller = controller
                )

                Spacer(modifier = Modifier.height(14.dp))

                MonoText(
                    text = "Reset to default",
                    color = Purp5,
                    size = 14.sp,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clickable {
                            ThemeState.reset(context)
                            hexText = formatThemeHex(ThemeBaseDefault)
                            controller.selectByColor(ThemeBaseDefault, fromUser = false)
                        }
                        .padding(vertical = 6.dp, horizontal = 8.dp)
                )
            }
        }
    }
}
