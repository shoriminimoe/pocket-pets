package com.pocketpets.app.domain.behavior

/**
 * World state read by [CatBehaviorRules.tick] and written by user actions
 * (drop food on bowl, drop toy on floor). Pure data; mutated only by `copy`.
 *
 * `bowlPosition` is the bowl's top-left in dp. `null` means "use the default
 * placement derived from the current habitat layout" — the ViewModel
 * materialises it once the screen has measured itself.
 */
data class HabitatWorld(
    val bowlFilled: Boolean = false,
    /** Filled, and the cat hasn't been to look yet. Not saved. */
    val bowlJustFilled: Boolean = false,
    val toy: Position? = null,
    val bowlPosition: Position? = null,
    /** What the cat was up to while nobody was there. Saved apart from the rest, through `PetRepo.comeBack`. */
    val surprise: Waiting? = null,
)
