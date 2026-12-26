package com.pocketpets.app.domain

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import kotlin.random.Random

class LittersTest {
    private val runs = (0 until 200).map { seed -> Litters(Random(seed)).let { litters -> List(9) { litters.next() } } }

    @Test fun `a litter is three kittens in different coats`() {
        for (litter in runs.flatten()) {
            assertThat(litter).hasSize(3)
            assertThat(litter).containsNoDuplicates()
        }
    }

    @Test fun `the first three litters show every coat`() {
        for (litters in runs) assertThat(litters.take(3).flatten().toSet()).isEqualTo(Coat.entries.toSet())
    }

    @Test fun `another litter is three others`() {
        for (litters in runs) {
            for ((before, after) in litters.zipWithNext()) assertThat(before.intersect(after.toSet())).isEmpty()
        }
    }

    @Test fun `any coat can come first, in any place`() {
        for (place in 0 until 3) {
            val seen = runs.groupingBy { it.first()[place] }.eachCount()
            for (coat in Coat.entries) assertWithMessage("$coat in $place").that(seen[coat] ?: 0).isAtLeast(10)
        }
    }
}
