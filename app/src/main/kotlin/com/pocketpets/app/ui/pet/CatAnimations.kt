package com.pocketpets.app.ui.pet

import com.pocketpets.app.R
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.Mood
import com.pocketpets.app.domain.behavior.CatBehaviorRules
import com.pocketpets.app.domain.behavior.CatState
import com.pocketpets.app.ui.sprite.Direction
import com.pocketpets.app.ui.sprite.SpriteAnimation
import com.pocketpets.app.ui.sprite.SpriteSheet

/**
 * Every animation for one growth stage. All stages share the sheet layout
 * documented in tools/generate_cat.py: 8 columns of 64x64 cells, walk
 * S/N/W/E on rows 0-3, then one row per pose.
 */
class CatAnimationSet internal constructor(
    resId: Int,
) {
    private val sheet = SpriteSheet(resId = resId, frameWidth = 64, frameHeight = 64, rows = 18, cols = 8)

    val walk = SpriteAnimation(sheet, row = 0, frameCount = 8, frameMs = 90)
    val trot = walk.copy(frameMs = (walk.frameMs / CatBehaviorRules.TROT).toLong())

    /** Mostly breathing, with a blink, an ear flick and a sideways glance. */
    val sit = SpriteAnimation(sheet, row = 4, cells = BREATHE + BREATHE + BLINK + BREATHE + FLICK + BREATHE + BLINK + GLANCE, frameMs = 170)
    val lay = SpriteAnimation(sheet, row = 5, frameCount = 4, frameMs = 520)
    val eat = SpriteAnimation(sheet, row = 6, frameCount = 4, frameMs = 130)

    /** Three sniffs, and then its nose in the air. A little longer than the cat takes, so it never starts again. */
    val sniff = SpriteAnimation(sheet, row = 15, cells = listOf(0, 1, 2, 1, 2, 1, 2, 0, 3, 3, 4, 4, 3, 3), frameMs = 150)

    /** Nose down in something, for as long as it takes. */
    val search = SpriteAnimation(sheet, row = 15, cells = listOf(0, 1, 2, 1, 2, 1), frameMs = 150)

    /** Soaked: a long offended look, and then it shakes itself dry. As long as the cat takes. */
    val wet = SpriteAnimation(sheet, row = 16, cells = listOf(0, 0, 1, 1, 0, 0, 2, 3, 4, 5, 2, 3, 4, 5, 2, 3, 4, 5), frameMs = 115)

    /** One paw out, over the water. */
    val swipe = SpriteAnimation(sheet, row = 7, cells = listOf(3, 4, 4, 5, 5, 5), frameMs = 110)

    /** Wiggle, wiggle, pounce, then bat the yarn about. */
    val play = SpriteAnimation(sheet, row = 7, cells = listOf(0, 1, 2, 1, 2, 3, 4, 5, 6, 7, 6, 7, 6, 5), frameMs = 120)
    val loved = SpriteAnimation(sheet, row = 8, frameCount = 4, frameMs = 170)
    val sad = SpriteAnimation(sheet, row = 9, frameCount = 4, frameMs = 400)
    val hungry = SpriteAnimation(sheet, row = 10, cells = listOf(0, 1, 2, 3, 0, 0, 3, 3), frameMs = 220)

    /** Has just seen something: both ears twitch. */
    val alert = SpriteAnimation(sheet, row = 4, cells = listOf(6, 6, 0), frameMs = 130)

    /** Missed, and wondering where it went. */
    val lookAround = SpriteAnimation(sheet, row = 4, cells = listOf(7, 7, 0), frameMs = 170)
    val wornOut = SpriteAnimation(sheet, row = 14, frameCount = 4, frameMs = 260)

    /** Asleep in its bowl, which is part of the drawing. */
    val inBowl = SpriteAnimation(sheet, row = 17, frameCount = 4, frameMs = 520)
    val woken = SpriteAnimation(sheet, row = 17, cells = listOf(4), frameMs = 1_000)

    /** Looks the other way, as if nothing happened. */
    val innocent = SpriteAnimation(sheet, row = 17, cells = listOf(5, 5, 6, 6), frameMs = 400)

    /** Paws out in front and eyes shut. As long as the cat takes. */
    val stretch = SpriteAnimation(sheet, row = 7, cells = listOf(5, 6, 6, 5), frameMs = 350)

    /** Side views have a gallop; up and down the room it is the walk, hurried. */
    fun run(facing: Direction): SpriteAnimation =
        when (facing) {
            Direction.WEST -> SpriteAnimation(sheet, row = 11, frameCount = 8, frameMs = 60)
            Direction.EAST -> SpriteAnimation(sheet, row = 12, frameCount = 8, frameMs = 60)
            Direction.NORTH -> walk.copy(row = walk.row + 1, frameMs = 55)
            Direction.SOUTH -> walk.copy(frameMs = 55)
        }

    fun wiggle(facing: Direction) = pounceRow(facing, cells = listOf(0, 1, 2, 1), frameMs = 110)

    fun leap(facing: Direction) = pounceRow(facing, cells = listOf(3, 4), frameMs = 175)

    fun bat(facing: Direction) = pounceRow(facing, cells = listOf(5, 6, 7, 6), frameMs = 110)

    /** Part of the [play] drawings, which face east; row 13 has them facing west. */
    private fun pounceRow(
        facing: Direction,
        cells: List<Int>,
        frameMs: Long,
    ) = SpriteAnimation(sheet, row = if (facing == Direction.WEST) 13 else 7, cells = cells, frameMs = frameMs)

    private companion object {
        val BREATHE = listOf(0, 1, 2, 3)
        val BLINK = listOf(4, 5, 4)
        val FLICK = listOf(6, 0, 6)
        val GLANCE = listOf(7, 7, 7, 7, 7, 0)
    }
}

