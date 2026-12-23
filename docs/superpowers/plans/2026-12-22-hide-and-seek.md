# Hide and Seek Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

> **After the first playtest** the box left the living room, any hiding place starts the game, and the pace changed. The design has the current rules; the tasks below are as they were first built.

**Goal:** Tap the cardboard box in the living room and find the cat, three times, by spotting what gives it away.

**Architecture:** A game in progress (`HideGame`) lives inside `CatBehavior`, next to the mouse's `Hunt`, so the cat and the game always change in one step. `CatBehaviorRules.tick` hands over to a new pure `HideRules` while a game is on. `BehaviorEngine` starts, guesses and stops, and reports each finished game exactly once. The hidden cat isn't drawn; the screen draws a small giveaway sprite behind the furniture, which moves out of the cached room picture and into the depth-sorted sprites.

**Tech Stack:** Kotlin, Jetpack Compose, Room, `SoundPool`, Python scripts run with `uv` (Pillow, numpy).

**Spec:** `docs/superpowers/specs/2026-12-22-hide-and-seek-design.md`

## Global Constraints

- Work in `.worktrees/mouse-on-a-string`, on `feat/hide-and-seek`. Don't touch the main checkout.
- Every Gradle command needs `JAVA_HOME=/opt/android-studio-quail3/jbr ANDROID_HOME=$HOME/Android/Sdk` and `--configuration-cache`.
- Per task, run only the named test classes plus `ktlintCheck`. The full suite runs in Task 7.
- Stop your own Gradle and Kotlin daemons by PID when done. Never use `./gradlew --stop`.
- `domain/` has no Android imports. Time comes from `Clock`, chance from the injected `Random`. Nothing in the ViewModel collects `state`.
- All drawing is on the art-pixel grid, through `drawArt` or whole art-pixel rects.
- Change art and sounds in `tools/`, then regenerate. Never edit the output files. `box_back.png` and `box_front.png` don't change.
- No database migration.
- Commit messages: `feat:` / `fix:` / `docs:`, ending with `Co-Authored-By: Claude Opus 5.6 <noreply@anthropic.com>`.
- Push and open the pull request only when the user says so.

## Review Focus

1. **Coming back after an hour with the cat hidden:** it strolls out once and the next round starts. The other rounds don't run out at the same moment. (Test in Task 3)
2. **Taps while the eyes are shut, or tapping the box twice to start:** no wrong guess, and no second game. (Task 3)
3. **Picking up the mouse while the cat is hidden:** the game is handed in once, and the cat is visible and hunting. (Task 4)
4. **Switching pets while the cat is hidden:** the first pet gets its rounds, and the new cat is visible and not in a game. (Task 4)
5. **Rotating, or the cat growing up, while it is hidden:** it is still in the same place, at that place's new position. (Task 4)

## File Structure

Paths are under `app/src/main/kotlin/com/pocketpets/app/`; tests mirror them.

| File | Role |
|---|---|
| `domain/behavior/HideRules.kt` (new) | `HidingPlace`, `HideGame`, and everything about the game. All tuning constants |
| `domain/behavior/CatState.kt`, `CatBehavior.kt`, `Anchors.kt`, `CatBehaviorRules.kt`, `BehaviorEngine.kt`, `Round.kt` | New states and fields, the hand-over, handing in a game |
| `domain/StatAdjustments.kt`, `data/repo/PetRepository.kt`, `domain/speech/*` | What a game does for the pet, and the closing lines |
| `ui/pet/HabitatLayout.kt`, `RoomBackdrop.kt`, `PetScreen.kt`, `PetViewModel.kt`, `CatAnimations.kt`, `CatEffects.kt` | The new room, wiring, poses |
| `ui/pet/HideAndSeek.kt` (new) | Giveaways, the closing eyes, and the tap targets |
| `sound/Sound.kt`, `sound/SoundCues.kt` | Two new sounds and when they play |
| `tools/generate_sprites.py`, `generate_cat.py`, `generate_sounds.py` | Furniture, giveaways, sounds |

---

### Task 1: The new room

