package com.pocketpets.app.domain.speech

import com.pocketpets.app.domain.Mood

object CatSpeech : SpeechBank {
    private val hungry =
        listOf(
            Phrase("Mrrowwww?? Mrow mrow!", "I have not eaten in NINE HUNDRED YEARS."),
            Phrase("Mrp? Mrp mrp mrp.", "The bowl is, technically, empty. Fix it."),
            Phrase("MEEOOOWWW.", "Refrigerate me a fish, immediately."),
            Phrase("Mrow. Mrow. Mrow.", "Hunger update: critical. Snack me."),
            Phrase("Mrrrrrr-OWW.", "Did the food disappear? Magic? Tragedy?"),
        )
    private val grossedOut =
        listOf(
            Phrase("Pfffft. Hssss.", "I demand an immediate housekeeping service."),
            Phrase("Mrow? *sniff* Hrk.", "Who left this here. Was it me? It was me."),
            Phrase("Brrrt. Mrowww.", "I am too dignified for this filth."),
            Phrase("Mrrrr...", "Please address the situation. I will not name names."),
        )
    private val sad =
        listOf(
            Phrase("Mew. Mew.", "Have you... forgotten me?"),
            Phrase("Mrrrr...", "I miss you. Even though you're right there."),
            Phrase("Mrp.", "I'm being brave. But it's hard."),
            Phrase("Mew?", "Did I do something wrong? Was it the curtains?"),
        )
    private val happy =
        listOf(
            Phrase("Prrrrrr! Mrrr!", "You are my favorite human in this house."),
            Phrase("Mrrrt!", "Today is officially the best day."),
            Phrase("Brrrr-mrow!", "I'd like to declare you Employee of the Month."),
            Phrase("Prrrrrt prrrrrt!", "I have decided to allow you to continue existing."),
            Phrase("Mrrrp-mrow?", "Bet you can't find me. Tap the curtains and count."),
        )
    private val idle =
        listOf(
            Phrase("Mrp.", "Just observing. Carry on."),
            Phrase("Mrow.", "Have you considered opening that door? For no reason."),
            Phrase("...", "Thinking deeply about the wallpaper."),
            Phrase("Brrrt?", "Statistically, there should be a snack here."),
            Phrase("Mrrrrr.", "I am content. Suspicious, but content."),
            Phrase("Brrrp.", "I know four excellent hiding spots. Tap one and see."),
        )
    private val sleepy =
        listOf(
            Phrase("Yawwwn... mrow.", "Goodnight cruel world. See you in 14 hours."),
            Phrase("Mrrrr... zzz.", "Do not disturb the sacred nap."),
            Phrase("Prrr... prr...", "I'll dream of mice. The good ones."),
            Phrase("Mrp. *blinks slowly*", "Loading new dream. Please wait."),
        )

    private val caughtIt =
        listOf(
            Phrase("Mrrrow-hah!", "The mouse has been dealt with. You're welcome."),
            Phrase("Prrrt. Prrrt.", "Undefeated. Tell the neighbors."),
            Phrase("Brrrrt!", "I let it go. Several times. That is called mercy."),
            Phrase("Mrow. *licks paw*", "I wasn't even trying. I was trying a little."),
            Phrase("Mrrrp!", "Put it on my résumé, under Mouse."),
        )
    private val missedIt =
        listOf(
            Phrase("Mrow?! MROW!", "That mouse CHEATS. I demand a review."),
            Phrase("Hsss. Mrp.", "I was wearing the wrong paws."),
            Phrase("Mrrr-ow!", "It had a STRING. Who gave it a string?"),
            Phrase("Mrp. *looks away*", "I didn't want it. Bring it back immediately."),
            Phrase("Mew!", "You moved it! I saw your hand!"),
        )

    private val foundEveryTime =
        listOf(
            Phrase("Mrrp?! Mrow!", "You peeked. Nobody is that good."),
            Phrase("Mew...", "It was my tail, wasn't it. It never listens."),
            Phrase("Mrow. Mrrp.", "Fine. You may join my detective agency."),
            Phrase("Brrrt!", "I was invisible! I closed my eyes and everything!"),
            Phrase("Mrrr. Mrp.", "Very impressive. Now forget all my secret spots."),
        )
    private val fooledYou =
        listOf(
            Phrase("Mrrrp-hee!", "You looked RIGHT at me. Almost."),
            Phrase("Prrrt. Prrrt.", "Hide: me. Seek: also me, basically."),
            Phrase("Mrow-hah!", "I could live back there and you'd never know."),
            Phrase("Mrrp. *grooms paw*", "I am ninety percent shadow."),
            Phrase("Brrrt! Brrrt!", "The furniture and I are a team."),
        )

    override fun afterHiding(foundFirstTry: Boolean): List<Phrase> = if (foundFirstTry) foundEveryTime else fooledYou

    override fun afterPlay(caught: Boolean): List<Phrase> = if (caught) caughtIt else missedIt

    override fun forMood(mood: Mood): List<Phrase> =
        when (mood) {
            Mood.HUNGRY -> hungry
            Mood.GROSSED_OUT -> grossedOut
            Mood.SAD -> sad
            Mood.HAPPY -> happy
            Mood.IDLE -> idle
            Mood.SLEEPY -> sleepy
        }
}
