package com.fosterbarnes.rngesus

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import kotlin.math.max

/** Custom coin face images. Animation feel lives in [AnimStorage]. */
object CoinStorage {
    private const val FACE_DIR = "coin_faces"
    private const val HEADS = "heads.jpg"
    private const val TAILS = "tails.jpg"
    private const val MAX_EDGE = 512

    /** @return true if the face file was written. */
    fun saveFace(context: Context, uri: Uri, heads: Boolean): Boolean {
        // Photo Picker streams often break inJustDecodeBounds (outWidth stays -1).
        // Copy once, then decode from a real file.
        val temp = File(context.cacheDir, "coin_face_import.tmp")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { output -> input.copyTo(output) }
            } ?: return false

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(temp.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false

            val decode = BitmapFactory.Options().apply {
                inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, MAX_EDGE)
            }
            val raw = BitmapFactory.decodeFile(temp.absolutePath, decode) ?: return false
            val scaled = scaleDown(raw)
            if (scaled !== raw) raw.recycle()

            val dest = faceFile(context, heads)
            dest.parentFile?.mkdirs()
            val wrote = dest.outputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            scaled.recycle()
            return wrote
        } finally {
            temp.delete()
        }
    }

    fun clearFace(context: Context, heads: Boolean) {
        val file = faceFile(context, heads)
        if (file.exists()) file.delete()
    }

    fun loadFaceBitmap(context: Context, heads: Boolean): ImageBitmap? {
        val file = faceFile(context, heads)
        if (!file.exists()) return null
        return BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
    }

    private fun faceFile(context: Context, heads: Boolean): File {
        val name = if (heads) HEADS else TAILS
        return File(File(context.filesDir, FACE_DIR), name)
    }

    private fun sampleSizeFor(width: Int, height: Int, maxEdge: Int): Int {
        var sample = 1
        var w = width
        var h = height
        while (max(w, h) / 2 >= maxEdge) {
            sample *= 2
            w /= 2
            h /= 2
        }
        return sample
    }

    private fun scaleDown(source: Bitmap): Bitmap {
        val edge = max(source.width, source.height)
        if (edge <= MAX_EDGE) return source
        val scale = MAX_EDGE.toFloat() / edge
        val w = (source.width * scale).toInt().coerceAtLeast(1)
        val h = (source.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, w, h, true)
    }
}