/** Picks the cat's animation from its stage, behaviour and mood. */
object CatAnimations {
    private val baby = CatAnimationSet(R.drawable.cat_baby_ginger)
    private val juvenile = CatAnimationSet(R.drawable.cat_juvenile_ginger)
    private val adult = CatAnimationSet(R.drawable.cat_adult_ginger)

    fun forStage(stage: GrowthStage): CatAnimationSet =
        when (stage) {
            GrowthStage.BABY -> baby
            GrowthStage.JUVENILE -> juvenile
            GrowthStage.ADULT -> adult
        }

    /**
     * [loved] is true for a moment after the user pets the cat. [facing] picks the
     * drawing for the hunting poses, which come facing both ways. [moving] is for
     * a cat coming out of its hiding place, until it has arrived. [trotting] is
     * for one that is hurrying to its bowl.
     */
    fun forState(
        state: CatState,
        stage: GrowthStage,
        mood: Mood = Mood.IDLE,
        loved: Boolean = false,
        facing: Direction = Direction.SOUTH,
        moving: Boolean = false,
        trotting: Boolean = false,
    ): SpriteAnimation {
        val set = forStage(stage)
        return when (state) {
            CatState.Walking -> {
                if (trotting) set.trot else set.walk
            }

            CatState.Lying -> {
                set.lay
            }

            CatState.Eating -> {
                set.eat
            }

            CatState.Sniffing -> {
                set.sniff
            }

            CatState.Playing -> {
                set.play
            }

            CatState.Alert -> {
                set.alert
            }

            CatState.Chasing -> {
                set.run(facing)
            }

            CatState.Stalking -> {
                set.wiggle(facing)
            }

            CatState.Leaping -> {
                set.leap(facing)
            }

            CatState.Landed -> {
                set.lookAround
            }

            CatState.Caught -> {
                set.bat(facing)
            }

            CatState.WornOut -> {
                set.wornOut
            }

            CatState.Counting, CatState.Hidden -> {
                set.sit
            }

            CatState.Found -> {
                if (moving) set.leap(Direction.EAST) else set.loved
            }

            CatState.Won -> {
                if (moving) set.leap(Direction.EAST) else set.play
            }

            CatState.Proud -> {
                set.loved
            }

            CatState.Innocent -> {
                set.innocent
            }

            CatState.InBowl -> {
                set.inBowl
            }

            CatState.Woken -> {
                set.woken
            }

            CatState.Stretching -> {
                set.stretch
            }

            // Only its tail shows, which is drawn apart.
            CatState.Tangled -> {
                set.sit
            }

            CatState.TumbledOut -> {
                if (moving) set.leap(Direction.EAST) else set.wornOut
            }

            CatState.StrollingOut -> {
                if (moving) set.walk else set.sit
            }

            CatState.Idle -> {
                when {
                    loved -> set.loved
                    mood == Mood.SAD -> set.sad
                    mood == Mood.HUNGRY -> set.hungry
                    else -> set.sit
                }
            }
        }
    }

    /**
     * The row offset to draw with. Only the walk has directional rows; [forState]
     * already picks the row for every other pose, so those get SOUTH (offset 0).
     */
    fun facingFor(
        state: CatState,
        behaviorFacing: Direction,
    ): Direction = if (state == CatState.Walking) behaviorFacing else Direction.SOUTH
}
