# Renaming and Vibration Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Rename a pet from the list of pets, and feel a light tap when a care action works, with a switch for all vibration.

**Architecture:** `PetRepo.rename` changes one column, so it can't collide with stat writes. `PetSheet` holds the list and the rename page in one bottom sheet. `GameHaptics` wraps Compose's `HapticFeedback` and `AppNav` provides it as `LocalHapticFeedback`.

**Tech Stack:** Kotlin, Compose, Room, DataStore, Robolectric.

**Spec:** `docs/superpowers/specs/2026-12-27-rename-and-vibration-design.md`

## Global Constraints

- Names: 1 to 20 characters after trimming.
- No database change.
- Vibration is on by default; `HapticFeedbackType.ContextClick` for care, `LongPress` stays for the rest.

## Review Focus

- A name of only spaces, or 21 characters: "Save" and Done do nothing.
- Renaming a pet that isn't the current one: the current one stays.
- Renaming while stats are being written: neither is lost.
- Back on the rename page: to the list, not out of the sheet.
- The switch covers vibration inside the bottom sheet too, which brings its own.

### Task 1: The name

**Files:** `domain/PetName.kt` (new), `data/db/PetDao.kt`, `data/repo/PetRepository.kt`, `ui/adopt/AdoptViewModel.kt`, `ui/select/PetSelectorViewModel.kt`. Tests: `PetNameTest`, `PetRepositoryTest`.

**Produces:** `PetName.isValid(name: String): Boolean`; `PetRepo.rename(id: Long, name: String)`; `PetSelectorViewModel.rename(id: Long, name: String)`.

- [ ] Failing tests: the rule; a trimmed name is saved; an invalid one changes nothing; stats, coat and current pet stay; finds show the new name
- [ ] Implement, tests pass

### Task 2: The rename page

**Files:** `tools/generate_sprites.py` (`ic_pencil`), `ui/pixel/NameField.kt` (moved from `AdoptPetScreen.kt`), `ui/select/PetSelectorSheet.kt`, `ui/select/RenamePet.kt` (new). Tests: `RenameScreenTest`, a journey in `WalkJourneyTest`.

**Consumes:** `PetName.isValid`, `PetSelectorViewModel.rename`.
**Produces:** `PetSheet(pets, stageOf, ageInDays, onSelect, onAdopt, onRename: (Pet, String) -> Unit)`.

- [ ] Failing tests: the pencil opens the page; save, Done, "Never mind" and back; "Save" off for bad names; sizes on a small phone with large text; the whole way from the room to the new name
- [ ] Implement, look at the pictures

### Task 3: Vibration

**Files:** `ui/haptics/GameHaptics.kt` (new), `data/settings/SettingsDataStore.kt`, `ui/settings/*`, `ui/nav/AppNav.kt`, `ui/pet/PetScreen.kt`, `ui/select/PetSelectorSheet.kt`. Tests: `GameHapticsTest`, `SettingsDataStoreTest`, `CareHapticsTest`.

**Produces:** `GameHaptics(isOn: () -> Boolean, out: HapticFeedback) : HapticFeedback`; `SettingsDataStore.vibrationOn: Flow<Boolean>`, `setVibrationOn(on: Boolean)`.

- [ ] Failing tests: on by default and stays off; the wrapper; one light tap for each care action that works, none for one that doesn't; the switch in Settings; off means still in the whole app
- [ ] Implement, tests pass

### Task 4: Finish

- [ ] `CLAUDE.md`, spec status
- [ ] Full check, review of the whole branch, PR that closes #74 and #80
