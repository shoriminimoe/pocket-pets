package com.pocketpets.app.ui.park

import android.content.res.Resources
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.pocketpets.app.R
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.TimeOfDay
import com.pocketpets.app.domain.park.Find
import com.pocketpets.app.domain.park.FishRules
import com.pocketpets.app.domain.park.Fishing
import com.pocketpets.app.domain.park.ParkMap
import com.pocketpets.app.domain.park.Spot
import com.pocketpets.app.domain.park.Walk
import com.pocketpets.app.domain.park.WalkState
import com.pocketpets.app.ui.pet.ArtPoint
import com.pocketpets.app.ui.pet.CatAnimations
import com.pocketpets.app.ui.pet.HabitatLayout
import com.pocketpets.app.ui.pet.tint
import com.pocketpets.app.ui.pixel.decodeArt
import com.pocketpets.app.ui.pixel.drawArt
import com.pocketpets.app.ui.pixel.rememberArt
import com.pocketpets.app.ui.sprite.Direction
import com.pocketpets.app.ui.sprite.SpriteAnimation
import com.pocketpets.app.ui.sprite.rememberSpriteFrame
import com.pocketpets.app.ui.sprite.srcOffsetFor
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** Rows of the sky above the horizon; the rest is behind the hedge. */
private const val SKY_HEIGHT = 158

/** Rows of the hedge above the horizon. */
private const val HEDGE_HEIGHT = 56

/** Where the path runs along the park, once it has come in through the gate. */
private const val PATH_X = 110
private const val PATH_Y = 104

private const val PATCH_WIDTH = 34
private const val SHADOW_CELL = 20

/** Seconds from the swipe to the splash, for each drawing of the splash, and for a caught fish to come down. */
private const val PAW_LANDS = 0.11f
private const val SPLASH_STEP = 0.1f
private const val SPLASH_STEPS = 5
private const val FLIGHT = 0.49f

