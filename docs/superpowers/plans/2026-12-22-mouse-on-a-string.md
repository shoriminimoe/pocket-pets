# Mouse on a String Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Let the player dangle a toy mouse that the cat stalks, chases and pounces on, with the game's first sounds.

**Architecture:** The mouse in hand (`Lure`) lives inside `CatBehavior`, so the cat and mouse always change together, in one emission per frame. `CatBehaviorRules.tick` steps the mouse's swing and hands over to a new pure `HuntRules` while there is a mouse to chase. `BehaviorEngine` reports each finished round exactly once; the ViewModel turns that into one database write and a closing line. Sounds are worked out by a pure function from the cat before and after.

**Tech Stack:** Kotlin, Jetpack Compose, Room, DataStore, `SoundPool`, Python scripts run with `uv` (Pillow, numpy).

**Spec:** `docs/superpowers/specs/2026-12-22-mouse-on-a-string-design.md`

## Global Constraints

- Work in `.worktrees/mouse-on-a-string`. Don't touch the main checkout; other sessions use it.
- Every Gradle command needs `JAVA_HOME=/opt/android-studio-quail3/jbr ANDROID_HOME=$HOME/Android/Sdk`. The JDK in `/usr/lib/jvm` has no compiler. Keep the same `JAVA_HOME` throughout, so one daemon serves every run.
- Add `--configuration-cache`, which lets lint and tests run side by side. Put everything a step needs in one Gradle call.
- Per task, run only the named test classes plus `ktlintCheck`. The full suite runs in Task 9.
- Stop your own Gradle and Kotlin daemons by PID when done. Never use `./gradlew --stop`.
- `domain/` has no Android imports. Time comes from `Clock`. Nothing in the ViewModel collects `state`.
- All drawing is on the art-pixel grid, through `drawArt` or whole art-pixel rects.
- Change art and sounds in `tools/`, then regenerate. Never edit the output files.
- No database migration.
- Commit messages: `feat:` / `fix:` / `docs:`, ending with `Co-Authored-By: Claude Opus 5.6 <noreply@anthropic.com>`.
- Pushing and opening pull requests: Task 1 and Task 9 only.

## Review Focus

1. **Pets switched mid-round with a second finger:** the first pet gets the round, the mouse is gone, and the new cat isn't hunting. (Test in Task 6)
2. **Drag cancelled by a call, rotation or the home gesture:** the round is saved without a closing line, and no mouse is left hanging. (Task 7)
3. **Mouse held over the tray, or past the edge of the screen:** the cat stays inside its bounds. (Task 5)
4. **A long stutter during a leap:** the cat lands on its target instead of flying past it. (Task 5)
5. **Tapping the mouse over and over:** no stats, no database writes, no closing line, and the cat settles back to normal. (Task 6)

## File Structure

Paths are under `app/src/main/kotlin/com/pocketpets/app/`; tests mirror them.

| File | Role |
|---|---|
| `domain/behavior/Lure.kt` (new) | The mouse in hand, and `LureRules` for its swing |
| `domain/behavior/HuntRules.kt` (new) | `Hunter`, `Hunt`, `Leap`, and everything the cat does about the mouse. All tuning constants |
| `domain/behavior/CatBehavior.kt`, `CatState.kt`, `CatBehaviorRules.kt`, `BehaviorEngine.kt` | New fields and states, the hand-over, rounds |
| `domain/StatAdjustments.kt`, `data/repo/PetRepository.kt` | What a round does for the pet |
| `domain/speech/*` | Closing lines |
| `ui/pet/MouseInHand.kt` (new) | Draws the rod, string and mouse |
| `ui/pet/HabitatLayout.kt`, `CatAnimations.kt`, `CatEffects.kt`, `PetScreen.kt`, `PetViewModel.kt` | Paw positions, poses, wiring |
| `ui/inventory/Item.kt`, `InventoryTray.kt`, `DropTargets.kt` | Fifth tray slot |
| `sound/Sound.kt`, `sound/SoundCues.kt`, `sound/SoundPlayer.kt` (new) | The sounds, when they play, and playing them |
| `data/settings/`, `ui/settings/` | The "Sounds" switch |
| `tools/generate_sounds.py` (new), `res/raw/*.wav` | The sound files |

