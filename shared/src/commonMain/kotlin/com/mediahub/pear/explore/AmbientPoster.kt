package com.mediahub.pear.explore

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mediahub.pear.net.loadRemoteBitmap
import com.mediahub.pear.shell.LocalHttp
import com.mediahub.pear.shell.LocalImageCache
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A Gaussian blur of a small picture, [sigma] in its own pixels. The edge pixels are repeated outwards. */
expect fun blurBitmap(source: ImageBitmap, sigma: Float): ImageBitmap

private const val SOURCE_EDGE = 144
private const val BLUR_RADIUS_DP = 70f
private const val OPACITY = 0.35f
private const val FADE_MILLIS = 600

/** The blur is baked for widths in steps of this, so a window being resized doesn't bake a new one every frame. */
private const val WIDTH_STEP_DP = 100

private class Baked(val image: ImageBitmap)

/**
 * The zoomed, blurred poster behind Discover (spec: `AmbientPoster` in `DiscoverSheets.swift`). The blur is baked once
 * into a tiny bitmap, because a live blur over the whole page would be filtered again on every frame it scrolls. The
 * old picture stays up while the next one loads, then they cross-fade. A null [url] fades the backdrop out.
 */
@Composable
fun AmbientPoster(url: () -> String?, modifier: Modifier = Modifier) {
    val http = LocalHttp.current
    val disk = LocalImageCache.current

    BoxWithConstraints(modifier.clipToBounds()) {
        // A 2:3 poster fitted inside the page, then three times that, or more where its sharp sides would show.
        val fitted = minOf(maxWidth.value, maxHeight.value * 2f / 3f)
        val shownWidth = maxOf(fitted * 3f, maxWidth.value + 2 * BLUR_RADIUS_DP)
        val step = (shownWidth / WIDTH_STEP_DP).roundToInt().coerceAtLeast(1)
        val wanted = url()
        var art by remember { mutableStateOf<Baked?>(null) }

        LaunchedEffect(wanted, step) {
            if (wanted == null) {
                art = null
                return@LaunchedEffect
            }
            val baked = withContext(Dispatchers.Default) {
                loadRemoteBitmap(http, wanted, SOURCE_EDGE, disk)?.let { source ->
                    blurBitmap(source, BLUR_RADIUS_DP * source.width / (step * WIDTH_STEP_DP))
                }
            }
            if (baked != null) art = Baked(baked)
        }

        Crossfade(
            targetState = art,
            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = OPACITY },
            animationSpec = tween(FADE_MILLIS),
            label = "discover-backdrop",
        ) { shown ->
            val image = shown?.image
            if (image != null) {
                Canvas(Modifier.fillMaxSize()) {
                    val width = shownWidth.dp.toPx()
                    val height = width * image.height / image.width
                    drawImage(
                        image = image,
                        dstOffset = IntOffset(((size.width - width) / 2).roundToInt(), ((size.height - height) / 2).roundToInt()),
                        dstSize = IntSize(width.roundToInt(), height.roundToInt()),
                        filterQuality = FilterQuality.High,
                    )
                }
            }
        }
    }
}