**Files:** Modify `tools/generate_sprites.py`, `HabitatLayout.kt`, `RoomBackdrop.kt`, `PetScreen.kt` (`Scene`). Create `HidingPlace` in `domain/behavior/HideRules.kt`. Test `HabitatLayoutTest`, `ScreenRenderTest`.

**Interfaces:**
- Produces: `enum class HidingPlace { Box, Plant, LeftCurtain, RightCurtain, Cubby }`
- Produces: `Anchors.hidingSpots: Map<HidingPlace, Position> = emptyMap()`, the cat's position when it comes out of each place, always inside `catBounds`
- Produces: `HabitatLayout.box: ArtPoint`, `leftCurtain`, `rightCurtain: ArtPoint`, `hidingTargets: Map<HidingPlace, DpRect>`, `hidingBaseline(place): Int`
- Produces drawables `curtain_left`, `curtain_right`, and new `plant`, `cat_tree`

- [ ] **Step 1: Write failing layout tests** in `HabitatLayoutTest`, over (width, height, dpPerArt) of (176, 320, 2.05), (180, 400, 2.2857), (200, 320, 2.0), (800, 360, 1.0), and every stage:
  - `every hiding place can be tapped`: `hidingTargets.keys` is all five; each is at least 48 dp wide and high, inside `0..width` and above `floorBottom`
  - `hiding places don't overlap`: no two targets intersect
  - `a cat can come out of every hiding place`: `catBounds.clamp(spot) == spot` for all five `anchors.hidingSpots`
  - `the box is clear of the bowl's usual place and the bed`: its rect doesn't intersect either on the (180, 400) screen
- [ ] **Step 2: Run them.** `.superpowers/sdd/gt HabitatLayoutTest`. Expected: compile errors for the missing names.
- [ ] **Step 3: Draw the furniture** in `generate_sprites.py`:
  - `plant()`: leaves and pot wide enough to hide the 34-pixel adult cat, no wider than 46 in all
  - `curtains()`: two mirrored pieces that hang from the gold ties (row 45 of the window) to the floor, widening below the sill to 36, with folds and a gold hem as in `window()`, whose own curtains now end at the ties
  - `cat_tree()`: same size, posts and perches; the base becomes a plum cubby about 30 high with a round dark door about 22 across
- [ ] **Step 4: Lay out the room.** Curtains meet the window's ties. Night light centered between the curtains. `box = ArtPoint(4, floorTop + 10)`. Spots for the wall places are at `catBounds.minY`, centered on the place and clamped; the box's has its feet 5 above the bottom of the box. Targets may reach past the art to get to 48 dp in landscape.
- [ ] **Step 5: Draw in depth order.** `paintShell` no longer paints plant and cat tree. `Scene` adds plant, curtains and cat tree at `hidingBaseline(place)`, just above `floorTop + 9` so that a walking cat is always in front of them, and the box as `box_back` (baseline `y + 14`) and `box_front` (`y + 45`).
- [ ] **Step 6: Regenerate and run.** `uv run tools/generate_sprites.py`, then `.superpowers/sdd/gt HabitatLayoutTest RoomBackdropTest ScreenRenderTest`. Expected: PASS, and `git status` shows only `plant`, `cat_tree`, `window` and the two curtains changed among the PNGs.
- [ ] **Step 7: Look at** `pet_baby_day`, `pet_adult_night` and `pet_landscape`. Fix what looks wrong.
- [ ] **Step 8: Commit** `feat: give the living room places to hide in`

### Task 2: Rustle and giggle

**Files:** Modify `tools/generate_sounds.py`, `sound/Sound.kt`. Test `SoundFilesTest`.

**Interfaces:** Produces `Sound.Rustle` (`isVoice = false`) and `Sound.Giggle` (`isVoice = true`).

- [ ] **Step 1: Add both to `Sound`** with `R.raw.rustle` and `R.raw.giggle`, and run `SoundFilesTest`. Expected: fails to compile, as the files don't exist.
- [ ] **Step 2: Write `rustle()`** (leafy bursts of `noise`, about 300 ms, peak 0.35) **and `giggle()`** (three or four short falling "mrrp"s through `voice` and `roll`, low-passed to sound muffled, about 450 ms, peak 0.5).
- [ ] **Step 3: Regenerate and run.** Expected: `SoundFilesTest` passes, and the six old WAVs are unchanged.
- [ ] **Step 4: Commit** `feat: add a rustle and a muffled giggle`