---

### Task 1: Energy recharges on local time (#99)

Its own branch, `fix/energy-local-time`, from `origin/main`, and its own pull request. Then rebase `feat/mouse-on-a-string` onto it.

**Files:** Modify `domain/StatDecay.kt`, `data/repo/PetRepository.kt`, `di/AppContainer.kt`, `ui/pet/PetViewModel.kt`. Test `StatDecayTest`, `PetRepositoryTest`, `PetCareWorkerTest`.

**Interfaces — Produces:** `StatDecay.tick(pet: Pet, now: Instant, zone: TimeZone): Pet` and `PetRepository(db, clock, zone: TimeZone)`. No default zone, so no caller can forget it.

- [ ] **Step 1: Write the failing tests** in `StatDecayTest` (existing tests pass `TimeZone.UTC`):

```kotlin
private val chicago = TimeZoneContext.System.get("America/Chicago") // UTC-6 in January

@Test fun `energy recovers during the local night`() {
    val elevenPm = Instant.parse("2026-01-02T05:00:00Z")
    val out = StatDecay.tick(pet(energy = 50f, lastTickAt = elevenPm), elevenPm.plusHours(1), chicago)
    assertThat(out.stats.energy).isWithin(0.01f).of(56f)
}

@Test fun `energy drains in the local evening even when it is night in UTC`() {
    val fivePm = Instant.parse("2026-01-01T23:00:00Z")
    val out = StatDecay.tick(pet(energy = 50f, lastTickAt = fivePm), fivePm.plusHours(1), chicago)
    assertThat(out.stats.energy).isWithin(0.01f).of(46f)
}
```

- [ ] **Step 2: Run `StatDecayTest`.** Expected: doesn't compile, because `tick` takes two arguments.
- [ ] **Step 3: Implement.** Remove the fixed `zone`. `AppContainer` passes `TimeZone.currentSystemDefault()`; the ViewModel passes the `zone` it already has.
- [ ] **Step 4: Run `StatDecayTest`, `PetRepositoryTest`, `PetCareWorkerTest`, `PetViewModelTest`.** Expected: PASS.
- [ ] **Step 5: Commit** `fix: recharge energy overnight in local time, not UTC`, push, and open a pull request that closes #99.

---

### Task 2: The six sounds, for listening

**Files:** Create `tools/generate_sounds.py`, `app/src/main/res/raw/{squeak,chirp,scamper,leap,thump,trill}.wav`, `sound/Sound.kt`. Test `sound/SoundFilesTest.kt`.

**Interfaces — Produces:** `enum class Sound(@RawRes val resId: Int, val isVoice: Boolean) { Squeak, Chirp, Scamper, Leap, Thump, Trill }`. Voices are `Chirp`, `Leap` and `Trill`.

- [ ] **Step 1: Write the failing test** `SoundFilesTest` (Robolectric), looping over `Sound.entries` and parsing each WAV header:

```kotlin
assertThat(wav.sampleRate).isEqualTo(22_050)
assertThat(wav.channels).isEqualTo(1)
assertThat(wav.bitsPerSample).isEqualTo(16)
assertThat(wav.durationMs).isIn(60..700)
assertThat(wav.peak).isIn(0.2f..0.8f)            // audible, never clipping
assertThat(abs(wav.samples.first())).isLessThan(0.02f) // no click at either end
assertThat(abs(wav.samples.last())).isLessThan(0.02f)
```

- [ ] **Step 2: Run it.** Expected: doesn't compile.
- [ ] **Step 3: Write the script.** PEP 723 header like the other tools, `numpy==2.3.5` only, WAVs written with the standard `wave` module, any noise from a fixed seed. Pulse or triangle waves with a pitch curve and a short fade at each end:

| Sound | Character | Length |
|---|---|---|
| squeak | two quick rising blips, 1.8 to 2.6 kHz | 140 ms |
| chirp | "prrt?": rolled, rising 500 to 900 Hz | 220 ms |
| scamper | six soft noise ticks, speeding up | 420 ms |
| leap | "mrrp!": rising 400 to 1000 Hz with a flick at the end | 200 ms |
| thump | falling 160 to 70 Hz with a puff of noise | 120 ms |
| trill | three happy rising warbles | 550 ms |

