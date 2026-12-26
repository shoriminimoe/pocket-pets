package com.pocketpets.app.ui.pixel

import android.content.res.Resources
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/**
 * Fewest art pixels a screen may span. The art is composed for 180 wide; a
 * little less is allowed so a 1079px window doesn't drop a whole scale step.
 */
private const val TARGET_WIDTH = 176
private const val TARGET_HEIGHT = 320

/**
 * Whole number of device pixels per art pixel for a window. Everything on
 * screen shares it, so all the art sits on one crisp, uniform grid.
 */
fun pixelScaleFor(window: IntSize): Int = minOf(window.width / TARGET_WIDTH, window.height / TARGET_HEIGHT).coerceAtLeast(1)

@Composable
fun rememberPixelScale(): Int = pixelScaleFor(LocalWindowInfo.current.containerSize)

/** [count] art pixels as a [Dp] length at this [scale]. */
fun Density.artDp(
    count: Int,
    scale: Int,
): Dp = (count * scale / density).dp

@Composable
fun artDp(count: Int): Dp {
    val scale = rememberPixelScale()
    return with(LocalDensity.current) { artDp(count, scale) }
}

/** Decodes a sprite without density scaling. */
fun decodeArt(
    resources: Resources,
    @DrawableRes resId: Int,
): ImageBitmap =
    BitmapFactory
        .decodeResource(resources, resId, BitmapFactory.Options().apply { inScaled = false })
        .asImageBitmap()

@Composable
fun rememberArt(
    @DrawableRes resId: Int,
): ImageBitmap {
    val resources = LocalResources.current
    return remember(resId, resources) { decodeArt(resources, resId) }
}

/** Draws [image] with its top-left at art coordinates ([x], [y]), unfiltered. */
fun DrawScope.drawArt(
    image: ImageBitmap,
    x: Int,
    y: Int,
    scale: Int,
    srcOffset: IntOffset = IntOffset.Zero,
    srcSize: IntSize = IntSize(image.width, image.height),
    alpha: Float = 1f,
    blendMode: BlendMode = BlendMode.SrcOver,
    colorFilter: ColorFilter? = null,
) {
    drawImage(
        image = image,
        srcOffset = srcOffset,
        srcSize = srcSize,
        dstOffset = IntOffset(x * scale, y * scale),
        dstSize = IntSize(srcSize.width * scale, srcSize.height * scale),
        alpha = alpha,
        blendMode = blendMode,
        colorFilter = colorFilter,
        filterQuality = FilterQuality.None,
    )
}

/** A sprite at its natural size on the shared pixel grid. */
@Composable
fun PixelImage(
    @DrawableRes resId: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
    colorFilter: ColorFilter? = null,
) {
    val image = rememberArt(resId)
    val scale = rememberPixelScale()
    val described =
        if (contentDescription == null) {
            modifier
        } else {
            modifier.semantics { this.contentDescription = contentDescription }
        }
    Canvas(described.size(artDp(image.width), artDp(image.height))) {
        drawArt(image, 0, 0, scale, alpha = alpha, colorFilter = colorFilter)
    }
}
