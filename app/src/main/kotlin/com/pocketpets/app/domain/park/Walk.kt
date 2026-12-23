package com.pocketpets.app.domain.park

import com.pocketpets.app.domain.behavior.Position
import com.pocketpets.app.ui.sprite.Direction
import kotlin.time.Instant

enum class WalkState {
    /** For the player to point somewhere. */
    Waiting,
    Trotting,

    /** Ears up: something has caught its eye. */
    Startled,

    /** After whatever it was. */
    Chasing,
    Searching,

    /** Shows off what it has just picked up. */
    Found,

    /** Has found something else, and the player has to choose. */
    Choosing,
    GoingHome,
    Home,
}

/** Something that catches the cat's eye on the way, and the [find] it leads to, if any. */
data class Distraction(
    val find: Find?,
)

/** A walk in the park so far. Everything there is to find was decided when it started. */
data class Walk(
    val petId: Long,
    val hidden: Map<Spot, Find>,
    /** Looks as if there were something in it. */
    val decoy: Spot,
    /** Still to come, by the number of places searched when they happen. */
    val distractions: Map<Int, Distraction>,
    /** What the very first search turns up when it would otherwise be nothing. */
    val sureFind: Find?,
    val at: Position,
    val facing: Direction,
    val state: WalkState = WalkState.Waiting,
    /** What is left of the way to where the cat is going. */
    val way: List<Position> = emptyList(),
    /** Where the cat is going, or is searching. Null when that is open grass. */
    val target: Spot? = null,
    /** Set while the cat is running after a distraction, or searching where it led. */
    val chased: Distraction? = null,
    /** A distraction strikes when this much of the way is left. */
    val turnsAt: Float? = null,
    /** When the current state ends, if it does so by itself. Null until its first moment. */
    val stateUntil: Instant? = null,
    val searched: Set<Spot> = emptySet(),
    val carrying: Find? = null,
    /** What it could have instead of what it is [carrying]. */
    val offered: Find? = null,
) {
    val searchesLeft: Int get() = WalkRules.SEARCHES - searched.size
}

/** What is left of a walk once the cat is home. */
data class WalkResult(
    val petId: Long,
    val searches: Int,
    val find: Find?,
)
