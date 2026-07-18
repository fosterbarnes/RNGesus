package com.fosterbarnes.rngesus

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

private fun appColorScheme() = darkColorScheme(
    primary = Purp,
    onPrimary = Purp5,
    secondary = PurpDark,
    onSecondary = Purp5,
    background = MainBg,
    onBackground = Purp5,
    surface = MainBg,
    onSurface = Purp5,
    surfaceVariant = CardBg,
    onSurfaceVariant = PurpMain
)

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ThemeState.ensureLoaded(this@MainActivity)
            // Read palette so MaterialTheme / Surface recompose on theme changes.
            val theme = ThemeState.palette
            MaterialTheme(colorScheme = appColorScheme()) {
                CompositionLocalProvider(LocalRippleConfiguration provides null) {
                    Surface(color = theme.mainBg) {
                        AppRoot()
                    }
                }
            }
        }
    }
}

@Composable
fun AppRoot() {
    var showCoinFlip by rememberSaveable { mutableStateOf(false) }
    var showDiceRoll by rememberSaveable { mutableStateOf(false) }
    var showRandomNumber by rememberSaveable { mutableStateOf(false) }
    var showSpinWheel by rememberSaveable { mutableStateOf(false) }

    when {
        showCoinFlip -> CoinFlipScreen(onBack = { showCoinFlip = false })
        showDiceRoll -> DiceRollScreen(onBack = { showDiceRoll = false })
        showRandomNumber -> RandomNumberScreen(onBack = { showRandomNumber = false })
        showSpinWheel -> SpinWheelScreen(onBack = { showSpinWheel = false })
        else -> MainScreen(
            onCoinClick = { showCoinFlip = true },
            onDiceClick = { showDiceRoll = true },
            onNumberClick = { showRandomNumber = true },
            onWheelClick = { showSpinWheel = true }
        )
    }
}

@Composable
fun MainScreen(
    onCoinClick: () -> Unit,
    onDiceClick: () -> Unit,
    onNumberClick: () -> Unit,
    onWheelClick: () -> Unit
) {
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showAbout by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = showSettings || showAbout) {
        when {
            showSettings -> showSettings = false
            showAbout -> showAbout = false
        }
    }

    when {
        showSettings -> {
            MainSettingsScreen(onBack = { showSettings = false })
            return
        }
        showAbout -> {
            AboutScreen(onBack = { showAbout = false })
            return
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MainBg)
            .statusBarsPadding()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = X_MARGIN, vertical = HeaderPadV)
        ) {
            Text(
                text = "RNGesus",
                color = PurpMain,
                fontSize = 28.sp,
                lineHeight = HeaderTitleLineHeight,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            Image(
                painter = painterResource(R.drawable.settings_icon),
                contentDescription = "Settings",
                colorFilter = ColorFilter.tint(Purp5),
                modifier = Modifier
                    .size(HeaderIconSize)
                    .clickable { showSettings = true }
            )
        }

        listOf(
            Triple(R.drawable.coin_icon, "Flip a Coin", onCoinClick),
            Triple(R.drawable.dice_icon, "Roll the Dice", onDiceClick),
            Triple(R.drawable.number_icon, "Random Number", onNumberClick),
            Triple(R.drawable.wheel_icon, "Spin the Wheel", onWheelClick)
        ).forEach { (icon, label, onClick) ->
            MenuCard(icon, label, onClick)
        }

        Spacer(modifier = Modifier.weight(1f))
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .clickable { showAbout = true }
                .padding(horizontal = X_MARGIN, vertical = 16.dp)
        ) {
            Text(
                text = "made with <3 by fosterbarnes",
                color = PurpMain,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.Center
            )
            Text(
                text = "(more info)",
                color = Purp5,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                textAlign = TextAlign.Center,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun MenuCard(iconRes: Int, label: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = X_MARGIN, end = X_MARGIN, bottom = 12.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(CardBg)
            .clickable(onClick = onClick)
            .padding(20.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(6.dp))
                .border(2.dp, Border, RoundedCornerShape(6.dp))
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(iconRes),
                contentDescription = label,
                colorFilter = ColorFilter.tint(PurpIcon)
            )
        }
        Spacer(modifier = Modifier.size(16.dp))
        Text(
            text = label,
            color = PurpMain,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.05.em
        )
    }
}
