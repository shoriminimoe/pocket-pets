package com.pocketpets.app.domain.behavior

import com.pocketpets.app.ui.sprite.Direction
import kotlin.time.Instant

/**
 * Snapshot of the cat's behaviour state. Mutations go through
 * [CatBehaviorRules.tick] only.
 *
 * [stateUntil] is non-null only for [CatState.momentary] states;
 * `tick` returns a state-exit transition when `now >= stateUntil`.
 *
 * [petId] is the pet this cat belongs to, null when there is none. Two
 * behaviours with different ids are different cats, so going from one to the
 * other is a pet switch, not something either cat did.
 *
 * The rest is about the mouse on a string, and is never saved. [lure] is the
 * mouse while it is in the player's hand, kept here so that cat and mouse always
 * change together. [hunt] is the round being played, [leap] the pounce under way,
 * and [lift] how far the cat is off the floor, in dp: [position] stays on the floor.
 *
 * [hide] is the game of hide and seek being played, which is never saved either.
 */
data class CatBehavior(
    val state: CatState,
    val position: Position,
    val target: Position,
    val facing: Direction,
    val nextWanderAt: Instant,
    val stateUntil: Instant? = null,
    val petId: Long? = null,
    val lure: Lure? = null,
    val hunt: Hunt? = null,
    val leap: Leap? = null,
    val lift: Float = 0f,
    val hide: HideGame? = null,
)
