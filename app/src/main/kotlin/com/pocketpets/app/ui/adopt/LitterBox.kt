package com.pocketpets.app.ui.adopt

import androidx.annotation.DrawableRes
import com.pocketpets.app.R
import com.pocketpets.app.ui.pet.ArtPoint

/** A box for three kittens, and where they sit in it. In art pixels. */
internal enum class LitterBox(
    @param:DrawableRes val back: Int,
    @param:DrawableRes val front: Int,
    val width: Int,
    /** From one kitten to the next, which is also the width of what a finger can tap. */
    val apart: Int,
) {
    Snug(R.drawable.box_back, R.drawable.box_front, 108, 27),

    /** For windows with small art pixels, like a phone on its side. */
    Roomy(R.drawable.box_wide_back, R.drawable.box_wide_front, 150, 48),
    ;

    private fun middleOf(index: Int) = width / 2 + (index - 1) * apart

    /** Top left of the cell of a kitten. The picked one sits up. */
    fun cellOf(
        index: Int,
        picked: Boolean,
    ) = ArtPoint(middleOf(index) - HEAD_MIDDLE, if (picked) -17 else -13)

    /** Left edge of what a finger can tap. */
    fun targetOf(index: Int): Int = middleOf(index) - apart / 2

    companion object {
        /** Of the picture: the box, and above it the kittens' heads. */
        const val HEIGHT = 66

        /** Its tail makes a sitting kitten wider on the right, so its head isn't in the middle of the cell. */
        private const val HEAD_MIDDLE = 31

        fun forScale(dpPerArt: Float): LitterBox = if (Snug.apart * dpPerArt >= 48f) Snug else Roomy
    }
}