- [ ] **Step 4: Run the script twice.** Expected: `git status` shows no change after the second run. Run `SoundFilesTest`. Expected: PASS.
- [ ] **Step 5: Commit** `feat: add sounds for playing with the cat`.
- [ ] **Step 6: Ask Sam to listen**, giving the folder path and a play command. Tasks 3 to 7 can go on meanwhile. **Task 8 waits for a yes.**

---

### Task 3: The mouse's swing

**Files:** Create `domain/behavior/Lure.kt`. Test `LureRulesTest`.

**Interfaces — Produces:**

```kotlin
/** The toy mouse in the player's hand. All dp; velocity in dp per second. */
data class Lure(val rodTip: Position, val position: Position, val velocity: Position, val spent: Boolean = false) {
    val speed: Float
}
object LureRules {
    const val STRING_DP = 48f
    fun pickedUp(rodTip: Position): Lure   // hanging still, STRING_DP below the tip
    fun step(lure: Lure, dtSeconds: Float): Lure
}
```

`spent` means the cat has worn itself out on this mouse and ignores it until it is picked up again.

- [ ] **Step 1: Write the failing tests:**

```kotlin
@Test fun `a mouse just picked up hangs still under the rod`()   // position == tip + (0, 48), speed == 0
@Test fun `the mouse lags behind a moving rod`()                 // tip jumps 100 right, after 16 ms: 0 < moved x < 50
@Test fun `the mouse swings past and then settles`()             // tip jumps 100 right: some x > 100; after 2 s within 1 dp, speed < 5
@Test fun `a slow frame does not fling the mouse away`()         // 50 steps of 0.1 s after the jump: always within 200 dp of the tip
```

- [ ] **Step 2: Run them.** Expected: doesn't compile.
- [ ] **Step 3: Implement `step`** as a damped spring toward the resting point: `accel = ω²·(rest − position) − 2·ζ·ω·velocity`, with `ω = 14`, `ζ = 0.35`. Update velocity before position, in slices of at most 8 ms.
- [ ] **Step 4: Run them.** Expected: PASS. **Step 5: Commit** `feat: add a toy mouse that swings from a rod`.

---

### Task 4: Poses for the hunt

**Files:** Modify `tools/generate_cat.py`, the three `cat_*.png`, `domain/behavior/CatState.kt`, `ui/pet/CatAnimations.kt`, `ui/pet/CatEffects.kt`, `PetScreen.kt` (the `forState` call), `data/repo/PetRepository.kt`. Test `CatAnimationsTest`, `CatEffectsTest` (new), `PetRepositoryTest`, `ScreenRenderTest`.

**Interfaces — Produces:**

- `CatState` gains `Alert, Chasing, Stalking, Leaping, Landed, Caught, WornOut`, and `val momentary: Boolean`: true for all of those plus `Eating` and `Playing`.
- `CatAnimations.forState(state, stage, mood, loved, facing: Direction = Direction.SOUTH)`. `facingFor` still returns SOUTH for everything but `Walking`.

New sheet rows (`ROWS = 15`): 11 run west, 12 run east (8 frames each), 13 play west (row 7 mirrored and re-lit, as walking west is), 14 worn out (4 frames, flopped on its side, panting, eyes happy). The run is a stretched gallop: front and back legs work in pairs, with more reach and body bob than the walk.

| State | Row and cells | Frame time |
|---|---|---|
| Alert | 4: 6, 6, 0 | 130 ms |
| Chasing west / east | 11 / 12: all 8 | 60 ms |
| Chasing north / south | walk rows 1 / 0: all 8 | 55 ms |
| Stalking west / other | 13 / 7: 0, 1, 2, 1 | 110 ms |
| Leaping west / other | 13 / 7: 3, 4 | 175 ms |
| Landed | 4: 7, 7, 0 | 170 ms |
| Caught west / other | 13 / 7: 5, 6, 7, 6 | 110 ms |
| WornOut | 14: all 4 | 260 ms |

- [ ] **Step 1: Write the failing tests:**

