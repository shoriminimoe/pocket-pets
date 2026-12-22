# Mouse on a string

**Date:** 2026-12-22
**Status:** Approved 2026-12-22
**Issue:** #100 (part of #98). Needs #99 (energy clock) and PR #96 merged first.
**Goal:** The first real game with the cat: dangle a toy mouse, and the cat stalks, chases and pounces on it. It also brings the game its first sounds.

"My call" marks a choice made while writing this, not one that was asked for.

## 1. Why

Check-ins last a few minutes, and there is little to do in them. Every toy today is "drop it and watch". What was asked for: real games with the pet, a mouse on a string that the cat chases around, and sounds.

**It works if** you pick up the mouse to feed the cat and find you've played for a minute, and if teasing the cat (letting it get ready, then whisking the mouse away) is fun with no score at all.

**It has failed if** the cat trails after your finger like a cursor, if it always or never catches the mouse, or if playing leaves the cat worse off.

## 2. How it plays

The mouse is a fifth item in the tray. Touch it and a short rod reaches up from your finger, with the mouse hanging from its tip on a string. At rest the mouse is where other carried items sit, 64 dp above the finger, so your hand doesn't cover it.

```
          rod tip
         /   |
        /    |  string
       /     |
      /    🐭          🐈  ...wiggle...
     👆
```

The mouse has weight: it lags behind, swings past and settles.

### What the cat does

| Moment | What you see |
|---|---|
| Mouse appears | Ears up and a chirp. A sleeping cat wakes and gets up. |
| Mouse is far away or moving fast | The cat runs after it, much faster than it walks. After 3 seconds it leaps anyway, so waving the mouse about nonstop still gets pounces. |
| Mouse is close and slow | The cat creeps up, crouches and wiggles for 0.6 to 1.4 seconds. **This is your cue to whisk it away.** Whisking it away mid-wiggle sets off the pounce, at the spot the mouse just left. |
| Pounce | It leaps to where the mouse was when it took off. Move in time and it misses. |
| Miss | It lands with a thump, looks around for half a second, and goes again. |
| Catch | It hugs and bats the mouse for 1.5 seconds with the string pulled tight. The phone gives a short buzz. Then it lets go and play continues. |
| Mouse held up over the wall | The cat waits underneath and leaps straight up. Within about a cat's height of the floor it can catch it; higher than that is out of reach. |

### How a round ends

- **You let go.** The mouse goes back to the tray and the cat says something about how it went: smug if it caught the mouse, outraged if it never did.
- **The cat is worn out**, after 15 leaps or 90 seconds. It has its say, then flops down on the spot, happy, for 10 seconds. Pick the mouse up again after that for another round.
- **You leave the app or switch pets.** The round is saved as it stands, without the closing line.

There is no timer on screen and no score (my call: a score would turn a cozy minute into a test). The closing line does that job.

### What it does for the cat

Added once, when the round ends:

- **Happiness:** +2 per leap, up to +20. Misses count too, so teasing isn't punished.
- **Energy:** -1 per leap, up to -10, and playing never takes it below 30, the point where the cat turns sleepy. A cat already below 30 loses nothing.

A round with no leaps changes nothing and gets no closing line.

### Other situations

- **Every mood plays.** A hungry, sad or sleepy cat still joins in, and goes back to bed or the bowl afterwards.
- **Eating:** it finishes its mouthful first (5 seconds at most).
- **Yarn on the floor** is ignored during a round and left where it is.
- **Petting** does nothing during a round.
- **An open speech bubble** closes when the mouse comes out.
- **Growth stages:** a baby runs slower (110 dp/s against 150) and leaps shorter.

## 3. Sounds

Six short sounds: mouse squeak, chirp, scampering paws, leap ("mrrp!"), landing thump, and a happy trill for a catch. A baby's voice is higher than an adult's, made by playing the same sounds faster.

