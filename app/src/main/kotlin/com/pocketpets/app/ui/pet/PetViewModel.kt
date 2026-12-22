package com.pocketpets.app.ui.pet

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pocketpets.app.data.repo.PetRepo
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.Mood
import com.pocketpets.app.domain.Pet
import com.pocketpets.app.domain.StatDecay
import com.pocketpets.app.domain.TimeOfDay
import com.pocketpets.app.domain.behavior.Anchors
import com.pocketpets.app.domain.behavior.CatBehavior
import com.pocketpets.app.domain.behavior.CatBehaviorRules
import com.pocketpets.app.domain.behavior.CatState
import com.pocketpets.app.domain.behavior.HabitatBounds
import com.pocketpets.app.domain.behavior.HabitatWorld
import com.pocketpets.app.domain.behavior.PetEnvironment
import com.pocketpets.app.domain.behavior.Position
import com.pocketpets.app.domain.speech.Phrase
import com.pocketpets.app.domain.speech.SpeechBank
import com.pocketpets.app.ui.sprite.Direction
import com.pocketpets.app.util.ticker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Instant

data class PetUiState(
    val pet: Pet? = null,
    val mood: Mood = Mood.IDLE,
    val stage: GrowthStage = GrowthStage.BABY,
    val activePhrase: Phrase? = null,
    val behavior: CatBehavior? = null,
    val world: HabitatWorld = HabitatWorld(),
    val timeOfDay: TimeOfDay = TimeOfDay.DAY,
)

