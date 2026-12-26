package com.pocketpets.app.domain.speech

import com.google.common.truth.Truth.assertThat
import com.pocketpets.app.domain.Mood
import org.junit.Test
import kotlin.random.Random

class CatSpeechTest {
    @Test fun `phrases have non-blank animal and translation`() {
        Mood.values().forEach { mood ->
            CatSpeech.forMood(mood).forEach { p ->
                assertThat(p.animal.isNotBlank()).isTrue()
                assertThat(p.translation.isNotBlank()).isTrue()
            }
        }
    }

    @Test fun `every mood has at least 7 phrases`() {
        for (mood in Mood.entries) assertThat(CatSpeech.forMood(mood).toSet().size).isAtLeast(7)
    }

    @Test fun `every occasion has at least 4 lines of its own`() {
        val all = Occasion.entries.flatMap { CatSpeech.on(it) } + Mood.entries.flatMap { CatSpeech.forMood(it) }
        assertThat(all).containsNoDuplicates()
        for (occasion in Occasion.entries) assertThat(CatSpeech.on(occasion).size).isAtLeast(4)
        for (line in all) {
            assertThat(line.animal).isNotEmpty()
            assertThat(line.translation).isNotEmpty()
        }
    }

    @Test fun `the same line never comes twice in a row`() {
        val pool = CatSpeech.forMood(Mood.HUNGRY)
        val rng = Random(42)
        var last: Phrase? = null
        val said =
            List(300) {
                val next = pool.pick(last, rng)
                assertThat(next).isNotEqualTo(last)
                last = next
                next
            }
        assertThat(said.toSet()).containsExactlyElementsIn(pool)
    }

    @Test fun `a cat with only one line repeats itself`() {
        val only = CatSpeech.forMood(Mood.SAD).take(1)
        assertThat(only.pick(only.single(), Random(1))).isEqualTo(only.single())
    }

    @Test fun `there are at least four different lines for winning and for losing`() {
        val won = CatSpeech.afterPlay(caught = true)
        val lost = CatSpeech.afterPlay(caught = false)
        assertThat(won.toSet().size).isAtLeast(4)
        assertThat(lost.toSet().size).isAtLeast(4)
        assertThat(won.intersect(lost.toSet())).isEmpty()
        for (line in won + lost) {
            assertThat(line.animal).isNotEmpty()
            assertThat(line.translation).isNotEmpty()
        }
    }

    @Test fun `there are at least four different lines after hide and seek, whoever did better`() {
        val impressed = CatSpeech.afterHiding(foundFirstTry = true)
        val smug = CatSpeech.afterHiding(foundFirstTry = false)
        assertThat(impressed.toSet().size).isAtLeast(4)
        assertThat(smug.toSet().size).isAtLeast(4)
        assertThat(impressed.intersect(smug.toSet())).isEmpty()
        for (line in impressed + smug) {
            assertThat(line.animal).isNotEmpty()
            assertThat(line.translation).isNotEmpty()
        }
    }

    @Test fun `a cat in the mood for it mentions hide and seek`() {
        for (mood in listOf(Mood.HAPPY, Mood.IDLE)) {
            assertThat(CatSpeech.forMood(mood).any { "hid" in it.translation || "find me" in it.translation }).isTrue()
        }
    }

    @Test fun `a cat with nothing on its mind points out the lead`() {
        assertThat(CatSpeech.forMood(Mood.IDLE).any { "lead" in it.translation }).isTrue()
    }
}
