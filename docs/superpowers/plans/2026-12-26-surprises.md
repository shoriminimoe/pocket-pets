# Surprises Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Now and then, when you come back after a while, the cat has been up to something.

**Architecture:** `SurpriseRules` (pure) decides on return whether there is one, and moves a cat that is part of one. `PetRepository` saves it per pet in a new table and hands out what it is worth in one transaction. `PetViewModel` asks for it whenever the screen starts showing a pet, and `HabitatWorld.surprise` holds it while it waits.

**Tech Stack:** Kotlin, Compose, Room (version 3 to 4).

**Spec:** `docs/superpowers/specs/2026-12-26-surprises-design.md`

## Global Constraints

- At least 3 hours away, then 1 in 4. A mess: 1 in 4 of them at 3 hours, rising in a straight line to 3 in 4 at 24 hours.
- Never the same one twice in a row for one cat. No bowl with food in it.
- A gift is 2 in 3 an ordinary find that isn't owned yet, never rare or a fish; otherwise a sock.
- +5 happiness when the player sorts it out, nothing when the cat gets out by itself.
- No new sounds, no notification, no work in the background.
- Every pet survives the database update.

## Review Focus

- The app is killed right after a gift is tapped: it is given once, not twice and not never.
- The find in a waiting gift turns up in the park first: the gift becomes a sock.
- The pet is switched while its surprise is being looked up: it never shows up in the other pet's room.
- Food, brush, yarn, mouse, lead and hide and seek with the cat in the bowl or curtain: it gets out, and nothing hangs.
- The phone is turned while the cat is in the bowl or curtain: it stays there, in the new layout.

### Task 1: Rules

**Files:** `domain/behavior/SurpriseRules.kt`, `CatState.kt`, `CatBehaviorRules.kt`, `Anchors.kt`, `HabitatWorld.kt`, `domain/StatAdjustments.kt`; test `SurpriseRulesTest.kt`

**Produces:** `enum Surprise { Gift, Bowl, Plant, Curtain }` with `isMess`; `Waiting(kind, gift: Find?, taps)`; `SurpriseRules.onReturn(away, last, bowlIsEmpty, owned, rng): Waiting?`, `act`, `release`, `letGo`, `tick`, `spotOf`; `CatState.Proud, Innocent, InBowl, Woken, Tangled, Stretching, TumbledOut`; `StatAdjustments.sortOut(pet)`

- [ ] Tests for each constraint above over many returns with a fixed seed, and for each state's end; see them fail; implement; see them pass; commit

### Task 2: Saving

**Files:** `data/db/SurpriseEntity.kt`, `SurpriseDao.kt`, `AppDatabase.kt`, `FindDao.kt`, `data/repo/PetRepository.kt`; tests `PetRepositoryTest`, `AppDatabaseMigrationTest`

**Produces:** `PetRepo.comeBack(id): Waiting?`, `seen(id)`, `sortOut(id)`, `dropSurprise(id)`

- [ ] Tests: first visit only notes the time; waiting survives a restart; a gift is given once; a gift found elsewhere becomes a sock; updates from versions 1, 2 and 3 keep every pet; fail, implement, pass, commit

### Task 3: Behaviour

**Files:** `BehaviorEngine.kt`, `PetViewModel.kt`, `SpeechBank.kt`, `CatSpeech.kt`, `SoundCues.kt`; tests alongside

**Produces:** `PetViewModel.onSurpriseTapped()`, `opened: StateFlow<Waiting?>`; `BehaviorEngine.stage(kind)`, `releaseCat()`, `letCatGo()`; `SpeechBank.forGift(find)`

- [ ] Tests for tapping each, for everything in the tray, the lead, hide and seek and a pet switch; fail, implement, pass, commit

### Task 4: Screen

**Files:** `HabitatLayout.kt`, `CatAnimations.kt`, `PetScreen.kt`, `ui/pet/Surprises.kt`; tests `HabitatLayoutTest`, `SurpriseScreenTest`

- [ ] Tests that tap each one and draw it for every age, time of day and window; fail, implement, pass, look at every picture, commit

### Task 5: Finish

- [ ] `CLAUDE.md`, full check, art regenerates without a difference, review of the whole branch with the focus points above, PR, APK
