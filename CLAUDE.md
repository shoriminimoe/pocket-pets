# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Build, test, run

Single-module Android (Kotlin 2.5 + Jetpack Compose), Gradle 9.6.0, JDK 17, AGP 9.5.3, compileSdk 37.2, minSdk 24.

| Task | Command |
|---|---|
| Run all unit tests (debug + release variants) | `./gradlew test` |
| Run a single test class | `./gradlew :app:testDebugUnitTest --tests "com.pocketpets.app.domain.StatDecayTest"` |
| Run one test method | `./gradlew :app:testDebugUnitTest --tests "com.pocketpets.app.domain.StatDecayTest.poop spawns 30 minutes after feeding when none scheduled"` |
| Build debug APK | `./gradlew :app:assembleDebug` |
| Build unsigned release APK with explicit versionCode | `./gradlew :app:assembleRelease -PreleaseVersionCode=20300` |
| Lint (Kotlin style) | `./gradlew ktlintCheck` |
| Auto-fix Kotlin style | `./gradlew ktlintFormat` |
| Android Lint | `./gradlew :app:lintDebug` |

`JAVA_HOME` must point at a JDK 17 install and `ANDROID_HOME` (or `ANDROID_SDK_ROOT`) at an SDK with `platforms/android-37.2` + `build-tools/36.0.0`.

The unit-test suite uses Robolectric (`sdk=33` pinned via `app/src/test/resources/robolectric.properties`) so all tests run on the JVM — there is no `androidTest/` source set.

### Regenerating sprites and sounds

All art and sound is made by code. The scripts are PEP-723 inline-deps Python with pinned versions, runnable directly via `uv`; output is deterministic:

```bash
uv run tools/generate_cat.py       # cat_*.png, and tell_*.png for hide and seek, one per stage and coat
uv run tools/generate_sprites.py   # room, props, UI, particles, launcher icons
uv run tools/generate_park.py      # park_*.png, find_*.png, fish_*.png
uv run tools/generate_sounds.py    # res/raw/*.wav
```

- **`tools/pixelart.py`** holds the shared palette ramps and the shape/shading/outline helpers. `ui/theme/Color.kt` mirrors those ramps; change them together.
- **`tools/generate_cat.py`** is a small rig: every pose is built from the same parts and the stages differ only by the proportions in `STAGES`, the coats only by what is in `COATS`. The sheet's row layout is documented there and mirrored in `CatAnimations.kt`.
- The committed PNGs and WAVs are the runtime source of truth; edit the scripts and re-run rather than editing them. A new sound also needs an entry in `sound/Sound.kt`, and a person to listen to it.

`ScreenRenderTest`, `SurpriseRenderTest`, `CoatRenderTest`, `AdoptScreenTest`, `ShelfRenderTest`, `ParkRenderTest` and the others based on `ScreenTest` draw every screen with real graphics on the JVM and save the pictures to `app/build/screenshots/`. Look at them after any visual change.

The README shows four of these pictures, copied by hand to `docs/screenshots/`.

### The font's licence

Jersey 10 asks for its licence to come with every copy. It is in `docs/licenses/` and, for the "Licences" page in Settings, in `res/raw/jersey10_ofl.txt`. `LicencesTest` fails if the two differ. Another font or library with such a condition belongs on that page too.

## Architecture

The app is a Tamagotchi-style pet simulator. Read `docs/superpowers/specs/2026-05-08-pocket-pets-design.md` for the product spec and `docs/superpowers/plans/2026-05-08-pocket-pets.md` for the original implementation plan and rationale on every numerical constant.

### Layering
- `domain/` — pure Kotlin, no Android deps. `StatDecay`, `StatAdjustments` (what each care action does), `Mood`, `GrowthStage`, `CatSpeech`, `Pet`, `PetStats`, `park/` (a walk in the park). Heavily unit-tested.
- `data/` — Room (`db/`), repository (`repo/PetRepository`), DataStore prefs (`settings/`).
- `ui/` — Compose screens (`pet/`, `park/`, `shelf/`, `adopt/`, `select/`, `settings/`) + `nav/AppNav` single-NavHost.
- `sound/` — `SoundCues` and `ParkSounds` (what plays when; `between` is a pure function of two states of the cat, or of a walk), `GameSounds` (the Settings switch and silent mode), `SoundPoolPlayer`.
- `work/` — `PetCareWorker` (periodic), `NotificationHelper`, `WorkScheduler`, `BootReceiver`.
- `di/AppContainer` — manual DI, hung off `PocketPetsApp.container`. No Hilt.