**CHECKPOINT: stop here.** Show the user the room by day, at night and in landscape, and give them the two sound files. Change what they ask for before Task 3.

### Task 3: The rules of the game

**Files:** Modify `domain/behavior/HideRules.kt`, `CatState.kt`, `CatBehavior.kt`, `CatBehaviorRules.kt`. Create `HideRulesTest`.

**Interfaces:**
- Consumes: `HidingPlace`, `Anchors.hidingSpots`
- Produces momentary states `CatState.Counting` (eyes shut), `Hidden`, `Found`, `StrollingOut`
- Produces `CatBehavior.hide: HideGame? = null` and:

```kotlin
data class HideGame(
    val place: HidingPlace,
    val roundStartedAt: Instant,   // when the eyes shut, then when they opened
    val rounds: Int = 0,           // finished
    val wrongGuesses: Int = 0,     // in the whole game
    val wrongThisRound: Int = 0,
    val gaveUpWaiting: Boolean = false, // the cat came out by itself at least once
    val pawsteps: Int = 0,         // scampers heard this round
    val tellUntil: Instant? = null,     // set while something gives the cat away
    val nextTellAt: Instant? = null,
    val behind: Boolean = false,   // coming out, but still behind the furniture
)

object HideRules {
    const val ROUNDS = 3
    fun start(b: CatBehavior, now: Instant, rng: Random): CatBehavior
    fun guess(b: CatBehavior, place: HidingPlace, now: Instant): CatBehavior
    fun stop(b: CatBehavior, now: Instant): CatBehavior      // out at once, Idle, hide = null
    fun isPlaying(b: CatBehavior): Boolean                   // hide != null and not finished
    fun isFinished(b: CatBehavior): Boolean                  // all rounds done and the last show is over
    fun tick(b: CatBehavior, now: Instant, anchors: Anchors, bounds: HabitatBounds, rng: Random): CatBehavior
}
```

Times: eyes shut 2 s, of which the first 400 ms are closing, with the cat still where it was; pawsteps at 400, 850 and 1300 ms. Found and StrollingOut 1.5 s each. Giveaway lengths, gaps, 2 wrong guesses, 15 s and 45 s as in the spec's tables. The cat comes out 30 dp down the floor from its spot, clamped: Found in a 350 ms leap (`lift` peaks at 30, `behind` for the first 40%), StrollingOut on foot.

- [ ] **Step 1: Write failing tests** in `HideRulesTest`, ticking 16 ms at a time with a seeded `Random`:
  - `starts from any state but eating`: for every other state, `Counting` with a game; for `Eating`, and with a mouse out, unchanged
  - `starting again during a game changes nothing`
  - `the cat goes to its hiding place while the eyes are shut`: old position at 300 ms, the place's spot at 500 ms, `Hidden` after 2 s
  - `never hides in the same place twice in a row`: 200 rounds
  - `each round has its own pace`: observed giveaway lengths and gaps per round are within the spec's ranges
  - `gets easier after two wrong guesses` and `gets easier after 15 seconds`: round 3 at round 1's pace
  - `a wrong guess gives the cat away at once`: `tellUntil` set, both counters up by one
  - `guesses don't count while the eyes are shut`
  - `a right guess brings the cat out`: `Found`, `rounds` is 1, `behind` first and then not, `lift` back to 0, in bounds
  - `a cat nobody finds strolls out after 45 seconds`: `StrollingOut`, `gaveUpWaiting`, `rounds` is 1
  - `an hour away costs one round`: tick at +1 h gives `StrollingOut`; the next round then lasts its full 45 s
  - `three rounds and it is over`: `isFinished`, state `Idle`, `rounds` is 3
  - `stopping brings the cat out where it is hidden`: `Idle`, spot position, `lift` 0