```kotlin
// CatAnimationsTest; the existing "every combination" test now passes facing to forState too
@Test fun `hunting poses face the mouse`()   // WEST and EAST differ for Chasing, Stalking, Leaping, Caught
@Test fun `running is faster than walking`() // frameMs of Chasing < frameMs of Walking, for all four facings
// CatEffectsTest
@Test fun `a sleepy cat has no zzz while it hunts`() // empty for Alert, Chasing, Stalking, Leaping, Landed
@Test fun `a cat that caught the mouse sings`()      // Caught → fx_note
@Test fun `a worn out cat is happy`()                // WornOut → fx_heart, whatever the mood
// PetRepositoryTest
@Test fun `momentary states are saved as idle`()     // for every CatState with momentary == true
```

- [ ] **Step 2: Run them.** Expected: doesn't compile.
- [ ] **Step 3: Implement**, and regenerate the sheets. `saveEnvironment` uses `momentary` instead of naming states.
- [ ] **Step 4: Add render tests** `pet_adult_running`, `pet_adult_leaping`, `pet_baby_leaping` and `pet_adult_worn_out`, which set the state by hand as `adult playing with yarn` does.
- [ ] **Step 5: Run the four test classes, then look at the new pictures and an enlarged view of rows 11 to 14 for all three stages.** Expected: PASS; the legs read as a run, west and east are lit from the same side, nothing is cut off by the cell.
- [ ] **Step 6: Commit** `feat: draw the cat running, pouncing both ways and flopping`.

---

### Task 5: The hunt

**Files:** Create `domain/behavior/HuntRules.kt`. Modify `CatBehavior.kt`, `CatBehaviorRules.kt`, `ui/pet/HabitatLayout.kt`. Test `HuntRulesTest` (new), `CatBehaviorRulesTest`, `HabitatLayoutTest`.

**Interfaces — Consumes:** `Lure`, `LureRules` (Task 3), the new states (Task 4). **Produces:**

```kotlin
/** What a cat's build means for hunting. Paws are offsets from its Position, in dp. */
data class Hunter(
    val pawsEast: Position = Position(0f, 0f), val pawsWest: Position = Position(0f, 0f),
    val leapHeight: Float = 90f, val leapRange: Float = 90f, val runSpeed: Float = 150f,
)
data class Leap(val from: Position, val to: Position, val height: Float, val startedAt: Instant)
/** One round so far. Taken away when the round is reported, which can be in mid-leap. */
data class Hunt(val startedAt: Instant, val leaps: Int = 0, val catches: Int = 0)

// CatBehavior gains:  val lure: Lure? = null,  val hunt: Hunt? = null,  val leap: Leap? = null,  val lift: Float = 0f  (dp off the floor)
// CatBehaviorRules.tick gains a last parameter:  hunter: Hunter = Hunter()
// HabitatLayout gains:  val hunter: Hunter
```

`HabitatLayout.hunter`: paws are `toyInCell` plus half of `YARN_SIZE`, and `pawsWest.x` is mirrored within the cell. `leapHeight` is `FEET_Y - CatEffects.headTop(stage)` in dp. Leap range is 60 dp for a baby and 90 for the others; run speed is 110 and 150 dp/s.

**Order in `tick`:** if `dtSeconds <= 0`, return `b`. Otherwise step the lure. If the cat is `Eating`, carry on as today. If there is an unspent lure, or the state is one of the seven hunting states, `HuntRules` decides. Otherwise carry on as today.

**Constants** (all in `HuntRules`): alert 400 ms, wiggle 600 to 1400 ms, chase limit 3 s, leap 350 ms, landed 500 ms, caught 1500 ms, worn out 10 s, `MAX_LEAPS = 15`, `MAX_ROUND = 90 s`, `FAST = 220` dp/s, `CREEP = 25` dp/s, `CATCH_RADIUS = 26` dp, `HOP = 14` dp, `UNDER = 12` dp, `FALL = 400` dp/s.

**Terms:** *spot* is where the cat stands with its paws on the mouse, clamped to the bounds. *Gap* is the distance from the cat to the spot. *Height* is how far above the unclamped floor the mouse is (unclamped spot above the clamped one). The cat faces the mouse's side, and only turns once the mouse is 8 dp past its middle. *In range* means gap ≤ `leapRange`, or gap ≤ `UNDER` when height > 0.