### The single load-bearing pattern: pure-function decay

`StatDecay.tick(pet, now, zone)` is the heart of the app. It's a pure function that takes a `Pet`, the current `Instant` and the local time zone (energy recharges overnight) and returns a fresh `Pet` with stats decayed for the elapsed time and at most one new poop spawned (poops fire 30 min after `lastFedAt`, then `lastFedAt` is consumed). It is called from **two** places, intentionally:

1. `PetViewModel` calls it inside `petNow`, a `combine(repo.observeActive(), ticker(60s))` flow, so the UI shows always-current stats without writing to the DB on every UI tick (recompute-on-read). `state` then adds the phrase, cat behavior and world, which can change 60 times a second: keep anything worked out from the time in `petNow`. The cat's movement and idle chatter run inside `state`, so everything stops 5 s after the screen goes away. Never collect `state` inside the ViewModel: that keeps everything running in the background. The movement loop belongs to `BehaviorEngine`, which only runs while its `behavior` flow is collected; read `behaviorFlow` to see the cat without setting it in motion.
2. `PetCareWorker` calls it via `PetRepository.runDecayTick()` every 30 min so background notifications are based on current state.

Care actions (`feed`, `clean`, `pet`, `talk`, `groom`, `play`, `hideAndSeek`, `walk`, `sortOut`) all flow through `PetRepository.mutate()`, which runs `StatDecay.tick` first to bring the pet up-to-date, then applies the action, then writes once and records the care event, all in one database transaction so the UI and the worker can't overwrite each other. Don't bypass this — it's the only path that keeps `lastTickAt` consistent.

### Coats

A pet has one `Coat` for life, picked from a litter of three on the adoption screen. It is only looks.

- `Litters` deals the coats like cards: the first three litters show all seven, and no litter shares a coat with the one before.
- `catSheet` and `tellSheet` in `CatArt.kt` give the drawings for a stage and a coat. Whatever draws a cat takes the coat without a default, so that a forgotten place doesn't compile instead of showing a ginger cat.
- A new coat needs an entry in `Coat`, one in `COATS` in `tools/generate_cat.py`, and a line in both functions. In a new pose, fill the big parts of the body with `fur()` and the small ones with `plain()` and `sock()`, so that every coat gets its markings.
- `LitterBox` places the kittens by their heads, because the tail makes a sitting kitten wider on one side.
- `Coat`s are saved by name, so don't rename one.

### Names

`PetName.isValid` is the rule wherever a name is typed (`NameField`). `PetRepo.rename` writes only the name, and stat writes (`PetCareUpdate`) never do, so neither can undo the other. Always look a name up by pet id, so that a new name shows everywhere.

### Releasing a pet

The "⋯" in the list of pets opens the pet's options, and from there it can be renamed or released: `PetSheet` holds the pages. A pet only leaves when the player says so twice. The game never suggests it, and what it says about it is always kind (`NewHomes`).

- `PetRepo.release` removes the pet and makes the first one that is left current, in one transaction. A new table with a `petId` needs a foreign key with `CASCADE`, or its rows removed there like those of `care_events`.
- Things may still arrive for a pet that is gone: `PetViewModel` saves the room of the pet that was current before. A write in `PetRepository` has to do nothing then, instead of failing on the foreign key.
- `NotificationHelper.forget` takes back what is showing and removes the flags. `PetCareWorker` calls it too, if the pet was released while it was at work.
- After the last pet, `AppNav` opens the adoption screen as soon as the sheet is closed, and takes the room off the back stack.

### Talking and eating

- Everything the cat says goes through `PetViewModel.say`, which never repeats the last line. `occasionFor` picks what a tapped cat talks about: being woken, a meal or brushing in the last 2 minutes, 8 hours without care, or else its mood.
- The cat eats when a whole meal fits (`StatAdjustments.hasRoomForMeal`), not only when it is `HUNGRY`. The engine gets that as the id of the pet with room, so it never counts for the pet you switch to.
- `HabitatWorld.bowlJustFilled` brings even a full cat over, to sniff (`CatState.Sniffing`) and turn up its nose. It lasts until the cat has been to look, and isn't saved.

### Sounds

