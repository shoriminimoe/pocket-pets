package com.pocketpets.app.domain.behavior

import com.pocketpets.app.domain.park.Find

/** What the cat has been up to while nobody was there. Saved by name, so never rename one. */
enum class Surprise(
    val isMess: Boolean = false,
) {
    /** Something under a leaf, and the cat sits beside it. */
    Gift,

    /** Asleep in its empty bowl. */
    Bowl,

    /** The plant lies on its side. */
    Plant(isMess = true),

    /** The cat is tangled up in the left curtain. */
    Curtain(isMess = true),
    ;

    /** True if the cat is stuck in the middle of it. */
    val holdsCat get() = this == Bowl || this == Curtain

    /** The hiding place that is out of order for now. */
    val place: HidingPlace?
        get() =
            when (this) {
                Plant -> HidingPlace.Plant
                Curtain -> HidingPlace.LeftCurtain
                Gift, Bowl -> null
            }
}

/** A surprise that nobody has sorted out yet. */
data class Waiting(
    val kind: Surprise,
    /** What is under the leaf. Null for a sock, and for every other surprise. */
    val gift: Find? = null,
    /** How often the curtain has been tapped. Not saved. */
    val taps: Int = 0,
)
