# Surprises

**Date:** 2026-12-26
**Status:** Approved 2026-12-26
**Issue:** #79, part of #98
**Goal:** Now and then, when you come back after a while, the cat has been up to something.

"My call" marks a choice made while writing this, not one that was asked for or agreed.

## 1. Why

What was asked for: a surprise that waits for you when you come back ("Just A"), the four small ones together, about 1 time in 4, and "the longer you've been away, the more likely the surprise is a mess."

Today the room is as you left it, except for the meters. A cat that did something while you were gone has a life of its own.

**It works if** you open the app and wonder what it has done this time.

**It has failed if** it feels like a chore, if it gets in the way of what you came to do, or if a mess feels like a punishment for staying away.

## 2. When

- **You have been away from this cat for at least 3 hours.** Time with it in the park counts as being there.
- **Then there is 1 chance in 4,** once for each time you come back. Closing and opening the app doesn't roll again: that takes another 3 hours away.
- **The longer you were away, the likelier it is a mess:**

| Away for | A mess | Something sweet |
|---|---|---|
| 3 hours | 1 in 4 | 3 in 4 |
| 12 hours | about 2 in 4 | about 2 in 4 |
| a day or more | 3 in 4 | 1 in 4 |

- Only the kind changes with time. The chance of a surprise stays 1 in 4, however long you were gone (my call).
- **Never the same one twice in a row** for the same cat.
- **It waits.** It is still there tomorrow if you leave it, and there is no second one on top of it. There is no notification.
- **Each cat has its own.** Switching to a cat you haven't seen for 3 hours counts as coming back to it.

Someone who looks in three times a day, hours apart, sees about five a week.

## 3. The four

**Sweet**

1. **The gift.** Something lies on the rug under a big leaf, and the cat sits beside it, very pleased. Tap it: the leaf flies off, and you see what it is.
   - Two times in three it is an ordinary find that you don't have yet, and it goes on the shelf, or in the cabinet if the shelf is full. Never a rare one or a fish: those are for the park.
   - Otherwise it is one of your own socks. Once you have every ordinary find, it is always the sock (my call).
2. **Asleep in the bowl.** The cat is curled up in its empty bowl. A kitten fits; a grown cat hangs over the sides. Tap it: it wakes, stretches and climbs out, offended. This one is skipped if there is food in the bowl.

**A mess**

3. **The plant.** It lies on its side with soil on the floor, and the cat looks the other way. Tap the plant: it is back up, and the soil is gone. "It was like that when I got here."
4. **The curtain.** The left curtain is out of its tie, and there is a lump in it with a tail sticking out. Tap it three times: it wriggles, wriggles harder, and the cat tumbles out. The curtain is back in its tie.

**Afterwards,** for each of them: the cat says something about it and gets +5 happiness, as for petting. A mess costs nothing, however long it lay there.

## 4. My calls for the odd cases

- **You can ignore it.** Feeding, cleaning, the park and the mouse all work as always. The gift and the plant stay where they are, and the cat gets on with its day.
- **A cat in the bowl or the curtain gets out by itself** as soon as you take anything from the tray or want to go out. That ends the surprise, without the +5.
- **Hide and seek:** tapping the plant or the curtain sorts out the surprise first; the next tap starts a game. If you start one somewhere else, the plant is back up when you open your eyes.
- **At night** a cat that is sleepy goes to bed once you have freed it.
- **A new cat,** and every cat right after this update, starts counting from the first time you see it, so nothing happens on the first visit.
- **If the phone's clock is turned back,** nothing happens until 3 hours have really passed again.
- **TalkBack** names each one and what a tap does, such as "The plant has fallen over. Put it back."

## 5. What has to be drawn

You see these before any of it is built:

- the leaf with something under it, and the sock
- the plant on its side, with soil
- the curtain out of its tie, with the lump and tail in three stages of wriggling
- the cat asleep in the bowl, at all three ages
- the cat looking the other way

Sitting proudly, stretching and tumbling out can use poses the cat has. The sounds are ones there are: rustle, thump, trill and meow.

## 6. Approaches

| | Trade-off |
|---|---|
| **The first four together (picked)** | Enough to keep you guessing, and all share the same rules |
| The gift alone, more later | The quickest, but always the same thing |
| All five, with yarn all around the room | The yarn is really a small game with its own touch handling |

Things that happen while you watch, such as a butterfly, were left out: on a short visit you would often miss them.

## 7. For the builder

- **Rules stay pure:** when, which and what is in the gift, in one file in `domain/`, with its constants and an injected `Random`. Everything is decided at the moment of coming back. The background worker has no part in it.
- **Coming back** is both opening the app and returning to it while it is still in memory, as well as switching cats.
- **Saved per cat,** in a table of its own that goes with the pet: when it was last seen, the surprise that is waiting, what is in the gift, and which one came last. Database version 3 to 4, with a migration and its test: a wrong one deletes every pet.
- **When the cat was last seen** has to be right even if Android closes the app without warning.
- **Sorting out a surprise** goes through `PetRepo` in one transaction: the +5, the find and clearing the surprise. A double tap or a restart must not give a gift twice or lose it.
- **A cat in the bowl or curtain** is held there by the surprise, so it doesn't wander, eat or go to bed until it is out.
- **Positions come from `HabitatLayout`,** also in landscape and on a small phone. The fallen plant and the gift must not lie under the bed, on the bowl or over a poop's target.

## 8. Checking it

- **Rules:** nothing before 3 hours; 1 in 4 over many returns with a fixed seed; the share of messes at 3 hours, 12 hours and a day; never twice in a row; no bowl with food in it; the gift is always new, never rare and never a fish.
- **Saving:** the migration keeps every pet; a surprise survives a restart; a gift is given once.
- **Living with the rest:** food, brush, yarn, mouse, lead and hide and seek with each of the four waiting; switching cats with one waiting.
- **Pictures:** all four, at each age and time of day, in landscape and on a small phone.
- **By hand, on a phone:** whether 1 in 4 feels right after a week.

## 9. Not included

Yarn around the room, a butterfly or other visitors, notifications, and new sounds.