`PetViewModel.sounds` merges three sources: changes in the cat (`SoundCues.between`), bites while it eats, and `actionSounds` for what the player does. A sound that nobody is listening to is dropped, never played late. Buttons click through `LocalClickSound`: use the widgets in `PixelWidgets.kt`, or wrap the action in `clicking`.

`ParkViewModel.sounds` merges changes in the walk (`ParkSounds.between`) with a bird or a cricket every 10 to 25 seconds. The splash and the wet cat's shake are timed by `Fishing.sinceSwipe`, so they stay in step with the drawing.

### Vibration

Vibrate through `LocalHapticFeedback`: `AppNav` provides `GameHaptics` there, which knows the switch in Settings. `LongPress` is for picking up and catching, the lighter `ContextClick` for a care action that worked. The newer types, like `Confirm`, do nothing on older phones. A bottom sheet or dialog has a window of its own and brings its own `LocalHapticFeedback`: pass ours in if something there has to vibrate.

### The mouse on a string

While the player holds the mouse, `CatBehavior.lure` is set and `CatBehaviorRules.tick` hands over to `HuntRules`. `LureRules` swings the mouse below the rod tip. Both are pure, and how the game feels is tuned by the constants in those two files.

- `lure`, `hunt`, `leap` and `lift` are never saved, and neither are the hunting states: `saveEnvironment` turns every `CatState.momentary` state into `Idle`.
- A round is counted in `CatBehavior.hunt`, in the same step that moves the cat, because a flow can skip values. `BehaviorEngine` hands each round to `onRoundOver` exactly once, however it ends (let go, worn out, cancelled, pet switched), with the id of the pet that played it. A round without a leap isn't handed in.
- `position` stays on the floor during a leap; `lift` is how high the cat is drawn above it.

### Hide and seek

Tapping any hiding place starts a game: `CatBehavior.hide` is set, and `CatBehaviorRules.tick` hands over to `HideRules` until three rounds are done. How hard it is depends only on the constants in that file.

- Every part of a round (`Counting`, `Hidden`, `Found`, `Won`, `StrollingOut`) is timed by `stateUntil`. The game counts itself in `HideGame`, for the same reason as `hunt`, and `BehaviorEngine` hands each game to `onHideOver` exactly once.
- `HidingPlace` says where the cat is; its coordinates come from `HabitatLayout` through `Anchors.hidingSpots`, so a game survives a rotation. `hidingTargets` is what can be tapped, at least 48 dp each way.
- A wrong guess shows where the cat was, and then it moves to another place (`sneaksAt`). Guesses don't count until it has moved (`HideRules.canLook`). The third in a round is a win for the cat.
- A hidden cat isn't drawn. `HideAndSeek.kt` draws what gives it away (`tell_*.png`), just behind the furniture.
- Only one game at a time: anything picked up from the tray ends hide and seek first.

### Surprises

After 3 hours away, 1 return in 4 finds the cat up to something: a gift, asleep in its bowl, the plant on its side, or tangled in the left curtain. When, which and what is in the gift is all in `SurpriseRules`, and depends only on the constants there.

- `PetRepo.comeBack(id)` both notes that the player is here and rolls for a surprise. It is called when a pet loads, on `PetViewModel.onShown` and every minute on screen, so "last seen" survives Android killing the app. `walk` notes it too. The worker has no part in it.
- What waits is saved per pet in `surprises`, and shown from `HabitatWorld.surprise`. `sortOut` pays, shelves the gift and clears it in one transaction; `dropSurprise` clears it unpaid. In the ViewModel, all three go through one `Mutex`, so that what was just sorted out can't come back.
- A cat in the bowl or curtain (`Surprise.holdsCat`) stays there until it is freed. Anything new that the player can do with the cat has to call `freeCat` first.
- The bowl is part of the drawing of the cat in it, which is placed by the bowl, not by the cat's `position`.
- `Surprise`s are saved by name, so don't rename one.

### Treasures

A treasure belongs to the pet that found it: `finds` is keyed by pet and find, so two pets can have the same, each with a shelf and a cabinet of its own. What is missing, new or in a gift always means for this pet.

- Everything in `FindDao` and `CollectionRepo` takes the pet's id. Pass the id of the pet that did it (`WalkResult.petId`), not of the current one, which may have changed in the meantime.
- `ShelfViewModel` follows the current pet. Its `Treasures` say whose they are, and `PetScreen` asks for `shelfOf` the pet that it shows, so one pet's things never stand on another's shelf during a switch.
- Bringing something to a pet that is gone does nothing.

