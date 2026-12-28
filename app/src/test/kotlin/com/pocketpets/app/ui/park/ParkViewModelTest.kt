package com.pocketpets.app.ui.park

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.common.truth.Truth.assertThat
import com.pocketpets.app.data.repo.FoundItem
import com.pocketpets.app.data.repo.PetRepo
import com.pocketpets.app.domain.Coat
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.Pet
import com.pocketpets.app.domain.PetStats
import com.pocketpets.app.domain.Species
import com.pocketpets.app.domain.TimeOfDay
import com.pocketpets.app.domain.park.Find
import com.pocketpets.app.domain.park.ParkMap
import com.pocketpets.app.domain.park.Spot
import com.pocketpets.app.domain.park.WalkResult
import com.pocketpets.app.domain.park.WalkState
import com.pocketpets.app.domain.speech.CatSpeech
import com.pocketpets.app.domain.speech.Occasion
import com.pocketpets.app.sound.Sound
import com.pocketpets.app.testing.FakeCollection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.datetime.TimeZone
import org.junit.Test
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ParkViewModelTest {
    private val noon = Instant.parse("2026-01-10T12:00:00Z")
    private val biscuit =
        Pet(
            id = 7,
            name = "Biscuit",
            species = Species.CAT,
            coat = Coat.Ginger,
            bornAt = noon - 30.days,
            stats = PetStats(80f, 80f, 80f, 80f),
            lastTickAt = noon,
            isActive = false,
            poopCount = 0,
            lastFedAt = null,
        )

    /** Only what a walk needs; anything else is a mistake. Saving takes [saveTime]. */
    private class FakePets(
        private val pet: Pet?,
        private val log: MutableList<String>,
        private val saveTime: Duration,
        private val unused: PetRepo =
            java.lang.reflect.Proxy.newProxyInstance(PetRepo::class.java.classLoader, arrayOf(PetRepo::class.java)) { _, method, _ ->
                error("the park has no business with ${method.name}")
            } as PetRepo,
    ) : PetRepo by unused {
        override suspend fun getById(id: Long) = pet?.takeIf { it.id == id }

        override suspend fun walk(result: WalkResult) {
            delay(saveTime)
            log += "walk:${result.petId}:${result.searches}:${result.find}"
        }
    }

    /** The app, with virtual time and a screen that can come and go. */
    private inner class Stage(
        saved: SavedStateHandle = SavedStateHandle(),
        pet: Pet? = biscuit,
        saveTime: Duration = Duration.ZERO,
        seed: Int = 3,
        startsAt: Instant = noon,
        treasures: Map<Long, List<FoundItem>> = emptyMap(),
    ) {
        val time = TestCoroutineScheduler()
        val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(time))
        val appScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(time))
        val log = mutableListOf<String>()
        private val clock =
            object : Clock {
                override fun now() = startsAt + time.currentTime.milliseconds
            }
        val store = ViewModelStore()
        val vm: ParkViewModel =
            ViewModelProvider(
                store,
                viewModelFactory {
                    initializer {
                        ParkViewModel(
                            petId = 7,
                            repo = FakePets(pet, log, saveTime),
                            collection = FakeCollection(log).apply { items.value = treasures },
                            clock = clock,
                            zone = TimeZone.UTC,
                            speech = CatSpeech,
                            saved = saved,
                            appScope = appScope,
                            rng = Random(seed),
                            externalScope = scope,
                        )
                    }
                },
            )[ParkViewModel::class.java]
        val walk get() = checkNotNull(vm.state.value.walk)

        init {
            scope.launch { vm.home.collect { log += "home:${it?.find}" } }
        }

        fun show(): Job = scope.launch { vm.state.collect {} }

        /** Each sound with the second it was heard in, from now on. */
        fun listen(): Pair<Job, List<Pair<Sound, Long>>> {
            val heard = mutableListOf<Pair<Sound, Long>>()
            return scope.launch { vm.sounds.collect { heard += it.sound to time.currentTime / 1_000 } } to heard
        }

        fun waitFor(condition: () -> Boolean) {
            repeat(1_000) {
                if (condition()) return
                time.advanceTimeBy(100.milliseconds)
            }
            error("still waiting after 100 seconds, at $walk")
        }

        /** Searches one place after the other until the cat has found something. */
        fun findSomething() {
            for (spot in Spot.entries) {
                waitFor { walk.state == WalkState.Waiting }
                if (walk.carrying != null) return
                vm.point(spot)
                waitFor { spot in walk.searched || walk.state == WalkState.Waiting }
            }
        }
    }

    private fun onStage(
        stage: Stage = Stage(),
        test: Stage.() -> Unit,
    ) = try {
        stage.test()
    } finally {
        stage.scope.cancel()
        stage.appScope.cancel()
    }

    @Test fun `a walk starts with the pet that was asked`() =
        onStage {
            show()
            assertThat(vm.state.value.pet).isEqualTo(biscuit)
            assertThat(vm.state.value.stage).isEqualTo(GrowthStage.ADULT)
            assertThat(vm.state.value.timeOfDay).isEqualTo(TimeOfDay.DAY)
            assertThat(walk.petId).isEqualTo(7)
            assertThat(walk.at).isEqualTo(ParkMap.GATE)
        }

    @Test fun `the first walk of a pet is sure to find something, whatever other pets have`() {
        val marble = listOf(FoundItem(Find.Marble, noon, shelf = 0))
        onStage(Stage(treasures = mapOf(1L to marble))) {
            show()
            assertThat(walk.sureFind).isNotNull()
            assertThat(vm.state.value.owned).isEmpty()
        }
        onStage(Stage(treasures = mapOf(7L to marble))) {
            show()
            assertThat(walk.sureFind).isNull()
            assertThat(vm.state.value.owned).containsExactly(Find.Marble)
        }
    }

    @Test fun `it says something as it sets off`() =
        onStage {
            show()
            assertThat(CatSpeech.on(Occasion.SettingOff)).contains(vm.state.value.phrase)
            vm.dismissPhrase()
            assertThat(vm.state.value.phrase).isNull()
        }

    @Test fun `without the pet there is no walk`() =
        onStage(Stage(pet = null)) {
            show()
            assertThat(log).containsExactly("home:null")
        }

    @Test fun `what the cat picks up is saved at once, and getting home saves the walk before leaving`() =
        onStage(Stage(saveTime = 2.seconds)) {
            show()
            findSomething()
            val find = walk.carrying
            assertThat(find).isNotNull()
            assertThat(log).containsExactly("carry:7:$find")
            val searches = walk.searched.size
            vm.goHome()
            waitFor { walk.state == WalkState.Home }
            assertThat(log).hasSize(1)
            time.advanceTimeBy(3.seconds)
            assertThat(log).containsExactly("carry:7:$find", "walk:7:$searches:$find", "home:$find").inOrder()
        }

    @Test fun `closing the screen on the way saves the walk`() =
        onStage {
            show()
            findSomething()
            val find = walk.carrying
            val searches = walk.searched.size
            scope.cancel()
            store.clear()
            assertThat(log).containsExactly("carry:7:$find", "walk:7:$searches:$find").inOrder()
        }

    @Test fun `closing the screen after getting home saves nothing twice`() =
        onStage {
            show()
            vm.goHome()
            waitFor { walk.state == WalkState.Home }
            store.clear()
            assertThat(log).containsExactly("walk:7:0:null", "home:null")
        }

    @Test fun `after the app was closed there is no new walk`() {
        val saved = SavedStateHandle()
        onStage(Stage(saved)) { show() }
        onStage(Stage(saved)) {
            show()
            assertThat(vm.state.value.walk).isNull()
            assertThat(log).containsExactly("home:null")
        }
    }

    @Test fun `the walk waits while the screen is away`() =
        onStage {
            val screen = show()
            vm.point(Spot.HollowTree)
            time.advanceTimeBy(1.seconds)
            screen.cancel()
            time.advanceTimeBy(10.seconds)
            val at = walk.at
            time.advanceTimeBy(60.seconds)
            assertThat(walk.at).isEqualTo(at)
            show()
            time.advanceTimeBy(1.seconds)
            assertThat(walk.at).isNotEqualTo(at)
        }

    @Test fun `back sends the cat home, and back again leaves at once`() =
        onStage {
            show()
            vm.point(Spot.HollowTree)
            time.advanceTimeBy(8.seconds)
            vm.onBack()
            assertThat(walk.state).isEqualTo(WalkState.GoingHome)
            assertThat(log).isEmpty()
            vm.onBack()
            assertThat(log.last()).isEqualTo("home:null")
        }

    @Test fun `places give signs while the cat waits`() =
        onStage {
            show()
            val seen = mutableSetOf<Spot>()
            repeat(200) {
                time.advanceTimeBy(100.milliseconds)
                seen += vm.state.value.signs
            }
            assertThat(seen).isEqualTo(walk.hidden.keys + walk.decoy)
        }

    @Test fun `the gate is heard on the way in and on the way out, but not when the screen comes back`() =
        onStage {
            show()
            val (screen, first) = listen()
            assertThat(first.map { it.first }).containsExactly(Sound.Gate)
            screen.cancel()
            val (_, second) = listen()
            assertThat(second).isEmpty()
            vm.goHome()
            waitFor { walk.state == WalkState.Home }
            assertThat(second.map { it.first }).contains(Sound.Gate)
        }

    @Test fun `without a walk there is no gate`() =
        onStage(Stage(pet = null)) {
            show()
            assertThat(listen().second).isEmpty()
        }

    @Test fun `now and then something sings, as long as somebody listens`() {
        val evening = Instant.parse("2026-01-10T19:00:00Z")
        for ((start, singer) in mapOf(noon to Sound.Tweet, evening to Sound.Cricket)) {
            onStage(Stage(startsAt = start)) {
                show()
                val (screen, heard) = listen()
                time.advanceTimeBy(300.seconds)
                val songs = heard.filter { it.first == singer }.map { it.second }
                assertThat(heard.map { it.first }.toSet()).containsExactly(Sound.Gate, singer)
                val pauses = (listOf(0L) + songs).zipWithNext { a, b -> b - a }
                assertThat(pauses.min()).isAtLeast(9)
                assertThat(pauses.max()).isAtMost(26)
                assertThat(pauses.toSet().size).isGreaterThan(1)
                screen.cancel()
                time.advanceTimeBy(60.seconds)
                assertThat(heard).hasSize(songs.size + 1)
            }
        }
    }
}
