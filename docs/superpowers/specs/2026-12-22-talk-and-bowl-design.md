# Tap to talk, and coming to the bowl

**Date:** 2026-12-22
**Status:** Approved 2026-12-22
**Issues:** #101 and #103 (part of #98), and the meow from #102
**Goal:** The cat reacts when you reach out to it: it answers a tap, and it comes to look when you fill its bowl.

## Why

The cat's lines are one of the best parts of the game, but they only come up by themselves every 2 minutes. And a full bowl is ignored until food drops below 30%, so feeding looks broken. Both make the cat feel absent.

**It works if** you tap the cat just to hear what it says. **It has failed if** tapping becomes the best way to fill the happiness meter, or if the cat's reactions get in the way of a game.

## Tap to talk

- A tap on the cat shows a bubble. Tapping the bubble translates it, holding the cat still pets it. The same line never comes twice in a row, whoever started the bubble.
- What it talks about, first match wins:

| When | Lines about |
|---|---|
| It is asleep | Being disturbed. It stays in bed |
| It was fed or brushed in the last 2 minutes | That |
| Nobody has cared for it in 8 hours | Being left alone. Talking counts as care, so only the first tap |
| Otherwise | Its mood, with a few more lines for each |

- **During a game** a tap on the cat does nothing.
- **Happiness:** +2 for the first 5 taps in 10 minutes, as with petting. After that it talks for free.
- **A meow** with each tapped line, higher for a kitten. Lines that come up by themselves stay silent.
- **Next to the cat:** its touch area is bigger than the cat. By the wall, a tap beside the cat still means the hiding place there.

## Coming to the bowl

A meal adds 40, so a cat at 60% or less has room for all of it.

| When the bowl is filled | What the cat does |
|---|---|
| Food at 60% or less | Trots over (half as fast again as walking) and eats |
| Food above 60% | Trots over, sniffs for 2 seconds, says something snooty and wanders off. The food stays |
| Asleep | Stays in bed, unless it is hungry enough to get up (below 30%). It looks when it wakes |
| Yarn on the floor, or a game | Finishes that first |

- It sniffs once per filling. Leftovers wait until it has room, and then it eats by itself, also if that happened while the app was closed.
- It eats sooner than before but not more, as the meter falls at the same rate. So there is no more poop.
- "Just filled" isn't saved. After a restart a full cat ignores leftovers.
- The sniff is a new row in the cat sheets.

## Approaches

| | Trade-off |
|---|---|
| **The world says the bowl was just filled, the rules decide what the cat does (chosen)** | Stays pure and testable, next to the yarn and the hungry cat |
| The ViewModel sends the cat to the bowl | Shorter, but a second place that moves the cat, which could fight with sleep, yarn and games |

## Not included

The other sounds of #102, the cat following the food while you drag it, and lines about games, which have their own.
