# A walk to the park

**Date:** 2026-12-23
**Status:** Approved 2026-12-23
**Issue:** #105 (part of #98)
**Goal:** Take the cat for a walk in the park. It searches where you point, finds small things, and brings one of them home to show on the shelf.

"My call" marks a choice made while writing this, not one that was asked for or agreed.

## 1. Why

What was asked for: "we are going for a walk. The cat can go and search the park to bring back small items to display. The cat can explore the edge of a fish pond and try to catch a fish." You can find several things, but bring only one back.

**It works if** you hesitate between the marble and the feather, and go back tomorrow for the one you left behind.

**It has failed if** searching feels like working through a list, if the cat ignoring you is annoying instead of funny, or if the living room gets cluttered.

## 2. The walk

### Going

A red lead hangs on a hook in the living room, under the picture of the fish. Tap it and you are off. The cat can go at any age and in any mood, but not when:

| | What happens instead |
|---|---|
| It is night (22:00 to 7:00) or it is lying asleep | It mumbles, as when you tap a sleeping cat |
| It has less than 40 energy | It says it is too tired |
| It is eating | The meal comes first |

Going for a walk ends any game in the living room, as picking something up from the tray does.

### In the park

The park is a little over three screens wide (my call), with the gate in the hedge at the left end and the path running through it, and has the light of the time of day.

```
 gate   bush   bench   flowers  |  log   POND   reeds  |  leaves   wall   hollow tree
 [||]   (##)   |--|     *** *   |  ===  ~~~~~~   |||   |   ,.,.    ####      (@)
 -------------------------------- path -------------------------------------------------
```

- **Tap a place and the cat trots there** and searches it for about 2 seconds. The view follows the cat. Swipe to look around without walking.
- **Eight places to search:** bush, bench, flowers, log, reeds, leaves, wall and hollow tree. Each can be searched once per walk. The pond is scenery until step 2.
- **What is where changes every walk.** One to three places hold something: 30% one, 40% two, 30% three.
- **A place with something in it gives a small sign** now and then, a rustle or a glint, but so does one empty place. Looking closely helps; it doesn't give everything away (my call).
- **Six searches, then the cat is tired.** Six paw prints at the top of the screen fade one by one. With eight places, you can't search everything. After the last one the cat turns for home by itself.
- **Go home sooner** by tapping the gate, or the home button beside the paw prints, which is always in view.

A walk takes about 2 minutes: simulated, the cat is busy for 80 seconds of it. There is no clock on it.

### Distractions

On about one trip in four, and at most twice per walk, the cat stops halfway with its ears up. Something has caught its eye: a butterfly, or something moving in the grass. It runs off after that instead.

- **It costs you nothing:** a distraction uses no paw print. It leads into the open grass, never to one of the eight places, so yours is still there to search. The cat waits for you to point again.
- **It is usually worth it:** 60% of the time there is a find in the grass, on top of the one to three.

### Keep or swap

The cat carries what it found in its mouth, where you can see it, for the rest of the walk. When it finds something else, you choose: keep the one you have, or swap. The other one is gone. The card shows both, with a mark on anything you already have. If the last search finds something, you choose before the cat turns for home.

### Coming home

The cat walks in and puts its find on the shelf, with a sparkle and something to say. If it found nothing, it has something to say about that too. The first walk ever always finds something (my call).

For the cat, once, at the end of the walk:

- **Energy:** -15 for a walk with at least one search, and never below 30, as with the games.
- **Happiness:** +2 per place searched, up to +12.

**If you leave the app,** the walk waits for you. If Android closes the app meanwhile, the cat is home when you come back, with whatever it was carrying.

## 3. What there is to find

24 things: 16 common, 5 rare and 3 fish. The fish come with the pond.

| | |
|---|---|
| **Common** | Feather, acorn, pine cone, pebble, red leaf, bottle cap, lost button, snail shell, daisy, twig, chestnut, half an eggshell, paper boat, bit of ribbon, tennis ball, blue marble |
| **Rare** | Four-leaf clover, silver key, old coin, fossil, star stone |
| **Fish** | Goldfish, koi, moonfish |

- One find in eight is rare (12%).
- Four times in ten, a find is picked from what you don't have yet.
- **How long it lasts:** in 2,000 simulated collections, the common ones took about 18 walks, and all 21 about 29 (nine in ten were done within 47). At one or two walks a day, that is two to four weeks.

A duplicate can be brought home but changes nothing. It is there to be left behind.

## 4. At home

- **The shelf** loses its books, fishbowl and plant, and holds up to four finds on two planks. It starts out empty. In a wide window it stands on the floor beside the cat tree, where the stats panel doesn't cover it.
- **A new find goes on the shelf** while there is room. After that it goes straight to the cabinet.
- **Tap the shelf to open the cabinet:** everything there is to find, with a dark outline for what is missing. The three fish join it with the pond, so there is never an outline you can't fill. Tap a find to see its name, who found it and when, and to put it on the shelf or take it off. If the shelf is full, you choose which one makes room.
- **One collection for all your cats.**

