package com.fosterbarnes.rngesus

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun WheelSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var animParams by remember { mutableStateOf(AnimStorage.load(context, AnimStorage.WHEEL)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MainBg)
            .statusBarsPadding()
    ) {
        ScreenHeader(title = "Wheel Settings", onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = X_MARGIN)
        ) {
            MonoText(text = "Animation", color = Purp5, size = 16.sp)
            Spacer(modifier = Modifier.height(12.dp))
            AnimSettingsSection(
                context = context,
                screen = AnimStorage.WHEEL,
                params = animParams,
                onParamsChange = { animParams = it }
            )
        }
    }
}