| State | What happens |
|---|---|
| unspent lure but no `hunt`, unless Leaping or WornOut | → Alert, with a new `Hunt` |
| Alert | When time is up → Chasing |
| Chasing | Run to the spot. In range and slower than `FAST` → Stalking. In range after the chase limit → Leaping |
| Stalking | Creep toward the spot. Faster than `FAST`, or wiggle time up → Leaping. Drifted beyond 1.3 × `leapRange` → Chasing |
| Leaping | On take-off `leaps + 1`, and the target is fixed: the spot, at most `leapRange` away, with a peak of `height` clamped to `HOP..leapHeight`. Lift follows `peak × sin(πt)`. From halfway on, paws within `CATCH_RADIUS` of the mouse → Caught, `catches + 1` (only while there is a `hunt`). At the end → Landed |
| Landed, Caught | Lift falls to 0 at `FALL`. While Caught, the mouse is pinned to the paws. When time is up: worn out if `leaps ≥ MAX_LEAPS` or the round is over `MAX_ROUND`, otherwise Chasing |
| WornOut | Marks the lure spent. When time is up → Idle, or Alert if there is a new lure |
| lure gone | A leap finishes first, WornOut runs its time, everything else → Idle with `hunt = null` and a new wander time |

- [ ] **Step 1: Write the failing tests** in `HuntRulesTest`. A helper `play(cat, forMs, mood, stepMs = 16, tip: (Long) -> Position?)` runs `CatBehaviorRules.tick` and returns every step; a null tip means let go. Bounds are 0..300 by 0..200.

```kotlin
@Test fun `a new mouse gets the cat's attention, then a chase`()     // Alert at 100 ms, Chasing by 500 ms
@Test fun `the cat runs much faster than it walks`()                 // more than 120 dp in the first second of Chasing
@Test fun `a still mouse is stalked, pounced on and caught`()        // states in order: Chasing, Stalking, Leaping, Caught; leaps 1, catches 1
@Test fun `the wiggle lasts between 0_6 and 1_4 seconds`()           // over 50 seeds
@Test fun `whisking the mouse away mid-wiggle makes the cat leap and miss`() // Leaping within 100 ms, then Landed; leaps 1, catches 0
@Test fun `moving the mouse during the leap makes it miss`()         // tip moves 120 dp right at take-off → Landed
@Test fun `a mouse waved about without stopping still gets pounces`() // 20 s of circles at over FAST → leaps at least 3
@Test fun `a mouse within reach over the wall is caught in mid-air`() // height 60: Caught, and the largest lift is at least 34
@Test fun `a mouse too high up is leapt at from right below, and missed`() // height 200: leaps ≥ 1, catches 0, x within 12 of the mouse's
@Test fun `the caught mouse stays in the cat's paws while the rod moves`()
@Test fun `the cat wears out after 15 leaps`()                       // WornOut with leaps == 15, lure.spent
@Test fun `the cat wears out after 90 seconds`()
@Test fun `a worn out cat ignores the mouse until it is picked up again`() // same lure for 20 s: never Chasing; new lure after 10 s: Alert
@Test fun `a sleeping cat wakes for the mouse and goes back to bed after`() // mood SLEEPY, from Lying, ends Lying at the bed
@Test fun `every mood plays`()
@Test fun `a cat finishes eating first`()
@Test fun `yarn on the floor is ignored while the mouse is out`()
@Test fun `letting go in mid-leap still lands`()                     // lure and hunt both removed: ends Idle at leap.to, lift 0
@Test fun `grabbing the mouse again in mid-leap starts a new round after landing`() // Alert, new Hunt with leaps 0
@Test fun `the cat never leaves its bounds, wherever the mouse is`() // tips at ±5000 on both axes, every step inside (Review Focus 3)
@Test fun `a slow frame in mid-leap lands on target`()               // one step of 1 s during Leaping: position == leap.to (Review Focus 4)
```

In `HabitatLayoutTest`: for every stage, the west and east paws average to the middle of the cell, and the leap heights go baby < juvenile < adult.

- [ ] **Step 2: Run them.** Expected: doesn't compile.
- [ ] **Step 3: Implement `HuntRules.tick`** with the same parameters as `CatBehaviorRules.tick`, following the table.
- [ ] **Step 4: Run `HuntRulesTest`, `CatBehaviorRulesTest`, `BehaviorEngineTest`, `HabitatLayoutTest`.** Expected: PASS, with the existing tests unchanged.
- [ ] **Step 5: Commit** `feat: make the cat stalk, chase and pounce on the mouse`.

---

### Task 6: Rounds, rewards and closing lines

**Files:** Modify `BehaviorEngine.kt`, `StatAdjustments.kt`, `PetRepository.kt`, `SpeechBank.kt`, `CatSpeech.kt`, `PetViewModel.kt`. Tests for each, plus both `FakeRepo`s.

**Interfaces — Consumes:** `CatBehavior.lure` / `.hunt`, `Hunter`. **Produces:**

```kotlin
enum class RoundEnd { LetGo, WornOut, Interrupted }
data class Round(val petId: Long, val leaps: Int, val catches: Int, val end: RoundEnd)