### The park

Tapping the lead opens `park/{petId}`: one walk with one pet, in `WalkRules` (pure), `WalkEngine` (moves the cat only while watched) and `ParkViewModel`. How a walk feels depends only on the constants in `WalkRules`, `FishRules` and `Finds`.

- Everything random (what is hidden where, the distractions, the fish) is decided in `WalkRules.start`.
- Coordinates in a walk are art pixels from the park's left edge and down from the horizon, the same in every window. `ParkMap` holds the places and `ParkLayout` fits them to a window. A cat's `Position` there is the middle of its feet, not the corner of its cell.
- What the cat picks up is saved at once in `carried_find`, one row per pet; `PetRepo.walk` turns it into a row of `finds`, in the same transaction as the stats. `AppContainer.settle` brings home what was left over when the app was closed. It must run once per process, before the first walk, and never during one.
- The pond is a `Spot` like the others, but the cat fishes there: `WalkRules.tick` hands over to `FishRules`, for one swipe at three shadows. A swipe is judged by `Fishing.elapsed`, the same time that `FishRules.swim` draws the fish by, so what you see is what counts. It works on touch, not on release.
- A paw print is used for each place searched and each go at the pond: count them with `Walk.used`, not `searched`.
- `Find`s are saved by name, so don't rename one.

### Database changes

Raise the version, add a migration to `AppDatabase.MIGRATIONS` and extend `AppDatabaseMigrationTest`, which fails if a step is missing.

If Room can't open the file (it comes from a newer version, or a migration is missing or leaves the wrong tables), it throws and the file stays as it was. Never add `fallbackToDestructiveMigration`: it deletes every pet. `AppContainer.canReadPets` finds this out once per process. Ask it before anything outside `AppNav`'s `NavHost` touches the database: `AppNav` then shows only `PetsAreSafeScreen`, and `PetCareWorker` does nothing.

### One pixel grid

The look is 16-bit: every sprite shares one art-pixel size. `pixelScaleFor` picks a whole number of device pixels per art pixel (about 180 art pixels across a phone), and everything draws through `drawArt` / `PixelImage` / `Modifier.nineSlice` with filtering off. Never scale a sprite individually or use `painterResource` for pixel art, which blurs it.

`HabitatLayout` is the single source for where things are in the room: drawing, the cat's bounds and anchors, and drop targets all come from it. It works in art pixels and converts to dp for the domain. A cat's `Position` is the top-left of its 64x64 cell, feet at y=60. `PetScreen`'s `Scene` draws the room as one cached bitmap, then sprites sorted by baseline (the plant, curtains and cat tree among them, as the cat hides behind them), then the `TimeOfDay` lighting.

### Active-pet exclusivity

Exactly one row in `pets` has `isActive=1`. `PetDao.setActiveExclusive(id)` is `@Transaction` — a SQL `UPDATE pets SET isActive = 0` followed by a targeted update. Nothing else changes the flag: stat writes go through `PetDao.updateCare`, whose `PetCareUpdate` has no `isActive`. The UI uses `observeActive(): Flow<Pet?>` everywhere; switching pets goes through `PetRepository.setActive(id)`.

### Notifications: hysteresis, not edge-triggered

`NotificationHelper` reads/writes per-pet per-event flags in DataStore (`notif_flag_<petId>_<kind>`). It fires when a stat crosses `< 25`, sets the flag, and only re-fires after the stat recovers above `25 + 10` (hysteresis). Quiet hours window is checked first. `PocketPetsApp` implements `WorkManager.Configuration.Provider` so the worker initializes on-demand without a manifest provider — required for Robolectric tests too.

A tap on a notification reaches `MainActivity` in `onCreate` or, while the app runs, in `onNewIntent`. Each one becomes a numbered `NotificationTap`, which `AppNav` follows once: it makes the pet current and goes back to the living room, except from the park, where the walk goes on. The number and what was followed are saved, so that turning the phone doesn't follow a tap again. A tap for a pet that no longer exists does nothing.

## Linting