- **Style (my call):** retro, to match the 16-bit look, and made by a script, `tools/generate_sounds.py`, as the art is. No recordings to find or license.
- **Settings:** one "Sounds" switch, on by default.
- **Good manners:** no sound while the phone is on silent or vibrate, and music or podcasts keep playing.
- **You listen first.** Claude can check a sound's length, pitch and loudness but can't hear it. The sound files go to you before they are wired into the game.

Sounds for everything else are in #102. No background music.

## 4. Approaches

**Where games happen** (picked in conversation):

| | Trade-off |
|---|---|
| A. Living room only | Closest to the pet and the quickest, but no walk or park |
| B. A menu of mini-game screens | Deeper games, but cut off from the pet, each with its own art and controls |
| **C. Living room, plus a park later (picked)** | Feels like your pet, and the park can reuse the same games |

**How you control the mouse** (my call):

| | Trade-off |
|---|---|
| **Hold and dangle (chosen)** | You are playing the whole time, and it works like the tray's other items |
| Fling it and it runs around by itself | Can be played with a tap, but you go back to watching. A good later toy for #77 |

## 5. Constraints for the builder

- **Rules stay pure.** The cat's new behavior goes in its own pure file next to `CatBehaviorRules`, which hands over to it, and the mouse's swing is a pure function of the last position, the rod tip and the elapsed time. Speeds, times and distances are named constants in one place, because they will be tuned by playing.
- **Only while watched.** The swing and the chase run inside `BehaviorEngine`'s existing loop, so they stop when the screen goes away. Nothing in the ViewModel collects `state`.
- **Count leaps and catches in the cat's own state.** A flow can skip values, so counting by watching for changes could miss some. A missed sound is harmless; a miscounted round isn't.
- **One database write per round**, through `PetRepository.mutate()`, recorded as a `play` care event for the pet that played.
- **The mouse in hand is never saved.** New cat states are stored as `Idle`, as `Eating` and `Playing` are. No database migration.
- **Priority:** the mouse comes before bed, yarn and bowl. The order of the other three doesn't change.
- **One pixel grid.** The rod, string and mouse are drawn in art pixels, with no smooth lines.
- **Art:** the yarn row already has the crouch, wiggle, leap and paw-swipe, facing east. It needs a west-facing copy, a run in both directions and a flop, for all three stages. Running toward or away from the viewer can use the walk, played faster. Change `generate_cat.py`, never the PNGs.
- **Tray:** five slots of 40 art pixels don't fit in the narrowest screen (176), so slots become 34 wide. The 32-pixel icons still fit. There is no room for a sixth, so the next toy needs a toy box (#77).
- **Sound player:** Android's `SoundPool` at media volume, without taking audio focus. Which sound to play is a pure function of the cat before and after, so it can be tested without audio.

## 6. Checking it

Tests first, as `CLAUDE.md` asks.

- **Rules:** chases a fast mouse, crouches at a slow one, misses if the mouse moves away, catches if it doesn't, waits under one that is out of reach, wakes from sleep, gets worn out. No wandering out of bounds.
- **Swing:** settles under the rod tip, and stays stable when a frame takes too long.
- **Round:** rewards and limits, energy never pushed below 30, one write, and the right pet credited after a switch.
- **Sounds:** the switch and silent mode are respected.
- **Pictures** (`ScreenRenderTest`): five-slot tray, mouse in hand, mid-leap, caught, worn out, and landscape.
- **By hand, on a phone:** whether it's fun. Tests can't answer that, so the first playable build goes to you for tuning before the pull request is finished.

## 7. Not included

Tap to talk (#101), other sounds (#102), more toys (#77), scores or records, and a TalkBack way to play. The tray can't be used with TalkBack today; that is #81.

## 8. Left to the builder

Names and number of the new states, how the mouse's position reaches the screen, the exact swing formula, how many frames the run has, and the wording of the closing lines (about four for each outcome, in the style of `CatSpeech`).
