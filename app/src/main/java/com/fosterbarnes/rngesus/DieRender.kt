package com.fosterbarnes.rngesus

import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

private const val DIE_RADIUS_DP = 88f
private const val CANVAS_SIZE_DP = 220f
private const val CAM_DIST = 4.5f
private const val MIN_PERSPECTIVE_DENOM = 0.05f
private const val ELEVATION_DEGREES = 30f
private const val NUMBER_LOCAL = 64f
private const val FACE_ON_THRESHOLD = 0.15f
private const val PIP_SPACING = 0.5f
private const val PIP_RADIUS_FRAC = 0.14f
private const val PIP_SEGMENTS = 16
private const val NUMBER_HALF_FRAC = 0.72f

private fun perspectiveScale(focal: Float, z: Float): Float =
    focal / (CAM_DIST - z).coerceAtLeast(MIN_PERSPECTIVE_DENOM)

private val LightDir = Vec3(-0.3f, 0.6f, 0.75f).normalized()
private val ViewTilt = Mat3.axisAngle(Vec3(1f, 0f, 0f), ELEVATION_DEGREES)
private val NumberSrc = floatArrayOf(
    -NUMBER_LOCAL, -NUMBER_LOCAL, NUMBER_LOCAL, -NUMBER_LOCAL,
    NUMBER_LOCAL, NUMBER_LOCAL, -NUMBER_LOCAL, NUMBER_LOCAL
)

// Pip layouts for faces 1–6: interleaved (x,y) in face space.
private val PipLayouts = arrayOf(
    floatArrayOf(), // unused
    floatArrayOf(0f, 0f),
    floatArrayOf(-1f, 1f, 1f, -1f),
    floatArrayOf(-1f, 1f, 1f, -1f, 0f, 0f),
    floatArrayOf(-1f, 1f, 1f, -1f, 1f, 1f, -1f, -1f),
    floatArrayOf(-1f, 1f, 1f, -1f, 1f, 1f, -1f, -1f, 0f, 0f),
    floatArrayOf(-1f, 1f, 1f, -1f, 1f, 1f, -1f, -1f, -1f, 0f, 1f, 0f)
)

private val WorldBasis = Mat3.fromRows(
    Vec3(1f, 0f, 0f),
    Vec3(0f, 0f, 1f),
    Vec3(0f, -1f, 0f)
)

/** Orientation that lands [value] flat on top, number reading upright from the camera. */
fun orientationFor(mesh: DieMesh, value: Int): Mat3 {
    val f = mesh.faceForValue(value)
    return WorldBasis * Mat3.fromRows(f.right, f.up, f.normal)
}

