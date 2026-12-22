package com.pocketpets.app.ui.pixel

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/**
 * Stretches a small framed sprite behind the content. Corners keep their
 * pixels; edges and centre stretch, which is seamless because the source art
 * is flat along them.
 */
@Composable
fun Modifier.nineSlice(
    @DrawableRes resId: Int,
): Modifier {
    val image = rememberArt(resId)
    val scale = rememberPixelScale()
    return drawBehind { drawNineSlice(image, scale) }
}

private fun DrawScope.drawNineSlice(
    image: ImageBitmap,
    scale: Int,
) {
    val corner = image.width / 2 - 1
    val mid = image.width - corner * 2
    val edge = corner * scale
    val w = size.width.toInt()
    val h = size.height.toInt()
    // (source start, source length, destination start, destination length)
    val columns = listOf(Span(0, corner, 0, edge), Span(corner, mid, edge, w - 2 * edge), Span(corner + mid, corner, w - edge, edge))
    val rows = listOf(Span(0, corner, 0, edge), Span(corner, mid, edge, h - 2 * edge), Span(corner + mid, corner, h - edge, edge))
    for (r in rows) {
        for (c in columns) {
            if (c.dstLength <= 0 || r.dstLength <= 0) continue
            drawImage(
                image = image,
                srcOffset = IntOffset(c.src, r.src),
                srcSize = IntSize(c.srcLength, r.srcLength),
                dstOffset = IntOffset(c.dst, r.dst),
                dstSize = IntSize(c.dstLength, r.dstLength),
                filterQuality = FilterQuality.None,
            )
        }
    }
}

private class Span(
    val src: Int,
    val srcLength: Int,
    val dst: Int,
    val dstLength: Int,
)
