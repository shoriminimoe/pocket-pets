# The walk and the shelf: Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Step 1 of the park: take the cat for a walk, let it search where you point, and bring one find home to the shelf.

**Architecture:** The park is its own place. Pure rules in `domain/park/` turn a `Walk` into the next `Walk`; `WalkEngine` runs them only while watched; `ParkViewModel` and `ParkScreen` show them. Finds live in a new table that all pets share, and the living room gets a lead (the way out), a shelf and a cabinet.

**Tech Stack:** Kotlin, Jetpack Compose, Room, Robolectric. No new dependencies.

**Spec:** `docs/superpowers/specs/2026-12-23-walk-to-the-park-design.md` (steps 2 and 3 of the spec, the pond and the polish, are not in this plan)

## Global Constraints

- Test first (`CLAUDE.md`): see each test fail before writing the code.
- Rules are pure. Chances and times are named constants in one place. Random choices use an injected `Random`, and all of them are made when the walk starts.
- The walk moves only while its screen is collected. Nothing in a ViewModel collects its own `state`.
- One pixel grid: draw through `drawArt` / `PixelImage` / `nineSlice`, scroll in whole art pixels, never scale a sprite.
- Every target is at least 48 dp each way and none overlap, in the narrowest window (176 art pixels), a normal phone and landscape.
- One stat write per walk, through `PetRepository.mutate()`, for the pet that went.
- All art is drawn by the scripts and already approved. No new sounds.
- Numbers from the spec: 6 searches; 8 places; 1/2/3 finds at 30/40/30%; 12% rare; 40% picked from what is missing; distraction on 1 trip in 4, at most 2, with a find 60% of the time; needs 40 energy; costs 15 energy (never below 30); +2 happiness per search.
- Commits: `feat:` / `test:` / `docs:`, with the attribution trailer. Nothing is pushed without asking.

## Choices this plan makes

- **Coordinates.** A walk uses art pixels measured from the park's left edge and from the horizon down. They mean the same in every window, so a rotation changes nothing. `ParkMap` holds the places; `ParkLayout` only fits them to a window.
- **The park is 580 art pixels wide**, a little over three phone screens, so that nothing overlaps. In a wider window (landscape) it is centered and the grass, hedge and path go on to the edges.
- **The gate stands in the hedge** and the path runs through it (asked for on 2026-12-23).
- **The first walk's sure find** is in the first place you search. "First" means while the collection is empty.
- **The cat takes the path** for longer trips, which also keeps it out of the pond.
- **A walk may be shorter than planned.** Simulated, the cat is busy for about 80 seconds in all. With looking around and choosing that is nearer 2 minutes than 3. `WalkRules.SPEED` is the one number to turn after playing it.

## Review Focus

1. The app is closed, or the phone restarted, in the middle of a walk → the cat is home, its find is on the shelf, and no new walk has started by itself. (Tasks 5, 10)
2. The app is updated from 0.9 → every pet is still there. `fallbackToDestructiveMigration` would silently wipe them if the migration were wrong. (Task 4)
3. Tapping quickly, or tapping two places in a row → one trip, one search, one paw print. (Task 2)
4. The phone is turned during the walk or while the keep-or-swap card is open → same walk, same card. (Tasks 9, 10)
5. A notification for another pet is tapped during a walk → the walk is credited to the pet that went, and the other pet doesn't talk about it. (Tasks 5, 6)

## File Structure

| File | Responsibility |
|---|---|
| `domain/park/Find.kt` | The 21 finds, and how one is picked |
| `domain/park/ParkMap.kt` | Where everything in the park is, and the way from one place to another |
| `domain/park/Walk.kt` | A walk so far (data), and `WalkResult` |
| `domain/park/WalkRules.kt` | Starting, pointing, searching, distractions, keep or swap, going home |
| `domain/park/WalkEngine.kt` | The loop; hands in the walk exactly once |
| `data/db/FindEntity.kt`, `FindDao.kt` | Tables `finds` and `carried_find` |
| `data/repo/CollectionRepository.kt` | The collection and the shelf |
| `ui/park/ParkLayout.kt` | Fits `ParkMap` to a window; tap targets; the view's position |
| `ui/park/ParkScene.kt`, `CarriedFind.kt` | Drawing the park; the find in the cat's mouth |
| `ui/park/ParkViewModel.kt`, `ParkScreen.kt` | The walk's screen, paw prints, card |
| `ui/park/FindArt.kt` | `Find.icon` |
| `ui/shelf/ShelfViewModel.kt`, `CabinetSheet.kt` | Shelf contents and the cabinet |
| `sound/ParkSounds.kt` | Which change in the walk plays what |

