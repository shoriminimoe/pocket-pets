package com.pocketpets.app.domain.park

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import kotlin.random.Random

class FindTest {
    private val rng = Random(1)
    private val common = Find.entries.filterNot { it.rare }.toSet()

    @Test fun `there are 16 common and 5 rare finds, and 3 fish`() {
        assertThat(common).hasSize(16)
        assertThat(Find.entries.filter { it.rare && !it.fish }).hasSize(5)
        assertThat(Find.entries.filter { it.fish }).containsExactly(Find.Goldfish, Find.Koi, Find.Moonfish)
        assertThat(Find.entries).hasSize(24)
    }

    @Test fun `there are no fish on land, and only fish in the pond`() {
        assertThat(List(20_000) { Finds.pick(emptySet(), emptySet(), rng) }.none { it.fish }).isTrue()
        assertThat(List(500) { Finds.pickFish(emptySet(), rng) }.all { it.fish }).isTrue()
    }

    @Test fun `one in eight is rare`() {
        val rare = List(20_000) { Finds.pick(emptySet(), emptySet(), rng) }.count { it.rare }
        assertThat(rare / 20_000f).isWithin(0.01f).of(0.12f)
    }

    @Test fun `nothing is picked twice in a walk`() {
        repeat(500) {
            val found = mutableSetOf<Find>()
            repeat(5) { assertThat(found.add(Finds.pick(emptySet(), found, rng))).isTrue() }
        }
    }

    @Test fun `what is missing turns up more often`() {
        val picked = List(20_000) { Finds.pick(common - Find.Twig, emptySet(), rng) }.filterNot { it.rare }
        assertThat(picked.count { it == Find.Twig } / picked.size.toFloat()).isWithin(0.02f).of(0.4f + 0.6f / 16)
    }

    @Test fun `a full collection still finds things`() {
        assertThat(List(500) { Finds.pick(Find.entries.toSet(), emptySet(), rng) }.toSet().size).isGreaterThan(10)
    }
}
