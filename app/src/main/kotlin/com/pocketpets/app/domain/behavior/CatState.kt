package com.pocketpets.app.domain.behavior

/**
 * Behavioural state of the cat. The state machine is implemented in
 * [CatBehaviorRules.tick], in [HuntRules] from [Alert] on, in [HideRules]
 * from [Counting] on, and in [SurpriseRules] from [Proud] on.
 *
 * [momentary] states end by themselves, at [CatBehavior.stateUntil], except
 * [InBowl] and [Tangled], which last until the cat is freed. None are ever
 * saved, because that time isn't.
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

    /** Sits beside its gift, very pleased. */
    Proud(momentary = true),

    /** Sits beside the fallen plant and looks the other way. */
    Innocent(momentary = true),

    /** Asleep in its empty bowl. */
    InBowl(momentary = true),

    /** Just woken in its bowl, and offended. */
    Woken(momentary = true),
    Stretching(momentary = true),

    /** Inside the curtain, with only its tail showing. */
    Tangled(momentary = true),
    TumbledOut(momentary = true),
}