// BehaviorEngine: last constructor parameter  onRoundOver: (Round) -> Unit = {};  Room gains  hunter: Hunter = Hunter()
fun pickUpMouse(rodTip: Position)
fun moveMouse(rodTip: Position)              // does nothing without a mouse
fun putAwayMouse(end: RoundEnd)

// StatAdjustments.play(pet: Pet, leaps: Int): Pet
// PetRepo.play(id: Long, leaps: Int)        // care event "play"
// SpeechBank.afterPlay(caught: Boolean): List<Phrase>
// PetViewModel: onMousePickedUp(rodTip), onMouseMoved(rodTip), onMouseReleased(cancelled: Boolean)
//               setHabitat gains a last parameter  hunter: Hunter = Hunter()
```

A round is reported once, only if it has at least one leap, by taking `hunt` out of `current` with `getAndUpdate`. That happens in `putAwayMouse`, when `animate` sees `WornOut` with a `hunt`, and first thing in `load` (as `Interrupted`).

- [ ] **Step 1: Write the failing tests:**

```kotlin
// StatAdjustmentsTest
@Test fun `each leap adds 2 happiness and costs 1 energy`()     // 5 leaps at 50/80 → 60/75
@Test fun `a round adds at most 20 and costs at most 10`()      // 15 leaps at 50/80 → 70/70
@Test fun `playing never takes energy below 30`()               // 10 leaps at energy 33 → 30
@Test fun `a cat already below 30 loses no energy`()            // 10 leaps at energy 20 → 20
// PetRepositoryTest
@Test fun `a round is one care event`()                         // exactly one "play" row
// BehaviorEngineTest
@Test fun `letting go reports the round once`()                 // putAwayMouse twice → one Round, LetGo
@Test fun `wearing out reports the round without letting go`()  // one Round, WornOut; putAwayMouse then adds none
@Test fun `a round without a leap is not reported`()
@Test fun `loading another cat ends the round for the first`()  // petId 1, Interrupted; the new cat has no lure
// CatSpeechTest
@Test fun `there are at least four different lines for winning and for losing`()
// PetViewModelTest
@Test fun `letting go saves the round and the cat comments on it`()     // calls == ["play:1:<leaps>"], phrase in afterPlay(caught)
@Test fun `a cancelled drag saves the round without a comment`()
@Test fun `switching pets mid-round credits the first pet`()            // "play:1:…", no "play:2", vm lure null (Review Focus 1)
@Test fun `tapping the mouse again and again changes nothing`()         // 10 quick taps: no calls, no phrase, cat Idle after 1 s (Review Focus 5)
@Test fun `picking up the mouse closes the speech bubble`()
@Test fun `the cat doesn't chatter or react to petting while the mouse is out`()
```

- [ ] **Step 2: Run them.** Expected: doesn't compile.
- [ ] **Step 3: Implement.** The closing line comes with `LetGo` and `WornOut`, only if that pet is still active, and calls no `talk`. `chatterWhenIdle` and `onCatHeld` do nothing while `behaviorFlow.value.lure != null`. Lines follow the style of `CatSpeech`: smug if caught, outraged if not.
- [ ] **Step 4: Run the five test classes.** Expected: PASS. **Step 5: Commit** `feat: reward playing with the mouse`.

---

### Task 7: The mouse in the tray and in your hand

**Files:** Create `ui/pet/MouseInHand.kt`. Modify `tools/generate_sprites.py` (+ `mouse_toy.png`, `mouse.png`), `Item.kt`, `InventoryTray.kt`, `DropTargets.kt`, `PetScreen.kt`. Test `MouseInHandTest` (new), `DropTargetsTest`, `ScreenRenderTest`.

**Interfaces — Consumes:** the ViewModel functions from Task 6. **Produces:**

```kotlin
@Composable fun MouseInHand(lure: Lure, dpPerArt: Float, modifier: Modifier = Modifier)
internal fun line(from: ArtPoint, to: ArtPoint): List<ArtPoint>      // Bresenham, both ends included
internal fun rod(finger: ArtPoint, tip: ArtPoint): List<ArtPoint>    // bowed to the left, so it clears the mouse
internal fun mouseFrame(lure: Lure): Int                             // 0 swinging left, 1 hanging, 2 swinging right
```

- `Item` becomes `{ Food, Scoop, Toy, Brush, Mouse }`. `dropTargetAt` always returns null for `Mouse`. Slots are 34 art pixels wide and still 40 high.
- `mouse_toy.png` is the 32x32 tray icon: rod, string and mouse. `mouse.png` has three 16x20 frames, hanging by the tail from the top middle. A grey mouse with pink ears, readable against both floor and wall.
- The rod tip is `previewCenterFor(finger)` moved up by `LureRules.STRING_DP`, so the resting mouse is 64 dp above the finger.
- `MouseInHand` is drawn after the tray, in place of the usual preview, and only while `behavior.lure != null`.
- `DraggableTray` reports pick-up, every move, and the end of a `Mouse` drag; `cancelled` is true unless the finger was lifted.
- The cat and its particles are drawn `lift` higher. Its shadow and drawing order stay on the floor.
- Entering `Caught` gives one `HapticFeedbackType.LongPress`. Holding the cat shows no hearts while the mouse is out.

- [ ] **Step 1: Write the failing tests:**

```kotlin
// MouseInHandTest
@Test fun `lines have no gaps`()                     // neighbours differ by at most 1 on each axis, for 8 directions
@Test fun `a line of no length is one pixel`()
@Test fun `the rod joins finger and tip and stays clear of the resting mouse`()
@Test fun `the mouse leans the way it swings`()
// DropTargetsTest
@Test fun `the mouse can't be dropped on anything`()
// ScreenRenderTest, with traySlot(i) updated for the narrower slots; the two drag tests use the looper-driven clock
@Test fun `the mouse dangles from the finger while it is held`()   // "pet_mouse_held": lure near the finger, cat hunting
@Test fun `letting go puts the mouse away`()                       // lure == null
@Test fun `a cancelled touch puts the mouse away`()                // ACTION_CANCEL → lure == null, no phrase (Review Focus 2)
@Test fun `adult holding the mouse`()                              // "pet_adult_caught", state set by hand
```

- [ ] **Step 2: Run them.** Expected: doesn't compile.
- [ ] **Step 3: Implement**, and regenerate the sprites. Expected: only the two new PNGs change.
- [ ] **Step 4: Run the three test classes. Look at `pet_mouse_held`, `pet_adult_caught`, `pet_adult_leaping`, `pet_landscape` and every picture with a tray.** Expected: PASS; five slots with nothing clipped, string joined to the mouse, no smooth edges.
- [ ] **Step 5: Commit** `feat: add a mouse on a string to the tray`.

---

### Task 8: Sound in the game

Starts once Sam has approved the sounds from Task 2.

**Files:** Create `sound/SoundCues.kt`, `sound/SoundPlayer.kt`. Modify `SettingsDataStore.kt`, `SettingsViewModel.kt`, `SettingsScreen.kt`, `AppContainer.kt`, `AppNav.kt`, `MainActivity.kt`, `PetViewModel.kt`, `PetScreen.kt`. Test `SoundCuesTest`, `GameSoundsTest`, `SettingsDataStoreTest` (all new), `PetViewModelTest`, `ScreenRenderTest`.

**Interfaces — Consumes:** `Sound` (Task 2). **Produces:**

```kotlin
data class SoundCue(val sound: Sound, val rate: Float = 1f)
object SoundCues { fun between(before: CatBehavior, after: CatBehavior, stage: GrowthStage): List<SoundCue> }
fun interface SoundPlayer { fun play(cue: SoundCue); companion object { val Silent: SoundPlayer } }
class GameSounds(isOn: () -> Boolean, isPhoneSilent: () -> Boolean, out: SoundPlayer) : SoundPlayer
class SoundPoolPlayer(context: Context) : SoundPlayer

