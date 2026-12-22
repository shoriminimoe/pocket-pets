package com.pocketpets.app.ui.sprite

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.pocketpets.app.ui.pixel.drawArt
import com.pocketpets.app.ui.pixel.rememberArt
import kotlinx.coroutines.delay

/**
 * Current step of [animation], advancing every [SpriteAnimation.frameMs] and
 * restarting from zero whenever the animation changes. Single-frame animations
 * don't start a ticker.
 */
@Composable
fun rememberSpriteFrame(animation: SpriteAnimation): Int {
    var frame by remember(animation) { mutableIntStateOf(0) }
    LaunchedEffect(animation) {
        while ((animation.loop && animation.frameCount > 1) || frame < animation.frameCount - 1) {
            delay(animation.frameMs)
            frame = (frame + 1) % animation.frameCount
        }
    }
    return frame
}

/**
 * Plays [animation] at [scale] device pixels per art pixel, from the top-left
 * of its bounds.
 *
 * [facing] picks a row offset for sheets that pack 4-direction animations into 4
 * consecutive rows. Out-of-bounds combinations of `animation.row + facing offset`
 * are caught by [requireFacingFits], which fails fast rather than reading garbage.
 *
 * [cropOffset] and [cropSize] select part of the cell, in art pixels; the
 * default is all of it.
 */
@Composable
fun AnimatedSprite(
    animation: SpriteAnimation,
    scale: Int,
    modifier: Modifier = Modifier,
    facing: Direction = Direction.SOUTH,
    cropOffset: IntOffset = IntOffset.Zero,
    cropSize: IntSize = IntSize(animation.sheet.frameWidth, animation.sheet.frameHeight),
) {
    requireFacingFits(animation, facing)
    val image = rememberArt(animation.sheet.resId)
    val frame = rememberSpriteFrame(animation)
    Canvas(modifier = modifier) {
        drawArt(image, 0, 0, scale, srcOffsetFor(frame, animation, facing) + cropOffset, cropSize)
    }
}

/**
 * Pure mapping of (frame index, animation, facing) to the top-left source pixel
 * for that frame on the sprite sheet. Extracted so the math can be unit-tested
 * without touching the Compose renderer.
 */
internal fun srcOffsetFor(
    frame: Int,
    animation: SpriteAnimation,
    facing: Direction,
): IntOffset {
    val row = animation.row + facingRowOffset(facing)
    return IntOffset(
        x = animation.cells[frame] * animation.sheet.frameWidth,
        y = row * animation.sheet.frameHeight,
    )
}

/** Row offset added on top of [SpriteAnimation.row] when rendering [facing]. */
internal fun facingRowOffset(facing: Direction): Int =
    when (facing) {
        Direction.SOUTH -> 0
        Direction.NORTH -> 1
        Direction.WEST -> 2
        Direction.EAST -> 3
    }

/**
 * Fail-fast bounds check before drawing. Lets a Phase 3 caller pass
 * Direction.NORTH against a sheet that lacks the required rows and get a clear
 * error instead of a garbage frame.
 */
internal fun requireFacingFits(
    animation: SpriteAnimation,
    facing: Direction,
) {
    val totalRow = animation.row + facingRowOffset(facing)
    require(totalRow < animation.sheet.rows) {
        "facing=$facing on animation.row=${animation.row} reads row=$totalRow which is " +
            "out of bounds for sheet with ${animation.sheet.rows} rows"
    }
}
