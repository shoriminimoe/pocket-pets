package com.pocketpets.app.domain.behavior

/** A game of hide and seek with at least one finished round, played by the cat of pet [petId]. */
data class HideResult(
    val petId: Long,
    val rounds: Int,
    /** No wrong guess, and the cat never had to come out by itself. */
    val foundFirstTry: Boolean,
    /** Something else got in the way, such as a switch to another pet. */
    val interrupted: Boolean,
)