// SettingsDataStore: val soundsOn: Flow<Boolean> (key "sounds_on", default true); suspend fun setSoundsOn(on: Boolean)
// SettingsViewModel: val soundsOn: StateFlow<Boolean?>; fun setSoundsOn(on: Boolean)
// PetViewModel: val sounds: Flow<SoundCue>, from behaviorFlow
// PetScreen: new parameter  sounds: SoundPlayer = SoundPlayer.Silent
```

| Change | Sounds |
|---|---|
| the mouse appears | Squeak |
| → Alert | Chirp |
| → Chasing | Scamper |
| → Leaping | Leap |
| → Landed | Thump |
| → Caught | Squeak and Trill |
| different `petId` | none |

Voices play at 1.35 for a baby, 1.15 for a juvenile and 1.0 for an adult. The others always play at 1.0.

- [ ] **Step 1: Write the failing tests:**

```kotlin
// SoundCuesTest: one test per table row, plus:
@Test fun `nothing plays while the cat stays in one state`()
@Test fun `a baby's voice is higher but its thump isn't`()
// GameSoundsTest
@Test fun `sounds play when switched on`()
@Test fun `nothing plays when switched off`()
@Test fun `nothing plays while the phone is on silent or vibrate`()
// SettingsDataStoreTest
@Test fun `sounds are on until switched off, and stay off`()
// PetViewModelTest
@Test fun `listening for sounds doesn't set the cat in motion`()  // collect vm.sounds only, 10 s: position unchanged
```

- [ ] **Step 2: Run them.** Expected: doesn't compile.
- [ ] **Step 3: Implement.** `SoundPoolPlayer`: 4 streams, `USAGE_GAME`, `CONTENT_TYPE_SONIFICATION`, all six sounds loaded at once, no audio focus. The phone is silent unless `AudioManager.ringerMode` is `RINGER_MODE_NORMAL`. `PetScreen` collects `vm.sounds` only while its lifecycle is `STARTED`. `MainActivity` sets `volumeControlStream = AudioManager.STREAM_MUSIC`. Settings gets a "Sound" section with one "Sounds" row, above "Notifications".
- [ ] **Step 4: Run the five test classes and look at `settings.png`.** Expected: PASS, and the new row matches the others. **Step 5: Commit** `feat: play sounds while the cat hunts the mouse`.

---

### Task 9: Play it, tune it, ship it

**Files:** Modify `CLAUDE.md`, and the constants in `HuntRules` and `LureRules` as tuning requires.

- [ ] **Step 1: Update `CLAUDE.md`:** the sounds script next to the sprite scripts, `HuntRules` / `Lure` / rounds under Architecture, and the fact that `CatBehavior.lure` is never saved.
- [ ] **Step 2: Run everything in one call:** `./gradlew test ktlintCheck :app:lintDebug :app:assembleDebug --configuration-cache`. Expected: `BUILD SUCCESSFUL`.
- [ ] **Step 3: Give Sam the APK** (`app/build/outputs/apk/debug/`) with the `adb install -r` command, and ask: does the cat feel like a cat, is the pounce avoidable but not too easy, is a round the right length, do the sounds fit? **Stop until Sam has played it.**
- [ ] **Step 4: Tune the constants** to what Sam says, updating the spec where its numbers change, and repeat Step 3 until Sam is happy.
- [ ] **Step 5: Run Step 2's command again**, get the final code review, fix what it finds, then push and open a pull request that closes #100.
- [ ] **Step 6: Stop the Gradle and Kotlin daemons this work started**, by PID.
