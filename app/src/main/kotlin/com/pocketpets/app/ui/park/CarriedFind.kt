package com.pocketpets.app.ui.park

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.ui.pet.ArtPoint
import com.pocketpets.app.ui.pet.HabitatLayout
import com.pocketpets.app.ui.sprite.Direction

/** Where a walking or sitting cat's mouth is in its cell. Null when it faces away and hides what it carries. */
fun mouthAt(
    stage: GrowthStage,
    facing: Direction,
): ArtPoint? {
    val front =
        when (stage) {
            GrowthStage.BABY -> ArtPoint(32, 47)
            GrowthStage.JUVENILE -> ArtPoint(32, 43)
            GrowthStage.ADULT -> ArtPoint(32, 40)
        }
    val west =
        when (stage) {
            GrowthStage.BABY -> ArtPoint(24, 49)
            GrowthStage.JUVENILE -> ArtPoint(19, 44)
            GrowthStage.ADULT -> ArtPoint(18, 41)
        }
    return when (facing) {
        Direction.NORTH -> null
        Direction.SOUTH -> front
        Direction.WEST -> west
        Direction.EAST -> ArtPoint(HabitatLayout.CELL - 1 - west.x, west.y)
    }
}

/** How many rows are empty above a find, which all stand on the bottom of their cell. */
fun emptyRowsAbove(find: ImageBitmap): Int {
    val pixels = find.toPixelMap()
    return (0 until find.height).firstOrNull { y -> (0 until find.width).any { x -> pixels[x, y].alpha > 0f } } ?: 0
}
