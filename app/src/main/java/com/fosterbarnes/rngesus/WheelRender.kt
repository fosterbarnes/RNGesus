package com.fosterbarnes.rngesus

import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Gameshow drum wheel seen head-on: a vertical cylinder spinning toward the
 * viewer, like The Price Is Right big wheel filmed straight-on. Segments are
 * horizontal bands that scroll vertically, foreshortened as they curve over
 * the top and bottom of the drum. The winning segment rests on the center
 * pointers (drum-local angle 0 = front center, matching WheelSpinAnim).
 */
internal val WheelWidth = 300.dp
internal val WheelHeight = 340.dp

private const val VISIBLE_DEG = 90f
private const val MIN_LABEL_BAND_PX = 16f

/** Cycle of segment fills derived from the theme; picked so neighbors always differ. */
private fun segmentColors(count: Int): List<Color> {
    val shades = listOf(
        PurpDark,
        lerp(PurpDark, Purp5, 0.35f),
        Purp,
        lerp(PurpDark, MainBg, 0.45f)
    )
    if (count <= 0) return shades
    // With a 4-color cycle, only count % 4 == 1 makes the last band touch an equal first.
    return List(count) { i ->
        if (i == count - 1 && count % shades.size == 1) shades[1] else shades[i % shades.size]
    }
}

@Composable
fun Wheel(
    entries: List<String>,
    rotationDeg: Float,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val clickMod = if (onClick != null) {
        Modifier.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onClick
        )
    } else Modifier

    Canvas(modifier = modifier.size(WheelWidth, WheelHeight).then(clickMod)) {
        val count = entries.size
        if (count == 0) return@Canvas
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = size.height / 2f * 0.96f
        val faceLeft = size.width * 0.06f
        val faceRight = size.width * 0.94f
        val faceW = faceRight - faceLeft
        val slice = 360f / count
        val colors = segmentColors(count)

        // Each segment can appear once directly and once wrapped across the
        // +/-180 seam; with slices <= 180 degrees two passes cover every case.
        for (i in 0 until count) {
            val base = (((i * slice + rotationDeg) % 360f) + 360f) % 360f
            val start = if (base >= 180f) base - 360f else base
            drawBand(i, start, slice, colors[i], cx, cy, radius, faceLeft, faceW, entries)
            drawBand(i, start - 360f, slice, colors[i], cx, cy, radius, faceLeft, faceW, entries)
        }

        // Divider pegs down both rails, one per visible band edge.
        val pegR = 3.dp.toPx()
        for (i in 0 until count) {
            val base = (((i * slice + rotationDeg) % 360f) + 360f) % 360f
            val edge = if (base >= 180f) base - 360f else base
            if (edge > -VISIBLE_DEG && edge < VISIBLE_DEG) {
                val y = cy - radius * sin(Math.toRadians(edge.toDouble())).toFloat()
                drawCircle(Purp5, pegR, Offset(faceLeft, y))
                drawCircle(Purp5, pegR, Offset(faceRight, y))
            }
        }

        // Curvature shading: the drum falls away toward the top and bottom.
        val shadeH = size.height * 0.22f
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent),
                startY = cy - radius,
                endY = cy - radius + shadeH
            ),
            topLeft = Offset(faceLeft, cy - radius),
            size = Size(faceW, shadeH)
        )
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)),
                startY = cy + radius - shadeH,
                endY = cy + radius
            ),
            topLeft = Offset(faceLeft, cy + radius - shadeH),
            size = Size(faceW, shadeH)
        )

        // Frame rails.
        val railW = 3.dp.toPx()
        drawLine(Border, Offset(faceLeft, cy - radius), Offset(faceLeft, cy + radius), railW)
        drawLine(Border, Offset(faceRight, cy - radius), Offset(faceRight, cy + radius), railW)
        drawLine(Border, Offset(faceLeft, cy - radius), Offset(faceRight, cy - radius), railW)
        drawLine(Border, Offset(faceLeft, cy + radius), Offset(faceRight, cy + radius), railW)

        // Center pointers: the segment resting between them is the result.
        val pointerLen = size.width * 0.055f
        val pointerHalfH = size.height * 0.028f
        val left = Path().apply {
            moveTo(faceLeft + pointerLen, cy)
            lineTo(faceLeft - pointerLen * 0.4f, cy - pointerHalfH)
            lineTo(faceLeft - pointerLen * 0.4f, cy + pointerHalfH)
            close()
        }
        val right = Path().apply {
            moveTo(faceRight - pointerLen, cy)
            lineTo(faceRight + pointerLen * 0.4f, cy - pointerHalfH)
            lineTo(faceRight + pointerLen * 0.4f, cy + pointerHalfH)
            close()
        }
        drawPath(left, color = PurpMain)
        drawPath(right, color = PurpMain)
        drawPath(left, color = Purp5, style = Stroke(width = 1.5.dp.toPx()))
        drawPath(right, color = Purp5, style = Stroke(width = 1.5.dp.toPx()))
    }
}