- [ ] **Step 2: Run them.** `.superpowers/sdd/gt HideRulesTest`. Expected: compile errors.
- [ ] **Step 3: Implement `HideRules`**, and in `CatBehaviorRules.tick` hand over to it while `isPlaying`, after the mouse and before bed, yarn and bowl. Add a `CatBehaviorRulesTest`: `a sleepy cat plays on instead of going to bed`.
- [ ] **Step 4: Run** `HideRulesTest CatBehaviorRulesTest HuntRulesTest`. Expected: PASS.
- [ ] **Step 5: Commit** `feat: teach the cat to hide`

### Task 4: Playing a whole game

**Files:** Modify `BehaviorEngine.kt`, `Round.kt`, `StatAdjustments.kt`, `PetRepository.kt`, `SpeechBank.kt`, `CatSpeech.kt`, `PetViewModel.kt`. Test `BehaviorEngineTest`, `StatAdjustmentsTest`, `PetRepositoryTest`, `PetViewModelTest`, the `CatSpeech` test. The `PetRepo` fakes in `PetViewModelTest` and `ScreenRenderTest` need the new method.

**Interfaces:**
- Consumes: `HideRules` and `HideGame` from Task 3
- Produces: `data class HideResult(petId: Long, rounds: Int, foundFirstTry: Boolean, interrupted: Boolean)`; `foundFirstTry` means no wrong guess and `gaveUpWaiting` false
- Produces: `BehaviorEngine(…, onHideOver: (HideResult) -> Unit = {})`, `startHiding()`, `guess(place)`, `stopHiding()`
- Produces: `StatAdjustments.hideAndSeek(pet, rounds)`, `PetRepo.hideAndSeek(id: Long, rounds: Int)` (care event `"hide"`), `SpeechBank.afterHiding(foundFirstTry: Boolean): List<Phrase>`
- Produces: `PetViewModel.onHidingPlaceTapped(place: HidingPlace)` (the box starts a game when none is on), `onItemPickedUp()`

- [ ] **Step 1: Write failing tests:**
  - `StatAdjustmentsTest`: 3 rounds give +15 happiness and -3 energy; happiness stops at 100; energy 31 goes to 30; energy 20 stays 20
  - `PetRepositoryTest`: one `hide` event and one write per game
  - `BehaviorEngineTest`: `a finished game is handed in once`; `a game with no finished round isn't handed in`; `switching pets hands in the first pet's rounds`, with the new cat `Idle` and `hide` null; `a hidden cat follows its hiding place to a new room` (`placeIn` with other spots, in `Hidden`)
  - `PetViewModelTest`: `tapping the box starts a game and closes the bubble`; `tapping the plant with no game on does nothing`; `picking up the mouse ends the game and the cat hunts` (handed in once, `hide` null, the cat becomes `Alert`); `the cat has the last word` (a phrase from `afterHiding`); `an interrupted game has no closing line`; `petting and chatter wait until the game is over`; `yarn stays on the floor when a game interrupts play`
- [ ] **Step 2: Run them.** Expected: compile errors.
- [ ] **Step 3: Implement.** Hand in with `getAndUpdate`, as `endRound` does, so that a game can't be handed in twice; `load` ends both kinds of game. `placeIn` puts a cat with a game at its place's spot. `onHidingPlaceTapped` does nothing while the mouse is out. Closing lines: at least four for each outcome. `CareEventEntity.kind`'s comment gets the kinds it is missing.
- [ ] **Step 4: Run** all five classes. Expected: PASS.
- [ ] **Step 5: Commit** `feat: keep score of hide and seek for the cat's sake`

### Task 5: Seeing it

**Files:** Modify `tools/generate_cat.py`, `CatAnimations.kt`, `CatEffects.kt`, `PetScreen.kt`. Create `ui/pet/HideAndSeek.kt`. Test `CatAnimationsTest`, `CatEffectsTest`, `ScreenRenderTest`.