Main code is under `app/src/main/kotlin/com/pocketpets/app/`, tests under the same package in `app/src/test/kotlin/`.

---

### Task 1: Finds and the map

**Files:** Create `domain/park/Find.kt`, `domain/park/ParkMap.kt`. Test: `domain/park/FindTest.kt`, `domain/park/ParkMapTest.kt`.

**Produces:**

```kotlin
enum class Find(val label: String, val rare: Boolean = false)
// Feather, Acorn, PineCone, Pebble, RedLeaf, BottleCap, Button, SnailShell, Daisy, Twig, Chestnut, Eggshell,
// PaperBoat, Ribbon, TennisBall, Marble; rare: Clover, SilverKey, OldCoin, Fossil, StarStone
// label: as in the spec, lower case, no article: "lost button", "blue marble", "four-leaf clover"
object Finds { fun pick(owned: Set<Find>, not: Set<Find>, rng: Random): Find }   // RARE = 0.12f, MISSING = 0.4f

enum class Spot { Bush, Bench, Flowers, Log, Reeds, Leaves, Wall, HollowTree }
object ParkMap {
    const val WIDTH = 580; const val DEPTH = 214            // art pixels; y = 0 is the horizon
    val GATE: Position                                       // (38, 14): where the cat comes in and goes out
    val stand: Map<Spot, Position>                           // the cat's feet while it searches
    val clearings: List<Position>                            // open grass a distraction can lead to
    fun route(from: Position, to: Position): List<Position>  // ends with `to`
    fun clearingNear(from: Position): Position               // the nearest at least 40 away
}
```

Stand points: Bush (121, 76), Bench (187, 62), Flowers (146, 212), Log (241, 212), Reeds (380, 108), Leaves (382, 210), Wall (447, 64), HollowTree (536, 104). Clearings: (90, 180), (205, 150), (300, 170), (300, 112), (430, 160), (500, 180). `route` goes straight if the places are at most 60 apart sideways; otherwise it joins the path at y = 130, 30 to the side of each end. From or to the gate it always goes by (50, 110).

