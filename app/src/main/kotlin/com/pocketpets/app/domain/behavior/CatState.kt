package com.pocketpets.app.domain.behavior

/**
 * Behavioural state of the cat. The state machine is implemented in
 * [CatBehaviorRules.tick], and in [HuntRules] from [Alert] on.
 *
 * [momentary] states end by themselves, at [CatBehavior.stateUntil]. They are
 * never saved, because that time isn't.
 */
enum class CatState(
    val momentary: Boolean = false,
) {
    Idle,
    Walking,
    Lying,
    Eating(momentary = true),
    Playing(momentary = true),

    /** Has just noticed the mouse on a string. */
    Alert(momentary = true),
    Chasing(momentary = true),

    /** Crouched and wiggling, about to pounce. */
    Stalking(momentary = true),
    Leaping(momentary = true),

    /** Missed, and looking around for the mouse. */
    Landed(momentary = true),

    /** Has the mouse in its paws. */
    Caught(momentary = true),

    /** Flopped down after a long round. */
    WornOut(momentary = true),
}