**Interfaces:**
- Consumes: `hidingTargets`, `hidingBaseline`, `HideGame`, `PetViewModel.onHidingPlaceTapped`, `onItemPickedUp`
- Produces drawables `tell_baby`, `tell_juvenile`, `tell_adult`: 4 columns of 32x32 cells; rows ears, tail, paws, eyes; cells 0-1 come into view, 2-3 repeat while it lasts
- Produces `tellFor(place: HidingPlace, stage: GrowthStage): Tell` (sheet, row, offset from the place) and `lidRows(closed: Float, height: Int): Int`

- [ ] **Step 1: Write failing tests:** `CatEffectsTest`: no particles while `Counting`, `Hidden` or `Found`. `CatAnimationsTest`: `Found` leaps, then sits; `StrollingOut` walks south; every place and stage has a tell inside its sheet. `lidRows`: 0 when open, and the two lids meet when shut, for odd and even heights.
- [ ] **Step 2: Run them.** Expected: compile errors.
- [ ] **Step 3: Draw the giveaways** from the same rig parts as the cat, one sheet per stage, and regenerate. The three cat sheets must not change.
- [ ] **Step 4: Draw the game in `Scene`:** no cat or shadow while `Hidden`; the giveaway just behind its furniture's baseline while `tellUntil` is set, from cell 0 each time; the eyes in the cubby after the lighting, so they shine; the cat just behind its place while `behind`; the curtain bulges by one column during its giveaway.
- [ ] **Step 5: Wire up the screen:** five tap targets with a label and a click action (box: "Cardboard box", action "Play hide and seek", or "Look here" during a game; others "Plant", "Left curtain", "Right curtain", "Cat tree cubby", action "Look here"), below the cat's and the bowl's; a tapped place shakes by one art pixel for 400 ms; the wall places take taps only during a game; no cat touch target while `Hidden`; `onItemPickedUp` before anything else when a tray item is picked up; a buzz on `Found`; the box twinkles for a second every 30 while no game is on. The lids close in 300 ms on `Counting` and open in 300 ms on `Hidden`, over the room and under the stats and tray.
- [ ] **Step 6: Add pictures** to `ScreenRenderTest`: eyes half shut and shut; the five giveaways for baby and adult, by day; plant and cubby at night; the leap out of the box and from behind the plant; a tap on the box that starts a game, and a tap on a wrong place during one.
- [ ] **Step 7: Run** `CatAnimationsTest CatEffectsTest ScreenRenderTest`. Expected: PASS. Look at every new picture and fix what looks wrong.
- [ ] **Step 8: Commit** `feat: play hide and seek in the living room`

### Task 6: Hearing it

**Files:** Modify `sound/SoundCues.kt`. Test `SoundCuesTest`.

**Interfaces:** Consumes `HideGame.pawsteps`, `wrongGuesses`, and the four states.

- [ ] **Step 1: Write failing tests:** each new pawstep plays `Scamper`; entering `Hidden` plays `Giggle`; a wrong guess plays `Rustle` and `Giggle`; entering `Found` plays `Trill`; a baby's giggle has rate 1.35; a new round's `pawsteps` going back to 0 plays nothing; a pet switch in the middle of a game plays nothing.
- [ ] **Step 2: Run them.** Expected: FAIL on the missing cues.
- [ ] **Step 3: Implement in `SoundCues.between`** and run again. Expected: PASS.
- [ ] **Step 4: Commit** `feat: hear the cat hide`

### Task 7: Finish

- [ ] **Step 1: Document it** in `CLAUDE.md`: a short "Hide and seek" section after the mouse's, and the plant, curtains and cat tree in "One pixel grid". Commit `docs: describe hide and seek`.
- [ ] **Step 2: Run everything:** `test ktlintCheck :app:lintDebug :app:assembleDebug`. Expected: BUILD SUCCESSFUL, no failed tests. Regenerate art and sounds: `git status` stays clean.
- [ ] **Step 3: Final review** of the whole branch, and fix what it finds.
- [ ] **Step 4: Give the user the APK** to try the game and judge how hard the giveaways are to spot. Tune the constants in `HideRules` to what they say.
- [ ] **Step 5:** Ask before pushing and opening the pull request, "Play hide and seek with the cat", which closes #104.
