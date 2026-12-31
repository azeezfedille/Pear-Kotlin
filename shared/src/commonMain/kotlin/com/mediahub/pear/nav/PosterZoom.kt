package com.mediahub.pear.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize

// The poster-to-page zoom (spec: PosterZoom.swift). A card marks its artwork with `zoomSource` and wraps its click in
// `ZoomSource.open`. The page that click opens grows out of the artwork and shrinks back into it.

/** By this point of the zoom the card's picture, carried on the page, has faded away. */
private const val CROSSFADE = 0.45f

/** How small a page starts, or ends, when the card it came from no longer exists. */
private const val LOST_SCALE = 0.85f

/** One card's artwork: where it is, and what it looks like. */
@Stable
class ZoomSource internal constructor(internal val cornerRadius: Dp) {
    internal var coords: LayoutCoordinates? = null
    internal var layer: GraphicsLayer? = null

    /** Set at the first click. Only then is the artwork recorded, so an untouched card costs nothing extra. */
    internal var used by mutableStateOf(false)

    /** How many open pages came out of this card. The card is not drawn while there are any. */
    internal var hidden by mutableIntStateOf(0)

    /** Runs [action]; a page or preview it opens zooms out of this card. */
    fun open(action: () -> Unit) {
        used = true
        val before = PosterZoom.pending
        PosterZoom.pending = this
        try {
            action()
        } finally {
            PosterZoom.pending = before
        }
    }

    /**
     * The artwork in window coordinates, or null once it is gone. The size is the unscaled one, placed about the drawn
     * centre, so a press or hover scale (or the tilt of a Discover row) does not skew it.
     */
    internal fun rect(): Rect? {
        val c = coords?.takeIf { it.isAttached } ?: return null
        val half = Offset(c.size.width / 2f, c.size.height / 2f)
        if (half.x <= 0f || half.y <= 0f) return null
        return Rect(c.localToWindow(half) - half, c.size.toSize())
    }
}

/** Hands the clicked card to whatever opens the page, without threading it through every callback. */
internal object PosterZoom {
    var pending: ZoomSource? = null

    /** The card being opened from, if any. Each click is taken once. */
    fun take(): ZoomSource? = pending.also { pending = null }
}

/** The zoom source of one card. [key] is the title, so a reused list slot does not keep another card's. */
@Composable
fun rememberZoomSource(key: Any, cornerRadius: Dp): ZoomSource = remember(key, cornerRadius) { ZoomSource(cornerRadius) }

/** Marks the artwork a zoom starts from. Goes before the artwork's clip and background, so both are part of it. */
@Composable
fun Modifier.zoomSource(source: ZoomSource): Modifier {
    val layer = rememberGraphicsLayer()
    DisposableEffect(source, layer) {
        source.layer = layer
        onDispose {
            source.layer = null
            source.coords = null
        }
    }
    return onGloballyPositioned { source.coords = it }
        .drawWithContent {
            if (source.used) {
                layer.record { this@drawWithContent.drawContent() }
                if (source.hidden == 0) drawLayer(layer)
            } else {
                drawContent()
            }
        }
}

/** Keeps [source]'s card blank while the caller, a page that came out of it, is composed. */
@Composable
internal fun HideZoomSource(source: ZoomSource) {
    DisposableEffect(source) {
        source.hidden++
        onDispose { source.hidden-- }
    }
}

/**
 * Draws this as a page zooming out of [source]: the card at [progress] 0, its own place at 1. The page is scaled to the
 * card's width and cut off at the card's height, and the card's picture fades off the top of it. [offsetY] moves the
 * open page (a pulled sheet). With the card gone, the page shrinks and fades about its middle instead.
 */
@Composable
internal fun Modifier.zoomFrom(source: ZoomSource, offsetY: () -> Float = { 0f }, progress: () -> Float): Modifier {
    // Where this sits untransformed. Unknown until the first placement, and nothing is drawn until then.
    var place by remember { mutableStateOf<Rect?>(null) }
    return onGloballyPositioned { place = Rect(it.positionInWindow(), it.size.toSize()) }
        .graphicsLayer {
            val to = place
            if (to == null || to.width <= 0f) {
                alpha = 0f
                return@graphicsLayer
            }
            val p = progress().coerceIn(0f, 1f)
            val from = source.rect()
            transformOrigin = TransformOrigin(0f, 0f)
            if (p >= 1f) {
                translationY = offsetY()
            } else if (from == null) {
                val s = LOST_SCALE + (1f - LOST_SCALE) * p
                scaleX = s
                scaleY = s
                translationX = (1f - s) * to.width / 2f
                translationY = (1f - s) * to.height / 2f + offsetY()
                alpha = p
            } else {
                val now = lerp(from, to, p)
                val s = now.width / to.width
                scaleX = s
                scaleY = s
                translationX = now.left - to.left
                translationY = now.top - to.top + offsetY() * p
                // In the page's own units, which the layer then scales.
                shape = TopSlice(
                    height = now.height / s,
                    radius = source.cornerRadius.toPx() * (1f - p) / s,
                )
                clip = true
            }
        }
        .drawWithContent {
            drawContent()
            val alpha = 1f - progress() / CROSSFADE
            val picture = source.layer
            if (alpha <= 0f || picture == null || picture.isReleased || picture.size.width <= 0) return@drawWithContent
            if (source.rect() == null) return@drawWithContent
            val k = size.width / picture.size.width
            val canvas = drawContext.canvas
            canvas.saveLayer(
                Rect(Offset.Zero, Size(size.width, picture.size.height * k)),
                Paint().also { it.alpha = alpha.coerceAtMost(1f) },
            )
            scale(k, k, pivot = Offset.Zero) { drawLayer(picture) }
            canvas.restore()
        }
}

/** The top [height] of the page, with round corners. */
private class TopSlice(private val height: Float, private val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(0f, 0f, size.width, height, CornerRadius(radius)))
}
