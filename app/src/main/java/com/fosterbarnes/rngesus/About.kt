package com.fosterbarnes.rngesus

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val DonateThumbShape = RoundedCornerShape(12.dp)
private val DonateThumbSize = 72.dp

private const val VENMO_URL = "https://venmo.com/u/Foster-Barnes"
private const val CASHAPP_URL = "https://cash.app/\$fosterTbarnes"
private const val COFFEE_URL = "https://buymeacoffee.com/fosterbarnes"
private const val GITHUB_URL = "https://github.com/fosterbarnes"
private const val YOUTUBE_URL = "https://www.youtube.com/@fosterbarnes-theresa/featured"
private const val TWITCH_URL = "https://www.twitch.tv/fosterbarnes"
private const val PRIVACY_URL =
    "https://github.com/fosterbarnes/RNGesus/blob/main/PRIVACY.md"
private const val SOURCE_URL = "https://github.com/fosterbarnes/RNGesus"

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current

    fun openUrl(url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "Couldn't open link", Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MainBg)
            .statusBarsPadding()
    ) {
        ScreenHeader(title = "About", onBack = onBack)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = X_MARGIN)
                .padding(bottom = 24.dp)
        ) {
            MonoText(text = "RNGesus", color = Purp5, size = 16.sp)
            Spacer(modifier = Modifier.height(8.dp))
            MonoText(
                text = "Made with love for wheres_joel",
                color = PurpMain,
                size = 14.sp
            )

            Spacer(modifier = Modifier.height(20.dp))
            MonoText(text = "Monetization", color = Purp5, size = 16.sp)
            Spacer(modifier = Modifier.height(8.dp))
            MonoText(
                text = "This app is completely free and open source. No ads. If you wish to donate, do so on one of the platforms below:",
                color = PurpMain,
                size = 14.sp
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)
            ) {
                DonateLink(
                    label = "Venmo",
                    iconRes = R.drawable.venmo,
                    onClick = { openUrl(VENMO_URL) },
                    labelCentered = true
                )
                DonateLink(
                    label = "CashApp",
                    iconRes = R.drawable.cashapp,
                    onClick = { openUrl(CASHAPP_URL) }
                )
                DonateLink(
                    label = "BuyMeACoffee",
                    iconRes = R.drawable.coffee,
                    onClick = { openUrl(COFFEE_URL) }
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
            MonoText(text = "About Me", color = Purp5, size = 16.sp)
            Spacer(modifier = Modifier.height(20.dp))
            MonoText(
                text = "~Hi~\nI make apps, music, and stream on Twitch. \n-fosterbarnes",
                color = PurpMain,
                size = 14.sp
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)
            ) {
                SocialLink(
                    label = "GitHub",
                    iconRes = R.drawable.github,
                    onClick = { openUrl(GITHUB_URL) }
                )
                SocialLink(
                    label = "YouTube",
                    iconRes = R.drawable.youtube,
                    onClick = { openUrl(YOUTUBE_URL) }
                )
                SocialLink(
                    label = "Twitch",
                    iconRes = R.drawable.twitch,
                    onClick = { openUrl(TWITCH_URL) }
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
            MonoText(text = "Legal Stuff", color = Purp5, size = 16.sp)
            Spacer(modifier = Modifier.height(8.dp))
            MonoText(
                text = "Copyright © 2026 Foster Barnes.\n\nThis app is free and open source under the MIT license. Source code is available at $SOURCE_URL",
                color = PurpMain,
                size = 14.sp
            )
            Spacer(modifier = Modifier.height(12.dp))
            MonoText(
                text = "Privacy policy",
                color = Purp5,
                size = 14.sp,
                modifier = Modifier.clickable { openUrl(PRIVACY_URL) }
            )

            Spacer(modifier = Modifier.height(20.dp))
            MonoText(text = "Open source", color = Purp5, size = 16.sp)
            Spacer(modifier = Modifier.height(8.dp))
            MonoText(
                text = "RNGesus — MIT\n" +
                    "colorpicker-compose (skydoves) — Apache-2.0\n" +
                    "AndroidX / Jetpack Compose — Apache-2.0\n\n" +
                    "Full license texts ship with those dependencies and on GitHub.",
                color = PurpMain,
                size = 14.sp
            )
        }
    }
}

@Composable
private fun SocialLink(
    label: String,
    iconRes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(DonateThumbSize)
            .clip(DonateThumbShape)
            .background(CardBg)
            .border(2.dp, Border, DonateThumbShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = label,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
        )
    }
}

@Composable
private fun DonateLink(
    label: String,
    iconRes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    labelCentered: Boolean = false
) {
    // Width locked to the thumb so long labels don't push icon spacing.
    val labelAlign = if (labelCentered) Alignment.CenterHorizontally else Alignment.Start
    Column(
        horizontalAlignment = labelAlign,
        modifier = modifier.width(DonateThumbSize)
    ) {
        MonoText(
            text = label,
            color = PurpMain,
            size = 16.sp,
            softWrap = false,
            maxLines = 1,
            modifier = Modifier.wrapContentWidth(
                if (labelCentered) Alignment.CenterHorizontally else Alignment.Start,
                unbounded = true
            )
        )
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .size(DonateThumbSize)
                .clip(DonateThumbShape)
                .background(CardBg)
                .border(2.dp, Border, DonateThumbShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(iconRes),
                contentDescription = label,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp)
            )
        }
    }
}
