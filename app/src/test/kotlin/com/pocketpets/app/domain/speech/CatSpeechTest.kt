package com.pocketpets.app.domain.speech

import com.google.common.truth.Truth.assertThat
import com.pocketpets.app.domain.Mood
import org.junit.Test
import kotlin.random.Random

class CatSpeechTest {
    @Test fun `every mood has at least 4 phrases`() {
        Mood.values().forEach { mood ->
            assertThat(CatSpeech.forMood(mood).size).isAtLeast(4)
        }
    }

    @Test fun `phrases have non-blank animal and translation`() {
        Mood.values().forEach { mood ->
            CatSpeech.forMood(mood).forEach { p ->
                assertThat(p.animal.isNotBlank()).isTrue()
                assertThat(p.translation.isNotBlank()).isTrue()
            }
        }
    }

    @Test fun `random returns a phrase from the mood category`() {
        val rng = Random(42)
        val mood = Mood.HUNGRY
        val pool = CatSpeech.forMood(mood)
        repeat(20) {
            val picked = CatSpeech.random(mood, rng)
            assertThat(pool).contains(picked)
        }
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
}
