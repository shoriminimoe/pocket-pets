package com.pocketpets.app.ui.pet

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.pocketpets.app.R
import com.pocketpets.app.domain.behavior.Lure
import com.pocketpets.app.domain.behavior.LureRules
import com.pocketpets.app.domain.behavior.Position
import com.pocketpets.app.ui.inventory.DRAG_PREVIEW_LIFT_DP
import com.pocketpets.app.ui.inventory.previewCenterFor
import com.pocketpets.app.ui.pixel.drawArt
import com.pocketpets.app.ui.pixel.rememberArt
import com.pocketpets.app.ui.pixel.rememberPixelScale
import com.pocketpets.app.ui.theme.Cream
import com.pocketpets.app.ui.theme.Ink
import com.pocketpets.app.ui.theme.Wood
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MOUSE_WIDTH = 20
private const val MOUSE_HEIGHT = 20

/** How far to the side, in dp, the mouse must be before it is drawn leaning. */
private const val LEAN_DP = 8f

/** Where the tip of the rod is for a finger at [finger]: high enough for the mouse to hang where other items are held. */
fun rodTipFor(finger: Position): Position = previewCenterFor(finger).let { Position(it.x, it.y - LureRules.STRING_DP) }

/** The rod, the string and the mouse, over everything else on the screen. */
@Composable
fun MouseInHand(
    lure: Lure,
    dpPerArt: Float,
    modifier: Modifier = Modifier,
) {
    val mouse = rememberArt(R.drawable.mouse)
    val scale = rememberPixelScale()

    fun art(
        x: Float,
        y: Float,
    ) = ArtPoint((x / dpPerArt).roundToInt(), (y / dpPerArt).roundToInt())

    val tip = art(lure.rodTip.x, lure.rodTip.y)
    val finger = art(lure.rodTip.x, lure.rodTip.y + LureRules.STRING_DP + DRAG_PREVIEW_LIFT_DP)
    val middle = art(lure.position.x, lure.position.y)
    val tail = ArtPoint(middle.x, middle.y - MOUSE_HEIGHT / 2)
    Canvas(modifier.fillMaxSize()) {
        val rod = rod(finger, tip)
        for (p in rod) dot(p.x - 1, p.y - 1, scale, Ink, size = 3)
        for (p in rod) dot(p.x, p.y, scale, Wood)
        for (p in line(tip, tail)) dot(p.x, p.y, scale, Cream)
        drawArt(
            mouse,
            tail.x - MOUSE_WIDTH / 2,
            tail.y,
            scale,
            IntOffset(mouseFrame(lure) * MOUSE_WIDTH, 0),
            IntSize(MOUSE_WIDTH, MOUSE_HEIGHT),
        )
    }
}

private fun DrawScope.dot(
    x: Int,
    y: Int,
    scale: Int,
    color: Color,
    size: Int = 1,
) = drawRect(color, Offset((x * scale).toFloat(), (y * scale).toFloat()), Size((size * scale).toFloat(), (size * scale).toFloat()))

/** Every art pixel on the straight line between two points, both included (Bresenham). */
internal fun line(
    from: ArtPoint,
    to: ArtPoint,
): List<ArtPoint> {
    val dx = abs(to.x - from.x)
    val dy = abs(to.y - from.y)
    val stepX = if (to.x < from.x) -1 else 1
    val stepY = if (to.y < from.y) -1 else 1
    var error = dx - dy
    var at = from
    return buildList {
        add(at)
        while (at != to) {
            val doubled = 2 * error
            var (x, y) = at
            if (doubled > -dy) {
                error -= dy
                x += stepX
            }
            if (doubled < dx) {
                error += dx
                y += stepY
            }
            at = ArtPoint(x, y)
            add(at)
        }
    }
}

/** The rod from [finger] to [tip], bowed to the left so that it clears the mouse hanging between the two. */
internal fun rod(
    finger: ArtPoint,
    tip: ArtPoint,
): List<ArtPoint> {
    // The curve goes halfway to this point, so it bows out by a third of its length.
    val pullX = (finger.x + tip.x) / 2f - (finger.y - tip.y) * 2 / 3f
    val pullY = (finger.y + tip.y) / 2f
    val joints =
        (0..ROD_PIECES).map { i ->
            val t = i / ROD_PIECES.toFloat()
            val s = 1 - t
            ArtPoint(
                (s * s * finger.x + 2 * s * t * pullX + t * t * tip.x).roundToInt(),
                (s * s * finger.y + 2 * s * t * pullY + t * t * tip.y).roundToInt(),
            )
        }
    return joints.zipWithNext { a, b -> line(a, b).drop(1) }.fold(listOf(finger)) { rod, piece -> rod + piece }
}

private const val ROD_PIECES = 10

/** Frame of the mouse sprite: 0 out to the left, 1 hanging, 2 out to the right. */
internal fun mouseFrame(lure: Lure): Int {
    val side = lure.position.x - lure.rodTip.x
    return when {
        side < -LEAN_DP -> 0
        side > LEAN_DP -> 2
        else -> 1
    }
}
