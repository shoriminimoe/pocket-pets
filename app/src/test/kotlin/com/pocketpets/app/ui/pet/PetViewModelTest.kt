package com.pocketpets.app.ui.pet

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.pocketpets.app.data.repo.PetRepo
import com.pocketpets.app.domain.Coat
import com.pocketpets.app.domain.Mood
import com.pocketpets.app.domain.Pet
import com.pocketpets.app.domain.PetStats
import com.pocketpets.app.domain.Species
import com.pocketpets.app.domain.behavior.Anchors
import com.pocketpets.app.domain.behavior.CatState
import com.pocketpets.app.domain.behavior.HabitatBounds
import com.pocketpets.app.domain.behavior.HidingPlace
import com.pocketpets.app.domain.behavior.Hunt
import com.pocketpets.app.domain.behavior.LureRules
import com.pocketpets.app.domain.behavior.PetEnvironment
import com.pocketpets.app.domain.behavior.Position
import com.pocketpets.app.domain.behavior.Surprise
import com.pocketpets.app.domain.behavior.Waiting
import com.pocketpets.app.domain.park.Find
import com.pocketpets.app.domain.park.WalkResult
import com.pocketpets.app.domain.speech.CatSpeech
import com.pocketpets.app.domain.speech.Occasion
import com.pocketpets.app.domain.speech.Phrase
import com.pocketpets.app.sound.Sound
import com.pocketpets.app.sound.SoundCue
import com.pocketpets.app.testing.FakeClock
import com.pocketpets.app.ui.sprite.Direction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import org.junit.Test
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class PetViewModelTest {
    private val clock = FakeClock(Instant.parse("2026-01-01T12:00:00Z"))
    private val zone = TimeZone.UTC

    private fun samplePet(
        id: Long = 1,
        hunger: Float = 80f,
    ) = Pet(
        id = id,
        name = "Whiskers",
        species = Species.CAT,
        coat = Coat.Ginger,
        bornAt = clock.now(),
        stats = PetStats(hunger, 80f, 80f, 80f),
        lastTickAt = clock.now(),
        isActive = true,
        poopCount = 0,
        lastFedAt = null,
    )

    private class FakeRepo(
        initial: Pet?,
        private val loadTime: Duration = Duration.ZERO,
    ) : PetRepo {
        val activeFlow = MutableStateFlow(initial)
        val calls = mutableListOf<String>()
        val environments = mutableMapOf<Long, PetEnvironment>()
        var lastCare: Instant? = null

        /** What waits for the player with each pet, and how long it takes to look. */
        val surprises = mutableMapOf<Long, Waiting>()
        var lookTime = Duration.ZERO
        var looks = 0

        override fun observeActive(): Flow<Pet?> = activeFlow

        override fun observeAll(): Flow<List<Pet>> = MutableStateFlow(listOfNotNull(activeFlow.value))

        override suspend fun getById(id: Long) = activeFlow.value?.takeIf { it.id == id }

        override suspend fun adopt(
            name: String,
            species: Species,
            coat: Coat,
        ): Long = error("nyi")

        override suspend fun rename(
            id: Long,
            name: String,
        ) = error("nyi")

        override suspend fun release(id: Long) = Unit

        override suspend fun setActive(id: Long) = true

        override suspend fun feed(id: Long) {
            calls += "feed:$id"
        }

        override suspend fun clean(id: Long) {
            calls += "clean:$id"
        }

        override suspend fun pet(id: Long) {
            calls += "pet:$id"
        }

        override suspend fun lastCaredForAt(id: Long) = lastCare

        override suspend fun talk(id: Long) {
            calls += "talk:$id"
        }

        override suspend fun groom(id: Long) {
            calls += "groom:$id"
        }

        override suspend fun play(
            id: Long,
            leaps: Int,
        ) {
            calls += "play:$id:$leaps"
        }

        override suspend fun hideAndSeek(
            id: Long,
            rounds: Int,
        ) {
            calls += "hide:$id:$rounds"
        }

        override suspend fun walk(result: WalkResult) {
            calls += "walk:${result.petId}"
        }

        override suspend fun comeBack(id: Long): Waiting? {
            looks++
            val waiting = surprises[id]
            delay(lookTime)
            return waiting
        }

        override suspend fun sortOut(id: Long): Waiting? {
            calls += "sortOut:$id"
            return surprises.remove(id)
        }

        override suspend fun dropSurprise(id: Long) {
            calls += "drop:$id"
            surprises -= id
        }

        override suspend fun runDecayTick(id: Long) {
            calls += "tick:$id"
        }

        override suspend fun getEnvironment(id: Long): PetEnvironment? {
            delay(loadTime)
            return environments[id]
        }

        override suspend fun saveEnvironment(
            id: Long,
            env: PetEnvironment,
        ) {
            environments[id] = env
        }
    }

    private fun newVm(
        repo: PetRepo,
        scope: CoroutineScope,
        seed: Int = 0,
    ) = PetViewModel(repo, clock, zone, CatSpeech, rng = Random(seed), externalScope = scope)

    @Test fun `displayed mood reflects stats and time`() =
        runTest {
            val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val repo = FakeRepo(samplePet(hunger = 20f))
            val vm = newVm(repo, testScope)
            try {
                val state = vm.state.first { it.pet != null }
                assertThat(state.mood).isEqualTo(Mood.HUNGRY)
            } finally {
                testScope.cancel()
            }
        }

    @Test fun `first setHabitat places the cat at home and later ones keep it in bounds`() =
        runTest {
            val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val vm = newVm(FakeRepo(samplePet()), testScope)
            try {
                val anchors = Anchors(bed = Position(90f, 90f), bowl = Position(0f, 90f))
                vm.setHabitat(HabitatBounds(0f, 0f, 200f, 200f), anchors, home = Position(150f, 60f))
                assertThat(vm.behaviorFlow.value.position).isEqualTo(Position(150f, 60f))

                vm.setHabitat(HabitatBounds(0f, 0f, 100f, 100f), anchors, home = Position(50f, 50f))
                assertThat(vm.behaviorFlow.value.position).isEqualTo(Position(100f, 60f))
            } finally {
                testScope.cancel()
            }
        }

    @Test fun `a sleeping cat moves with its bed when the room is resized`() =
        runTest {
            val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val vm = newVm(FakeRepo(samplePet()), testScope)
            try {
                val bounds = HabitatBounds(0f, 0f, 200f, 200f)
                vm.setHabitat(bounds, Anchors(Position(90f, 90f), Position(0f, 90f)), home = Position(50f, 50f))
                vm.behaviorFlow.value = vm.behaviorFlow.value.copy(state = CatState.Lying, position = Position(90f, 90f))
                vm.setHabitat(bounds, Anchors(Position(140f, 120f), Position(0f, 90f)), home = Position(50f, 50f))
                assertThat(vm.behaviorFlow.value.position).isEqualTo(Position(140f, 120f))
            } finally {
                testScope.cancel()
            }
        }

    @Test fun `switching to a new pet sets up its room without another setHabitat`() =
        runTest {
            val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val repo = FakeRepo(samplePet(id = 1))
            val vm = newVm(repo, testScope)
            try {
                vm.setHabitat(
                    HabitatBounds(0f, 0f, 200f, 200f),
                    Anchors(bed = Position(90f, 90f), bowl = Position(0f, 90f)),
                    defaultBowlPosition = Position(10f, 150f),
                    home = Position(150f, 60f),
                )
                vm.onBowlMoved(Position(80f, 80f))
                vm.behaviorFlow.value = vm.behaviorFlow.value.copy(position = Position(5f, 5f), target = Position(5f, 5f))

                repo.activeFlow.value = samplePet(id = 2)

                assertThat(vm.world.value.bowlPosition).isEqualTo(Position(10f, 150f))
                assertThat(vm.behaviorFlow.value.position).isEqualTo(Position(150f, 60f))
            } finally {
                testScope.cancel()
            }
        }

    @Test fun `talk emits a phrase from current mood category`() =
        runTest {
            val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val repo = FakeRepo(samplePet(hunger = 20f))
            val vm = newVm(repo, testScope, seed = 7)
            try {
                vm.state.first { it.pet != null }
                vm.talk()
                val state = vm.state.first { it.activePhrase != null }
                assertThat(CatSpeech.forMood(Mood.HUNGRY)).contains(state.activePhrase)
            } finally {
                testScope.cancel()
            }
        }

    @Test fun `dismissPhrase clears it`() =
        runTest {
            val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val repo = FakeRepo(samplePet(hunger = 20f))
            val vm = newVm(repo, testScope, seed = 7)
            try {
                vm.state.first { it.pet != null }
                vm.talk()
                vm.state.first { it.activePhrase != null }
                vm.dismissPhrase()
                assertThat(vm.state.first().activePhrase).isNull()
            } finally {
                testScope.cancel()
            }
        }

    @Test fun `onFoodDroppedOnBowl flips world bowlFilled true`() =
        runTest {
            val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val repo = FakeRepo(samplePet())
            val vm = newVm(repo, testScope)
            try {
                vm.state.first { it.pet != null }
                vm.onFoodDroppedOnBowl()
                val state = vm.state.first { it.world.bowlFilled }
                assertThat(state.world.bowlFilled).isTrue()
            } finally {
                testScope.cancel()
            }
        }

    @Test fun `onScoopDroppedOnPoop calls repo clean`() =
        runTest {
            val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val repo = FakeRepo(samplePet())
            val vm = newVm(repo, testScope)
            try {
                vm.state.first { it.pet != null }
                vm.onScoopDroppedOnPoop(0)
                assertThat(repo.calls).contains("clean:1")
            } finally {
                testScope.cancel()
            }
        }

    @Test fun `onToyDropped sets world toy position`() =
        runTest {
            val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val repo = FakeRepo(samplePet())
            val vm = newVm(repo, testScope)
            try {
                vm.state.first { it.pet != null }
                vm.onToyDropped(
                    com.pocketpets.app.domain.behavior
                        .Position(50f, 60f),
                )
                val state = vm.state.first { it.world.toy != null }
                assertThat(state.world.toy)
                    .isEqualTo(
                        com.pocketpets.app.domain.behavior
                            .Position(50f, 60f),
                    )
            } finally {
                testScope.cancel()
            }
        }

    @Test fun `onBowlMoved updates world bowlPosition clamped to bowl bounds`() =
        runTest {
            val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val repo = FakeRepo(samplePet())
            val vm = newVm(repo, testScope)
            try {
                vm.state.first { it.pet != null }
                vm.setHabitat(
                    bounds =
                        com.pocketpets.app.domain.behavior
                            .HabitatBounds(0f, 0f, 240f, 200f),
                    anchors =
                        com.pocketpets.app.domain.behavior.Anchors(
                            bed =
                                com.pocketpets.app.domain.behavior
                                    .Position(180f, 160f),
                            bowl =
                                com.pocketpets.app.domain.behavior
                                    .Position(40f, 160f),
                        ),
                    bowlBounds =
                        com.pocketpets.app.domain.behavior
                            .HabitatBounds(0f, 0f, 336f, 268f),
                )
                vm.onBowlMoved(
                    com.pocketpets.app.domain.behavior
                        .Position(100f, 120f),
                )
                val state = vm.state.first { it.world.bowlPosition != null }
                assertThat(state.world.bowlPosition)
                    .isEqualTo(
                        com.pocketpets.app.domain.behavior
                            .Position(100f, 120f),
                    )
            } finally {
                testScope.cancel()
            }
        }

    @Test fun `onBowlMoved past bowl bounds snaps to edge`() =
        runTest {
            val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val repo = FakeRepo(samplePet())
            val vm = newVm(repo, testScope)
            try {
                vm.state.first { it.pet != null }
                vm.setHabitat(
                    bounds =
                        com.pocketpets.app.domain.behavior
                            .HabitatBounds(0f, 0f, 240f, 200f),
                    anchors =
                        com.pocketpets.app.domain.behavior.Anchors(
                            bed =
                                com.pocketpets.app.domain.behavior
                                    .Position(180f, 160f),
                            bowl =
                                com.pocketpets.app.domain.behavior
                                    .Position(40f, 160f),
                        ),
                    bowlBounds =
                        com.pocketpets.app.domain.behavior
                            .HabitatBounds(0f, 0f, 336f, 268f),
                )
                vm.onBowlMoved(
                    com.pocketpets.app.domain.behavior
                        .Position(9999f, 9999f),
                )
                val state = vm.state.first { it.world.bowlPosition != null }
                assertThat(state.world.bowlPosition?.x).isEqualTo(336f)
                assertThat(state.world.bowlPosition?.y).isEqualTo(268f)
            } finally {
                testScope.cancel()
            }
        }

    @Test fun `setHabitat materialises default bowl position once`() =
        runTest {
            val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val repo = FakeRepo(samplePet())
            val vm = newVm(repo, testScope)
            try {
                vm.state.first { it.pet != null }
                val defaultPos =
                    com.pocketpets.app.domain.behavior
                        .Position(24f, 468f)
                vm.setHabitat(
                    bounds =
                        com.pocketpets.app.domain.behavior
                            .HabitatBounds(0f, 0f, 240f, 200f),
                    anchors =
                        com.pocketpets.app.domain.behavior.Anchors(
                            bed =
                                com.pocketpets.app.domain.behavior
                                    .Position(180f, 160f),
                            bowl =
                                com.pocketpets.app.domain.behavior
                                    .Position(40f, 160f),
                        ),
                    bowlBounds =
                        com.pocketpets.app.domain.behavior
                            .HabitatBounds(0f, 0f, 336f, 568f),
                    defaultBowlPosition = defaultPos,
                )
                val state = vm.state.first { it.world.bowlPosition != null }
                assertThat(state.world.bowlPosition).isEqualTo(defaultPos)
            } finally {
                testScope.cancel()
            }
        }

    @Test fun `onCatHeld calls repo pet`() =
        runTest {
            val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val repo = FakeRepo(samplePet())
            val vm = newVm(repo, testScope)
            try {
                vm.state.first { it.pet != null }
                vm.onCatHeld()
                assertThat(repo.calls).contains("pet:1")
            } finally {
                testScope.cancel()
            }
        }

    @Test fun `transition into Eating clears bowl and calls repo feed once`() =
        runTest {
            val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val repo = FakeRepo(samplePet())
            val vm = newVm(repo, testScope)
            try {
                vm.state.first { it.pet != null }
                // Set bowl filled, then simulate the cat reaching the bowl by
                // overwriting the behaviour to the Eating state directly.
                vm.onFoodDroppedOnBowl()
                assertThat(
                    vm.state
                        .first()
                        .world.bowlFilled,
                ).isTrue()

                val before = vm.behaviorFlow.value
                val eating =
                    before.copy(
                        state = com.pocketpets.app.domain.behavior.CatState.Eating,
                        stateUntil =
                            kotlin.time.Instant.fromEpochMilliseconds(
                                clock.now().toEpochMilliseconds() + 5000L,
                            ),
                    )
                vm.behaviorFlow.value = eating

                // Unconfined dispatcher: the observer collect runs inline with
                // the .value = assignment above, so by the time we read
                // repo.calls / state.value here, the dispatch has fired.
                assertThat(repo.calls.count { it == "feed:1" }).isEqualTo(1)
                assertThat(
                    vm.state
                        .first()
                        .world.bowlFilled,
                ).isFalse()
            } finally {
                testScope.cancel()
            }
        }

    @Test fun `transition into Playing calls repo pet once and toy clears on Playing to Idle`() =
        runTest {
            val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val repo = FakeRepo(samplePet())
            val vm = newVm(repo, testScope)
            try {
                vm.state.first { it.pet != null }
                val toyPos =
                    com.pocketpets.app.domain.behavior
                        .Position(60f, 70f)
                vm.onToyDropped(toyPos)
                assertThat(
                    vm.state
                        .first()
                        .world.toy,
                ).isEqualTo(toyPos)

                val before = vm.behaviorFlow.value
                val playing =
                    before.copy(
                        state = com.pocketpets.app.domain.behavior.CatState.Playing,
                        position = toyPos,
                        target = toyPos,
                        stateUntil =
                            kotlin.time.Instant.fromEpochMilliseconds(
                                clock.now().toEpochMilliseconds() + 10000L,
                            ),
                    )
                vm.behaviorFlow.value = playing

                assertThat(repo.calls.count { it == "pet:1" }).isEqualTo(1)
                // Toy still out while Playing.
                assertThat(
                    vm.state
                        .first()
                        .world.toy,
                ).isEqualTo(toyPos)

                // Now simulate the Playing→Idle exit.
                val idle = playing.copy(state = com.pocketpets.app.domain.behavior.CatState.Idle, stateUntil = null)
                vm.behaviorFlow.value = idle
                assertThat(
                    vm.state
                        .first()
                        .world.toy,
                ).isNull()
            } finally {
                testScope.cancel()
            }
        }

    @Test fun `switching active pet preserves each pet's environment state`() =
        runTest {
            val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val repo = FakeRepo(samplePet(id = 1))
            val vm = newVm(repo, testScope, seed = 7)
            try {
                vm.state.first { it.pet != null }

                // Dirty pet 1's environment.
                vm.setHabitat(
                    bounds =
                        com.pocketpets.app.domain.behavior
                            .HabitatBounds(0f, 0f, 240f, 200f),
                    anchors =
                        com.pocketpets.app.domain.behavior.Anchors(
                            bed =
                                com.pocketpets.app.domain.behavior
                                    .Position(180f, 160f),
                            bowl =
                                com.pocketpets.app.domain.behavior
                                    .Position(40f, 160f),
                        ),
                    bowlBounds =
                        com.pocketpets.app.domain.behavior
                            .HabitatBounds(0f, 0f, 336f, 268f),
                )
                vm.onFoodDroppedOnBowl()
                val pet1Toy =
                    com.pocketpets.app.domain.behavior
                        .Position(50f, 60f)
                vm.onToyDropped(pet1Toy)
                val pet1Bowl =
                    com.pocketpets.app.domain.behavior
                        .Position(100f, 120f)
                vm.onBowlMoved(pet1Bowl)
                val pet1CatPos =
                    com.pocketpets.app.domain.behavior
                        .Position(200f, 175f)
                vm.behaviorFlow.value =
                    vm.behaviorFlow.value.copy(
                        position = pet1CatPos,
                        target = pet1CatPos,
                    )
                vm.state.first {
                    it.world.bowlFilled &&
                        it.world.toy == pet1Toy &&
                        it.world.bowlPosition == pet1Bowl &&
                        it.behavior?.position == pet1CatPos
                }

                // Switch to pet 2 — fresh slate (no saved environment yet).
                repo.activeFlow.value = samplePet(id = 2)
                val pet2State =
                    vm.state.first {
                        it.pet?.id == 2L &&
                            !it.world.bowlFilled &&
                            it.world.toy == null &&
                            it.world.bowlPosition == null
                    }
                assertThat(pet2State.behavior?.state)
                    .isEqualTo(com.pocketpets.app.domain.behavior.CatState.Idle)

                // Dirty pet 2's environment differently.
                val pet2Toy =
                    com.pocketpets.app.domain.behavior
                        .Position(10f, 20f)
                vm.onToyDropped(pet2Toy)
                vm.state.first { it.world.toy == pet2Toy }

                // Switch back to pet 1 — pet 1's saved environment should restore.
                repo.activeFlow.value = samplePet(id = 1)
                val pet1Restored =
                    vm.state.first {
                        it.pet?.id == 1L &&
                            it.world.bowlFilled &&
                            it.world.toy == pet1Toy &&
                            it.world.bowlPosition == pet1Bowl
                    }
                assertThat(pet1Restored.behavior?.position).isEqualTo(pet1CatPos)

                // Switch to pet 2 again — pet 2's saved environment should restore.
                repo.activeFlow.value = samplePet(id = 2)
                val pet2Restored =
                    vm.state.first {
                        it.pet?.id == 2L && it.world.toy == pet2Toy
                    }
                assertThat(pet2Restored.world.bowlFilled).isFalse()
                assertThat(pet2Restored.world.bowlPosition).isNull()
            } finally {
                testScope.cancel()
            }
        }

    @Test fun `clearing the active pet saves its environment under the old id`() =
        runTest {
            val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val repo = FakeRepo(samplePet(id = 1))
            val vm = newVm(repo, testScope)
            try {
                vm.state.first { it.pet != null }
                val toyPos =
                    com.pocketpets.app.domain.behavior
                        .Position(70f, 80f)
                vm.onToyDropped(toyPos)
                vm.state.first { it.world.toy == toyPos }

                // No active pet — the collector should still save pet 1's
                // current state before applying defaults.
                repo.activeFlow.value = null
                vm.state.first { it.pet == null }
                assertThat(repo.environments[1L]?.toyPosition).isEqualTo(toyPos)

                // Re-activating pet 1 should restore the saved state.
                repo.activeFlow.value = samplePet(id = 1)
                val restored = vm.state.first { it.pet?.id == 1L && it.world.toy == toyPos }
                assertThat(restored.world.toy).isEqualTo(toyPos)
            } finally {
                testScope.cancel()
            }
        }

    @Test fun `onBowlMoved does not persist on each delta, only onBowlDragEnded does`() =
        runTest {
            val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val repo = FakeRepo(samplePet(id = 1))
            val vm = newVm(repo, testScope)
            try {
                vm.state.first { it.pet != null }
                vm.setHabitat(
                    bounds =
                        com.pocketpets.app.domain.behavior
                            .HabitatBounds(0f, 0f, 240f, 200f),
                    anchors =
                        com.pocketpets.app.domain.behavior.Anchors(
                            bed =
                                com.pocketpets.app.domain.behavior
                                    .Position(180f, 160f),
                            bowl =
                                com.pocketpets.app.domain.behavior
                                    .Position(40f, 160f),
                        ),
                    bowlBounds =
                        com.pocketpets.app.domain.behavior
                            .HabitatBounds(0f, 0f, 336f, 268f),
                )
                // Many drag-delta events — none should reach the repo.
                repeat(20) { i ->
                    vm.onBowlMoved(
                        com.pocketpets.app.domain.behavior
                            .Position(10f + i, 20f + i),
                    )
                }
                assertThat(repo.environments[1L]).isNull()

                // Drag-end fires one save with the final position.
                vm.onBowlDragEnded()
                val finalPos =
                    com.pocketpets.app.domain.behavior
                        .Position(29f, 39f)
                assertThat(repo.environments[1L]?.bowlPosition).isEqualTo(finalPos)
            } finally {
                testScope.cancel()
            }
        }

    @Test fun `same-state writes to behaviorFlow do not re-fire side effects`() =
        runTest {
            val testScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val repo = FakeRepo(samplePet())
            val vm = newVm(repo, testScope)
            try {
                vm.state.first { it.pet != null }
                vm.onFoodDroppedOnBowl()
                val before = vm.behaviorFlow.value
                val eating =
                    before.copy(
                        state = com.pocketpets.app.domain.behavior.CatState.Eating,
                        stateUntil =
                            kotlin.time.Instant.fromEpochMilliseconds(
                                clock.now().toEpochMilliseconds() + 5000L,
                            ),
                    )
                vm.behaviorFlow.value = eating
                vm.behaviorFlow.value = eating.copy(position = before.position) // same state, different position
                assertThat(repo.calls.count { it == "feed:1" }).isEqualTo(1)
            } finally {
                testScope.cancel()
            }
        }

    /**
     * A ViewModel on virtual time, with a screen that can come and go. The
     * scheduler is its own rather than `runTest`'s, which would wait forever for
     * the ViewModel's endless tickers.
     */
    private inner class Stage(
        val repo: FakeRepo = FakeRepo(samplePet()),
        seed: Int = 0,
    ) {
        val time = TestCoroutineScheduler()
        val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(time))
        var clockReads = 0
        private val start = clock.now()
        private val virtualClock =
            object : Clock {
                override fun now(): Instant {
                    clockReads++
                    return start + time.currentTime.milliseconds
                }
            }
        val vm = PetViewModel(repo, virtualClock, zone, CatSpeech, Random(seed), scope)

        val catPosition get() = vm.behaviorFlow.value.position

        fun show() = scope.launch { vm.state.collect {} }

        /** Sends the cat on a walk that takes minutes to finish. */
        fun startLongWalk() {
            val home = Position(0f, 0f)
            vm.setHabitat(HabitatBounds(0f, 0f, 50_000f, 1f), Anchors(bed = home, bowl = home), home = home)
            vm.behaviorFlow.value = vm.behaviorFlow.value.copy(state = CatState.Walking, target = Position(50_000f, 0f))
        }
    }

    private fun onStage(
        repo: FakeRepo = FakeRepo(samplePet()),
        seed: Int = 0,
        test: Stage.() -> Unit,
    ) {
        val stage = Stage(repo, seed)
        try {
            stage.test()
        } finally {
            stage.scope.cancel()
        }
    }

    /** A room small enough to cross in a few seconds. */
    private fun Stage.enterSmallRoom() =
        vm.setHabitat(
            HabitatBounds(0f, 0f, 200f, 100f),
            Anchors(
                bed = Position(180f, 80f),
                bowl = Position(20f, 80f),
                hidingSpots = HidingPlace.entries.associateWith { Position(40f * it.ordinal, 0f) },
            ),
            defaultBowlPosition = Position(20f, 80f),
            home = Position(100f, 50f),
        )

    @Test fun `a saved cat position survives until the room is measured`() {
        val repo = FakeRepo(samplePet(id = 1))
        val saved = Position(30f, 40f)
        repo.environments[1L] = PetEnvironment(saved, Direction.SOUTH, CatState.Idle, Position(60f, 70f), false, null)
        onStage(repo) {
            show()
            time.advanceTimeBy(100.milliseconds)
            enterSmallRoom()
            assertThat(catPosition).isEqualTo(saved)
            assertThat(vm.world.value.bowlPosition).isEqualTo(Position(60f, 70f))
        }
    }

    @Test fun `a hungry cat walks to a full bowl and is fed once`() =
        onStage(FakeRepo(samplePet(hunger = 20f))) {
            show()
            enterSmallRoom()
            vm.onFoodDroppedOnBowl()
            time.advanceTimeBy(20.seconds)
            assertThat(repo.calls).containsExactly("feed:1")
            assertThat(vm.world.value.bowlFilled).isFalse()
        }

    @Test fun `a cat walks to a toy, is petted once and puts the toy away`() =
        onStage {
            show()
            enterSmallRoom()
            vm.onToyDropped(Position(30f, 40f))
            time.advanceTimeBy(5.seconds)
            assertThat(vm.behaviorFlow.value.state).isEqualTo(CatState.Playing)
            assertThat(vm.world.value.toy).isEqualTo(Position(30f, 40f))
            time.advanceTimeBy(10.seconds)
            assertThat(repo.calls).containsExactly("pet:1")
            assertThat(vm.world.value.toy).isNull()
        }

    @Test fun `a walking cat stops soon after the screen goes away`() =
        onStage {
            val screen = show()
            startLongWalk()
            time.advanceTimeBy(1.seconds)
            assertThat(catPosition.x).isGreaterThan(50f)

            screen.cancel()
            time.advanceTimeBy(6.seconds)
            val stoppedAt = catPosition
            time.advanceTimeBy(10.seconds)
            assertThat(catPosition).isEqualTo(stoppedAt)
        }

    @Test fun `a walking cat carries on from where it stopped when the screen returns`() =
        onStage {
            val screen = show()
            startLongWalk()
            time.advanceTimeBy(1.seconds)
            screen.cancel()
            time.advanceTimeBy(1.hours)
            val stoppedAt = catPosition

            show()
            time.advanceTimeBy(20.milliseconds)
            assertThat(catPosition.x - stoppedAt.x).isLessThan(2f)
            time.advanceTimeBy(1.seconds)
            assertThat(catPosition.x - stoppedAt.x).isGreaterThan(50f)
        }

    @Test fun `stats are not refreshed while the screen is away`() =
        onStage {
            val screen = show()
            screen.cancel()
            time.advanceTimeBy(6.seconds)
            clockReads = 0
            time.advanceTimeBy(5.minutes)
            assertThat(clockReads).isEqualTo(0)
        }

    @Test fun `movement, speech and room changes reuse the last stats`() =
        onStage {
            show()
            clockReads = 0
            repeat(10) { step ->
                val position = Position(step.toFloat(), 0f)
                vm.behaviorFlow.value = vm.behaviorFlow.value.copy(position = position)
                assertThat(
                    vm.state.value.behavior
                        ?.position,
                ).isEqualTo(position)
            }
            vm.talk()
            assertThat(vm.state.value.activePhrase).isNotNull()
            vm.onToyDropped(Position(30f, 0f))
            assertThat(vm.state.value.world.toy).isEqualTo(Position(30f, 0f))
            // Decay, mood, growth stage and time of day all start from the current time.
            // The one look at the clock is the cat's, to see if it has any news.
            assertThat(clockReads).isEqualTo(1)
        }

    @Test fun `stats refresh once a minute while the cat walks`() =
        onStage {
            val start = clock.now()
            val refreshedAt = mutableSetOf<Instant>()
            scope.launch { vm.state.collect { state -> state.pet?.let { refreshedAt += it.lastTickAt } } }
            startLongWalk()
            time.advanceTimeBy(3.minutes + 1.seconds)
            assertThat(refreshedAt).containsExactly(start, start + 1.minutes, start + 2.minutes, start + 3.minutes)
        }

    @Test fun `stats refresh every minute when nothing else happens`() =
        onStage {
            show()
            val before = vm.state.value.pet!!
            time.advanceTimeBy(1.minutes + 1.seconds)
            val after = vm.state.value.pet!!
            assertThat(after.lastTickAt).isEqualTo(before.lastTickAt + 1.minutes)
            assertThat(after.stats.hunger).isLessThan(before.stats.hunger)
        }

    @Test fun `a change to the pet shows up without waiting for the next refresh`() =
        onStage(FakeRepo(samplePet(hunger = 20f))) {
            show()
            time.advanceTimeBy(10.seconds)
            assertThat(vm.state.value.mood).isEqualTo(Mood.HUNGRY)

            repo.activeFlow.value = samplePet(hunger = 60f).copy(lastTickAt = clock.now() + 10.seconds)
            assertThat(
                vm.state.value.pet
                    ?.stats
                    ?.hunger,
            ).isEqualTo(60f)
            assertThat(vm.state.value.mood).isEqualTo(Mood.HAPPY)
        }

    @Test fun `idle chatter speaks up after two minutes on screen`() =
        onStage {
            show()
            time.advanceTimeBy(119.seconds)
            assertThat(vm.state.value.activePhrase).isNull()
            time.advanceTimeBy(2.seconds)
            assertThat(vm.state.value.activePhrase).isNotNull()
        }

    @Test fun `idle chatter stays quiet while the screen is away`() =
        onStage {
            val screen = show()
            time.advanceTimeBy(1.seconds)
            screen.cancel()
            time.advanceTimeBy(10.minutes)

            show()
            time.advanceTimeBy(1.seconds)
            assertThat(vm.state.value.activePhrase).isNull()
        }

    @Test fun `switching pets while the screen is away still saves and restores environments`() =
        onStage {
            val screen = show()
            startLongWalk()
            vm.onToyDropped(Position(30f, 0f))
            screen.cancel()
            time.advanceTimeBy(6.seconds)

            repo.activeFlow.value = samplePet(id = 2)
            assertThat(repo.environments[1L]?.toyPosition).isEqualTo(Position(30f, 0f))
            assertThat(vm.world.value.toy).isNull()

            repo.activeFlow.value = samplePet(id = 1)
            assertThat(vm.world.value.toy).isEqualTo(Position(30f, 0f))
        }

    @Test fun `switching away from a playing cat leaves both pets as they were`() = switchAwayFromPlayingCat(FakeRepo(samplePet(id = 1)))

    /**
     * As above, but the next pet takes a moment to load, as it does on a device.
     * The switch then resumes from the dispatcher, so whatever watches the cat
     * sees the new one while the rest of the switch is still to come.
     */
    @Test fun `switching away from a playing cat leaves both pets as they were when loading takes time`() =
        switchAwayFromPlayingCat(FakeRepo(samplePet(id = 1), loadTime = 50.milliseconds))

    private fun switchAwayFromPlayingCat(repo: FakeRepo) {
        val toy = Position(5f, 5f)
        val next = PetEnvironment(Position(30f, 40f), Direction.SOUTH, CatState.Idle, Position(60f, 70f), true, Position(9f, 9f))
        repo.environments[2L] = next
        onStage(repo) {
            show()
            time.advanceTimeBy(100.milliseconds)
            vm.onToyDropped(toy)
            vm.behaviorFlow.value = vm.behaviorFlow.value.copy(state = CatState.Playing, position = toy, target = toy)

            repo.activeFlow.value = samplePet(id = 2)
            time.advanceTimeBy(100.milliseconds)

            assertThat(repo.environments[1L]?.toyPosition).isEqualTo(toy)
            assertThat(repo.environments[1L]?.catPosition).isEqualTo(toy)
            assertThat(repo.environments[2L]).isEqualTo(next)
            assertThat(vm.world.value.toy).isEqualTo(next.toyPosition)
            assertThat(catPosition).isEqualTo(next.catPosition)
        }
    }

    /** Where to hold the rod for the mouse to hang still in the small room. */
    private val rod = Position(150f, 50f - LureRules.STRING_DP)

    /** Dangles the mouse until the cat has pounced on it at least once, and returns the leaps so far. */
    private fun Stage.playForAWhile(): Int {
        show()
        enterSmallRoom()
        vm.onMousePickedUp(rod)
        time.advanceTimeBy(4.seconds)
        val hunt = checkNotNull(vm.behaviorFlow.value.hunt)
        assertThat(hunt.catches).isAtLeast(1)
        assertThat(repo.calls).isEmpty()
        return hunt.leaps
    }

    @Test fun `letting go saves the round and the cat comments on it`() =
        onStage {
            val leaps = playForAWhile()
            vm.onMouseReleased(cancelled = false)
            assertThat(repo.calls).containsExactly("play:1:$leaps")
            assertThat(CatSpeech.afterPlay(caught = true)).contains(vm.state.value.activePhrase)
        }

    @Test fun `a cat that caught nothing complains`() =
        onStage {
            show()
            enterSmallRoom()
            vm.onMousePickedUp(rod)
            vm.behaviorFlow.value = vm.behaviorFlow.value.copy(hunt = Hunt(clock.now(), leaps = 3, catches = 0))
            vm.onMouseReleased(cancelled = false)
            assertThat(repo.calls).containsExactly("play:1:3")
            assertThat(CatSpeech.afterPlay(caught = false)).contains(vm.state.value.activePhrase)
        }

    @Test fun `a worn out cat comments while the mouse is still out`() =
        onStage {
            playForAWhile()
            time.advanceTimeBy(90.seconds)
            assertThat(repo.calls).hasSize(1)
            assertThat(repo.calls.single()).startsWith("play:1:")
            assertThat(CatSpeech.afterPlay(caught = true)).contains(vm.state.value.activePhrase)
        }

    @Test fun `a cancelled drag saves the round without a comment`() =
        onStage {
            val leaps = playForAWhile()
            vm.onMouseReleased(cancelled = true)
            assertThat(repo.calls).containsExactly("play:1:$leaps")
            assertThat(vm.state.value.activePhrase).isNull()
        }

    @Test fun `switching pets mid-round credits the first pet`() {
        for (loadTime in listOf(Duration.ZERO, 50.milliseconds)) {
            onStage(FakeRepo(samplePet(id = 1), loadTime)) {
                time.advanceTimeBy(100.milliseconds)
                playForAWhile()
                repo.activeFlow.value = samplePet(id = 2)
                time.advanceTimeBy(100.milliseconds)
                vm.onMouseMoved(rod)
                time.advanceTimeBy(5.seconds)
                vm.onMouseReleased(cancelled = false)

                assertThat(repo.calls).hasSize(1)
                assertThat(repo.calls.single()).startsWith("play:1:")
                assertThat(vm.behaviorFlow.value.petId).isEqualTo(2L)
                assertThat(vm.behaviorFlow.value.lure).isNull()
                assertThat(vm.state.value.activePhrase).isNull()
            }
        }
    }

    @Test fun `the new pet doesn't comment on a round the last one played`() =
        onStage(FakeRepo(samplePet(id = 1), loadTime = 50.milliseconds)) {
            time.advanceTimeBy(100.milliseconds)
            val leaps = playForAWhile()
            repo.activeFlow.value = samplePet(id = 2)
            // The new pet is still loading when the mouse is let go.
            vm.onMouseReleased(cancelled = false)
            assertThat(repo.calls).containsExactly("play:1:$leaps")
            assertThat(vm.state.value.activePhrase).isNull()
        }

    @Test fun `tapping the mouse again and again changes nothing`() =
        onStage {
            show()
            enterSmallRoom()
            repeat(10) {
                vm.onMousePickedUp(rod)
                time.advanceTimeBy(80.milliseconds)
                vm.onMouseReleased(cancelled = false)
                time.advanceTimeBy(80.milliseconds)
            }
            time.advanceTimeBy(1.seconds)
            assertThat(repo.calls).isEmpty()
            assertThat(vm.state.value.activePhrase).isNull()
            assertThat(vm.behaviorFlow.value.state).isEqualTo(CatState.Idle)
        }

    @Test fun `picking up the mouse closes the speech bubble`() =
        onStage {
            show()
            vm.talk()
            assertThat(vm.state.value.activePhrase).isNotNull()
            vm.onMousePickedUp(rod)
            assertThat(vm.state.value.activePhrase).isNull()
        }

    @Test fun `the cat doesn't chatter or react to petting while the mouse is out`() =
        onStage {
            show()
            // The room isn't measured, so the cat stays put and there is no round to comment on.
            vm.onMousePickedUp(rod)
            vm.onCatHeld()
            time.advanceTimeBy(125.seconds)
            assertThat(vm.state.value.activePhrase).isNull()
            assertThat(repo.calls).isEmpty()

            vm.onMouseReleased(cancelled = false)
            vm.onCatHeld()
            assertThat(repo.calls).containsExactly("pet:1")
        }

    @Test fun `a round is heard from squeak to catch, in the cat's own voice`() =
        onStage {
            val heard = mutableListOf<SoundCue>()
            scope.launch { vm.sounds.collect { heard += it } }
            playForAWhile()
            // The cat was born just now.
            assertThat(heard.take(6))
                .containsExactly(
                    SoundCue(Sound.Squeak),
                    SoundCue(Sound.Chirp, 1.35f),
                    SoundCue(Sound.Leap, 1.35f),
                    SoundCue(Sound.Squeak),
                    SoundCue(Sound.Trill, 1.35f),
                    SoundCue(Sound.Leap, 1.35f),
                ).inOrder()
        }

    @Test fun `listening for sounds doesn't set the cat in motion`() =
        onStage {
            startLongWalk()
            val from = catPosition
            scope.launch { vm.sounds.collect {} }
            time.advanceTimeBy(10.seconds)
            assertThat(catPosition).isEqualTo(from)
        }

    private val Stage.cat get() = vm.behaviorFlow.value

    /** Starts hide and seek and finds the cat [times] times, ending in the middle of the next round. */
    private fun Stage.hideAndSeek(times: Int) {
        show()
        enterSmallRoom()
        vm.onHidingPlaceTapped(HidingPlace.Plant)
        repeat(times) {
            time.advanceTimeBy(4.seconds)
            vm.onHidingPlaceTapped(checkNotNull(cat.hide).place)
            assertThat(cat.state).isEqualTo(CatState.Found)
        }
        time.advanceTimeBy(4.seconds)
    }

    @Test fun `tapping any hiding place starts a game and closes the bubble`() {
        for (place in HidingPlace.entries) {
            onStage {
                show()
                enterSmallRoom()
                vm.talk()
                vm.onHidingPlaceTapped(place)
                assertThat(cat.state).isEqualTo(CatState.Counting)
                assertThat(vm.state.value.activePhrase).isNull()
            }
        }
    }

    @Test fun `a meal comes before a game`() =
        onStage {
            show()
            enterSmallRoom()
            vm.talk()
            vm.behaviorFlow.value = cat.copy(state = CatState.Eating, stateUntil = clock.now() + 5.seconds)
            vm.onHidingPlaceTapped(HidingPlace.Plant)
            assertThat(cat.state).isEqualTo(CatState.Eating)
            assertThat(vm.state.value.activePhrase).isNotNull()
        }

    @Test fun `a finished game is saved once and the cat has the last word`() =
        onStage {
            hideAndSeek(times = 3)
            time.advanceTimeBy(5.seconds)
            assertThat(repo.calls).containsExactly("hide:1:3")
            assertThat(CatSpeech.afterHiding(foundFirstTry = true)).contains(vm.state.value.activePhrase)
        }

    @Test fun `a cat that fooled the player is smug about it`() =
        onStage {
            hideAndSeek(times = 1)
            vm.onHidingPlaceTapped(HidingPlace.entries.first { it != cat.hide?.place })
            vm.onItemPickedUp()
            assertThat(repo.calls).containsExactly("hide:1:1")
            assertThat(CatSpeech.afterHiding(foundFirstTry = false)).contains(vm.state.value.activePhrase)
            assertThat(cat.hide).isNull()
        }

    @Test fun `picking something up before the first round is over costs nothing`() =
        onStage {
            hideAndSeek(times = 0)
            vm.onItemPickedUp()
            assertThat(cat.state).isEqualTo(CatState.Idle)
            assertThat(repo.calls).isEmpty()
            assertThat(vm.state.value.activePhrase).isNull()
        }

    @Test fun `picking up the mouse ends the game and the cat hunts`() =
        onStage {
            hideAndSeek(times = 1)
            vm.onItemPickedUp()
            vm.onMousePickedUp(rod)
            time.advanceTimeBy(100.milliseconds)
            assertThat(repo.calls).containsExactly("hide:1:1")
            assertThat(cat.state).isEqualTo(CatState.Alert)
            assertThat(vm.state.value.activePhrase).isNull()
        }

    @Test fun `switching pets in the middle of a game credits the first pet, without a comment`() {
        for (loadTime in listOf(Duration.ZERO, 50.milliseconds)) {
            onStage(FakeRepo(samplePet(id = 1), loadTime)) {
                time.advanceTimeBy(100.milliseconds)
                hideAndSeek(times = 2)
                repo.activeFlow.value = samplePet(id = 2)
                time.advanceTimeBy(200.milliseconds)
                assertThat(repo.calls).containsExactly("hide:1:2")
                assertThat(vm.state.value.activePhrase).isNull()
                assertThat(cat.petId).isEqualTo(2L)
                assertThat(cat.hide).isNull()
                assertThat(cat.state).isEqualTo(CatState.Idle)
            }
        }
    }

    @Test fun `petting and chatter wait until the game is over`() =
        onStage {
            show()
            enterSmallRoom()
            time.advanceTimeBy(110.seconds)
            vm.onHidingPlaceTapped(HidingPlace.Plant)
            time.advanceTimeBy(1.seconds)
            vm.onCatHeld()
            time.advanceTimeBy(20.seconds)
            assertThat(repo.calls).isEmpty()
            assertThat(vm.state.value.activePhrase).isNull()
        }

    @Test fun `yarn stays on the floor when a game interrupts play`() =
        onStage {
            show()
            enterSmallRoom()
            vm.onToyDropped(Position(30f, 40f))
            time.advanceTimeBy(5.seconds)
            assertThat(cat.state).isEqualTo(CatState.Playing)
            vm.onHidingPlaceTapped(HidingPlace.Plant)
            time.advanceTimeBy(1.seconds)
            assertThat(vm.world.value.toy).isEqualTo(Position(30f, 40f))
        }

    private val Stage.said get() = vm.state.value.activePhrase

    @Test fun `every tap gets another line`() =
        onStage {
            show()
            enterSmallRoom()
            var last: Phrase? = null
            repeat(40) {
                vm.talk()
                assertThat(said).isNotNull()
                assertThat(said).isNotEqualTo(last)
                last = said
            }
            assertThat(repo.calls).hasSize(40)
        }

    @Test fun `a cat that starts talking by itself doesn't repeat its last line either`() {
        for (seed in 1..20) {
            onStage(seed = seed) {
                show()
                enterSmallRoom()
                time.advanceTimeBy(115.seconds)
                vm.talk()
                val last = said
                vm.dismissPhrase()
                time.advanceTimeBy(6.seconds)
                assertThat(said).isNotNull()
                assertThat(said).isNotEqualTo(last)
            }
        }
    }

    @Test fun `a sleeping cat grumbles and stays in bed`() =
        onStage {
            show()
            enterSmallRoom()
            vm.behaviorFlow.value = cat.copy(state = CatState.Lying, position = Position(180f, 80f), target = Position(180f, 80f))
            vm.talk()
            assertThat(CatSpeech.on(Occasion.Asleep)).contains(said)
            assertThat(cat.state).isEqualTo(CatState.Lying)
        }

    @Test fun `the cat talks about its meal for two minutes`() =
        onStage(FakeRepo(samplePet(hunger = 50f))) {
            show()
            enterSmallRoom()
            vm.onFoodDroppedOnBowl()
            time.advanceTimeBy(20.seconds)
            assertThat(repo.calls).containsExactly("feed:1")
            vm.talk()
            assertThat(CatSpeech.on(Occasion.Fed)).contains(said)
            time.advanceTimeBy(2.minutes)
            vm.talk()
            assertThat(CatSpeech.on(Occasion.Fed)).doesNotContain(said)
        }

    @Test fun `the cat talks about being brushed, and another pet doesn't`() =
        onStage {
            show()
            enterSmallRoom()
            time.advanceTimeBy(1.seconds)
            vm.onBrushDroppedOnCat()
            vm.talk()
            assertThat(CatSpeech.on(Occasion.Brushed)).contains(said)
            repo.activeFlow.value = samplePet(id = 2)
            time.advanceTimeBy(1.seconds)
            vm.talk()
            assertThat(said).isNotNull()
            assertThat(CatSpeech.on(Occasion.Brushed)).doesNotContain(said)
        }

    @Test fun `a cat that was left alone for eight hours says so`() {
        fun lineAfter(
            lastCare: Duration?,
            age: Duration,
        ): Phrase? {
            val pet = samplePet().copy(bornAt = clock.now() - age)
            var line: Phrase? = null
            onStage(FakeRepo(pet).apply { this.lastCare = lastCare?.let { clock.now() - it } }) {
                show()
                enterSmallRoom()
                vm.talk()
                line = said
            }
            return line
        }
        val alone = CatSpeech.on(Occasion.LeftAlone)
        assertThat(alone).contains(lineAfter(lastCare = 9.hours, age = 90.hours))
        assertThat(alone).doesNotContain(lineAfter(lastCare = 7.hours, age = 90.hours))
        // Nothing on record: either it is new, or it has been too long.
        assertThat(alone).contains(lineAfter(lastCare = null, age = 90.hours))
        assertThat(alone).doesNotContain(lineAfter(lastCare = null, age = 1.hours))
    }

    @Test fun `a cat in the middle of a game doesn't answer`() =
        onStage {
            hideAndSeek(times = 0)
            vm.talk()
            assertThat(said).isNull()
            assertThat(repo.calls).isEmpty()
        }

    @Test fun `a full cat sniffs once, says something snooty and leaves the food`() =
        onStage(FakeRepo(samplePet(hunger = 80f))) {
            show()
            enterSmallRoom()
            vm.onFoodDroppedOnBowl()
            var sniffs = 0
            scope.launch {
                vm.behaviorFlow
                    .map { it.state }
                    .distinctUntilChanged()
                    .collect { if (it == CatState.Sniffing) sniffs++ }
            }
            time.advanceTimeBy(6.seconds)
            assertThat(CatSpeech.on(Occasion.FullUp)).contains(said)
            time.advanceTimeBy(60.seconds)
            assertThat(sniffs).isEqualTo(1)
            assertThat(repo.calls).isEmpty()
            assertThat(vm.world.value.bowlFilled).isTrue()

            // Filling it again is news again.
            vm.onFoodDroppedOnBowl()
            time.advanceTimeBy(20.seconds)
            assertThat(sniffs).isEqualTo(2)
        }

    @Test fun `leftovers are eaten once there is room`() {
        val repo = FakeRepo(samplePet(hunger = 60.5f))
        repo.environments[1L] = PetEnvironment(Position(100f, 50f), Direction.SOUTH, CatState.Idle, Position(20f, 80f), true, null)
        onStage(repo) {
            show()
            enterSmallRoom()
            time.advanceTimeBy(50.seconds)
            assertThat(repo.calls).isEmpty()
            // At 8 an hour, half a point takes four minutes.
            time.advanceTimeBy(5.minutes)
            assertThat(repo.calls).containsExactly("feed:1")
            assertThat(vm.world.value.bowlFilled).isFalse()
        }
    }

    @Test fun `the cat meows in its own voice when tapped, but not when it talks by itself`() =
        onStage {
            show()
            enterSmallRoom()
            val heard = mutableListOf<SoundCue>()
            scope.launch { vm.sounds.collect { heard += it } }
            time.advanceTimeBy(121.seconds)
            assertThat(said).isNotNull()
            assertThat(heard).isEmpty()
            vm.talk()
            vm.talk()
            // The cat was born just now.
            assertThat(heard).containsExactly(SoundCue(Sound.Meow, 1.35f), SoundCue(Sound.Meow, 1.35f))
        }

    @Test fun `a tap that nobody was listening to isn't heard later`() =
        onStage {
            show()
            enterSmallRoom()
            vm.talk()
            val heard = mutableListOf<SoundCue>()
            scope.launch { vm.sounds.collect { heard += it } }
            assertThat(heard).isEmpty()
        }

    /** Everything heard from now on. */
    private fun Stage.listen(): List<SoundCue> = mutableListOf<SoundCue>().also { scope.launch { vm.sounds.collect(it::add) } }

    @Test fun `a meal is poured, and then crunched until it is gone`() =
        onStage(FakeRepo(samplePet(hunger = 20f))) {
            show()
            enterSmallRoom()
            val heard = listen()
            vm.onFoodDroppedOnBowl()
            assertThat(heard).containsExactly(SoundCue(Sound.Pour))
            time.advanceTimeBy(4.seconds)
            assertThat(cat.state).isEqualTo(CatState.Eating)
            time.advanceTimeBy(30.seconds)
            val bites = heard.drop(1)
            assertThat(bites.map { it.sound }.toSet()).containsExactly(Sound.Crunch)
            assertThat(bites.size).isIn(7..9)
            // No two bites in a row sound the same.
            assertThat(bites.zipWithNext().none { (a, b) -> a == b }).isTrue()
        }

    @Test fun `scooping and dropping the yarn can be heard`() =
        onStage {
            show()
            enterSmallRoom()
            val heard = listen()
            vm.onScoopDroppedOnPoop(0)
            assertThat(heard).containsExactly(SoundCue(Sound.Scoop))
            vm.onToyDropped(Position(30f, 40f))
            assertThat(heard.last()).isEqualTo(SoundCue(Sound.Bounce))
        }

    @Test fun `picking something up pops, but the mouse only squeaks`() =
        onStage {
            show()
            enterSmallRoom()
            val heard = listen()
            vm.onItemPickedUp()
            assertThat(heard).containsExactly(SoundCue(Sound.Pickup))
            vm.onMousePickedUp(Position(100f, 0f))
            assertThat(heard).containsExactly(SoundCue(Sound.Pickup), SoundCue(Sound.Squeak)).inOrder()
        }

    @Test fun `a cat purrs in its own voice while it is petted, but not in a game`() =
        onStage {
            show()
            enterSmallRoom()
            val heard = listen()
            vm.onCatHeld()
            // The cat was born just now.
            assertThat(heard).containsExactly(SoundCue(Sound.Purr, 1.35f))
            vm.onHidingPlaceTapped(HidingPlace.Plant)
            vm.onCatHeld()
            assertThat(heard).hasSize(1)
        }

    @Test fun `a brushed cat purrs once the brush is done`() =
        onStage {
            show()
            enterSmallRoom()
            val heard = listen()
            vm.onBrushDroppedOnCat()
            assertThat(heard).containsExactly(SoundCue(Sound.Brush))
            time.advanceTimeBy(1.seconds)
            assertThat(heard).containsExactly(SoundCue(Sound.Brush), SoundCue(Sound.Purr, 1.35f)).inOrder()
        }

    // -- the lead by the door

    private fun tired(energy: Float) = FakeRepo(samplePet().let { it.copy(stats = it.stats.copy(energy = energy)) })

    @Test fun `the lead takes a rested cat out`() =
        onStage {
            show()
            enterSmallRoom()
            vm.talk()
            assertThat(vm.onLeadTapped()).isTrue()
            assertThat(said).isNull()
        }

    @Test fun `at night it mumbles and stays`() {
        for ((time, goes) in listOf("06:59" to false, "07:00" to true, "21:59" to true, "22:00" to false)) {
            clock.setTo(Instant.parse("2026-01-01T$time:00Z"))
            onStage {
                show()
                enterSmallRoom()
                assertWithMessage(time).that(vm.onLeadTapped()).isEqualTo(goes)
                if (!goes) assertThat(CatSpeech.on(Occasion.Asleep)).contains(said)
            }
        }
    }

    @Test fun `a cat asleep in the daytime stays in bed`() =
        onStage {
            show()
            enterSmallRoom()
            vm.behaviorFlow.value = cat.copy(state = CatState.Lying)
            assertThat(vm.onLeadTapped()).isFalse()
            assertThat(CatSpeech.on(Occasion.Asleep)).contains(said)
        }

    @Test fun `a cat without the energy says so`() {
        onStage(tired(39f)) {
            show()
            enterSmallRoom()
            assertThat(vm.onLeadTapped()).isFalse()
            assertThat(CatSpeech.on(Occasion.TooTired)).contains(said)
        }
        onStage(tired(40f)) {
            show()
            enterSmallRoom()
            assertThat(vm.onLeadTapped()).isTrue()
        }
    }

    @Test fun `an eating cat finishes its meal`() =
        onStage {
            show()
            enterSmallRoom()
            vm.behaviorFlow.value = cat.copy(state = CatState.Eating, stateUntil = clock.now() + 5.seconds)
            assertThat(vm.onLeadTapped()).isFalse()
            assertThat(said).isNull()
            assertThat(cat.state).isEqualTo(CatState.Eating)
        }

    @Test fun `without a cat the lead does nothing`() =
        onStage(FakeRepo(null)) {
            show()
            assertThat(vm.onLeadTapped()).isFalse()
        }

    @Test fun `leaving ends hide and seek and counts its rounds`() =
        onStage {
            hideAndSeek(times = 1)
            assertThat(vm.onLeadTapped()).isTrue()
            assertThat(repo.calls).containsExactly("hide:1:1")
            assertThat(cat.hide).isNull()
            assertThat(said).isNull()
        }

    @Test fun `the cat walks in and talks about what it brought home`() {
        val lines =
            mapOf(
                Find.Twig to Occasion.BroughtHome,
                Find.Fossil to Occasion.BroughtRare,
                null to Occasion.BroughtNothing,
            )
        for ((find, occasion) in lines) {
            onStage {
                show()
                enterSmallRoom()
                vm.onHomecoming(WalkResult(1, searches = 3, find))
                assertThat(CatSpeech.on(occasion)).contains(said)
                assertThat(catPosition.x).isEqualTo(0f)
                assertThat(cat.state).isEqualTo(CatState.Walking)
                time.advanceTimeBy(5.seconds)
                assertThat(catPosition).isEqualTo(Position(100f, 50f))
            }
        }
    }

    @Test fun `a pet that wasn't on the walk says nothing about it`() =
        onStage {
            show()
            enterSmallRoom()
            vm.onHomecoming(WalkResult(petId = 2, searches = 3, find = Find.Twig))
            assertThat(said).isNull()
            assertThat(catPosition).isEqualTo(Position(100f, 50f))
        }

    @Test fun `what one pet brought home doesn't sparkle on the shelf of the next`() =
        onStage {
            show()
            enterSmallRoom()
            vm.onHomecoming(WalkResult(1, searches = 3, find = Find.Twig))
            assertThat(vm.justFound.value).isEqualTo(Find.Twig)
            repo.activeFlow.value = samplePet(id = 2)
            assertThat(vm.justFound.value).isNull()
        }

    // -- what the cat was up to while nobody was there

    private fun repoWith(
        kind: Surprise,
        gift: Find? = null,
    ) = FakeRepo(samplePet()).apply { surprises[1] = Waiting(kind, gift) }

    private val besideGift = Position(60f, 50f)
    private val besidePlant = Position(120f, 20f)

    /** [shift] moves everything, as when the phone is turned. */
    private fun Stage.enterRoom(shift: Float = 0f) {
        fun at(p: Position) = Position(p.x + shift, p.y)
        vm.setHabitat(
            HabitatBounds(0f, 0f, 200f, 100f),
            Anchors(
                bed = at(Position(150f, 80f)),
                bowl = at(Position(20f, 80f)),
                hidingSpots = HidingPlace.entries.associateWith { at(Position(40f * it.ordinal, 0f)) },
                inBowl = Position(-10f, -40f),
                besideGift = at(besideGift),
                besidePlant = at(besidePlant),
            ),
            bowlBounds = HabitatBounds(20f + shift, 0f, 200f, 100f),
            defaultBowlPosition = at(Position(20f, 80f)),
            home = at(Position(100f, 50f)),
        )
    }

    private val Stage.surprise get() = vm.world.value.surprise

    /** Comes back to find [kind]. */
    private fun comeBackTo(
        kind: Surprise,
        gift: Find? = null,
        test: Stage.() -> Unit,
    ) = onStage(repoWith(kind, gift)) {
        show()
        enterRoom()
        test()
    }

    @Test fun `the cat is where its surprise is when the room opens`() {
        val spots =
            mapOf(
                Surprise.Gift to (CatState.Proud to besideGift),
                Surprise.Bowl to (CatState.InBowl to Position(10f, 40f)),
                Surprise.Plant to (CatState.Innocent to besidePlant),
                Surprise.Curtain to (CatState.Tangled to Position(40f * HidingPlace.LeftCurtain.ordinal, 0f)),
            )
        for ((kind, expected) in spots) {
            comeBackTo(kind) {
                assertThat(surprise).isEqualTo(Waiting(kind))
                assertThat(cat.state to catPosition).isEqualTo(expected)
            }
        }
    }

    @Test fun `turning the phone keeps the cat with its surprise`() {
        for (kind in Surprise.entries) {
            comeBackTo(kind) {
                val before = catPosition
                enterRoom(shift = 30f)
                assertWithMessage("$kind").that(catPosition).isEqualTo(Position(before.x + 30f, before.y))
            }
        }
    }

    @Test fun `opening a gift shows what it is and pays once`() {
        for ((gift, occasion) in listOf(Find.Feather to Occasion.GaveFind, null to Occasion.GaveSock)) {
            comeBackTo(Surprise.Gift, gift) {
                val heard = listen()
                vm.onSurpriseTapped()
                vm.onSurpriseTapped()
                assertThat(repo.calls).containsExactly("sortOut:1")
                assertThat(surprise).isNull()
                assertThat(vm.opened.value).isEqualTo(Waiting(Surprise.Gift, gift))
                assertThat(vm.justFound.value).isEqualTo(gift)
                assertThat(CatSpeech.on(occasion)).contains(said)
                assertThat(heard).containsExactly(SoundCue(Sound.Rustle))
                time.advanceTimeBy(4.seconds)
                assertThat(vm.opened.value).isNull()
                assertThat(vm.justFound.value).isNull()
            }
        }
    }

    @Test fun `a cat woken in its bowl is offended, and then gets on with its day`() =
        comeBackTo(Surprise.Bowl) {
            val heard = listen()
            vm.onSurpriseTapped()
            assertThat(cat.state).isEqualTo(CatState.Woken)
            assertThat(heard).containsExactly(SoundCue(Sound.Meow, 1.35f))
            assertThat(CatSpeech.on(Occasion.WokenInBowl)).contains(said)
            assertThat(repo.calls).containsExactly("sortOut:1")
            time.advanceTimeBy(1_500.milliseconds)
            assertThat(cat.state).isEqualTo(CatState.Stretching)
            assertThat(catPosition).isEqualTo(Position(20f, 80f))
            time.advanceTimeBy(1_500.milliseconds)
            assertThat(cat.state).isEqualTo(CatState.Idle)
        }

    @Test fun `the plant is put back first, and is a hiding place after that`() =
        comeBackTo(Surprise.Plant) {
            val heard = listen()
            vm.onHidingPlaceTapped(HidingPlace.Plant)
            assertThat(surprise).isNull()
            assertThat(cat.hide).isNull()
            assertThat(CatSpeech.on(Occasion.PlantFell)).contains(said)
            assertThat(heard).containsExactly(SoundCue(Sound.Thump))
            assertThat(repo.calls).containsExactly("sortOut:1")
            vm.onHidingPlaceTapped(HidingPlace.Plant)
            assertThat(cat.hide).isNotNull()
        }

    @Test fun `it takes three taps to get the cat out of the curtain`() =
        comeBackTo(Surprise.Curtain) {
            val heard = listen()
            vm.onSurpriseTapped()
            assertThat(surprise?.taps).isEqualTo(1)
            vm.onHidingPlaceTapped(HidingPlace.LeftCurtain)
            assertThat(surprise?.taps).isEqualTo(2)
            assertThat(cat.state).isEqualTo(CatState.Tangled)
            assertThat(repo.calls).isEmpty()
            // A look in between doesn't start it over.
            time.advanceTimeBy(61.seconds)
            assertThat(surprise?.taps).isEqualTo(2)
            vm.onSurpriseTapped()
            assertThat(surprise).isNull()
            assertThat(cat.state).isEqualTo(CatState.TumbledOut)
            assertThat(CatSpeech.on(Occasion.Untangled)).contains(said)
            assertThat(repo.calls).containsExactly("sortOut:1")
            assertThat(heard.map { it.sound }).containsExactly(Sound.Rustle, Sound.Rustle, Sound.Rustle, Sound.Thump, Sound.Meow).inOrder()
        }

    /** Everything that is more interesting than being stuck. */
    private val distractions: Map<String, Stage.() -> Unit> =
        mapOf(
            "tray" to { vm.onItemPickedUp() },
            "mouse" to { vm.onMousePickedUp(Position(100f, 0f)) },
            "lead" to { assertThat(vm.onLeadTapped()).isTrue() },
            "hiding" to { vm.onHidingPlaceTapped(HidingPlace.Cubby) },
        )

    @Test fun `a stuck cat gets out by itself for something better, unpaid`() {
        for (kind in listOf(Surprise.Bowl, Surprise.Curtain)) {
            for ((name, distract) in distractions) {
                comeBackTo(kind) {
                    distract()
                    assertWithMessage("$kind $name").that(repo.calls).containsExactly("drop:1")
                    assertThat(surprise).isNull()
                    assertThat(cat.state).isNoneOf(CatState.InBowl, CatState.Tangled)
                    assertThat(catPosition.y).isAtLeast(30f)
                    time.advanceTimeBy(3.seconds)
                    assertWithMessage("$kind $name").that(cat.state).isNoneOf(CatState.InBowl, CatState.Tangled)
                }
            }
        }
    }

    @Test fun `a gift and a fallen plant can wait`() {
        for (kind in listOf(Surprise.Gift, Surprise.Plant)) {
            for ((name, distract) in distractions - "hiding") {
                comeBackTo(kind) {
                    distract()
                    assertWithMessage("$kind $name").that(repo.calls).isEmpty()
                    assertThat(surprise).isEqualTo(Waiting(kind))
                }
            }
        }
    }

    @Test fun `a tired cat stays in its bowl when it is asked out`() {
        val repo = tired(energy = 20f).apply { surprises[1] = Waiting(Surprise.Bowl) }
        onStage(repo) {
            show()
            enterRoom()
            assertThat(vm.onLeadTapped()).isFalse()
            assertThat(cat.state).isEqualTo(CatState.InBowl)
            assertThat(repo.calls).isEmpty()
        }
    }

    @Test fun `the plant is back up when the player's eyes open`() =
        comeBackTo(Surprise.Plant) {
            vm.onHidingPlaceTapped(HidingPlace.Cubby)
            time.advanceTimeBy(200.milliseconds)
            assertThat(surprise).isNotNull()
            time.advanceTimeBy(1.seconds)
            assertThat(cat.state).isEqualTo(CatState.Counting)
            assertThat(surprise).isNull()
            assertThat(repo.calls).containsExactly("drop:1")
        }

    @Test fun `a gift waits until the game is over`() =
        comeBackTo(Surprise.Gift) {
            vm.onHidingPlaceTapped(HidingPlace.Cubby)
            time.advanceTimeBy(4.seconds)
            vm.onSurpriseTapped()
            assertThat(surprise).isEqualTo(Waiting(Surprise.Gift))
            assertThat(repo.calls).isEmpty()
        }

    @Test fun `it is there when the player comes back to an app that was still open`() =
        onStage {
            show()
            enterRoom()
            assertThat(surprise).isNull()
            repo.surprises[1] = Waiting(Surprise.Curtain)
            vm.onShown()
            assertThat(surprise).isEqualTo(Waiting(Surprise.Curtain))
            assertThat(cat.state).isEqualTo(CatState.Tangled)
        }

    @Test fun `a cat that left its gift isn't called back to it`() =
        comeBackTo(Surprise.Gift) {
            time.advanceTimeBy(31.seconds)
            assertThat(cat.state).isEqualTo(CatState.Idle)
            vm.onShown()
            time.advanceTimeBy(61.seconds)
            assertThat(cat.state).isNotEqualTo(CatState.Proud)
            assertThat(surprise).isNotNull()
        }

    @Test fun `it looks in on the cat every minute, but only while someone is there`() =
        onStage {
            val watching = show()
            enterRoom()
            val before = repo.looks
            time.advanceTimeBy(5.minutes + 1.seconds)
            assertThat(repo.looks - before).isEqualTo(5)
            watching.cancel()
            time.advanceTimeBy(6.seconds)
            val after = repo.looks
            time.advanceTimeBy(1.hours)
            assertThat(repo.looks).isEqualTo(after)
        }

    @Test fun `a surprise never turns up with another pet`() =
        onStage {
            show()
            enterRoom()
            repo.lookTime = 50.milliseconds
            repo.surprises[1] = Waiting(Surprise.Plant)
            vm.onShown()
            repo.activeFlow.value = samplePet(id = 2)
            time.advanceTimeBy(1.seconds)
            assertThat(cat.petId).isEqualTo(2)
            assertThat(surprise).isNull()
            assertThat(cat.state).isNotEqualTo(CatState.Innocent)
            repo.activeFlow.value = samplePet(id = 1)
            time.advanceTimeBy(1.seconds)
            assertThat(surprise).isEqualTo(Waiting(Surprise.Plant))
        }

    @Test fun `what was sorted out during a look doesn't come back`() =
        comeBackTo(Surprise.Plant) {
            repo.lookTime = 50.milliseconds
            vm.onShown()
            vm.onSurpriseTapped()
            time.advanceTimeBy(1.seconds)
            assertThat(surprise).isNull()
            assertThat(repo.calls).containsExactly("sortOut:1")
        }

    @Test fun `a cat that is stuck doesn't chatter`() {
        for (kind in listOf(Surprise.Bowl, Surprise.Curtain)) {
            comeBackTo(kind) {
                time.advanceTimeBy(5.minutes)
                assertThat(said).isNull()
            }
        }
    }
}
