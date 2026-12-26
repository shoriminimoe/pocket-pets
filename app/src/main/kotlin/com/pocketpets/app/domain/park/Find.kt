package com.pocketpets.app.domain.park

import kotlin.random.Random

/** Everything there is to find in the park, in the order of the cabinet. Saved by name, so never rename one. */
enum class Find(
    val label: String,
    val rare: Boolean = false,
) {
    Feather("feather"),
    Acorn("acorn"),
    PineCone("pine cone"),
    Pebble("pebble"),
    RedLeaf("red leaf"),
    BottleCap("bottle cap"),
    Button("lost button"),
    SnailShell("snail shell"),
    Daisy("daisy"),
    Twig("twig"),
    Chestnut("chestnut"),
    Eggshell("half an eggshell"),
    PaperBoat("paper boat"),
    Ribbon("bit of ribbon"),
    TennisBall("tennis ball"),
    Marble("blue marble"),
    Clover("four-leaf clover", rare = true),
    SilverKey("silver key", rare = true),
    OldCoin("old coin", rare = true),
    Fossil("fossil", rare = true),
    StarStone("star stone", rare = true),
    ;

    /** For the middle of a sentence. */
    val withThe get() = "the ${label.replace("half an ", "half ")}"
}

object Finds {
    private const val RARE = 0.12f

    /** How often a find is picked from what is still missing, if anything is. */
    private const val MISSING = 0.4f

    /** Something to find that is [not] in the park already, for a player who has [owned]. */
    fun pick(
        owned: Set<Find>,
        not: Set<Find>,
        rng: Random,
    ): Find {
        val rare = rng.nextFloat() < RARE
        val pool = Find.entries.filter { it.rare == rare && it !in not }
        val missing = pool.filter { it !in owned }
        return if (missing.isNotEmpty() && rng.nextFloat() < MISSING) missing.random(rng) else pool.random(rng)
    }
}
