package com.pocketpets.app.domain.behavior

/**
 * Behavioural state of the cat. The state machine is implemented in
 * [CatBehaviorRules.tick], in [HuntRules] from [Alert] on, and in [HideRules]
 * from [Counting] on.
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

    /** Has come to look at a full bowl, but isn't hungry. */
    Sniffing(momentary = true),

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

    /** Off to hide, while the player's eyes are shut. */
    Counting(momentary = true),
    Hidden(momentary = true),

    /** Jumps out of its hiding place, pleased with itself. */
    Found(momentary = true),

    /** Fooled the player too often in one round, and jumps out to celebrate. */
    Won(momentary = true),

    /** Nobody found it, so it comes out by itself. */
    StrollingOut(momentary = true),
}
