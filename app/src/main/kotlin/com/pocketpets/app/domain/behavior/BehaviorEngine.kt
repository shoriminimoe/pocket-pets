package com.pocketpets.app.domain.behavior

import com.pocketpets.app.domain.Mood
import com.pocketpets.app.ui.sprite.Direction
import com.pocketpets.app.util.alongside
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit

/**
 * Owns what the cat is doing and the loop that moves it along. The rules are
 * all in [CatBehaviorRules]; this supplies them with the time, the [mood], the
 * [world] and the room.
 */
class BehaviorEngine(
    private val mood: StateFlow<Mood>,
    private val world: StateFlow<HabitatWorld>,
    private val clock: Clock,
    private val rng: Random,
) {
    /** The room as the cat knows it: where it can go, and where it starts. */
    class Room(
        val bounds: HabitatBounds,
        val anchors: Anchors,
        val home: Position?,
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

    /** Swaps in [petId]'s cat as it was [saved], or a new one. Follow with [placeIn] to fit it to the room. */
    fun load(
        petId: Long?,
        saved: PetEnvironment?,
    ) {
        needsHome = saved == null
        val fresh = freshBehavior().copy(petId = petId)
        current.value =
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
            val position =
                when {
                    home != null -> home
                    b.state == CatState.Lying -> room.anchors.bed
                    b.state == CatState.Eating -> CatBehaviorRules.bowlAnchor(room.anchors, room.bounds, world.value)
                    else -> room.bounds.clamp(b.position)
                }
            b.copy(position = position, target = if (b.state == CatState.Walking) room.bounds.clamp(b.target) else position)
        }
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
            current.update { b ->
                CatBehaviorRules.tick(
                    b = b,
                    now = now,
                    dtSeconds = dtSec,
                    mood = mood.value,
                    bounds = room.bounds,
                    anchors = room.anchors,
                    rng = rng,
                    world = world.value,
                )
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
