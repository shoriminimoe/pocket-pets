# The fish pond

**Date:** 2026-12-26
**Status:** Approved 2026-12-26, with special fish made rarer
**Issue:** #105, step 2 of the [walk to the park](2026-12-23-walk-to-the-park-design.md), whose section 5 this fills in
**Goal:** Let the cat fish in the pond: three shadows pass, and it swipes once.

"My call" marks a choice made while writing this, not one that was asked for or agreed.

## 1. Why

What was asked for: "The cat can explore the edge of a fish pond and try to catch a fish."

**It works if** you let an easy fish go by because the next one might glimmer.

**It has failed if** it is only a test of reflexes, if a miss feels unfair, or if it makes searching the park pointless.

## 2. A go at the pond

1. **Tap the pond.** The cat trots to the bank, as it does to any other place, and something may catch its eye on the way. At the bank it creeps to the edge and crouches, facing the water.
2. **Three shadows pass,** one after the other, with a pause of 1 to 3 seconds between them. Each one comes out of the deep, glides past the cat's nose through a patch of lighter water, and is gone.
3. **Tap when one is in the lighter patch,** and the cat swipes. You can tap anywhere, so your finger doesn't have to cover the fish (my call).

| | Plain | Special |
|---|---|---|
| **How often** | Nine shadows in ten | One in ten |
| **Looks like** | A dark shadow | The same, with a faint glimmer |
| **In the patch for** | About 0.6 seconds | About 0.35 seconds |

- **You can't see what is still to come.** About one go in four has a special fish in it.
- **One swipe a go.** Hit or miss, the others swim off.
- **A miss** is a splash, and a wet and offended cat that shakes itself dry.
- **No swipe at all:** the last shadow leaves, and the cat gets up.
- **Every go costs one paw print,** from the moment the cat crouches. You can have another go as long as there are any left.

A go lasts about 10 seconds. The times above are where I start; they are set by playing.

## 3. What you catch

- **A plain fish is eaten on the spot:** +15 food, and nothing to choose.
- **A special fish** is a goldfish, a koi or a moonfish, all three equally likely, except that four times in ten it is one you don't have yet. A card offers two things:

```
   Biscuit caught a koi!                New

   [ Take the koi home ]    leaves the feather behind, if it has one
   [ Eat the koi       ]    +15 food, and it keeps the feather
```

- **On the shelf** the fish swims in a little bowl of its own. The cabinet grows from 21 to 24 finds.

For the cat, at the end of the walk, in the same single write as before:

- **Happiness:** +2 for each go, the same as for a place searched, so still at most +12.
- **Food:** +15 for each fish eaten, up to 100. It is a snack, not a meal, so it doesn't lead to a poop (my call).
- **Energy:** no change. A walk costs 15 if the cat searched or fished at all.

## 4. My calls for the odd cases

- **Leaving the app** in the middle of a go stops the fish as well. They go on when you come back.
- **If Android closes the app,** a fish being carried is on the shelf next time. Food from fish eaten on that walk is lost, just as its energy isn't charged.
- **Hasty taps** don't count: not in the first half second of a go, nor in the first moments of the card.
- **Going home** works at any time, also while the cat is crouching.
- **The first walk ever** is still sure to find something, but only by searching, not by fishing.
- **Searching never turns up a fish,** and fishing never turns up anything else.
- **TalkBack** names the pond, the shadows' pass and the card, but the timing isn't made easier. Nothing but the three fish depends on it.

## 5. What has to be drawn

You see these before any game is built on them:

- the shadow, plain and glimmering, the lighter patch and the splash
- the three fish, each in its bowl for the shelf and without it for the cat's mouth
- a wet cat, sitting and shaking itself, at all three ages

Crouching, wiggling, swiping and eating are drawn already. Sounds are the ones there are; the splash and the wet cat shaking itself came with the park's own sounds in step 3.

## 6. Approaches

| | Trade-off |
|---|---|
| **Three shadows, one swipe (picked)** | A choice as well as timing, so it stays interesting once you have the knack |
| One shy fish that stops and turns back | Tense and funny, but nothing to choose, and the tricks wear off |
| Tap the fish itself | The liveliest, but it becomes about aiming, and your finger covers the fish |

## 7. For the builder

- **Rules stay pure:** the fishing goes in a file of its own in `domain/park/`, with its constants, and `WalkRules.tick` hands over to it, as `CatBehaviorRules` does to `HideRules`.
- **The three shadows are decided when the cat crouches,** with an injected `Random`.
- **A tap is judged by where the fish is at that moment,** not where it is when the paw lands. What you see is what counts.
- **Fish move by time watched,** not by the clock.
- **Paw prints** are places searched plus goes at the pond. Distractions count trips the same way.
- **No database change.** `Find` gets three new names; an older version of the app already ignores names it doesn't know.
- **The pond becomes a target in `ParkLayout`** and must not overlap the reeds, bench or tree.

## 8. Checking it

- **Rules:** early, late and exact taps for both kinds of fish; one swipe a go; no swipe; each go costs one paw print; the last one leads home, after the card; the share of special fish over many goes with a fixed seed.
- **Saving:** food, happiness, energy and find in one write; closing the app while a fish is carried; the first walk's sure find isn't used up by fishing.
- **Pictures:** each stage crouching, swiping, wet and carrying a fish; the pond at each time of day, as the shadows must still show at night; the card; the bowls on the shelf; the cabinet with 24.
- **By hand, on a phone:** whether the special fish is hard but fair, and whether you ever let a plain one go.

## 9. Not included

The mouse on a string in the park, other animals, and new sounds (step 3).
