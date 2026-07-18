package com.fosterbarnes.rngesus

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.cos

private const val BASE_TILT_DEGREES = -30f
private const val COIN_SIZE_DP = 160f
private const val COIN_THICKNESS_DP = 14f

@Composable
internal fun rememberCoinFaceBitmaps(version: Int): Pair<ImageBitmap?, ImageBitmap?> {
    val context = LocalContext.current
    val faces by produceState<Pair<ImageBitmap?, ImageBitmap?>>(
        initialValue = null to null,
        version,
        context
    ) {
        value = withContext(Dispatchers.IO) {
            CoinStorage.loadFaceBitmap(context, heads = true) to
                CoinStorage.loadFaceBitmap(context, heads = false)
        }
    }
    return faces
}

@Composable
fun Coin(
    rotationDegrees: Float,
    zRotationDegrees: Float,
    jumpFraction: Float,
    maxJumpHeightPx: Float,
    headsBitmap: ImageBitmap?,
    tailsBitmap: ImageBitmap?,
    onClick: () -> Unit
) {
    val density = LocalDensity.current
    val thicknessPx = with(density) { COIN_THICKNESS_DP.dp.toPx() }
    val coinSizePx = with(density) { COIN_SIZE_DP.dp.toPx() }
    val latestOnClick by rememberUpdatedState(onClick)

    val visualRadians = Math.toRadians((BASE_TILT_DEGREES + rotationDegrees).toDouble())
    val cosTheta = cos(visualRadians).toFloat()
    val showingHeads = cosTheta >= 0f
    val faceScaleY = abs(cosTheta).coerceAtLeast(0.02f)

    Box(
        modifier = Modifier
            .width(COIN_SIZE_DP.dp)
            .height((COIN_SIZE_DP + COIN_THICKNESS_DP).dp)
            .graphicsLayer {
                translationY = -(jumpFraction * maxJumpHeightPx)
                rotationZ = zRotationDegrees
                // Subtle airborne stretch, relaxing on the ground.
                scaleY = 1f + jumpFraction * 0.06f
                scaleX = 1f + jumpFraction * 0.015f
            }
            .pointerInput(Unit) {
                detectTapGestures { latestOnClick() }
            },
        contentAlignment = Alignment.Center
    ) {
        // One fill for far face + edge bridge — no borders/clips between layers
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val rx = coinSizePx / 2f
            val ry = rx * faceScaleY
            val nearCy = cy - thicknessPx / 2f
            val farCy = cy + thicknessPx / 2f

            drawOval(
                color = PurpDark,
                topLeft = Offset(cx - rx, farCy - ry),
                size = Size(rx * 2f, ry * 2f)
            )
            // Slight Y overlap hides AA seams between oval and rect
            drawRect(
                color = PurpDark,
                topLeft = Offset(cx - rx, nearCy - 1f),
                size = Size(rx * 2f, thicknessPx + 2f)
            )
        }

        Box(
            modifier = Modifier
                .size(COIN_SIZE_DP.dp)
                .graphicsLayer {
                    scaleY = faceScaleY
                    translationY = -thicknessPx / 2f
                }
                .clip(CircleShape)
                .border(4.dp, Border, CircleShape)
                .background(CardBg),
            contentAlignment = Alignment.Center
        ) {
            when {
                showingHeads && headsBitmap != null -> {
                    Image(
                        bitmap = headsBitmap,
                        contentDescription = "Heads",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                showingHeads -> {
                    Image(
                        painter = painterResource(R.drawable.coin_icon),
                        contentDescription = "Heads",
                        colorFilter = ColorFilter.tint(PurpIcon),
                        modifier = Modifier.size(72.dp)
                    )
                }
                tailsBitmap != null -> {
                    Image(
                        bitmap = tailsBitmap,
                        contentDescription = "Tails",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                else -> {
                    Image(
                        painter = painterResource(R.drawable.butt),
                        contentDescription = "Tails",
                        colorFilter = ColorFilter.tint(PurpIcon),
                        modifier = Modifier.size(72.dp)
                    )
                }
            }
        }
    }
}
