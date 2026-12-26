package com.pocketpets.app.domain.park

import com.pocketpets.app.util.alongside
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.DurationUnit

/**
 * Owns the walk and the loop that moves it along; the rules are in [WalkRules].
 * [onCarrying] hears about each new thing in the cat's mouth, and [onHome] gets
 * the walk exactly once, whether the cat got to the gate or the walk was cut short.
 */
class WalkEngine(
    private val clock: Clock,
    private val onCarrying: (petId: Long, Find) -> Unit = { _, _ -> },
    private val onHome: (WalkResult) -> Unit = {},
) {
    private val _current = MutableStateFlow<Walk?>(null)

    /** The walk, without setting the cat in motion. */
    val current: StateFlow<Walk?> = _current.asStateFlow()

    /** The walk, for whoever is watching. The cat only moves while this is collected, so have just one collector. */
    val walk: Flow<Walk?> = _current.alongside { launch { animate() } }

    fun start(walk: Walk) {
        _current.value = walk
    }

    fun point(spot: Spot) = change { WalkRules.point(it, spot) }

    fun choose(swap: Boolean) = change { WalkRules.choose(it, swap) }

    fun swipe() = change(WalkRules::swipe)

    fun goHome() = change(WalkRules::goHome)

    /** Takes the cat straight home. Does nothing if it is there already. */
    fun end() = change { WalkRules.goHome(it).copy(state = WalkState.Home, at = ParkMap.GATE, way = emptyList()) }

    /** Every change goes through here, so that nothing the cat picks up, or brings home, is missed or counted twice. */
    private fun change(rule: (Walk) -> Walk) {
        while (true) {
            val before = _current.value ?: return
            val after = rule(before)
            if (!_current.compareAndSet(before, after)) continue
            if (after.carrying != null && after.carrying != before.carrying) onCarrying(after.petId, after.carrying)
            if (after.state == WalkState.Home && before.state != WalkState.Home) {
                onHome(WalkResult(after.petId, after.used, after.carrying, after.eaten))
            }
            return
        }
    }

    /** About 60 steps a second. Time spent stopped doesn't count. */
    private suspend fun animate() {
        var lastFrame = clock.now()
        while (true) {
            delay(16)
            val now = clock.now()
            val dt = (now - lastFrame).toDouble(DurationUnit.SECONDS).toFloat().coerceAtMost(0.1f)
            lastFrame = now
            change { WalkRules.tick(it, now, dt) }
        }
    }
}
