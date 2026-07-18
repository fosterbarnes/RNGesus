package com.fosterbarnes.rngesus

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Shared with home header so the settings gear doesn't jump on navigate. */
internal val HeaderIconSize = 27.dp
internal val HeaderPadV = 16.dp
/** Same line box on home (28.sp) and inner (22.sp) titles → same header height. */
internal val HeaderTitleLineHeight = 34.sp

@Composable
fun ScreenHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onHistory: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = X_MARGIN, end = X_MARGIN, top = HeaderPadV, bottom = HeaderPadV)
    ) {
        Image(
            painter = painterResource(R.drawable.back_icon),
            contentDescription = "Back",
            colorFilter = ColorFilter.tint(Purp5),
            modifier = Modifier
                .size(HeaderIconSize)
                .clickable { onBack() }
        )
        Spacer(modifier = Modifier.size(12.dp))
        Text(
            text = title,
            color = PurpMain,
            fontSize = 22.sp,
            lineHeight = HeaderTitleLineHeight,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        if (onHistory != null) {
            Image(
                painter = painterResource(R.drawable.history_icon),
                contentDescription = "History",
                colorFilter = ColorFilter.tint(Purp5),
                modifier = Modifier
                    .size(HeaderIconSize)
                    .clickable { onHistory() }
            )
        }
        if (onHistory != null && onSettings != null) {
            Spacer(modifier = Modifier.size(12.dp))
        }
        if (onSettings != null) {
            Image(
                painter = painterResource(R.drawable.settings_icon),
                contentDescription = "Settings",
                colorFilter = ColorFilter.tint(Purp5),
                modifier = Modifier
                    .size(HeaderIconSize)
                    .clickable { onSettings() }
            )
        }
    }
}
