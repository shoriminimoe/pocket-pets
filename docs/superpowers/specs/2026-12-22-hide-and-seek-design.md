# Hide and seek

**Date:** 2026-12-22
**Status:** Approved 2026-12-22. Changed after the first playtest the same day: no box in the living room, any hiding place starts the game, and it is harder. Changed again after the second: the cat moves after every wrong guess, and wins a round after three.
**Issue:** #104 (part of #98)
**Goal:** The second real game with the cat: it hides somewhere in the living room, something gives it away, and you find it.

"My call" marks a choice made while writing this, not one that was asked for.

## 1. Why

Hide and seek was asked for by name, as one of the "real games with the pet" that fill a check-in of a few minutes. The mouse is about quick hands; this one is about looking closely at your own cat's home.

**It works if** you catch yourself staring at the plant, sure you saw it move, and if being wrong is as funny as being right.

**It has failed if** you tap every hiding place in turn because that is faster than looking, if you can get stuck, or if the room looks worse for it.

## 2. How it plays

Tap any hiding place to play: the plant, a curtain or the cat tree.

| Moment | What you see and hear |
|---|---|
| Start | The screen closes like a pair of eyes, and paws scamper off. After about 2 seconds the eyes open and the cat is gone. |
| Hidden | A muffled "mrrp", then stillness. Every few seconds something gives the cat away for a moment. |
| Wrong guess | The place you tapped rustles and shakes: nobody there. The cat giggles and shows for a moment where it was (0.7 s: its tail, paws or eyes), then its paws scamper to another place. |
| Third wrong guess in a round | The cat wins: it leaps out from where it was and prances for 2.5 seconds. That counts as a round too. |
| Found | The cat leaps out with a trill, very pleased with itself, and the phone buzzes. A second and a half later the eyes close for the next round. |
| Not found | After a minute the cat gets bored and strolls out, smug. That counts as a round too. |
| After 3 rounds | It has its say, and life goes on. |

### Hiding places

Four places. It never picks the same one twice in a row.

| Place | What gives the cat away |
|---|---|
| Plant | A tail swishes out from the side |
| Left curtain, right curtain | Paws show under the hem, and the curtain bulges |
| Cat tree cubby | Two eyes blink in the dark |

### Getting harder

| Round | A giveaway lasts | Time between them |
|---|---|---|
| 1 | 0.9 s | 6 to 8 s |
| 2 | 0.7 s | 9 to 11 s |
| 3 | 0.5 s | 12 to 14 s |

The same wait comes before the first giveaway of a round. After 30 seconds any round gets easy (1.2 s, every 2 to 3 s), so nobody gets stuck. A guess doesn't count while the cat shows where it was. As it moves after every wrong guess and you only get three, you can't simply tap all four. The first version was much easier, and too easy.

### Stopping

Pick up anything from the tray and the game is over: the cat comes out for whatever you are holding. Rounds already finished still count. If you leave the app or open Settings, the game waits, and the cat may have got bored by the time you are back. Switching pets ends it. There is no stop button (my call), as the game ends by itself and the tray is always there.

### What it does for the cat

Added once, when the game ends:

- **Happiness:** +5 per finished round, so up to +15.
- **Energy:** -1 per finished round, and never below 30, as with the mouse.

A game with no finished round changes nothing and gets no closing line. There is no timer or score on screen. The closing line depends on how you did: impressed if you never guessed wrong, smug if you did or if the cat had to come out by itself.

### Other situations

- **Every mood plays.** A sleeping cat gets up for it, and goes back to bed or the bowl afterwards.
- **Eating:** tapping a hiding place only makes it wobble. The meal comes first.
- **Yarn on the floor** is left where it is.
- **Petting and idle chatter** stop during a game, and an open speech bubble closes when it starts.
- **Growth stages:** the tail, paws and eyes are the size of your cat's, so a kitten is harder to spot.
- **Night:** the eyes in the cubby shine, and the other giveaways must still be visible in the dark.
- **Finding out about it (my call):** while no game is on, one of the hiding places twinkles for a moment every half minute, and the cat sometimes brings it up.
- **A cat in the way:** tapping the cat itself never starts a game, only what shows around it.

## 3. What changes in the room

```
      |========= window =========|
      | |                      | |        ____
  \|/ | |                      | |       |____|_
 \\|//|_|______________________|_|         || |__|
 \\|// / |                    | \         _||__||_
  \|/ /  |     mushroom       |  \       |   __   |
 [___]____|         o          |___\     |__(  )__|   <- cubby
 ------------------------------------------------------
                                           floor
```

