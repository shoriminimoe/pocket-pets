package com.pocketpets.app.domain.behavior

/** Why a round with the mouse on a string ended. */
enum class RoundEnd {
    /** The player let go of the mouse. */
    LetGo,

    /** The cat had enough. The mouse can still be in the player's hand. */
    WornOut,

    /** Something else got in the way, such as a switch to another pet. */
    Interrupted,
}

/** A finished round, with at least one leap in it, played by the cat of pet [petId]. */
data class Round(
    val petId: Long,
    val leaps: Int,
    val catches: Int,
    val end: RoundEnd,
)
