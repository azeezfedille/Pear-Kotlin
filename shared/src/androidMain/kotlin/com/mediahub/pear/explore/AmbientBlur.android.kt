package com.mediahub.pear.explore

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.roundToInt

/** In software, so it works on every Android version. The picture is tiny and this runs off the UI thread. */
actual fun blurBitmap(source: ImageBitmap, sigma: Float): ImageBitmap {
    if (sigma <= 0.3f) return source
    val bitmap = source.asAndroidBitmap()
    val width = bitmap.width
    val height = bitmap.height
    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

    val radius = ceil(sigma * 3).toInt()
    val weights = FloatArray(radius * 2 + 1) {
        val distance = (it - radius).toFloat()
        exp(-distance * distance / (2 * sigma * sigma))
    }
    val total = weights.sum()
    for (i in weights.indices) weights[i] /= total

    // Across, then down.
    val across = IntArray(pixels.size)
    blurLines(pixels, across, weights, lines = height, length = width, lineStep = width, pixelStep = 1)
    blurLines(across, pixels, weights, lines = width, length = height, lineStep = 1, pixelStep = width)
    return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** One direction of the blur over [lines] rows or columns of [length] pixels. Posters are opaque, so alpha stays full. */
private fun blurLines(
    from: IntArray,
    to: IntArray,
    weights: FloatArray,
    lines: Int,
    length: Int,
    lineStep: Int,
    pixelStep: Int,
) {
    val radius = weights.size / 2
    for (line in 0 until lines) {
        val start = line * lineStep
        for (at in 0 until length) {
            var red = 0f
            var green = 0f
            var blue = 0f
            for (k in weights.indices) {
                val pixel = from[start + (at + k - radius).coerceIn(0, length - 1) * pixelStep]
                val weight = weights[k]
                red += ((pixel shr 16) and 0xFF) * weight
                green += ((pixel shr 8) and 0xFF) * weight
                blue += (pixel and 0xFF) * weight
            }
            to[start + at * pixelStep] = (0xFF shl 24) or
                (red.roundToInt().coerceAtMost(255) shl 16) or
                (green.roundToInt().coerceAtMost(255) shl 8) or
                blue.roundToInt().coerceAtMost(255)
        }
    }
}