- **Plant:** bushier, with a wider pot.
- **Curtains:** they now fall to the floor on both sides, widening below the sill to about the width of the cat. The view through the window stays as it is.
- **Cat tree:** its base becomes a cubby with a round door.
- **Night light:** moves to the middle of the wall, between the curtains.
- **No box.** The first version had the cardboard box on the floor as a fifth hiding place and the way into the game. It was too big for the room.

This is how the room looks all the time, not only during a game.

## 4. Sounds

Two new ones: a **rustle** for a wrong guess, and a **muffled giggle**. The scamper, trill and thump come from the mouse game. Same script, same style, same switch, and a kitten's giggle is higher. As before, the new sound files go to you before they are wired in.

## 5. Approaches

| | Trade-off |
|---|---|
| **A. Hide around the room (picked)** | Real hide and seek in your cat's own home. More drawing, and the room changes for good |
| B. Three boxes that shuffle | Quicker to build and no change to the room, but it is a shell game: you follow a box instead of looking for your cat |

**How the cat is hidden** (my call):

| | Trade-off |
|---|---|
| **Don't draw it; draw only the giveaway (chosen)** | Nothing sticks out by accident, whatever the cat's size. Needs small new sprites |
| Draw the whole cat behind the furniture | No new sprites, but every place must cover every pose of three sizes of cat |

**You hide and the cat seeks** is left out: you would mostly be watching.

## 6. Constraints for the builder

- **Rules stay pure.** The game goes in its own file next to `HuntRules`, and `CatBehaviorRules.tick` hands over to it. Times and rewards are named constants in one place. The random choices use the injected `Random`.
- **Only one game at a time.** The mouse always wins: picking it up ends hide and seek first.
- **Only while watched.** The game runs inside `BehaviorEngine`'s loop. Nothing in the ViewModel collects `state`.
- **Count rounds and wrong guesses in the cat's own state**, in the step that changes them, and hand in the finished game exactly once, as the mouse does, with the id of the pet that played.
- **One database write per game**, through `PetRepository.mutate()`, as a care event of its own kind. No database migration.
- **Nothing about the game is saved.** Its states are momentary, so they are stored as `Idle`. A hidden cat's `position` is always a legal spot on the floor by its hiding place, so a restored cat is never stuck behind the furniture.
- **Remember the hiding place, not its coordinates.** The room can change size in the middle of a game (rotation, growing up).
- **`HabitatLayout` stays the single source** for where the hiding places are, where the cat leaps out to, and what can be tapped. Each target is at least 48 dp each way, they don't overlap, and all four are on screen in the narrowest window (176 art pixels) and in landscape.
- **Depth:** plant, curtains and cat tree come out of the cached room picture and become sprites sorted with the rest, so the giveaway and the leap come from behind them.
- **Closed eyes ignore taps**, and are drawn in art pixels over the room but under the stats and the tray.
- **Art comes from the scripts**, never from edited PNGs. The adoption screen keeps its box as it is.
- **Labels for TalkBack:** the hiding places get a label and a click action. A label never says where the cat is. The rest of TalkBack is #81.

## 7. Checking it

Tests first, as `CLAUDE.md` asks.

- **Rules:** never the same place twice in a row, the pace of each round, moving after every wrong guess, a win for the cat after three in a round, easier after 30 seconds, bored after a minute, three rounds and out, works from every state except eating.
- **Game:** rewards and limits, energy never pushed below 30, one write, the right pet credited after a switch, tray items end it, and a game left open in the background carries on properly.
- **Layout:** the target rules above, for every stage and for narrow, normal and landscape windows.
- **Pictures** (`ScreenRenderTest`): the new room by day, at night and in landscape; closing eyes; every giveaway for a kitten and for an adult; a wrong guess; the leap out.
- **By hand, on a phone:** whether the giveaways are too easy or too hard to spot. The first playable build goes to you before the pull request is finished.

**Order of work:** the room comes first. You see pictures of it before the game is built on top, because that is the part you will look at every day.

## 8. Not included

Hiding yourself, the cat napping in the cubby outside a game, scores or records, and tap to talk (#101).

## 9. Left to the builder

Names and number of the new states, how the eyes close, what each giveaway's animation looks like frame by frame, and the wording of the closing lines (about four for each outcome, in the style of `CatSpeech`).