- [ ] **Step 1: Failing tests**
  - `FindTest`: `there are 16 common and 5 rare finds`; `one in eight is rare` (20,000 picks with `Random(1)`, share within 0.12 ± 0.01); `nothing is picked twice in a walk` (never in `not`); `what is missing turns up more often` (15 of 16 commons owned: the last one's share among commons is 0.4 + 0.6/16 ± 0.02); `a full collection still finds things`.
  - `ParkMapTest`: `every spot and clearing is in the park`; `no way crosses the pond` (every pair of spots, clearings and gate, sampled each pixel, stays outside the ellipse centered (297, 53) with radii 72 and 35); `a clearing is never where the cat already is`.
- [ ] **Step 2:** `.superpowers/sdd/gt FindTest ParkMapTest` → fails to compile: unresolved `Find`, `ParkMap`.
- [ ] **Step 3: Implement.** If a route crosses the pond, move a clearing or the joining point, not the test.
- [ ] **Step 4:** Same command → passes.
- [ ] **Step 5:** Commit `feat: add what there is to find and where in the park to look`.

### Task 2: The rules of a walk

**Files:** Create `domain/park/Walk.kt`, `domain/park/WalkRules.kt`. Test: `domain/park/WalkRulesTest.kt`.

**Consumes:** Task 1.

**Produces:**

```kotlin
enum class WalkState { Waiting, Trotting, Startled, Chasing, Searching, Found, Choosing, GoingHome, Home }
class Distraction(val find: Find?)
data class Walk(
    val petId: Long,
    val hidden: Map<Spot, Find>,
    val decoy: Spot,                              // gives a sign, holds nothing
    val distractions: Map<Int, Distraction>,      // by the number of searches done when it happens
    val sureFind: Find?,                          // first walk only
    val at: Position, val facing: Direction,
    val state: WalkState = WalkState.Waiting,
    val way: List<Position> = emptyList(),        // still to walk
    val target: Spot? = null,                     // null while in a clearing
    val turnsAt: Float? = null,                   // distance left at which a distraction strikes
    val stateUntil: Instant? = null,
    val searched: Set<Spot> = emptySet(),
    val carrying: Find? = null, val offered: Find? = null,
) { val searchesLeft: Int }
data class WalkResult(val petId: Long, val searches: Int, val find: Find?)
object WalkRules {
    const val SEARCHES = 6; const val SPEED = 28f; const val HURRY = 1.6f   // chasing and going home
    fun start(petId: Long, owned: Set<Find>, rng: Random): Walk
    fun point(w: Walk, spot: Spot): Walk
    fun choose(w: Walk, swap: Boolean, now: Instant): Walk
    fun goHome(w: Walk): Walk
    fun tick(w: Walk, now: Instant, dtSeconds: Float): Walk
    fun signs(w: Walk, now: Instant): Set<Spot>
}
```

Times: Startled 0.6 s, Searching 2 s (1 s in a clearing), Found 1.2 s. Signs last 0.8 s every 7 to 11 s, worked out from the time and the spot alone, so the decoy looks like the rest.

The flow, for one trip:

```text
Waiting/Trotting --point--> Trotting --arrived--> Searching --2 s--> nothing: next()
      Trotting --half way, distraction due--> Startled --> Chasing --> Searching in the clearing --> same as below
Searching --find, nothing carried--> Found (carrying = find) --1.2 s--> next()
Searching --find, something carried--> Choosing (offered = find) --choose--> next()
next(): 6 places searched ? GoingHome : Waiting
GoingHome --at the gate--> Home
```

- [ ] **Step 1: Failing tests**, using a helper `run(walk, until)` that ticks at 60 a second:
  - Start: `a walk hides one to three things` (5,000 seeds: 30/40/30 ± 3%); `the decoy holds nothing`; `one trip in four has a distraction, never more than two`; `a distraction leads to a find six times in ten`; `nothing turns up twice in a walk`.
  - Searching: `the cat goes where you point and searches it`; `a place can be searched once`; `after six searches the cat goes home by itself`; `what it finds goes in its mouth`.
  - Pointing: `pointing elsewhere on the way changes course and uses one search`; `pointing does nothing while it searches, chases, chooses or goes home`.
  - Distractions: `a distraction uses no search and leaves the place to be searched`; `after one the cat waits for you`; `the same trip isn't interrupted twice`.
  - Choosing: `with something in its mouth you choose`; `keep leaves the new one behind`; `swap leaves the old one behind`; `the choice waits for ever`; `after the last search you choose before it goes home`.
  - First walk: `while the collection is empty the first search finds something`; `later walks can come home with nothing`.
  - Home: `going home early works from every state`, and with a card open keeps what it has; `it ends at the gate`.
  - Signs: `every place with something in it gives a sign, and the decoy too`; `a searched place gives none`; `a sure find is not given away`.
- [ ] **Step 2:** `.superpowers/sdd/gt WalkRulesTest` → fails to compile.
- [ ] **Step 3: Implement.** Facing comes from `CatBehaviorRules.directionOf`; make it internal if it is private.
- [ ] **Step 4:** Same command → passes.
- [ ] **Step 5: How long it takes.** Add `a collection takes weeks, not days`: 300 collections with `Random(1)`, always searching six random places and taking anything new; the median to all 21 is between 20 and 45 walks. Run it → passes (simulated beforehand: 28).
- [ ] **Step 6:** Commit `feat: add the rules of a walk in the park`.

### Task 3: The engine

**Files:** Create `domain/park/WalkEngine.kt`. Test: `domain/park/WalkEngineTest.kt`.

**Produces:**

```kotlin
class WalkEngine(clock: Clock, onCarrying: (petId: Long, Find) -> Unit = {}, onHome: (WalkResult) -> Unit = {}) {
    val current: StateFlow<Walk?>      // doesn't set the cat in motion
    val walk: Flow<Walk?>              // the cat moves while this is collected
    fun start(walk: Walk); fun point(spot: Spot); fun choose(swap: Boolean); fun goHome()
    fun end()                          // hands in a walk that didn't get to the gate
}
```

- [ ] **Step 1: Failing tests** (collect in `backgroundScope`, as `BehaviorEngineTest` does): `the cat only moves while it is watched`; `a pause isn't walked in one step` (dt at most 0.1 s); `each new thing in its mouth is reported once` (also after a swap); `coming home is handed in once`; `ending a walk early hands it in with what it carried`; `ending it after it got home does nothing`.
- [ ] **Step 2:** Run → fails to compile. **Step 3:** Implement with `getAndUpdate`, like `BehaviorEngine`. **Step 4:** Run → passes.
- [ ] **Step 5:** Commit `feat: run a walk while it is watched`.

### Task 4: Saving finds

**Files:** Create `data/db/FindEntity.kt`, `data/db/FindDao.kt`, `data/repo/CollectionRepository.kt`. Modify `data/db/AppDatabase.kt`, `di/AppContainer.kt`. Test: `data/db/AppDatabaseMigrationTest.kt`, `data/repo/CollectionRepositoryTest.kt`.

**Produces:**

```kotlin
@Entity("finds") class FindEntity(@PrimaryKey val find: String, val petId: Long, val foundAt: Instant, val shelf: Int?)
@Entity("carried_find") class CarriedFindEntity(@PrimaryKey val id: Int = 1, val find: String, val petId: Long)

data class FoundItem(val find: Find, val finder: String, val foundAt: Instant, val shelf: Int?)   // finder: joined from pets
interface CollectionRepo {
    fun observe(): Flow<List<FoundItem>>
    suspend fun owned(): Set<Find>
    suspend fun carry(petId: Long, find: Find)
    suspend fun putOnShelf(find: Find, slot: Int)        // 0..3; whatever stood there goes back to the cabinet
    suspend fun takeOffShelf(find: Find)
    suspend fun settle()                                 // a carried find that never got home becomes a find
}
// FindDao, used by Task 5 too:
@Transaction suspend fun bringHome(find: String, petId: Long, at: Instant)   // keeps an older record; first free slot; empties carried_find
```

Names of finds that this version doesn't know are skipped when reading, never deleted.

- [ ] **Step 1: Failing migration test** `an update from version 2 keeps every pet`: write a real version 2 file (all three tables, one pet, one environment) with `FrameworkSQLiteOpenHelperFactory`, open it with `Room.databaseBuilder(...).addMigrations(MIGRATION_1_2, MIGRATION_2_3)` **without** a destructive fallback, and read the pet back. Room checks the new tables against the entities as it opens. Add the same from version 1.
- [ ] **Step 2:** Run → fails: no migration from 2 to 3. **Step 3:** Version 3, `MIGRATION_2_3`, entities, DAO; register the migration in `AppContainer`. **Step 4:** Run → passes.
- [ ] **Step 5: Failing repository tests:** `a new find goes on the shelf while there is room`; `the fifth goes in the cabinet`; `a second of the same changes nothing`; `putting a find on a full place sends the other back`; `moving a find along the shelf leaves its old place empty`; `settle brings home what was carried, once`; `settle with nothing carried does nothing`; `a find knows who found it`; `an unknown find is skipped`.
- [ ] **Step 6:** Implement → passes.
- [ ] **Step 7:** Commit `feat: save what the cats find`.

### Task 5: What a walk does for the cat

**Files:** Modify `domain/StatAdjustments.kt`, `data/repo/PetRepository.kt`, `data/db/CareEventEntity.kt` (comment). Test: `StatAdjustmentsTest.kt`, `PetRepositoryTest.kt`. Fakes of `PetRepo` in `ScreenRenderTest` and `PetViewModelTest` get the new method.

**Produces:** `StatAdjustments.walk(pet: Pet, searches: Int): Pet`; `StatAdjustments.canWalk(pet: Pet): Boolean` (energy ≥ 40); `PetRepo.walk(result: WalkResult)`.

- [ ] **Step 1: Failing tests.** Stats: `a walk costs 15 energy and gives 2 happiness per search`; `a walk never tires a cat below 30`; `a cat needs 40 energy to go`. Repository: `a walk is one care event of kind walk`; `the find and the stats are saved together`; `a walk without a search changes nothing but still saves the find it carried`; `the pet that went gets the credit, not the active one`; `a walk handed in after settle doesn't add its find twice`.
- [ ] **Step 2:** Run → fails. **Step 3:** Implement `walk` in one transaction: `mutate` (only if `searches > 0`), then `FindDao.bringHome` or clear `carried_find`. **Step 4:** Run → passes.
- [ ] **Step 5:** Commit `feat: a walk tires the cat and cheers it up`.

### Task 6: Leaving and coming home, in the living room's ViewModel

**Files:** Modify `domain/speech/SpeechBank.kt`, `CatSpeech.kt`, `ui/pet/PetViewModel.kt`, `domain/behavior/BehaviorEngine.kt`. Test: `CatSpeechTest.kt`, `PetViewModelTest.kt`, `BehaviorEngineTest.kt`.

**Produces:** `Occasion.TooTired, SettingOff, BroughtHome, BroughtRare, BroughtNothing` (five lines each, in the style of `CatSpeech`), one `idle` line that mentions the red lead; `PetViewModel.onLeadTapped(): Boolean` (true: go); `PetViewModel.onHomecoming(petId: Long, find: Find?)`; `BehaviorEngine.walkIn()` (from the left edge to the home spot).

- [ ] **Step 1: Failing tests:** `the lead takes a rested cat out`; `at night it mumbles and stays` (22:00 and 6:59 stay, 21:59 and 7:00 go); `a cat asleep in the day stays`; `under 40 energy it says it is too tired`; `an eating cat finishes its meal` (false, says nothing); `leaving ends hide and seek and counts its rounds`; `it talks about what it brought home`, `about something rare`, `about nothing`; `a pet that wasn't on the walk says nothing about it`; `it walks in from the side`.
- [ ] **Step 2:** Run → fails. **Step 3:** Implement. Everything it says goes through `say`. **Step 4:** Run → passes.
- [ ] **Step 5:** Commit `feat: the cat says whether it wants to go out`.

### Task 7: The lead and the shelf

**Files:** Create `ui/park/FindArt.kt`, `ui/shelf/ShelfViewModel.kt`. Modify `ui/pet/HabitatLayout.kt`, `ui/pet/PetScreen.kt`. Test: `HabitatLayoutTest.kt`, `ScreenRenderTest.kt`.

**Produces:** `Find.icon: Int`; `HabitatLayout.lead`, `leadTarget`, `shelfTarget`, `shelfSlots: List<ArtPoint>` (offsets (8,3), (28,3), (8,24), (28,24)); `shelf` moves to `ArtPoint(width - 52, floorTop - 112)`, `lead = ArtPoint(14, floorTop - 80)`; `PetScreen(…, shelf: List<Find?> = emptyList(), onOpenShelf: () -> Unit = {}, onGoOut: () -> Unit = {})`; `ShelfViewModel(collection: CollectionRepo)` with `items: StateFlow<List<FoundItem>>`, `put(find, slot)`, `takeOff(find)`.

- [ ] **Step 1: Failing layout test** `the lead and the shelf can be tapped without touching a hiding place`, over the same windows and stages as the existing target test, and at least 48 dp.
- [ ] **Step 2:** Run → fails. **Step 3:** Implement; the lead's target grows upward, over the picture. **Step 4:** Run → passes.
- [ ] **Step 5: Failing screen tests:** tapping the lead calls `onGoOut` when the cat can go, and only sways the lead when it can't; tapping the shelf calls `onOpenShelf`; labels "Go for a walk" and "Shelf, 2 finds". Pictures `shelf_empty`, `shelf_full`, `shelf_night`, `shelf_landscape`.
- [ ] **Step 6:** Implement → passes. A find that has just arrived sparkles for 3 seconds. **Look at the pictures**, in landscape too, where the stats panel is close to the shelf.
- [ ] **Step 7:** Commit `feat: hang up a lead and show finds on the shelf`.

### Task 8: The cabinet

**Files:** Create `ui/shelf/CabinetSheet.kt`. Modify `ui/pixel/PixelArt.kt` (`drawArt` and `PixelImage` take a `colorFilter: ColorFilter? = null`). Test: `ui/shelf/CabinetTest.kt`, `ScreenRenderTest.kt`.

**Produces:** `CabinetSheet(vm: ShelfViewModel, onDismiss)`, and `internal fun Cabinet(items: List<FoundItem>, zone: TimeZone, onPut: (Find, Int) -> Unit, onTakeOff: (Find) -> Unit)`; `fun foundLine(item: FoundItem, zone: TimeZone): String`.

- [ ] **Step 1: Failing tests:** `foundLine` gives "Blue marble. Biscuit found it on 24 December."; a missing find's label is "Not found yet" and never its name; "Put on the shelf" uses the first free place; with a full shelf it asks "Which one makes room?" and swaps the chosen one; "Take off the shelf" works. Pictures `cabinet_empty`, `cabinet_some`, `cabinet_choose`.
- [ ] **Step 2:** Run → fails. **Step 3:** Implement as a `ModalBottomSheet`, like `PetSelectorSheet`: a grid of `ui_slot`s in the order of `Find`, dark shapes for what is missing, details below. Buttons are `PixelButton`, cells use `clicking`. **Step 4:** Run → passes; look at the pictures.
- [ ] **Step 5:** Commit `feat: open a cabinet of everything the cats have found`.

### Task 9: Drawing the park

**Files:** Create `ui/park/ParkLayout.kt`, `ParkScene.kt`, `CarriedFind.kt`. Modify `ui/pet/CatAnimations.kt` (`search`: row 15, cells 0, 1, 2, 1, 2, 1). Test: `ui/park/ParkLayoutTest.kt`, `ui/park/ParkSceneTest.kt`, `ScreenRenderTest.kt`.

**Produces:**

```kotlin
class ParkLayout(val width: Int, val height: Int, val dpPerArt: Float, bottomInset: Int = 0) {
    val horizon: Int; val parkWidth: Int; val left: Int          // left: extra park on each side in a wide window
    val sprites: List<ParkSprite>                                 // image, x, baseline, spot?
    val targets: Map<Spot, DpRect>; val gateTarget: DpRect        // in park coordinates; the view's position is added when drawing
    fun viewFor(cat: Position, look: Int = 0): Int                // 0..parkWidth - width
}
fun mouthAt(stage: GrowthStage, facing: Direction): ArtPoint?     // null when it faces away
```

`horizon = min(height * 0.4, height - DEPTH - bottomInset)`. Sprite places (x, baseline below the horizon): gate 6, 8; bush 84, 68; bench 146, 54; flowers 108, 204; log 198, 208; pond 222, 90; reeds 352, 100; leaves 340, 202; wall 400, 56; hollow tree 478, 96; plain trees (-22, 234), (256, 18), (536, 240). The path starts with `park_path_start` at (0, 0) and goes on with `park_path` from x = 110, y = 104. The sky scrolls at a fifth of the speed.

- [ ] **Step 1: Failing tests.** Layout: `every place to search fits between the horizon and the bottom` (heights 320 to 480; the two trees in front may be cut off); `every place can be tapped and none overlap` (windows as in `HabitatLayoutTest`); `the view never leaves the park`; `a wide window shows the whole park, centered`; `the cat stands in front of what it searches` (its baseline is below the sprite's). `mouthAt` gives a point inside the cell for every stage facing south, east and west.
- [ ] **Step 2:** Run → fails. **Step 3:** Implement. The still background is one cached bitmap as wide as the park; sprites and cat are sorted by baseline; then the light (`TimeOfDay.tint`, made internal). The night sky gets one `park_moon`, which stays put. A sign is a shake of one pixel and a sparkle. **Step 4:** Run → passes.
- [ ] **Step 5: Pictures**, and look at each: `park_gate/pond/tree` at dawn, day, dusk and night; `park_landscape`; every stage carrying a feather, a marble and a paper boat facing south, east and west; a sign; each stage searching.
- [ ] **Step 6:** Commit `feat: draw the park`.

### Task 10: The park's screen

**Files:** Create `ui/park/ParkViewModel.kt`, `ParkScreen.kt`, `sound/ParkSounds.kt`. Modify `tools/generate_sprites.py` (`ic_paw`, `ic_paw_used`, `ic_home`). Test: `ui/park/ParkViewModelTest.kt`, `sound/ParkSoundsTest.kt`, `ScreenRenderTest.kt`.

**Produces:**

```kotlin
data class ParkUiState(val pet: Pet?, val stage: GrowthStage, val timeOfDay: TimeOfDay, val walk: Walk?, val owned: Set<Find>, val phrase: Phrase?)
class ParkViewModel(petId: Long, repo: PetRepo, collection: CollectionRepo, clock, zone, speech, saved: SavedStateHandle,
                    appScope: CoroutineScope, rng: Random = Random.Default, externalScope: CoroutineScope? = null) {
    val state: StateFlow<ParkUiState>; val sounds: Flow<SoundCue>
    val home: Flow<WalkResult>                 // once: leave the park
    fun point(spot: Spot); fun choose(swap: Boolean); fun goHome(); fun onBack()
}
object ParkSounds { fun between(before: Walk, after: Walk, stage: GrowthStage): List<SoundCue> }
@Composable fun ParkScreen(vm: ParkViewModel, onHome: (WalkResult) -> Unit, sounds: SoundPlayer = SoundPlayer.Silent)
```

Sounds: Startled → Chirp; Chasing → Scamper; Searching → Rustle, Snuffle; Found and Choosing → Trill; a swap → Pickup.

- [ ] **Step 1: Failing ViewModel tests:** `a walk starts with the pet that was asked`; `what is picked up is saved at once, and in order`; `getting home saves the walk before leaving`; `closing the screen on the way saves the walk` (`onCleared`, on `appScope`); `after the app was killed there is no new walk` (`saved` says one had started: `home` fires at once and `settle` has run); `turning the phone changes nothing`; `back sends the cat home, and back again leaves at once`; `it says something as it sets off`.
- [ ] **Step 2:** Run → fails. **Step 3:** Implement. Saves go through one queue on `appScope`, so they can't overtake each other. **Step 4:** Run → passes.
- [ ] **Step 5: Failing screen and sound tests:** tapping a place points the cat there; tapping the gate or the home button sends it home; swiping looks around, and the view returns to the cat when it moves; the card offers "Keep the feather" and "Swap for the blue marble", marks "New" or "Already at home", and can't be dismissed by tapping beside it; labels "Bush", "Bush, rustling", "Bush, searched", and "4 searches left", none of which say what is hidden. `ParkSoundsTest`: the list above, and nothing on a pet switch or a restart. Pictures `park_hud`, `park_card`, `park_card_owned`, `park_card_landscape`.
- [ ] **Step 6:** Implement → passes; look at the pictures.
- [ ] **Step 7:** Commit `feat: walk the cat through the park`.

### Task 11: Putting it together

**Files:** Modify `ui/nav/AppNav.kt`, `di/AppContainer.kt` (`collection`, `appScope`), `CLAUDE.md`, the spec (the gate, the two planks, what the simulation says about length). Test: `ui/nav/WalkJourneyTest.kt`.

- [ ] **Step 1: Failing journey test** with the real database in memory: tap the lead → park; point at a place on a first walk → find; go home → living room, the find on the shelf, stats changed once, one `walk` event; go again → the collection isn't empty, so nothing is certain.
- [ ] **Step 2:** Run → fails. **Step 3:** Route `park/{petId}`; the result goes back through the pet entry's `savedStateHandle` as pet id and find name; `settle()` runs once at start-up, before the first screen shows. **Step 4:** Run → passes.
- [ ] **Step 5:** `CLAUDE.md`: a section "The park", `generate_park.py`, `walk` among the care actions, and the rule that a new table needs a migration, as the fallback wipes every pet.
- [ ] **Step 6: Everything:** `g full test ktlintCheck :app:lintDebug :app:assembleDebug` → all pass, no failures in debug or release. Regenerate all art → no difference.
- [ ] **Step 7:** Commit `feat: go for a walk in the park`. Review the whole branch once more. Then the APK goes to Sam to play **before** anything is pushed.

## What to try by hand

Whether the signs help without giving it all away; whether distractions stay funny; whether a walk is long enough; whether keep or swap is ever a hard choice; whether the find looks right in a kitten's mouth.
