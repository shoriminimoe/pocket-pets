package com.pocketpets.app.ui.pet

import androidx.annotation.DrawableRes
import com.pocketpets.app.R
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.Mood
import com.pocketpets.app.domain.behavior.CatState

/** One little sprite floating around the cat, in cell coordinates. */
data class Particle(
    @param:DrawableRes val resId: Int,
    val x: Int,
    val y: Int,
    val alpha: Float = 1f,
)

/**
 * Particles that tell moods and actions apart at a glance. Pure: the same
 * [frame] always gives the same picture, so nothing needs remembering.
 */
object CatEffects {
    /** Too busy for its mood to show. */
    private val BUSY =
        setOf(
            CatState.Alert,
            CatState.Chasing,
            CatState.Stalking,
            CatState.Leaping,
            CatState.Landed,
            CatState.Counting,
            CatState.Hidden,
            CatState.StrollingOut,
            CatState.Sniffing,
            CatState.Woken,
            CatState.Stretching,
            CatState.Tangled,
            CatState.TumbledOut,
        )

    private val SINGING = setOf(CatState.Playing, CatState.Caught, CatState.Found, CatState.Innocent)

    fun particles(
        state: CatState,
        mood: Mood,
        stage: GrowthStage,
        loved: Boolean,
        frame: Int,
    ): List<Particle> {
        val top = if (state == CatState.Lying || state == CatState.WornOut) headTopLying(stage) else headTop(stage)
        return when {
            state in BUSY -> emptyList()
            state == CatState.WornOut -> forMood(Mood.HAPPY, frame, top)
            state == CatState.InBowl -> forMood(Mood.SLEEPY, frame, top)
            loved -> List(5) { i -> rising(R.drawable.fx_heart, frame, i * 5, 24, 12 + (i * 19) % 36, top + 6) }
            state == CatState.Eating -> crumbs(frame)
            state == CatState.Won -> List(3) { i -> rising(R.drawable.fx_note, frame, i * 9, 26, 10 + i * 18, top + 4 + i % 2 * 5) }
            state == CatState.Proud -> forMood(Mood.HAPPY, frame, top)
            state in SINGING -> listOf(rising(R.drawable.fx_note, frame, 0, 26, 14, top + 4))
            else -> forMood(mood, frame, top)
        }
    }

    private fun forMood(
        mood: Mood,
        frame: Int,
        top: Int,
    ): List<Particle> =
        when (mood) {
            Mood.HAPPY -> {
                listOf(rising(R.drawable.fx_heart, frame, 0, 36, 44, top + 4))
            }

            Mood.SLEEPY -> {
                List(2) { i -> rising(R.drawable.fx_zzz, frame, i * 17, 34, 40 + i * 6, top + 2) }
            }

            Mood.SAD -> {
                val life = frame % 22
                listOf(Particle(R.drawable.fx_tear, 20, top + 18 + life, if (life < 16) 1f else 0f))
            }

            Mood.GROSSED_OUT -> {
                listOf(Particle(R.drawable.fx_yuck, 44 + frame / 4 % 2, top - 4 - frame / 6 % 2))
            }

            Mood.IDLE, Mood.HUNGRY -> {
                emptyList()
            }
        }

    /** Drifts up 18 pixels with a slight sway, fading over the last third. */
    private fun rising(
        @DrawableRes resId: Int,
        frame: Int,
        offset: Int,
        period: Int,
        x: Int,
        y: Int,
    ): Particle {
        val t = ((frame + offset) % period) / period.toFloat()
        val sway = if ((t * 6).toInt() % 2 == 0) 0 else 1
        return Particle(resId, x + sway, y - (t * 18).toInt(), ((1f - t) * 3f).coerceAtMost(1f))
    }

    private fun crumbs(frame: Int): List<Particle> =
        List(3) { i ->
            val life = (frame + i * 3) % 9
            val direction = if (i == 1) 1 else -1
            Particle(R.drawable.fx_crumb, 14 + i * 5 + direction * life / 2, 50 - life + life * life / 6)
        }

    /** First row of the cell the head reaches, so effects clear the ears. */
    fun headTop(stage: GrowthStage): Int =
        when (stage) {
            GrowthStage.BABY -> 31
            GrowthStage.JUVENILE -> 25
            GrowthStage.ADULT -> 20
        }

    private fun headTopLying(stage: GrowthStage): Int =
        when (stage) {
            GrowthStage.BABY -> 40
            GrowthStage.JUVENILE -> 38
            GrowthStage.ADULT -> 35
        }
}
