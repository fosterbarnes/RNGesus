package com.fosterbarnes.rngesus

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val FaceThumbShape = RoundedCornerShape(12.dp)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CoinFlipSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var facesVersion by remember { mutableIntStateOf(0) }
    var animParams by remember { mutableStateOf(AnimStorage.load(context, AnimStorage.COIN)) }
    val (headsBitmap, tailsBitmap) = rememberCoinFaceBitmaps(facesVersion)

    val headsPicker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                CoinStorage.saveFace(context, uri, heads = true)
            }
            if (saved) facesVersion++
            else Toast.makeText(context, "Couldn't import image", Toast.LENGTH_SHORT).show()
        }
    }
    val tailsPicker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                CoinStorage.saveFace(context, uri, heads = false)
            }
            if (saved) facesVersion++
            else Toast.makeText(context, "Couldn't import image", Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MainBg)
            .statusBarsPadding()
    ) {
        ScreenHeader(
            title = "Coin Flip Settings",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = X_MARGIN)
        ) {
            MonoText(text = "Animation", color = Purp5, size = 16.sp)
            Spacer(modifier = Modifier.height(12.dp))

            AnimSettingsSection(
                context = context,
                screen = AnimStorage.COIN,
                params = animParams,
                onParamsChange = { animParams = it }
            )

            Spacer(modifier = Modifier.height(28.dp))

            MonoText(text = "Coin Face Customization", color = Purp5, size = 16.sp)
            Spacer(modifier = Modifier.height(6.dp))
            MonoText(text = "Tap to pick. Long-press to reset.", color = Purp5, size = 12.sp)
            Spacer(modifier = Modifier.height(16.dp))

            Row {
                FacePicker(
                    label = "Heads",
                    bitmap = headsBitmap,
                    defaultContent = {
                        Image(
                            painter = painterResource(R.drawable.coin_icon),
                            contentDescription = "Default heads",
                            colorFilter = ColorFilter.tint(PurpIcon),
                            modifier = Modifier.size(40.dp)
                        )
                    },
                    onPick = {
                        headsPicker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                    },
                    onClear = {
                        CoinStorage.clearFace(context, heads = true)
                        facesVersion++
                    }
                )
                Spacer(modifier = Modifier.size(28.dp))
                FacePicker(
                    label = "Tails",
                    bitmap = tailsBitmap,
                    defaultContent = {
                        Image(
                            painter = painterResource(R.drawable.butt),
                            contentDescription = "Default tails",
                            colorFilter = ColorFilter.tint(PurpIcon),
                            modifier = Modifier.size(40.dp)
                        )
                    },
                    onPick = {
                        tailsPicker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                    },
                    onClear = {
                        CoinStorage.clearFace(context, heads = false)
                        facesVersion++
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FacePicker(
    label: String,
    bitmap: ImageBitmap?,
    defaultContent: @Composable () -> Unit,
    onPick: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.Start,
        modifier = modifier
    ) {
        MonoText(text = label, color = PurpMain, size = 16.sp)
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(FaceThumbShape)
                .background(CardBg)
                .border(2.dp, Border, FaceThumbShape)
                .combinedClickable(
                    onClick = onPick,
                    onLongClick = onClear
                ),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                defaultContent()
            }
        }
    }
}