- **ktlint** runs via the JLLeitschuh Gradle plugin with the default `ktlint_official` style. The Compose-aware ruleset (`io.nlopez.compose.rules:ktlint`) is added so `@Composable` PascalCase coexists with the `function-naming` rule, and `LocalNotificationTap` is on the `compose_allowed_composition_locals` allowlist in `.editorconfig` — add new CompositionLocals there sparingly. ktlint version is pinned to 1.8.0 in `build.gradle.kts` (compatible with compose-rules 0.7.0).
- **Android Lint** runs against `:app:lintDebug` with `abortOnError = true` and `warningsAsErrors = true`, no baseline. The single check that's disabled is `AndroidGradlePluginVersion` — an AGP bump can pull Gradle, Kotlin and the SDK along with it, so it gets its own dedicated PR, not a "fix lint" patch. Kotlin support is built into AGP 9, so there is no `kotlin-android` plugin.
- WorkManager's `androidx.startup` content provider is explicitly removed from the manifest (see the `tools:node="remove"` block) because we self-initialise via `Configuration.Provider`; don't put it back.

## Testing gotchas

- **`PetViewModelTest` does NOT use `TestScope`.** While `state` is collected, endless loops run (cat movement, idle chatter, the 60 s ticker); if the ViewModel's scope shares a `TestScheduler` with `runTest`, they keep `runTest` alive forever. Tests instead pass `externalScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)` and cancel it in `finally`. The `externalScope` constructor parameter on `PetViewModel` exists *only* to support this — production code uses the default `viewModelScope`. Tests that need virtual time use `onStage`, which has a scheduler of its own. Test the cat's movement in `BehaviorEngineTest` instead where you can: it needs no such workaround, because it collects in `runTest`'s `backgroundScope`.
- Room/DataStore/repository tests use `@RunWith(RobolectricTestRunner::class)` and `Room.inMemoryDatabaseBuilder`. `PetCareWorkerTest` uses `TestListenableWorkerBuilder` directly — do **not** call `WorkManagerTestInitHelper.initializeTestWorkManager`; it conflicts with the app's own `Configuration.Provider`.
- Tests of the real `MainActivity` need a recomposer paced by the looper for every activity, or its endless animations keep the looper busy: see `NotificationTapTest`.
- Time is always injected via `kotlin.time.Clock`. Production wires `Clock.System`; tests use `app/src/test/.../testing/FakeClock.kt`.

## Test-driven development

Follow the `superpowers:test-driven-development` skill for all production code changes (features, bug fixes, refactors).

## Versioning and CI/CD

- Conventional commits drive everything. `feat:` → minor bump (within 0.x), `fix:` → patch, anything else (`build:`, `ci:`, `docs:`, `chore:`) → no release. The repo is in 0.x with `bump-minor-pre-major: true` so a `feat:` correctly bumps the minor.
- `release-please` (config in `release-please-config.json`, manifest in `.release-please-manifest.json`) opens a release PR on every push to `main`. Merging it tags + creates the GitHub release. **All releases are marked pre-release** (`prerelease: true`) until explicitly turned off.
- The `versionName` in `app/build.gradle.kts` is bumped automatically via the `// x-release-please-version` anchor — leave that comment in place.
- `versionCode` is **not** committed-bumped; it's derived at release-build time as `major*10000 + minor*100 + patch` (floored at 100) and passed in as `-PreleaseVersionCode=N`. The committed default of `1` is a dev-build placeholder.
- A release carries a release build, signed by `tools/sign_release.sh` with a private key. Only the Actions secrets `RELEASE_KEYSTORE_BASE64` and `RELEASE_KEYSTORE_PASSWORD` and the maintainer's backup hold it. Without them the job fails; it never falls back to `app/debug.keystore`, which is public. Gradle itself leaves the release variant unsigned, so forks and local machines need no key.
- Releases up to 0.11.0 were signed with that debug key. The script adds a signing lineage from it to the private key, so that Android 9 and later install an update over them. Keep both signers in every release: without the lineage, 0.x can't be updated, and without the debug key, no phone with Android 8.1 or older can.
- The release-build job lives **inline** in `.github/workflows/release-please.yml`, not in a separate workflow listening on `release: published`. That's because `GITHUB_TOKEN`-created releases don't trigger downstream workflows (GitHub anti-recursion guard) — keep it inline unless you switch to a PAT or GitHub App token.

## Agent skills

### Issue tracker

Issues and specs live as GitHub issues in `shoriminimoe/pocket-pets`, managed with the `gh` CLI. See `docs/agents/issue-tracker.md`.

### Triage labels

The five default labels: `needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`. See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: `GLOSSARY.md` and `docs/adr/` at the repo root, created when first needed. See `docs/agents/domain.md`.