## 5. The pond (step 2)

Tap the pond and the cat creeps along the edge and crouches. A shadow glides closer. **Tap when it is right in front of the cat** and it swipes.

- **Too early or too late:** a splash, and a wet and offended cat. Each go costs a paw print, so you can stop and search elsewhere.
- **A catch:** carry it home as your one thing, or let the cat eat it there and then, for +15 food. Most fish are plain ones that can only be eaten. One in four is a goldfish, koi or moonfish, which stands on the shelf in its own little bowl.
- The timing is set by playing it. It gets its own short design when step 1 is done.

## 6. A problem to fix first

**Cats don't sleep enough.** A cat loses 60 energy in a day (15 hours at 4) but a night gives back only 54 (9 hours at 6). It loses a little more every day, and after about nine days it is sleepy from 13:00, every day. That is so today, without a park. With one walk a day it would be from 9:30.

**The fix (my call):** a night gives back 12 an hour, so every cat wakes up full. Then energy becomes a budget for the day:

| Walks that day | The cat gets sleepy at |
|---|---|
| None | Bedtime, 22:00 |
| One | About 20:45 |
| Two | About 17:00 |

It is a small change with its own pull request, before the park.

## 7. Approaches

| | Trade-off |
|---|---|
| **The park is its own place (picked)** | A new screen with its own rules, using the cat's drawings, sounds and lighting. The living room and its games can't break. No mouse on a string there at first |
| One engine for every place | The mouse would work there from the start, but about 1,300 lines that work today would have to be rebuilt first |
| A game inside the living room's code | Fewest new files, but bed, bowl, sleep and yarn would all need exceptions outdoors |

## 8. Constraints for the builder

- **Rules stay pure:** `domain/park/`, with a walk as data and a `tick`, as `HideRules` does it. Chances and times are named constants in one place. The random choices use an injected `Random`.
- **Decide what is hidden where when the walk starts,** so that nothing depends on the order of taps.
- **Only while watched.** The walk moves only while its screen is showing.
- **`ParkLayout` is the single source** for where things are, as `HabitatLayout` is for the room: drawing, targets and where the cat stands. Every target is at least 48 dp each way, and none overlap. It must work in the narrowest window (176 art pixels) and in landscape.
- **One pixel grid.** The view scrolls in whole art pixels. Background, path and foreground come from `tools/generate_park.py`.
- **The find is drawn in the mouth of the existing walk drawings,** at a point given per stage and direction. No new walk rows.
- **One write per walk** through `PetRepository.mutate()`, as a care event of its own kind, for the pet that went, even if another pet is active by then.
- **Database:** version 3, with a tested migration. A table for finds: which one, which pet, when, and its place on the shelf. One row for the find that is being carried, written when it is picked up and turned into a find on arrival, or at the next start if the app was closed. Never both.
- **Shelf and lead are targets in `HabitatLayout`,** and must not overlap the hiding places.
- **Labels for TalkBack** on the lead, shelf, cabinet, places in the park and the keep-or-swap card. A label may say "rustling" when there is a sign to see, and nothing more.
- **Sounds:** step 1 uses what there is (sniff, rustle, trill, pickup). Step 3 added a splash, a wet cat shaking itself, the gate on the way in and out, and a bird by day or a cricket from dusk, every 10 to 25 seconds.

## 9. Checking it

Tests first, as `CLAUDE.md` asks.

- **Rules:** six searches and home; each place once; one to three finds, always one on the first walk; distractions cost nothing and come at most twice; keep and swap; the shares of rare and new finds over many walks with a fixed seed.
- **Saving:** the migration keeps existing pets; leaving, closing and switching pets in the middle of a walk never loses or doubles a find; one write per walk.
- **Layout:** the target rules, for every stage and for narrow, normal and landscape windows.
- **Pictures** (`ScreenRenderTest`): all three parts of the park at each time of day; each stage carrying something each way; the card; the shelf empty and full; the cabinet.
- **By hand, on a phone:** whether the signs help, whether distractions stay funny, and whether a walk is the right length.

## 10. Order of work

Each is its own pull request, with a build to play first.

1. **Energy fix** (section 6).
2. **Step 1: the walk, the shelf and the cabinet.** Pictures of the park and the 21 finds come to you first, before any game is built on them.
3. **Step 2: the pond.**
4. **Step 3: polish from playing it,** with the park's own sounds.

## 11. Not included

The mouse on a string in the park, other animals to meet, weather, trading or selling finds, and random events at home (#79).

## 12. Left to the builder

The names in the code, the exact place of everything in the park, how the signs look, the cabinet's layout, and the cat's lines (about five each for: setting off, too tired, coming home with something, with something rare, and with nothing).