@Composable
fun Die(
    mesh: DieMesh,
    orientation: Mat3,
    jumpFraction: Float,
    maxJumpHeightPx: Float,
    onClick: () -> Unit
) {
    val density = LocalDensity.current
    val theme = ThemeState.palette
    val litFace = remember(theme) { lerp(theme.cardBg, theme.purp, 0.45f) }
    val darkFace = remember(theme) { lerp(theme.cardBg, theme.mainBg, 0.55f) }
    val radiusPx = with(density) { DIE_RADIUS_DP.dp.toPx() }
    val edgeWidthPx = with(density) { 2.dp.toPx() }
    val edgeStroke = remember(edgeWidthPx) { Stroke(width = edgeWidthPx) }
    val numberPaint = remember {
        Paint().apply {
            isAntiAlias = true
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    numberPaint.color = theme.purp5.toArgb()
    val faceMat = remember { Matrix() }
    val dst = remember { FloatArray(8) }
    val projected = remember(mesh) { Array(mesh.vertices.size) { Offset.Zero } }
    val worldM = remember { Mat3(FloatArray(9)) }
    val isClassicD6 = remember(mesh) {
        mesh.faces.maxOf { it.value } == 6 && mesh.faces.all { it.indices.size == 4 }
    }
    val latestOnClick by rememberUpdatedState(onClick)

    Canvas(
        modifier = Modifier
            .size(CANVAS_SIZE_DP.dp)
            .graphicsLayer {
                translationY = -(jumpFraction * maxJumpHeightPx)
            }
            .pointerInput(Unit) {
                detectTapGestures { latestOnClick() }
            }
    ) {
        ViewTilt.multiplyInto(orientation, worldM.m)
        val m = worldM
        val cx = size.width / 2f
        val cy = size.height / 2f
        val focal = radiusPx * CAM_DIST

        val verts = mesh.vertices
        for (i in verts.indices) {
            val v = m * verts[i]
            val s = perspectiveScale(focal, v.z)
            projected[i] = Offset(cx + v.x * s, cy - v.y * s)
        }

        val pipPath = Path()
        for (face in mesh.faces) {
            val normal = m * face.normal
            if (normal.z <= 0f) continue

            // Fresh Path per draw — mutating a remembered Path after drawPath breaks faces.
            val facePath = Path()
            val idx = face.indices
            for (i in idx.indices) {
                val p = projected[idx[i]]
                if (i == 0) facePath.moveTo(p.x, p.y) else facePath.lineTo(p.x, p.y)
            }
            facePath.close()

            drawPath(facePath, lerp(darkFace, litFace, normal.dot(LightDir).coerceIn(0f, 1f)))
            drawPath(facePath, theme.border, style = edgeStroke)

            if (normal.z <= FACE_ON_THRESHOLD) continue

            val center = m * face.center
            val right = m * face.right
            val up = m * face.up

            if (isClassicD6) {
                val o = face.inradius * PIP_SPACING
                val pipR = face.inradius * PIP_RADIUS_FRAC
                val layout = PipLayouts[face.value]
                var i = 0
                while (i < layout.size) {
                    val p3 = center + right * (layout[i] * o) + up * (layout[i + 1] * o)
                    pipPath.rewind()
                    for (j in 0 until PIP_SEGMENTS) {
                        val a = j * (Math.PI * 2.0 / PIP_SEGMENTS)
                        val pt3 = p3 + right * (cos(a).toFloat() * pipR) +
                            up * (sin(a).toFloat() * pipR)
                        val s = perspectiveScale(focal, pt3.z)
                        val px = cx + pt3.x * s
                        val py = cy - pt3.y * s
                        if (j == 0) pipPath.moveTo(px, py) else pipPath.lineTo(px, py)
                    }
                    pipPath.close()
                    drawPath(pipPath, theme.purp5)
                    i += 2
                }
            } else {
                val half = face.inradius * NUMBER_HALF_FRAC
                fun facePt(u: Float, v: Float): Offset {
                    val p = center + right * u - up * v
                    val s = perspectiveScale(focal, p.z)
                    return Offset(cx + p.x * s, cy - p.y * s)
                }
                val tl = facePt(-half, -half)
                val tr = facePt(half, -half)
                val br = facePt(half, half)
                val bl = facePt(-half, half)
                dst[0] = tl.x; dst[1] = tl.y
                dst[2] = tr.x; dst[3] = tr.y
                dst[4] = br.x; dst[5] = br.y
                dst[6] = bl.x; dst[7] = bl.y
                if (!faceMat.setPolyToPoly(NumberSrc, 0, dst, 0, 4)) continue

                val label = face.value.toString()
                numberPaint.textSize =
                    if (label.length >= 2) NUMBER_LOCAL * 0.9f else NUMBER_LOCAL * 1.15f
                drawContext.canvas.nativeCanvas.apply {
                    save()
                    concat(faceMat)
                    val textY = -(numberPaint.ascent() + numberPaint.descent()) / 2f
                    drawText(label, 0f, textY, numberPaint)
                    if (face.value == 6 || face.value == 9) {
                        val y = textY + NUMBER_LOCAL * 0.12f
                        val halfW = numberPaint.measureText(label) * 0.4f
                        numberPaint.style = Paint.Style.STROKE
                        numberPaint.strokeWidth = NUMBER_LOCAL * 0.07f
                        drawLine(-halfW, y, halfW, y, numberPaint)
                        numberPaint.style = Paint.Style.FILL
                    }
                    restore()
                }
            }
        }
    }
}