/** The park as seen from [view], with the cat in it. Places in [signs] stir. */
@Composable
fun ParkScene(
    layout: ParkLayout,
    walk: Walk,
    stage: GrowthStage,
    time: TimeOfDay,
    view: Int,
    signs: Set<Spot>,
    frame: Int,
    scale: Int,
    modifier: Modifier = Modifier,
) {
    val sky =
        rememberArt(
            when (time) {
                TimeOfDay.DAWN -> R.drawable.park_sky_dawn
                TimeOfDay.DAY -> R.drawable.park_sky_day
                TimeOfDay.DUSK -> R.drawable.park_sky_dusk
                TimeOfDay.NIGHT -> R.drawable.park_sky_night
            },
        )
    val zenith = remember(sky) { sky.toPixelMap(0, 0, 1, 1)[0, 0] }
    val moon = if (time == TimeOfDay.NIGHT) rememberArt(R.drawable.park_moon) else null
    val ground = rememberGround(layout)
    val things = layout.sprites.map { it to rememberArt(it.image) }
    val shadow = rememberArt(if (stage == GrowthStage.BABY) R.drawable.shadow_small else R.drawable.shadow)
    val sparkle = rememberArt(R.drawable.fx_sparkle)
    val butterfly = rememberArt(R.drawable.fx_butterfly)
    val paw = rememberArt(R.drawable.ic_paw_used)

    val animation = animationFor(walk, stage)
    val isWalking = animation.row == 0
    val catSheet = rememberArt(animation.sheet.resId)
    val catFrame = rememberSpriteFrame(animation)
    val inMouth = rememberFind(if (walk.state == WalkState.Choosing) walk.offered else walk.carrying)
    // It needs its mouth for searching, for fish, and for whatever it has just found.
    val fishing = walk.fishing
    val hasPutDown = walk.state == WalkState.Searching || walk.state == WalkState.Choosing || fishing != null
    val pond = if (fishing != null) rememberPondArt(fishing) else null
    val onGrass = rememberFind(walk.carrying.takeIf { hasPutDown })

    Canvas(modifier.fillMaxSize()) {
        drawRect(zenith)
        for (x in -(view / 5) % sky.width until layout.width step sky.width) drawArt(sky, x, layout.horizon - SKY_HEIGHT, scale)
        if (moon != null) drawArt(moon, layout.width - 46, layout.horizon * 3 / 10, scale)
        drawArt(ground, 0, layout.horizon - HEDGE_HEIGHT, scale, IntOffset(view, 0), IntSize(layout.width, ground.height))

        for ((thing, image) in things) if (thing.isFlat) drawArt(image, thing.x - view, thing.y, scale)
        if (fishing != null && pond != null) drawWater(layout, fishing, pond, view, frame, scale)

        // Paw prints where the cat has been.
        for ((thing, _) in things) {
            if (thing.spot in walk.searched) drawArt(paw, thing.x - view + (thing.width - paw.width) / 2, thing.baseline + 1, scale)
        }

        val cell = layout.cell(walk.at).let { ArtPoint(it.x - view, it.y) }
        val feet = cell.y + HabitatLayout.FEET_Y

        fun drawCat() {
            drawArt(shadow, cell.x + (HabitatLayout.CELL - shadow.width) / 2, feet - 4, scale)
            val facing = if (isWalking) walk.facing else Direction.SOUTH
            val size = IntSize(HabitatLayout.CELL, HabitatLayout.CELL)
            drawArt(catSheet, cell.x, cell.y, scale, srcOffsetFor(catFrame, animation, facing), size)
            // At the pond, the other side of the cat is water.
            if (onGrass != null) drawArt(onGrass.image, cell.x + if (fishing != null) -20 else 46, feet - FIND_SIZE + 2, scale)
            val mouth = mouthAt(stage, facing)
            if (inMouth != null && mouth != null && (!hasPutDown || walk.state == WalkState.Choosing)) {
                drawArt(inMouth.image, cell.x + mouth.x - FIND_SIZE / 2, cell.y + mouth.y - inMouth.emptyRows, scale)
            }
        }

        var isCatDrawn = false
        for ((thing, image) in things.filterNot { it.first.isFlat }) {
            if (!isCatDrawn && thing.baseline > feet) {
                drawCat()
                isCatDrawn = true
            }
            drawArt(image, thing.x - view + if (thing.spot in signs) frame % 2 * 2 - 1 else 0, thing.y, scale)
        }
        if (!isCatDrawn) drawCat()
        if (fishing != null && pond != null) {
            // Time stands still while the player chooses, so the splash would too.
            if (walk.state != WalkState.Choosing) drawSplash(layout, fishing, pond, view, scale)
            if (walk.state == WalkState.Eating) {
                val mouth = mouthAt(stage, Direction.WEST)
                if (mouth != null) drawArt(pond.fish, cell.x + mouth.x - FIND_SIZE, feet - 12, scale)
            }
        }

        if (time != TimeOfDay.DAY) drawRect(time.tint, blendMode = BlendMode.Multiply)

        for ((thing, _) in things) {
            if (thing.spot in signs) drawTwinkles(sparkle, thing.x - view + thing.width / 2, thing.y + thing.height / 3, frame, scale)
        }
        if (walk.state == WalkState.Found) drawTwinkles(sparkle, cell.x + 32, cell.y + 44, frame, scale)
        if (walk.state == WalkState.Startled || walk.state == WalkState.Chasing) {
            val ahead = if (walk.facing == Direction.WEST) -30 else 26
            val flutter = listOf(0, -2, -3, -1, 1, 2)[frame / 2 % 6]
            drawArt(butterfly, cell.x + 28 + ahead, cell.y + 12 + flutter, scale, IntOffset(frame / 2 % 2 * 9, 0), IntSize(9, 8))
        }
    }
}

private class PondArt(
    val patch: ImageBitmap,
    val shadows: ImageBitmap,
    val splash: ImageBitmap,
    /** What the cat has caught, or would have. */
    val fish: ImageBitmap,
)

@Composable
private fun rememberPondArt(fishing: Fishing) =
    PondArt(
        rememberArt(R.drawable.park_fishing_spot),
        rememberArt(R.drawable.park_fish_shadow),
        rememberArt(R.drawable.fx_splash),
        rememberArt(fishing.caught?.kind?.carriedIcon ?: R.drawable.fish_plain),
    )

/** The lighter patch, and the shadows of the fish. */
private fun DrawScope.drawWater(
    layout: ParkLayout,
    fishing: Fishing,
    art: PondArt,
    view: Int,
    frame: Int,
    scale: Int,
) {
    val patch = layout.point(ParkMap.FISHING_SPOT)
    val size = IntSize(PATCH_WIDTH, art.patch.height)
    drawArt(art.patch, patch.x - view - size.width / 2, patch.y - size.height / 2, scale, IntOffset(frame / 3 % 3 * PATCH_WIDTH, 0), size)
    for (shadow in fishing.shadows) {
        // One that is caught is out of the water once the paw lands.
        if (shadow == fishing.caught && fishing.sinceSwipe > PAW_LANDS) continue
        val fish = FishRules.swim(shadow, fishing.elapsed) ?: continue
        val at = layout.point(fish.at)
        val column = listOf(0, 1, 0, 2)[frame / 2 % 4] + if (shadow.kind == null) 0 else 3
        drawArt(
            art.shadows,
            at.x - view - SHADOW_CELL / 2,
            at.y - SHADOW_CELL / 2,
            scale,
            IntOffset(column * SHADOW_CELL, fish.heading * SHADOW_CELL),
            IntSize(SHADOW_CELL, SHADOW_CELL),
            alpha = fish.clearness,
        )
    }
}

