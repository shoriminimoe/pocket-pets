package com.pocketpets.app.ui.park

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pocketpets.app.data.repo.CollectionRepo
import com.pocketpets.app.data.repo.PetRepo
import com.pocketpets.app.domain.Coat
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.Pet
import com.pocketpets.app.domain.TimeOfDay
import com.pocketpets.app.domain.park.Find
import com.pocketpets.app.domain.park.Spot
import com.pocketpets.app.domain.park.Walk
import com.pocketpets.app.domain.park.WalkEngine
import com.pocketpets.app.domain.park.WalkResult
import com.pocketpets.app.domain.park.WalkRules
import com.pocketpets.app.domain.park.WalkState
import com.pocketpets.app.domain.speech.Occasion
import com.pocketpets.app.domain.speech.Phrase
import com.pocketpets.app.domain.speech.SpeechBank
import com.pocketpets.app.domain.speech.pick
import com.pocketpets.app.sound.ParkSounds
import com.pocketpets.app.sound.SoundCue
import com.pocketpets.app.util.ticker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlin.random.Random
import kotlin.time.Clock

data class ParkUiState(
    val pet: Pet? = null,
    val stage: GrowthStage = GrowthStage.BABY,
    val timeOfDay: TimeOfDay = TimeOfDay.DAY,
    /** What this pet has already. */
    val owned: Set<Find> = emptySet(),
    val walk: Walk? = null,
    val signs: Set<Spot> = emptySet(),
    val phrase: Phrase? = null,
) {
    val coat: Coat get() = pet?.coat ?: Coat.Ginger
}

/** One walk with one pet, from the gate and back. */
class ParkViewModel(
    private val petId: Long,
    private val repo: PetRepo,
    private val collection: CollectionRepo,
    private val clock: Clock,
    private val zone: TimeZone,
    private val speech: SpeechBank,
    private val saved: SavedStateHandle,
    /** Outlives this screen, so that a walk is saved however it ends. */
    appScope: CoroutineScope,
    private val rng: Random = Random.Default,
    externalScope: CoroutineScope? = null,
) : ViewModel() {
    /** [externalScope] is for tests, as in `PetViewModel`. */
    private val scope: CoroutineScope = externalScope ?: viewModelScope

    private val pet = MutableStateFlow<Pet?>(null)
    private val phrase = MutableStateFlow<Phrase?>(null)

    /** Done one after the other, so that a find can't be noted as carried after it has got home. */
    private val saves = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    private val _home = Channel<WalkResult?>(Channel.CONFLATED)

    /** Emits once, when it is time to leave the park: how the walk went, or null if there wasn't one. */
    val home: Flow<WalkResult?> = _home.receiveAsFlow()

    /** `internal` so that tests can put a walk in a given state; the UI reads [state]. */
    internal val engine =
        WalkEngine(
            clock,
            onCarrying = { id, find -> saves.trySend { collection.carry(id, find) } },
            onHome = { result ->
                saves.trySend {
                    repo.walk(result)
                    _home.send(result)
                }
            },
        )

    /** The part of [state] that only changes with the minute. */
    private val now: Flow<ParkUiState> =
        combine(pet, collection.observe(petId), ticker(60_000L)) { pet, items, _ ->
            val now = clock.now()
            ParkUiState(
                pet = pet,
                stage = pet?.let { GrowthStage.fromAge(it.bornAt, now) } ?: GrowthStage.BABY,
                timeOfDay = TimeOfDay.from(now, zone),
                owned = items.map { it.find }.toSet(),
            )
        }

    /** A waiting cat changes nothing, but the places around it still stir. */
    private val signs: Flow<Set<Spot>> =
        ticker(SIGNS_EVERY_MS)
            .map {
                engine.current.value
                    ?.let { WalkRules.signs(it, clock.now()) }
                    .orEmpty()
            }.distinctUntilChanged()

    /** What the screen shows. The cat only moves while this is collected, so nothing in here may collect it. */
    val state: StateFlow<ParkUiState> =
        combine(now, engine.walk, signs, phrase) { now, walk, signs, phrase ->
            now.copy(walk = walk, signs = signs, phrase = phrase)
        }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), ParkUiState())

    /** The screen can come and go, but the cat comes in through the gate once. */
    private var hasArrived = false

    private val happenings: Flow<SoundCue> =
        flow {
            var before: Walk? = null
            engine.current.collect { after ->
                val last = before
                if (after != null && !hasArrived) {
                    hasArrived = true
                    emit(ParkSounds.arriving)
                }
                if (last != null && after != null) ParkSounds.between(last, after, state.value.stage).forEach { emit(it) }
                before = after
            }
        }

    /** Now and then something sings, wherever the cat is. */
    private val nature: Flow<SoundCue> =
        flow {
            while (true) {
                delay(Random.nextLong(SINGS_FROM_MS, SINGS_TO_MS))
                if (engine.current.value != null) emit(ParkSounds.nature(state.value.timeOfDay))
            }
        }

    /** What to play as things happen, for a screen that is showing [state]. */
    val sounds: Flow<SoundCue> = merge(happenings, nature)

    init {
        appScope.launch { for (save in saves) save() }
        scope.launch { setOff() }
    }

    private suspend fun setOff() {
        val pet = repo.getById(petId)
        // Android closed the app during a walk: the cat went home, and what it carried is there already.
        val wasOut = saved.get<Boolean>(SET_OFF) == true
        if (pet == null || wasOut) {
            _home.send(null)
            return
        }
        val owned = collection.owned(petId)
        saved[SET_OFF] = true
        this.pet.value = pet
        engine.start(WalkRules.start(petId, owned, rng))
        phrase.value = speech.on(Occasion.SettingOff).pick(null, rng)
    }

    fun point(spot: Spot) = engine.point(spot)

    /** The cat's one try at whatever is in front of it. */
    fun swipe() = engine.swipe()

    /** Lets the cat keep what it has, or [swap] it for what it has just found. */
    fun choose(swap: Boolean) = engine.choose(swap)

    fun goHome() = engine.goHome()

    /** The first time the cat turns for home. After that there is no need to watch it walk. */
    fun onBack() {
        if (engine.current.value?.state == WalkState.GoingHome) engine.end() else engine.goHome()
    }

    fun dismissPhrase() {
        phrase.value = null
    }

    override fun onCleared() {
        engine.end()
        saves.close()
    }

    private companion object {
        const val SET_OFF = "set_off"
        const val SIGNS_EVERY_MS = 100L
        const val SINGS_FROM_MS = 10_000L
        const val SINGS_TO_MS = 25_000L
    }
}
