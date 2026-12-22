package com.pocketpets.app.domain.behavior

import com.pocketpets.app.ui.sprite.Direction
import kotlin.time.Instant

/**
 * Snapshot of the cat's behaviour state. Mutations go through
 * [CatBehaviorRules.tick] only.
 *
 * [stateUntil] is non-null only for duration-bounded states (Eating, Playing);
 * `tick` returns a state-exit transition when `now >= stateUntil`.
 *
 * [petId] is the pet this cat belongs to, null when there is none. Two
 * behaviours with different ids are different cats, so going from one to the
 * other is a pet switch, not something either cat did.
 */
data class CatBehavior(
    val state: CatState,
    val position: Position,
    val target: Position,
    val facing: Direction,
    val nextWanderAt: Instant,
    val stateUntil: Instant? = null,
    val petId: Long? = null,
)