/** Water, and with luck a fish, flying up from where the paw came down. */
private fun DrawScope.drawSplash(
    layout: ParkLayout,
    fishing: Fishing,
    art: PondArt,
    view: Int,
    scale: Int,
) {
    val since = fishing.sinceSwipe - PAW_LANDS
    if (since < 0f) return
    val spot = layout.point(ParkMap.FISHING_SPOT)
    val step = (since / SPLASH_STEP).toInt()
    if (step < SPLASH_STEPS) {
        val size = IntSize(art.splash.width / SPLASH_STEPS, art.splash.height)
        drawArt(art.splash, spot.x - view - size.width / 2, spot.y - size.height + 7, scale, IntOffset(step * size.width, 0), size)
    }
    val flight = since / FLIGHT
    if (fishing.caught != null && flight < 1f) {
        val x = spot.x - (flight * 22).roundToInt()
        val y = spot.y - (sin(flight * PI) * 34).roundToInt()
        drawArt(art.fish, x - view - FIND_SIZE / 2, y - FIND_SIZE / 2, scale)
    }
}

/** Seconds since the cat swiped, or less than none if it hasn't. */
private val Fishing.sinceSwipe get() = swipedAt?.let { elapsed - it } ?: -1f

private fun DrawScope.drawTwinkles(
    sparkle: ImageBitmap,
    x: Int,
    y: Int,
    frame: Int,
    scale: Int,
) {
    repeat(3) { i ->
        val at = ArtPoint(x + listOf(-18, 12, -2)[i], y + listOf(2, 8, -7)[i])
        drawArt(sparkle, at.x, at.y, scale, IntOffset((frame / 2 + i) % 4 * 7, 0), IntSize(7, 7))
    }
}

/** The gallop is only for an empty mouth. */
private fun animationFor(
    walk: Walk,
    stage: GrowthStage,
): SpriteAnimation {
    val set = CatAnimations.forStage(stage)
    return when (walk.state) {
        WalkState.Trotting -> set.walk
        WalkState.GoingHome -> set.trot
        WalkState.Chasing -> if (walk.carrying == null) set.run(walk.facing) else set.trot
        WalkState.Startled -> set.alert
        WalkState.Searching -> set.search
        WalkState.Fishing -> set.wiggle(Direction.EAST)
        WalkState.Swiping -> set.swipe
        WalkState.Wet -> set.wet
        WalkState.Eating -> set.eat
        WalkState.Waiting, WalkState.Found, WalkState.Choosing, WalkState.Home -> set.sit
    }
}

private class FindArt(
    val image: ImageBitmap,
    val emptyRows: Int,
)

@Composable
private fun rememberFind(find: Find?): FindArt? {
    if (find == null) return null
    val image = rememberArt(find.carriedIcon)
    return remember(image) { FindArt(image, emptyRowsAbove(image)) }
}

/** The hedge, the grass and the path, which never change, as one picture as wide as the park. */
@Composable
private fun rememberGround(layout: ParkLayout): ImageBitmap {
    val resources = LocalResources.current
    return remember(layout.parkWidth, layout.height, layout.horizon, resources) { paintGround(resources, layout) }
}

private fun paintGround(
    resources: Resources,
    layout: ParkLayout,
): ImageBitmap {
    val out = ImageBitmap(layout.parkWidth, layout.height - layout.horizon + HEDGE_HEIGHT)
    val canvas = Canvas(out)
    val paint = Paint()

    fun tile(
        @DrawableRes id: Int,
        xs: IntRange,
        ys: IntRange,
    ) {
        val image = decodeArt(resources, id)
        for (y in ys step image.height) {
            for (x in xs step image.width) canvas.drawImage(image, Offset(x.toFloat(), y.toFloat()), paint)
        }
    }

    tile(R.drawable.park_grass, 0 until out.width, HEDGE_HEIGHT until out.height)
    tile(R.drawable.park_treeline, 0 until out.width, 0..0)
    tile(R.drawable.park_path, layout.left + PATH_X until out.width, HEDGE_HEIGHT + PATH_Y..HEDGE_HEIGHT + PATH_Y)
    tile(R.drawable.park_path_start, layout.left..layout.left, HEDGE_HEIGHT..HEDGE_HEIGHT)
    return out
}