class PetViewModel(
    private val repo: PetRepo,
    private val clock: Clock,
    private val zone: TimeZone,
    private val speech: SpeechBank,
    private val rng: Random = Random.Default,
    externalScope: CoroutineScope? = null,
) : ViewModel() {
    private val scope: CoroutineScope = externalScope ?: viewModelScope

    /** What the screen last told [setHabitat]. */
    private class Habitat(
        val bounds: HabitatBounds,
        val anchors: Anchors,
        val bowlBounds: HabitatBounds,
        val defaultBowlPosition: Position?,
        val home: Position?,
    )

    /** Null until the screen has measured itself; the cat stays put until then. */
    @Volatile private var habitat: Habitat? = null

    /** True while the active pet has no position of its own and belongs at home. */
    private var needsHome = true

    @Volatile private var currentMood: Mood = Mood.IDLE

    /**
     * Id of the pet whose environment is currently materialised in
     * [behaviorFlow]/[_world]. Tracked so the [observeActive] collector can
     * persist the *outgoing* pet's state under its own id before loading the
     * incoming pet's saved environment.
     */
    @Volatile private var lastActivePetId: Long? = null

    /**
     * The cat's behaviour state, advanced by the frame ticker via
     * [CatBehaviorRules.tick]. Marked `internal` so unit tests can simulate
     * specific state transitions without driving the wall-clock-dependent
     * frame ticker. Not part of the public ViewModel API — UI consumers read
     * [state] (which exposes a snapshot via [PetUiState.behavior]).
     */
    internal val behaviorFlow: MutableStateFlow<CatBehavior> =
        MutableStateFlow(freshBehavior())

    private fun freshBehavior(): CatBehavior =
        CatBehavior(
            state = CatState.Idle,
            position = Position(120f, 100f),
            target = Position(120f, 100f),
            facing = Direction.SOUTH,
            nextWanderAt = clock.now().plusSeconds(45),
        )

    private val currentPhrase = MutableStateFlow<Phrase?>(null)
    private val _world: MutableStateFlow<HabitatWorld> = MutableStateFlow(HabitatWorld())
    val world: StateFlow<HabitatWorld> = _world.asStateFlow()

    /**
     * The part of [state] that depends on the time: stats, mood, growth stage and
     * time of day. Worked out only when the pet changes or a minute passes, so
     * that the cat's movement, up to 60 times a second, doesn't repeat it.
     */
    private val petNow: Flow<PetUiState> =
        combine(repo.observeActive(), ticker(60_000L)) { rawPet, _ ->
            val now = clock.now()
            val ticked = rawPet?.let { StatDecay.tick(it, now) }
            PetUiState(
                pet = ticked,
                mood = ticked?.let { Mood.from(it, now, zone) } ?: Mood.IDLE,
                stage = ticked?.let { GrowthStage.fromAge(it.bornAt, now) } ?: GrowthStage.BABY,
                timeOfDay = TimeOfDay.from(now, zone),
            )
        }.onEach { currentMood = it.mood }

    /**
     * What the screen shows. Everything that only matters while someone is
     * watching (the refresh ticker, the cat's movement, idle chatter) lives and
     * dies with this flow, so nothing in the ViewModel may collect it: that would
     * keep it all running in the background.
     */
    val state: StateFlow<PetUiState> =
        combine(petNow, currentPhrase, behaviorFlow, _world) { pet, phrase, behavior, worldNow ->
            pet.copy(activePhrase = phrase, behavior = behavior, world = worldNow)
        }.alongside {
            launch { chatterWhenIdle() }
            launch { animateCat() }
        }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), PetUiState())

    init {
        // Persist-and-restore the per-pet environment whenever the active pet
        // changes. The ViewModel is scoped to the navigation entry, not the
        // pet, so without this hook the previous pet's bowl/toy/cat-position
        // would either carry over (silent shared state) or be wiped to defaults
        // (the user's complaint that motivated this loader).
        scope.launch {
            repo
                .observeActive()
                .map { it?.id }
                .distinctUntilChanged()
                .collect { newId ->
                    val oldId = lastActivePetId
                    if (oldId != null && oldId != newId) {
                        repo.saveEnvironment(oldId, currentEnvironment())
                    }
                    val saved = if (newId != null) repo.getEnvironment(newId) else null
                    applyEnvironment(saved)
                    lastActivePetId = newId
                }
        }
        // Side-effect dispatch on state transitions. Observes behaviorFlow and
        // fires repo calls / world mutations exactly once per transition. Stays
        // out of the frame ticker so tests can drive transitions directly via
        // behaviorFlow.value = newBehavior.
        scope.launch {
            var prev: CatBehavior? = null
            behaviorFlow.collect { current ->
                val before = prev
                if (before != null && before.state != current.state) {
                    when {
                        current.state == CatState.Eating -> {
                            _world.value = _world.value.copy(bowlFilled = false)
                            withActive { repo.feed(it) }
                            persistEnvironment()
                        }

                        current.state == CatState.Playing -> {
                            withActive { repo.pet(it) }
                        }

                        before.state == CatState.Playing && current.state == CatState.Idle -> {
                            _world.value = _world.value.copy(toy = null)
                            persistEnvironment()
                        }
                    }
                }
                prev = current
            }
        }
    }

    /**
     * Every 2 minutes on screen, if no bubble is currently shown, surfaces a
     * phrase from the current mood. Waits first, so coming back to the screen
     * doesn't trigger one from the state it was left in.
     */
    private suspend fun chatterWhenIdle() {
        while (true) {
            delay(120_000L)
            val st = state.value
            if (st.pet != null && currentPhrase.value == null) {
                currentPhrase.value = speech.random(st.mood, rng)
            }
        }
    }

    /** Advances [behaviorFlow] at ~60 FPS. Time spent stopped doesn't count as movement. */
    private suspend fun animateCat() {
        var lastFrame = clock.now()
        while (true) {
            delay(16)
            val now = clock.now()
            val dtSec =
                ((now.toEpochMilliseconds() - lastFrame.toEpochMilliseconds()) / 1000f)
                    .coerceAtMost(0.1f)
            lastFrame = now
            val room = habitat ?: continue
            behaviorFlow.update { b ->
                CatBehaviorRules.tick(
                    b = b,
                    now = now,
                    dtSeconds = dtSec,
                    mood = currentMood,
                    bounds = room.bounds,
                    anchors = room.anchors,
                    rng = rng,
                    world = _world.value,
                )
            }
        }
    }

    private fun currentEnvironment(): PetEnvironment {
        val b = behaviorFlow.value
        val w = _world.value
        // Transient Eating/Playing states are collapsed to Idle by the
        // repository's saveEnvironment; we don't sanitise here so the snapshot
        // faithfully reflects what's on screen at capture time.
        return PetEnvironment(
            catPosition = b.position,
            catFacing = b.facing,
            catState = b.state,
            bowlPosition = w.bowlPosition,
            bowlFilled = w.bowlFilled,
            toyPosition = w.toy,
        )
    }

    private fun applyEnvironment(env: PetEnvironment?) {
        currentPhrase.value = null
        needsHome = env == null
        if (env == null) {
            behaviorFlow.value = freshBehavior()
            _world.value = HabitatWorld()
        } else {
            behaviorFlow.value =
                freshBehavior().copy(
                    state = env.catState,
                    position = env.catPosition,
                    target = env.catPosition,
                    facing = env.catFacing,
                )
            _world.value =
                HabitatWorld(
                    bowlFilled = env.bowlFilled,
                    toy = env.toyPosition,
                    bowlPosition = env.bowlPosition,
                )
        }
        fitToHabitat()
    }

    /**
     * Fire-and-forget save of the active pet's current environment. Called
     * from user actions that mutate `_world` so the state survives an app
     * restart (or process death) without waiting for the next pet switch.
     * No-op if no pet has been activated yet.
     */
    private fun persistEnvironment() {
        val id = lastActivePetId ?: return
        val env = currentEnvironment()
        scope.launch { repo.saveEnvironment(id, env) }
    }

    /**
     * Tells the behaviour tick how big the room is. A pet with no saved
     * position starts at [home]; otherwise (rotation, growing up, a restored
     * pet) the cat and bowl stay where they were, nudged inside the new bounds.
     */
    fun setHabitat(
        bounds: HabitatBounds,
        anchors: Anchors,
        bowlBounds: HabitatBounds = bounds,
        defaultBowlPosition: Position? = null,
        home: Position? = null,
    ) {
        habitat = Habitat(bounds, anchors, bowlBounds, defaultBowlPosition, home)
        fitToHabitat()
    }

    /**
     * Places the bowl and cat in the current room. Runs both when the room is
     * measured and when a pet's environment loads, as either can come first.
     */
    private fun fitToHabitat() {
        val room = habitat ?: return
        val bowl = (_world.value.bowlPosition ?: room.defaultBowlPosition)?.let(room.bowlBounds::clamp)
        _world.value = _world.value.copy(bowlPosition = bowl)
        val goHome = needsHome && room.home != null
        if (goHome) needsHome = false
        behaviorFlow.update { b ->
            val position =
                when {
                    goHome -> room.home ?: b.position
                    b.state == CatState.Lying -> room.anchors.bed
                    b.state == CatState.Eating -> CatBehaviorRules.bowlAnchor(room.anchors, room.bounds, _world.value)
                    else -> room.bounds.clamp(b.position)
                }
            b.copy(position = position, target = if (b.state == CatState.Walking) room.bounds.clamp(b.target) else position)
        }
    }

    /**
     * Records a bowl drag in the world state; a hungry cat follows it (see
     * [CatBehaviorRules.bowlAnchor]).
     *
     * Deliberately does NOT persist: Compose's drag gesture fires this once
     * per pointer delta (tens of times per second). Persistence happens at
     * the drag boundary via [onBowlDragEnded], or implicitly on the next pet
     * switch / world-mutating action.
     */
    fun onBowlMoved(position: Position) {
        val clamped = habitat?.bowlBounds?.clamp(position) ?: position
        _world.value = _world.value.copy(bowlPosition = clamped)
    }

    /** Called when the user finishes dragging the bowl. Persists the final position. */
    fun onBowlDragEnded() {
        persistEnvironment()
    }

    fun feed() = withActive { repo.feed(it) }

    fun clean() = withActive { repo.clean(it) }

    fun pet() = withActive { repo.pet(it) }

    fun talk() =
        withActive { id ->
            val mood = state.value.mood
            val phrase = speech.random(mood, rng)
            currentPhrase.value = phrase
            repo.talk(id)
        }

    fun dismissPhrase() {
        currentPhrase.value = null
    }

    fun onFoodDroppedOnBowl() {
        _world.value = _world.value.copy(bowlFilled = true)
        persistEnvironment()
    }

    fun onScoopDroppedOnPoop(
        @Suppress("UNUSED_PARAMETER") poopIndex: Int,
    ) = withActive { repo.clean(it) }

    fun onToyDropped(position: Position) {
        _world.value = _world.value.copy(toy = position)
        persistEnvironment()
    }

    fun onBrushDroppedOnCat() = withActive { repo.groom(it) }

    fun onCatHeld() = withActive { repo.pet(it) }

    private fun withActive(block: suspend (Long) -> Unit) {
        val id = state.value.pet?.id ?: return
        scope.launch { block(id) }
    }
}

/** Runs [work] for as long as this flow is being collected. */
private fun <T> Flow<T>.alongside(work: CoroutineScope.() -> Unit): Flow<T> =
    flow {
        coroutineScope {
            work()
            emitAll(this@alongside)
        }
    }

private fun Instant.plusSeconds(s: Long): Instant = Instant.fromEpochMilliseconds(toEpochMilliseconds() + s * 1000)

private fun MutableStateFlow<CatBehavior>.update(transform: (CatBehavior) -> CatBehavior) {
    value = transform(value)
}