/** Draws one segment band if any of it faces the viewer (drum angle within +/-90). */
private fun DrawScope.drawBand(
    index: Int,
    startDeg: Float,
    sliceDeg: Float,
    fill: Color,
    cx: Float,
    cy: Float,
    radius: Float,
    faceLeft: Float,
    faceW: Float,
    entries: List<String>
) {
    val a1 = max(startDeg, -VISIBLE_DEG)
    val a2 = min(startDeg + sliceDeg, VISIBLE_DEG)
    if (a1 >= a2) return

    val yTop = cy - radius * sin(Math.toRadians(a2.toDouble())).toFloat()
    val yBottom = cy - radius * sin(Math.toRadians(a1.toDouble())).toFloat()
    val bandH = yBottom - yTop
    if (bandH < 0.5f) return

    val mid = (a1 + a2) / 2f
    val cosMid = cos(Math.toRadians(mid.toDouble())).toFloat()
    // Darken as the band tilts away from the viewer.
    val shaded = lerp(fill, Color.Black, (1f - cosMid) * 0.55f)
    drawRect(
        color = shaded,
        topLeft = Offset(faceLeft, yTop),
        size = Size(faceW, bandH)
    )
    drawLine(MainBg, Offset(faceLeft, yTop), Offset(faceLeft + faceW, yTop), 2.dp.toPx())
    drawLine(MainBg, Offset(faceLeft, yBottom), Offset(faceLeft + faceW, yBottom), 2.dp.toPx())

    if (bandH < MIN_LABEL_BAND_PX) return
    // Full-height band size for this slice count, then squashed by curvature.
    val fullBandH = 2f * radius * sin(Math.toRadians(sliceDeg / 2.0)).toFloat()
    val fontPx = (fullBandH * 0.42f).coerceIn(10f, radius * 0.16f)
    drawIntoCanvas { canvas ->
        val paint = android.graphics.Paint().apply {
            isAntiAlias = true
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textSize = fontPx
            textAlign = android.graphics.Paint.Align.CENTER
            color = labelColorFor(shaded).toArgb()
        }
        val text = ellipsizeToWidth(entries[index], paint, faceW * 0.88f)
        canvas.nativeCanvas.save()
        canvas.nativeCanvas.translate(cx, (yTop + yBottom) / 2f)
        // Vertical squash matches the band's own foreshortening.
        canvas.nativeCanvas.scale(1f, cosMid.coerceAtLeast(0.05f))
        canvas.nativeCanvas.drawText(text, 0f, -(paint.ascent() + paint.descent()) / 2f, paint)
        canvas.nativeCanvas.restore()
    }
}

private fun labelColorFor(fill: Color): Color =
    if (fill.luminance() > 0.35f) MainBg else Purp5

private fun ellipsizeToWidth(
    text: String,
    paint: android.graphics.Paint,
    maxWidth: Float
): String {
    if (paint.measureText(text) <= maxWidth) return text
    var keep = text.length
    while (keep > 0 && paint.measureText(text, 0, keep) + paint.measureText("…") > maxWidth) {
        keep--
    }
    return text.take(keep) + "…"
}
