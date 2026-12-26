package com.pocketpets.app.domain.behavior

import com.pocketpets.app.domain.Mood
import com.pocketpets.app.ui.sprite.Direction
import com.pocketpets.app.util.alongside
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit

/**
 * Owns what the cat is doing and the loop that moves it along. The rules are
 * all in [CatBehaviorRules]; this supplies them with the time, the [mood], the
 * [world] and the room. [petWithRoom] is the id of the pet that could eat a whole
 * meal now, if any: an id, so that it never counts for the next pet.
 *
 * It also holds the mouse on a string, and hands every round played with it to
 * [onRoundOver], and every game of hide and seek to [onHideOver], exactly once.
 */
class BehaviorEngine(
    private val mood: StateFlow<Mood>,
    private val world: StateFlow<HabitatWorld>,
    private val clock: Clock,
    private val rng: Random,
    private val petWithRoom: StateFlow<Long?> = MutableStateFlow(null),
    private val onRoundOver: (Round) -> Unit = {},
    private val onHideOver: (HideResult) -> Unit = {},
) {
    /** The room as the cat knows it: where it can go, where it starts, and what it can reach. */
    class Room(
        val bounds: HabitatBounds,
        val anchors: Anchors,
        val home: Position?,
        val hunter: Hunter = Hunter(),
    )

    /** Null until the screen has measured itself; the cat stays put until then. */
    @Volatile private var room: Room? = null

    /** True while the cat has no position of its own and belongs at home. */
    private var needsHome = true

    /**
     * What the cat is doing, without setting it in motion. Mutable so that tests
     * can put the cat in a given state; everything else goes through this class.
     */
    internal val current: MutableStateFlow<CatBehavior> = MutableStateFlow(freshBehavior())

    /**
     * What the cat is doing, for whoever is watching. The cat only moves while
     * this is collected, and each collector runs its own loop, so have just one.
     */
    val behavior: Flow<CatBehavior> = current.alongside { launch { animate() } }

    /**
     * Swaps in [petId]'s cat as it was [saved], or a new one, which ends any game
     * the last cat was playing. Follow with [placeIn] to fit it to the room.
     */
    fun load(
        petId: Long?,
        saved: PetEnvironment?,
    ) {
        needsHome = saved == null
        val fresh = freshBehavior().copy(petId = petId)
        val next =
            if (saved == null) {
                fresh
            } else {
                fresh.copy(
                    state = saved.catState,
                    position = saved.catPosition,
                    target = saved.catPosition,
                    facing = saved.catFacing,
                )
            }
        val before = current.getAndUpdate { next }
        handIn(before, RoundEnd.Interrupted)
        handInHiding(before, interrupted = true)
    }

    /** Takes out the mouse, hanging below [rodTip]. Any hiding is over. */
    fun pickUpMouse(rodTip: Position) {
        stopHiding()
        current.update { it.copy(lure = LureRules.pickedUp(rodTip)) }
    }

    /** Moves the rod. The mouse swings after it. Does nothing if the mouse isn't out. */
    fun moveMouse(rodTip: Position) = current.update { b -> b.copy(lure = b.lure?.copy(rodTip = rodTip)) }

    fun putAwayMouse(end: RoundEnd) = endRound(end) { it.copy(lure = null) }

    /** Applies [change] and hands in the round, if there is one, in a single step so it can't be handed in twice. */
    private fun endRound(
        end: RoundEnd,
        change: (CatBehavior) -> CatBehavior = { it },
    ) {
        handIn(current.getAndUpdate { change(it).copy(hunt = null) }, end)
    }

    private fun handIn(
        before: CatBehavior,
        end: RoundEnd,
    ) {
        val hunt = before.hunt ?: return
        val petId = before.petId ?: return
        if (hunt.leaps > 0) onRoundOver(Round(petId, hunt.leaps, hunt.catches, end))
    }

    /** Starts hide and seek. False if the cat can't play now, or is playing already. */
    fun startHiding(): Boolean {
        if (room == null) return false
        val before = current.getAndUpdate { HideRules.start(it, clock.now(), rng) }
        return before.hide == null && current.value.hide != null
    }

    /** The player looks in [place]. */
    fun guess(place: HidingPlace) = current.update { HideRules.guess(it, place, clock.now()) }

    /** Ends hide and seek early, wherever the cat is. Does nothing if there is no game. */
    fun stopHiding() = handInHiding(current.getAndUpdate { HideRules.stop(it, clock.now(), rng) }, interrupted = false)

    /** Puts the cat where the player finds it on coming back, in the middle of [kind]. Any game is over. */
    fun stage(kind: Surprise) {
        endRound(RoundEnd.Interrupted) { it.copy(lure = null) }
        handInHiding(current.getAndUpdate { it.copy(hide = null) }, interrupted = true)
        current.update { b ->
            val acting = SurpriseRules.act(b, kind, clock.now())
            val spot = room?.let { SurpriseRules.spotOf(acting.state, it.anchors, it.bounds, world.value) } ?: b.position
            acting.copy(position = spot, target = spot)
        }
    }

    /** The player frees a cat that is stuck. Does nothing if it isn't. */
    fun releaseCat() = current.update { SurpriseRules.release(it, clock.now()) }

    /** A cat that is stuck, or only just woken, gets out at once. */
    fun letCatGo() =
        current.update { b ->
            val out = room?.let { SurpriseRules.wayOut(b.state, it.anchors, it.bounds, world.value) } ?: b.position
            if (SurpriseRules.isActing(b)) SurpriseRules.letGo(b.copy(position = out), clock.now()) else b
        }

    private fun handInHiding(
        before: CatBehavior,
        interrupted: Boolean,
    ) {
        val hide = before.hide ?: return
        val petId = before.petId ?: return
        if (hide.rounds > 0) onHideOver(HideResult(petId, hide.rounds, hide.wrongGuesses == 0 && !hide.gaveUpWaiting, interrupted))
    }

    /**
     * Puts the cat in [room]. A cat with no saved position starts at home;
     * otherwise (rotation, growing up, a restored pet) it stays where it was,
     * nudged inside the new bounds.
     */
    fun placeIn(room: Room) {
        this.room = room
        val home = if (needsHome) room.home else null
        if (home != null) needsHome = false
        current.update { b ->
            val hidingSpot = b.hide?.let { room.anchors.hidingSpots[it.place] }
            val surpriseSpot = SurpriseRules.spotOf(b.state, room.anchors, room.bounds, world.value)
            val atBowl = b.state == CatState.Eating || b.state == CatState.Sniffing
            val position =
                when {
                    surpriseSpot != null -> surpriseSpot
                    home != null -> home
                    hidingSpot != null -> hidingSpot
                    b.state == CatState.Lying -> room.anchors.bed
                    atBowl -> CatBehaviorRules.bowlAnchor(room.anchors, room.bounds, world.value)
                    else -> room.bounds.clamp(b.position)
                }
            b.copy(position = position, target = if (b.state == CatState.Walking) room.bounds.clamp(b.target) else position)
        }
    }

    /** Comes in from the side, as from a walk, and goes to its place in the middle of the room. */
    fun walkIn() {
        val room = room ?: return
        val home = room.home ?: return
        val door = Position(room.bounds.minX, home.y)
        current.update { it.copy(state = CatState.Walking, position = door, target = home, facing = Direction.EAST, stateUntil = null) }
    }

    /** Advances [current] at ~60 FPS. Time spent stopped doesn't count as movement. */
    private suspend fun animate() {
        var lastFrame = clock.now()
        while (true) {
            delay(16)
            val now = clock.now()
            val dtSec = (now - lastFrame).toDouble(DurationUnit.SECONDS).toFloat().coerceAtMost(0.1f)
            lastFrame = now
            val room = room ?: continue
            val cat =
                current.updateAndGet { b ->
                    CatBehaviorRules.tick(
                        b = b,
                        now = now,
                        dtSeconds = dtSec,
                        mood = mood.value,
                        bounds = room.bounds,
                        anchors = room.anchors,
                        rng = rng,
                        world = world.value,
                        hunter = room.hunter,
                        hasRoom = b.petId != null && b.petId == petWithRoom.value,
                    )
                }
            if (cat.state == CatState.WornOut) endRound(RoundEnd.WornOut)
            if (HideRules.isFinished(cat)) {
                handInHiding(current.getAndUpdate { if (HideRules.isFinished(it)) it.copy(hide = null) else it }, interrupted = false)
            }
        }
    }

    private fun freshBehavior(): CatBehavior =
        CatBehavior(
            state = CatState.Idle,
            position = Position(120f, 100f),
            target = Position(120f, 100f),
            facing = Direction.SOUTH,
            nextWanderAt = clock.now() + 45.seconds,
        )
}
