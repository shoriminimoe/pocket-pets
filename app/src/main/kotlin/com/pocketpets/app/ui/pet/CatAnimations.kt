package com.pocketpets.app.ui.pet

import com.pocketpets.app.R
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.Mood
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
    private val sheet = SpriteSheet(resId = resId, frameWidth = 64, frameHeight = 64, rows = 11, cols = 8)

    val walk = SpriteAnimation(sheet, row = 0, frameCount = 8, frameMs = 90)

    /** Mostly breathing, with a blink, an ear flick and a sideways glance. */
    val sit = SpriteAnimation(sheet, row = 4, cells = BREATHE + BREATHE + BLINK + BREATHE + FLICK + BREATHE + BLINK + GLANCE, frameMs = 170)
    val lay = SpriteAnimation(sheet, row = 5, frameCount = 4, frameMs = 520)
    val eat = SpriteAnimation(sheet, row = 6, frameCount = 4, frameMs = 130)

    /** Wiggle, wiggle, pounce, then bat the yarn about. */
    val play = SpriteAnimation(sheet, row = 7, cells = listOf(0, 1, 2, 1, 2, 3, 4, 5, 6, 7, 6, 7, 6, 5), frameMs = 120)
    val loved = SpriteAnimation(sheet, row = 8, frameCount = 4, frameMs = 170)
    val sad = SpriteAnimation(sheet, row = 9, frameCount = 4, frameMs = 400)
    val hungry = SpriteAnimation(sheet, row = 10, cells = listOf(0, 1, 2, 3, 0, 0, 3, 3), frameMs = 220)

    private companion object {
        val BREATHE = listOf(0, 1, 2, 3)
        val BLINK = listOf(4, 5, 4)
        val FLICK = listOf(6, 0, 6)
        val GLANCE = listOf(7, 7, 7, 7, 7, 0)
    }
}

/** Picks the cat's animation from its stage, behaviour and mood. */
object CatAnimations {
    private val baby = CatAnimationSet(R.drawable.cat_baby)
    private val juvenile = CatAnimationSet(R.drawable.cat_juvenile)
    private val adult = CatAnimationSet(R.drawable.cat_adult)

    fun forStage(stage: GrowthStage): CatAnimationSet =
        when (stage) {
            GrowthStage.BABY -> baby
            GrowthStage.JUVENILE -> juvenile
            GrowthStage.ADULT -> adult
        }

    /** [loved] is true for a moment after the user pets the cat. */
    fun forState(
        state: CatState,
        stage: GrowthStage,
        mood: Mood = Mood.IDLE,
        loved: Boolean = false,
    ): SpriteAnimation {
        val set = forStage(stage)
        return when (state) {
            CatState.Walking -> {
                set.walk
            }

            CatState.Lying -> {
                set.lay
            }

            CatState.Eating -> {
                set.eat
            }

            CatState.Playing -> {
                set.play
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
     * Only the walk has directional rows. Every other pose is drawn facing one
     * way, so its facing is coerced to SOUTH (row offset 0) to stay on its row.
     */
    fun facingFor(
        state: CatState,
        behaviorFacing: Direction,
    ): Direction = if (state == CatState.Walking) behaviorFacing else Direction.SOUTH
}
