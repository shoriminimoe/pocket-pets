package com.pocketpets.app.domain.behavior

/** Fixed habitat positions the cat can navigate to deliberately. */
data class Anchors(
    val bed: Position,
    val bowl: Position,
    /** Where the cat stands to eat, relative to the bowl's top-left. */
    val bowlReach: Position = Position(0f, 0f),
    /** Where the cat is when it comes out of each hiding place. */
    val hidingSpots: Map<HidingPlace, Position> = emptyMap(),
    /** Where the cat is when it sleeps in the bowl, relative to the bowl's top-left. */
    val inBowl: Position = Position(0f, 0f),
    val besideGift: Position = Position(0f, 0f),
    val besidePlant: Position = Position(0f, 0f),
)
