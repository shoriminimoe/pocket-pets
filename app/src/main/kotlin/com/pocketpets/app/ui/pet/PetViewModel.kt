package com.pocketpets.app.ui.pet

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pocketpets.app.data.repo.PetRepo
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.Mood
import com.pocketpets.app.domain.Pet
import com.pocketpets.app.domain.StatAdjustments
import com.pocketpets.app.domain.StatDecay
import com.pocketpets.app.domain.TimeOfDay
import com.pocketpets.app.domain.behavior.Anchors
import com.pocketpets.app.domain.behavior.BehaviorEngine
import com.pocketpets.app.domain.behavior.CatBehavior
import com.pocketpets.app.domain.behavior.CatState
import com.pocketpets.app.domain.behavior.HabitatBounds
import com.pocketpets.app.domain.behavior.HabitatWorld
import com.pocketpets.app.domain.behavior.HideResult
import com.pocketpets.app.domain.behavior.HidingPlace
import com.pocketpets.app.domain.behavior.Hunter
import com.pocketpets.app.domain.behavior.PetEnvironment
import com.pocketpets.app.domain.behavior.Position
import com.pocketpets.app.domain.behavior.Round
import com.pocketpets.app.domain.behavior.RoundEnd
import com.pocketpets.app.domain.behavior.Surprise
import com.pocketpets.app.domain.behavior.SurpriseRules
import com.pocketpets.app.domain.behavior.Waiting
import com.pocketpets.app.domain.park.Find
import com.pocketpets.app.domain.park.WalkResult
import com.pocketpets.app.domain.speech.Occasion
import com.pocketpets.app.domain.speech.Phrase
import com.pocketpets.app.domain.speech.SpeechBank
import com.pocketpets.app.domain.speech.pick
import com.pocketpets.app.sound.Sound
import com.pocketpets.app.sound.SoundCue
import com.pocketpets.app.sound.SoundCues
import com.pocketpets.app.util.alongside
import com.pocketpets.app.util.ticker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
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
    /**
     * [externalScope] exists only for tests. While [state] is collected its
     * tickers never finish, so tests need a scope of their own to cancel.
     */
    private val scope: CoroutineScope = externalScope ?: viewModelScope

    /** What the screen last told [setHabitat]. */
    private class Habitat(
        val room: BehaviorEngine.Room,
        val bowlBounds: HabitatBounds,
        val defaultBowlPosition: Position?,
    )

    /** Null until the screen has measured itself. */
    private var habitat: Habitat? = null

    private val currentMood = MutableStateFlow(Mood.IDLE)
    private val petWithRoom = MutableStateFlow<Long?>(null)
    private val currentPhrase = MutableStateFlow<Phrase?>(null)

    /** The last thing any cat said, so that it isn't said twice in a row. */
    private var lastPhrase: Phrase? = null

    /** Something that was just done for a pet, which it will talk about for a while. */
    private class News(
        val petId: Long,
        val occasion: Occasion,
        val at: Instant,
    )

    private var news: News? = null
    private val _world: MutableStateFlow<HabitatWorld> = MutableStateFlow(HabitatWorld())
    val world: StateFlow<HabitatWorld> = _world.asStateFlow()

    /** One look or change at a time, in order, so that what was just sorted out can't come back. */
    private val surprises = Mutex()

    private val _opened = MutableStateFlow<Waiting?>(null)

    /** The gift that was just opened, for as long as it can be seen. */
    val opened: StateFlow<Waiting?> = _opened.asStateFlow()

    private val engine = BehaviorEngine(currentMood, _world, clock, rng, petWithRoom, ::onRoundOver, ::onHideOver)

    /**
     * The cat's behaviour, without setting it in motion. `internal` and mutable
     * so that tests can put the cat in a given state; the UI reads [state].
     */
    internal val behaviorFlow: MutableStateFlow<CatBehavior> get() = engine.current

    /**
     * Id of the pet whose environment is currently materialised in
     * [behaviorFlow]/[_world]. Tracked so the [observeActive] collector can
     * persist the *outgoing* pet's state under its own id before loading the
     * incoming pet's saved environment.
     */
    @Volatile private var lastActivePetId: Long? = null

    /**
     * The part of [state] that depends on the time: stats, mood, growth stage and
     * time of day. Worked out only when the pet changes or a minute passes, so
     * that the cat's movement, up to 60 times a second, doesn't repeat it.
     */
    private val petNow: Flow<PetUiState> =
        combine(repo.observeActive(), ticker(60_000L)) { rawPet, _ ->
            val now = clock.now()
            val ticked = rawPet?.let { StatDecay.tick(it, now, zone) }
            PetUiState(
                pet = ticked,
                mood = ticked?.let { Mood.from(it, now, zone) } ?: Mood.IDLE,
                stage = ticked?.let { GrowthStage.fromAge(it.bornAt, now) } ?: GrowthStage.BABY,
                timeOfDay = TimeOfDay.from(now, zone),
            )
        }.onEach {
            currentMood.value = it.mood
            petWithRoom.value = it.pet?.takeIf(StatAdjustments::hasRoomForMeal)?.id
        }

    /**
     * What the screen shows. Everything that only matters while someone is
     * watching (the refresh ticker, the cat's movement, idle chatter) lives and
     * dies with this flow, so nothing in the ViewModel may collect it: that would
     * keep it all running in the background.
     */
    val state: StateFlow<PetUiState> =
        combine(petNow, currentPhrase, engine.behavior, _world) { pet, phrase, behavior, worldNow ->
            pet.copy(activePhrase = phrase, behavior = behavior, world = worldNow)
        }.alongside {
            launch { chatterWhenIdle() }
            launch { lookEveryMinute() }
        }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), PetUiState())

    /** What the player's own actions sound like. Lost if nobody is listening, so that none are heard later. */
    private val actionSounds = MutableSharedFlow<SoundCue>(extraBufferCapacity = 4)

    /**
     * What to play as things happen, for a screen that is showing [state]. Like
     * [behaviorFlow], it doesn't set the cat in motion.
     */
    val sounds: Flow<SoundCue> =
        merge(
            actionSounds,
            crunching(),
            flow {
                var before: CatBehavior? = null
                behaviorFlow.collect { after ->
                    before?.let { SoundCues.between(it, after, state.value.stage) }?.forEach { emit(it) }
                    before = after
                }
            },
        )

    /** Bite after bite, for as long as the cat eats. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun crunching(): Flow<SoundCue> =
        behaviorFlow
            .map { it.state == CatState.Eating }
            .distinctUntilChanged()
            .transformLatest { eating ->
                var bite = 0
                while (eating) {
                    emit(SoundCues.bite(bite++))
                    delay(SoundCues.BITE_EVERY)
                }
            }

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
                    val waiting = newId?.let { surprises.withLock { repo.comeBack(it) } }
                    applyEnvironment(newId, saved, waiting)
                    lastActivePetId = newId
                }
        }
        // Side-effect dispatch on state transitions. Observes behaviorFlow and
        // fires repo calls / world mutations exactly once per transition. A pet
        // switch also changes the state, but no cat did anything, and it can be
        // seen here before the switch has finished, so it must not count. Reads
        // behaviorFlow rather than engine.behavior, which would keep the cat
        // moving with nobody watching.
        scope.launch {
            var prev: CatBehavior? = null
            behaviorFlow.collect { current ->
                val before = prev
                // The player's eyes are shut, and somebody has put the plant back up.
                val eyesShut = (current.hide?.pawsteps ?: 0) > 0
                if (eyesShut && _world.value.surprise?.kind == Surprise.Plant) forgetSurprise()
                if (before != null && before.petId == current.petId && before.state != current.state) {
                    when {
                        current.state == CatState.Eating -> {
                            _world.value = _world.value.copy(bowlFilled = false, bowlJustFilled = false)
                            withActive {
                                news = News(it, Occasion.Fed, clock.now())
                                repo.feed(it)
                            }
                            persistEnvironment()
                        }

                        current.state == CatState.Playing -> {
                            withActive { repo.pet(it) }
                        }

                        current.state == CatState.Sniffing -> {
                            _world.value = _world.value.copy(bowlJustFilled = false)
                        }

                        before.state == CatState.Sniffing && current.state == CatState.Idle -> {
                            say(speech.on(Occasion.FullUp))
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
            val isStuck =
                _world.value.surprise
                    ?.kind
                    ?.holdsCat == true
            if (st.pet != null && currentPhrase.value == null && !isPlaying && !isStuck) {
                say(speech.forMood(st.mood))
            }
        }
    }

    private fun currentEnvironment(): PetEnvironment {
        val b = behaviorFlow.value
        val w = _world.value
        // States that only last a moment are collapsed to Idle by the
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

    private fun applyEnvironment(
        petId: Long?,
        env: PetEnvironment?,
        waiting: Waiting?,
    ) {
        currentPhrase.value = null
        _opened.value = null
        engine.load(petId, env)
        _world.value =
            if (env == null) {
                HabitatWorld(surprise = waiting)
            } else {
                HabitatWorld(
                    bowlFilled = env.bowlFilled,
                    toy = env.toyPosition,
                    bowlPosition = env.bowlPosition,
                    surprise = waiting,
                )
            }
        waiting?.let { engine.stage(it.kind) }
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
     * Takes the room's size from the screen. A pet with no saved position
     * starts at [home]; otherwise (rotation, growing up, a restored pet) the
     * cat and bowl stay where they were, nudged inside the new bounds.
     */
    fun setHabitat(
        bounds: HabitatBounds,
        anchors: Anchors,
        bowlBounds: HabitatBounds = bounds,
        defaultBowlPosition: Position? = null,
        home: Position? = null,
        hunter: Hunter = Hunter(),
    ) {
        habitat = Habitat(BehaviorEngine.Room(bounds, anchors, home, hunter), bowlBounds, defaultBowlPosition)
        fitToHabitat()
    }

    /**
     * Places the bowl and cat in the current room. Runs both when the room is
     * measured and when a pet's environment loads, as either can come first.
     */
    private fun fitToHabitat() {
        val habitat = habitat ?: return
        val bowl = (_world.value.bowlPosition ?: habitat.defaultBowlPosition)?.let(habitat.bowlBounds::clamp)
        // The bowl first, because an eating cat is placed beside it.
        _world.value = _world.value.copy(bowlPosition = bowl)
        engine.placeIn(habitat.room)
    }

    /**
     * Records a bowl drag in the world state; a cat that wants its food follows it (see
     * `CatBehaviorRules.bowlAnchor`).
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

    /** The player taps the cat, and it answers, unless they are in the middle of a game. */
    fun talk() {
        if (isPlaying) return
        withActive { id ->
            val occasion = occasionFor(id)
            // Looking that up can take a moment.
            val now = state.value
            if (isPlaying || now.pet?.id != id) return@withActive
            say(occasion?.let(speech::on) ?: speech.forMood(now.mood))
            actionSounds.tryEmit(SoundCues.answer(now.stage))
            repo.talk(id)
        }
    }

    /** What the active pet, [id], has to talk about besides its mood. */
    private suspend fun occasionFor(id: Long): Occasion? {
        if (behaviorFlow.value.state == CatState.Lying) return Occasion.Asleep
        val now = clock.now()
        news?.takeIf { it.petId == id && now - it.at < NEWS_LASTS }?.let { return it.occasion }
        // Nothing on record: it is new, or it has been a very long time.
        val lastCare = repo.lastCaredForAt(id) ?: state.value.pet?.bornAt ?: return null
        return Occasion.LeftAlone.takeIf { now - lastCare >= LONELY_AFTER }
    }

    private fun say(lines: List<Phrase>) {
        val phrase = lines.pick(lastPhrase, rng)
        lastPhrase = phrase
        currentPhrase.value = phrase
    }

    fun dismissPhrase() {
        currentPhrase.value = null
    }

    fun onFoodDroppedOnBowl() {
        _world.value = _world.value.copy(bowlFilled = true, bowlJustFilled = true)
        actionSounds.tryEmit(SoundCue(Sound.Pour))
        persistEnvironment()
    }

    fun onScoopDroppedOnPoop(
        @Suppress("UNUSED_PARAMETER") poopIndex: Int,
    ) = withActive {
        actionSounds.tryEmit(SoundCue(Sound.Scoop))
        repo.clean(it)
    }

    fun onToyDropped(position: Position) {
        _world.value = _world.value.copy(toy = position)
        actionSounds.tryEmit(SoundCue(Sound.Bounce))
        persistEnvironment()
    }

    fun onBrushDroppedOnCat() =
        withActive {
            news = News(it, Occasion.Brushed, clock.now())
            actionSounds.tryEmit(SoundCue(Sound.Brush))
            repo.groom(it)
            delay(SoundCues.BRUSHING)
            actionSounds.tryEmit(SoundCues.purr(state.value.stage))
        }

    /** Petting, which a cat has no time for while it is playing. */
    fun onCatHeld() {
        if (isPlaying) return
        withActive {
            actionSounds.tryEmit(SoundCues.purr(state.value.stage))
            repo.pet(it)
        }
    }

    /** The cat is in the middle of a game with the player. */
    val isPlaying: Boolean get() = behaviorFlow.value.let { it.lure != null || it.hide != null }

    /** Tapping any hiding place starts hide and seek. During a game, it looks there. */
    fun onHidingPlaceTapped(place: HidingPlace) {
        if (behaviorFlow.value.hide != null) {
            engine.guess(place)
        } else if (_world.value.surprise
                ?.kind
                ?.place == place
        ) {
            onSurpriseTapped()
        } else {
            freeCat()
            if (engine.startHiding()) dismissPhrase()
        }
    }

    /** Anything from the tray is more interesting than hiding. The mouse has [onMousePickedUp]. */
    fun onItemPickedUp() {
        engine.stopHiding()
        freeCat()
        actionSounds.tryEmit(SoundCue(Sound.Pickup))
    }

    /** Credits the pet that hid, and lets it have the last word if it is still here. */
    private fun onHideOver(game: HideResult) {
        scope.launch { repo.hideAndSeek(game.petId, game.rounds) }
        if (!game.interrupted && game.petId == state.value.pet?.id) {
            say(speech.afterHiding(game.foundFirstTry))
        }
    }

    /** The player holds the rod with its tip at [rodTip], in the same dp as the cat's position. */
    fun onMousePickedUp(rodTip: Position) {
        freeCat()
        engine.pickUpMouse(rodTip)
        dismissPhrase()
    }

    fun onMouseMoved(rodTip: Position) = engine.moveMouse(rodTip)

    /** [cancelled] is true when the player didn't choose to let go, as when the app is left. */
    fun onMouseReleased(cancelled: Boolean) = engine.putAwayMouse(if (cancelled) RoundEnd.Interrupted else RoundEnd.LetGo)

    /** Credits the pet that played, and lets it have the last word if it is still here. */
    private fun onRoundOver(round: Round) {
        scope.launch { repo.play(round.petId, round.leaps) }
        if (round.end != RoundEnd.Interrupted && round.petId == state.value.pet?.id) {
            say(speech.afterPlay(caught = round.catches > 0))
        }
    }

    /** The player wants to take the cat out. True if it goes; if not, it may say why. */
    fun onLeadTapped(): Boolean {
        val pet = state.value.pet ?: return false
        val now = clock.now()
        val occasion =
            when {
                behaviorFlow.value.state == CatState.Eating -> return false
                behaviorFlow.value.state == CatState.Lying || Mood.isBedtime(now, zone) -> Occasion.Asleep
                !StatAdjustments.canWalk(StatDecay.tick(pet, now, zone)) -> Occasion.TooTired
                else -> null
            }
        if (occasion != null) {
            say(speech.on(occasion))
            return false
        }
        engine.stopHiding()
        freeCat()
        dismissPhrase()
        return true
    }

    private val _justFound = MutableStateFlow<Find?>(null)

    /** What the cat has just brought home, for as long as it sparkles. */
    val justFound: StateFlow<Find?> = _justFound.asStateFlow()

    /** The cat is back from the park. Nothing happens if another pet is here by now, which [state] may not know yet. */
    fun onHomecoming(walk: WalkResult) {
        if (walk.petId != lastActivePetId) return
        engine.walkIn()
        _justFound.showFor(NEW_FIND_SPARKLES, walk.find)
        val occasion =
            when {
                walk.find == null -> Occasion.BroughtNothing
                walk.find.rare -> Occasion.BroughtRare
                else -> Occasion.BroughtHome
            }
        say(speech.on(occasion))
    }

    /**
     * The player can see the room again. [state] isn't enough to tell: a phone
     * that went to sleep at once never got around to stopping it.
     */
    fun onShown() {
        scope.launch { look() }
    }

    private suspend fun lookEveryMinute() {
        while (true) {
            delay(60_000L)
            look()
        }
    }

    /** Sees whether the cat has been up to something, and notes that the player is here. */
    private suspend fun look() =
        surprises.withLock {
            val id = lastActivePetId ?: return@withLock
            val before = _world.value.surprise
            val waiting = repo.comeBack(id)
            // By now it may have been sorted out, or another pet may be here.
            if (id != lastActivePetId || _world.value.surprise !== before || waiting == before?.copy(taps = 0)) return@withLock
            _world.value = _world.value.copy(surprise = waiting)
            if (waiting != null && waiting.kind != before?.kind) {
                dismissPhrase()
                engine.stage(waiting.kind)
            }
        }

    /** The player taps the gift, the cat in its bowl, the plant or the curtain. */
    fun onSurpriseTapped() {
        val id = lastActivePetId ?: return
        val surprise = _world.value.surprise ?: return
        if (isPlaying) return
        if (surprise.kind == Surprise.Curtain) {
            actionSounds.tryEmit(SoundCue(Sound.Rustle))
            if (surprise.taps + 1 < SurpriseRules.CURTAIN_TAPS) {
                _world.value = _world.value.copy(surprise = surprise.copy(taps = surprise.taps + 1))
                return
            }
        }
        _world.value = _world.value.copy(surprise = null)
        engine.releaseCat()
        val occasion =
            when (surprise.kind) {
                Surprise.Gift -> if (surprise.gift == null) Occasion.GaveSock else Occasion.GaveFind
                Surprise.Bowl -> Occasion.WokenInBowl
                Surprise.Plant -> Occasion.PlantFell
                Surprise.Curtain -> Occasion.Untangled
            }
        if (surprise.kind == Surprise.Gift) {
            actionSounds.tryEmit(SoundCue(Sound.Rustle))
            _opened.showFor(OPENED_STAYS, surprise)
            _justFound.showFor(NEW_FIND_SPARKLES, surprise.gift)
        }
        if (surprise.kind == Surprise.Plant) actionSounds.tryEmit(SoundCue(Sound.Thump))
        say(speech.on(occasion))
        scope.launch { surprises.withLock { repo.sortOut(id) } }
    }

    /** The cat has something better to do than being stuck. */
    private fun freeCat() {
        if (_world.value.surprise
                ?.kind
                ?.holdsCat == true
        ) {
            forgetSurprise()
        }
        engine.letCatGo()
    }

    private fun forgetSurprise() {
        val id = lastActivePetId ?: return
        _world.value = _world.value.copy(surprise = null)
        scope.launch { surprises.withLock { repo.dropSurprise(id) } }
    }

    private fun <T> MutableStateFlow<T?>.showFor(
        time: Duration,
        thing: T?,
    ) {
        value = thing
        scope.launch {
            delay(time)
            value = null
        }
    }

    private fun withActive(block: suspend (Long) -> Unit) {
        val id = state.value.pet?.id ?: return
        scope.launch { block(id) }
    }

    private companion object {
        /** How long a cat goes on about its meal or its fur. */
        val NEWS_LASTS = 2.minutes
        val LONELY_AFTER = 8.hours
        val NEW_FIND_SPARKLES = 3.seconds
        val OPENED_STAYS = 3.seconds
    }
}
