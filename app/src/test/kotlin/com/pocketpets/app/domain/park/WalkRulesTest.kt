package com.pocketpets.app.domain.park

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class WalkRulesTest {
    private val t0 = Instant.parse("2026-01-10T12:00:00Z")
    private var now = t0

    /** A walk with nothing in it but what a test puts there. */
    private fun walk(
        hidden: Map<Spot, Find> = emptyMap(),
        distractions: Map<Int, Distraction> = emptyMap(),
        sureFind: Find? = null,
        carrying: Find? = null,
    ) = WalkRules
        .start(petId = 1, owned = setOf(Find.Twig), rng = Random(1))
        .copy(hidden = hidden, decoy = Spot.Wall, distractions = distractions, sureFind = sureFind, carrying = carrying)

    private fun Walk.step(): Walk {
        now += 16.milliseconds
        return WalkRules.tick(this, now, 0.016f)
    }

    /** Lets time pass until [done], which has to happen within two minutes. */
    private fun Walk.until(done: (Walk) -> Boolean): Walk {
        var w = this
        repeat(7_500) {
            if (done(w)) return w
            w = w.step()
        }
        error("still $w")
    }

    private fun Walk.until(state: WalkState) = until { it.state == state }

    private fun Walk.forSeconds(seconds: Int): Walk = (1..seconds * 60).fold(this) { w, _ -> w.step() }

    private fun Walk.search(spot: Spot) =
        WalkRules.point(this, spot).until {
            it.state in
                setOf(WalkState.Waiting, WalkState.Choosing, WalkState.GoingHome)
        }

    private fun manyWalks(owned: Set<Find> = setOf(Find.Twig)) = List(5_000) { WalkRules.start(1, owned, Random(it)) }

    // -- what a walk has in store

    @Test fun `a walk hides one to three things`() {
        val counts = manyWalks().groupingBy { it.hidden.size }.eachCount()
        assertThat(counts.keys).containsExactly(1, 2, 3)
        assertThat(counts.getValue(1) / 5_000f).isWithin(0.03f).of(0.3f)
        assertThat(counts.getValue(2) / 5_000f).isWithin(0.03f).of(0.4f)
    }

    @Test fun `the decoy holds nothing`() {
        for (w in manyWalks()) assertThat(w.hidden).doesNotContainKey(w.decoy)
    }

    @Test fun `one trip in four has a distraction, never more than two`() {
        val walks = manyWalks()
        assertThat(walks.maxOf { it.distractions.size }).isEqualTo(2)
        assertThat(walks.flatMap { it.distractions.keys }.toSet()).containsExactly(0, 1, 2, 3, 4, 5)
        assertThat(walks.count { 0 in it.distractions } / 5_000f).isWithin(0.02f).of(0.25f)
    }

    @Test fun `a distraction leads to a find six times in ten`() {
        val all = manyWalks().flatMap { it.distractions.values }
        assertThat(all.count { it.find != null } / all.size.toFloat()).isWithin(0.02f).of(0.6f)
    }

    @Test fun `nothing turns up twice in a walk`() {
        for (w in manyWalks(owned = emptySet())) {
            assertThat(w.hidden.values + w.distractions.values.mapNotNull { it.find } + listOfNotNull(w.sureFind)).containsNoDuplicates()
        }
    }

    // -- searching

    @Test fun `the cat goes where you point and searches it`() {
        val there = WalkRules.point(walk(), Spot.Bush).until(WalkState.Searching)
        assertThat(there.at).isEqualTo(ParkMap.stand[Spot.Bush])
        val searched = there.until(WalkState.Waiting)
        assertThat(searched.searched).containsExactly(Spot.Bush)
        assertThat(searched.searchesLeft).isEqualTo(5)
        assertThat(searched.carrying).isNull()
    }

    @Test fun `it takes its time to search`() {
        val there = WalkRules.point(walk(), Spot.Bush).until(WalkState.Searching)
        val began = now
        there.until(WalkState.Waiting)
        assertThat((now - began).inWholeMilliseconds).isIn(1_950L..2_050L)
    }

    @Test fun `a place can be searched once`() {
        val searched = walk().search(Spot.Bush)
        assertThat(WalkRules.point(searched, Spot.Bush)).isEqualTo(searched)
    }

    @Test fun `after six searches the cat goes home by itself`() {
        val tired = Spot.entries.take(6).fold(walk()) { w, spot -> w.search(spot) }
        assertThat(tired.searchesLeft).isEqualTo(0)
        assertThat(tired.state).isEqualTo(WalkState.GoingHome)
        assertThat(tired.until(WalkState.Home).at).isEqualTo(ParkMap.GATE)
    }

    @Test fun `what it finds goes in its mouth`() {
        val found = WalkRules.point(walk(hidden = mapOf(Spot.Log to Find.Marble)), Spot.Log).until(WalkState.Found)
        assertThat(found.carrying).isEqualTo(Find.Marble)
        assertThat(found.until(WalkState.Waiting).carrying).isEqualTo(Find.Marble)
    }

    // -- pointing

    @Test fun `pointing elsewhere on the way changes course and uses one search`() {
        val onTheWay = WalkRules.point(walk(), Spot.HollowTree).forSeconds(3)
        val done = onTheWay.search(Spot.Bush)
        assertThat(done.searched).containsExactly(Spot.Bush)
        assertThat(done.at).isEqualTo(ParkMap.stand[Spot.Bush])
    }

    @Test fun `pointing twice at the same place is the same as once`() {
        val going = WalkRules.point(walk(), Spot.HollowTree).forSeconds(3)
        assertThat(WalkRules.point(going, Spot.HollowTree)).isEqualTo(going)
    }

    @Test fun `pointing does nothing while the cat is busy`() {
        val searching = WalkRules.point(walk(), Spot.Bush).until(WalkState.Searching)
        val distracted = walk(distractions = mapOf(0 to Distraction(null)))
        val startled = WalkRules.point(distracted, Spot.Log).until(WalkState.Startled)
        val chasing = startled.until(WalkState.Chasing)
        val choosing = walk(hidden = mapOf(Spot.Bush to Find.Marble), carrying = Find.Twig).search(Spot.Bush)
        val goingHome = WalkRules.goHome(searching)
        for (busy in listOf(searching, startled, chasing, choosing, goingHome)) {
            assertWithMessage("${busy.state}").that(WalkRules.point(busy, Spot.Reeds)).isEqualTo(busy)
        }
    }

    // -- distractions

    @Test fun `a distraction uses no search and leaves the place to be searched`() {
        val w = walk(distractions = mapOf(0 to Distraction(Find.Daisy)))
        val after =
            WalkRules
                .point(w, Spot.Log)
                .until(WalkState.Startled)
                .until(WalkState.Chasing)
                .until(WalkState.Searching)
        assertThat(ParkMap.clearings).contains(after.at)
        assertThat(after.target).isNull()
        val waiting = after.until(WalkState.Found).until(WalkState.Waiting)
        assertThat(waiting.carrying).isEqualTo(Find.Daisy)
        assertThat(waiting.searchesLeft).isEqualTo(6)
        assertThat(waiting.searched).isEmpty()
    }

    @Test fun `it strikes on the way, not at the start or the end`() {
        val going = WalkRules.point(walk(distractions = mapOf(0 to Distraction(null))), Spot.HollowTree)
        val struck = going.until(WalkState.Startled)
        assertThat(struck.at.x).isGreaterThan(ParkMap.GATE.x + 60)
        assertThat(struck.at.x).isLessThan(ParkMap.stand.getValue(Spot.HollowTree).x - 60)
    }

    @Test fun `the same trip isn't interrupted twice`() {
        val waiting =
            WalkRules
                .point(
                    walk(distractions = mapOf(0 to Distraction(null))),
                    Spot.Log,
                ).until(WalkState.Startled)
                .until(WalkState.Waiting)
        assertThat(waiting.search(Spot.Log).searched).containsExactly(Spot.Log)
    }

    @Test fun `a later trip can be interrupted too`() {
        val w = walk(distractions = mapOf(1 to Distraction(null))).search(Spot.Bush)
        assertThat(w.searched).containsExactly(Spot.Bush)
        WalkRules.point(w, Spot.HollowTree).until(WalkState.Startled)
    }

    // -- keep or swap

    private fun choosing() = walk(hidden = mapOf(Spot.Bush to Find.Marble), carrying = Find.Twig).search(Spot.Bush)

    @Test fun `with something in its mouth you choose`() {
        assertThat(choosing().state).isEqualTo(WalkState.Choosing)
        assertThat(choosing().carrying).isEqualTo(Find.Twig)
        assertThat(choosing().offered).isEqualTo(Find.Marble)
    }

    @Test fun `keep leaves the new one behind`() {
        val kept = WalkRules.choose(choosing(), swap = false)
        assertThat(kept.state).isEqualTo(WalkState.Waiting)
        assertThat(kept.carrying).isEqualTo(Find.Twig)
        assertThat(kept.offered).isNull()
    }

    @Test fun `swap leaves the old one behind`() {
        val swapped = WalkRules.choose(choosing(), swap = true)
        assertThat(swapped.state).isEqualTo(WalkState.Waiting)
        assertThat(swapped.carrying).isEqualTo(Find.Marble)
        assertThat(swapped.offered).isNull()
    }

    @Test fun `the choice waits for ever`() {
        assertThat(choosing().forSeconds(300).state).isEqualTo(WalkState.Choosing)
    }

    @Test fun `choosing means nothing without a choice`() {
        assertThat(WalkRules.choose(walk(carrying = Find.Twig), swap = true)).isEqualTo(walk(carrying = Find.Twig))
    }

    @Test fun `after the last search you choose before it goes home`() {
        val five =
            Spot.entries
                .take(
                    5,
                ).fold(walk(hidden = mapOf(Spot.HollowTree to Find.Marble), carrying = Find.Twig)) { w, s -> w.search(s) }
        val last = five.search(Spot.HollowTree)
        assertThat(last.state).isEqualTo(WalkState.Choosing)
        assertThat(WalkRules.choose(last, swap = true).state).isEqualTo(WalkState.GoingHome)
    }

    // -- the first walk

    @Test fun `while the collection is empty the first search finds something`() {
        for (seed in 0 until 50) {
            val w = WalkRules.start(1, owned = emptySet(), Random(seed)).copy(distractions = emptyMap())
            val empty = Spot.entries.first { it !in w.hidden }
            assertThat(w.search(empty).carrying).isEqualTo(w.sureFind)
            assertThat(w.sureFind).isNotNull()
        }
    }

    @Test fun `only the first`() {
        val w = walk(sureFind = Find.Acorn).search(Spot.Bush)
        assertThat(w.carrying).isEqualTo(Find.Acorn)
        assertThat(w.search(Spot.Log).state).isEqualTo(WalkState.Waiting)
    }

    @Test fun `later walks can come home with nothing`() {
        assertThat(WalkRules.start(1, setOf(Find.Twig), Random(1)).sureFind).isNull()
    }

    // -- going home

    @Test fun `going home early works from every state`() {
        val going = WalkRules.point(walk(hidden = mapOf(Spot.Bush to Find.Marble)), Spot.Bush)
        val distracted = WalkRules.point(walk(distractions = mapOf(0 to Distraction(null))), Spot.Log)
        val states =
            listOf(
                walk(),
                going,
                going.until(WalkState.Searching),
                going.until(WalkState.Found),
                distracted.until(WalkState.Startled),
                distracted.until(WalkState.Chasing),
                choosing(),
            )
        assertThat(states.map { it.state }.toSet()).hasSize(7)
        for (w in states) {
            val home = WalkRules.goHome(w).until(WalkState.Home)
            assertThat(home.at).isEqualTo(ParkMap.GATE)
            assertThat(home.carrying).isEqualTo(w.carrying)
            assertThat(home.offered).isNull()
        }
    }

    @Test fun `a cat at home stays home`() {
        val home = WalkRules.goHome(walk()).until(WalkState.Home)
        assertThat(WalkRules.goHome(home)).isEqualTo(home)
        assertThat(WalkRules.point(home, Spot.Bush)).isEqualTo(home)
        assertThat(home.forSeconds(5)).isEqualTo(home)
    }

    // -- signs

    /** Every place that gives a sign in the next minute. */
    private fun signsOf(w: Walk): Set<Spot> = (0 until 600).flatMap { WalkRules.signs(w, t0 + (it * 100).milliseconds) }.toSet()

    @Test fun `every place with something in it gives a sign, and the decoy too`() {
        val w = walk(hidden = mapOf(Spot.Bush to Find.Marble, Spot.Log to Find.Twig))
        assertThat(signsOf(w)).containsExactly(Spot.Bush, Spot.Log, Spot.Wall)
    }

    @Test fun `a sign is short and comes back within a dozen seconds`() {
        val w = walk(hidden = mapOf(Spot.Bush to Find.Marble))
        for (spot in listOf(Spot.Bush, Spot.Wall)) {
            val seen = (0 until 6_000).map { spot in WalkRules.signs(w, t0 + (it * 10).milliseconds) }
            assertThat(seen.count { it } / 6_000f).isIn(
                com.google.common.collect.Range
                    .closed(0.05f, 0.15f),
            )
            assertThat(
                (0 until 48).all { second ->
                    (second until second + 12).any { s -> (0 until 100).any { seen[s * 100 + it] } }
                },
            ).isTrue()
        }
    }

    @Test fun `a searched place gives none`() {
        val w = walk(hidden = mapOf(Spot.Bush to Find.Marble)).search(Spot.Bush).search(Spot.Wall)
        assertThat(signsOf(w)).isEmpty()
    }

    @Test fun `a sure find is not given away`() {
        assertThat(signsOf(walk(sureFind = Find.Acorn))).containsExactly(Spot.Wall)
    }

    // -- how long it takes

    @Test fun `a collection takes weeks, not days`() {
        val rng = Random(1)
        val walks =
            List(300) {
                val owned = mutableSetOf<Find>()
                var walks = 0
                while (owned.size < Find.entries.count { !it.fish }) {
                    walks++
                    val w = WalkRules.start(1, owned, rng)
                    val found =
                        Spot.entries
                            .shuffled(rng)
                            .take(WalkRules.SEARCHES)
                            .mapNotNull { w.hidden[it] }
                    (found + w.distractions.values.mapNotNull { it.find }).filter { it !in owned }.maxByOrNull { it.rare }?.let(owned::add)
                }
                walks
            }.sorted()
        assertThat(walks[150]).isIn(20..45)
    }

    @Test fun `the cat is busy for one to two minutes`() {
        val rng = Random(1)
        val seconds =
            List(40) {
                val began = now
                Spot.entries
                    .shuffled(rng)
                    .take(6)
                    .fold(walk()) { w, s -> w.search(s) }
                    .until(WalkState.Home)
                (now - began).inWholeSeconds
            }.sorted()
        assertThat(seconds[20]).isIn(60L..120L)
        assertThat((now - t0) > 1.seconds).isTrue()
    }
}
