package com.mediahub.pear.explore

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.IRect
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Surface

actual fun blurBitmap(source: ImageBitmap, sigma: Float): ImageBitmap {
    val image = Image.makeFromBitmap(source.asSkiaBitmap())
    val surface = Surface.makeRasterN32Premul(source.width, source.height)
    val paint = Paint()
    try {
        // The crop rectangle gives the clamp its edges; without it the borders fade to transparent.
        paint.imageFilter = ImageFilter.makeBlur(
            sigma,
            sigma,
            FilterTileMode.CLAMP,
            crop = IRect.makeWH(source.width, source.height),
        )
        surface.canvas.drawImage(image, 0f, 0f, paint)
        // The snapshot is not closed: the returned bitmap draws it.
        return surface.makeImageSnapshot().toComposeImageBitmap()
    } finally {
        paint.close()
        surface.close()
        image.close()
    }
}
