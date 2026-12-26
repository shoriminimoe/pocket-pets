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
            Phrase("Mrow? Mrrrow?", "I can see my ribs. Under the fluff. Trust me."),
            Phrase("Mrrrp. *stares at bowl*", "If I look at it long enough, it fills up. Any minute now."),
            Phrase("MROW!", "I just licked a chair. This is what you've driven me to."),
        )
    private val grossedOut =
        listOf(
            Phrase("Pfffft. Hssss.", "I demand an immediate housekeeping service."),
            Phrase("Mrow? *sniff* Hrk.", "Who left this here. Was it me? It was me."),
            Phrase("Brrrt. Mrowww.", "I am too dignified for this filth."),
            Phrase("Mrrrr...", "Please address the situation. I will not name names."),
            Phrase("Hrrrk. Mrow.", "I'm breathing through my ears until this is fixed."),
            Phrase("Mrrp! Mrrp!", "There's a scoop. You have thumbs. Think about it."),
            Phrase("Pfft. *shakes paw*", "I stepped in something. We both know what."),
        )
    private val sad =
        listOf(
            Phrase("Mew. Mew.", "Have you... forgotten me?"),
            Phrase("Mrrrr...", "I miss you. Even though you're right there."),
            Phrase("Mrp.", "I'm being brave. But it's hard."),
            Phrase("Mew?", "Did I do something wrong? Was it the curtains?"),
            Phrase("Mrrrow...", "I told the plant everything. It's a good listener."),
            Phrase("Mew. *flops*", "This is my spot now. The sad spot."),
            Phrase("Mrrp...", "I practiced purring alone today. It's not the same."),
        )
    private val happy =
        listOf(
            Phrase("Prrrrrr! Mrrr!", "You are my favorite human in this house."),
            Phrase("Mrrrt!", "Today is officially the best day."),
            Phrase("Brrrr-mrow!", "I'd like to declare you Employee of the Month."),
            Phrase("Prrrrrt prrrrrt!", "I have decided to allow you to continue existing."),
            Phrase("Mrrrp-mrow?", "Bet you can't find me. Tap the curtains and count."),
            Phrase("Mrrrow! Prrr.", "I knocked nothing over today. That was my gift to you."),
            Phrase("Prrrp!", "If I had a tail to wag... wait, I do. Look!"),
            Phrase("Mrow-mrow-mrow!", "I wrote you a song. That was all of it."),
        )
    private val idle =
        listOf(
            Phrase("Mrp.", "Just observing. Carry on."),
            Phrase("Mrow.", "Have you considered opening that door? For no reason."),
            Phrase("...", "Thinking deeply about the wallpaper."),
            Phrase("Brrrt?", "Statistically, there should be a snack here."),
            Phrase("Mrrrrr.", "I am content. Suspicious, but content."),
            Phrase("Brrrp.", "I know four excellent hiding spots. Tap one and see."),
            Phrase("Mrow? Mrp.", "I heard a noise in 2019. Still looking into it."),
            Phrase("Mrrp.", "One of us should do something. Not me."),
            Phrase("*blinks*", "That was a staring contest. You lost."),
            Phrase("Mrrp? Mrow.", "The red lead has been looking at me all day. Tap it."),
        )
    private val sleepy =
        listOf(
            Phrase("Yawwwn... mrow.", "Goodnight cruel world. See you in 14 hours."),
            Phrase("Mrrrr... zzz.", "Do not disturb the sacred nap."),
            Phrase("Prrr... prr...", "I'll dream of mice. The good ones."),
            Phrase("Mrp. *blinks slowly*", "Loading new dream. Please wait."),
            Phrase("Mrrf. Mrrf.", "Five more minutes. Or hours. Whichever is longer."),
            Phrase("Yaaawn-ow.", "I did nothing all day and I'm exhausted."),
            Phrase("Prrr... mrp?", "Is the bed warm? I'm asking for me."),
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

    private val asleep =
        listOf(
            Phrase("Mrrf. *one eye opens*", "This had better be about fish."),
            Phrase("Hrrrmph.", "I was winning that dream."),
            Phrase("Zzz... mrow... zzz.", "The cat you are trying to reach is unavailable."),
            Phrase("Mrrrgh.", "Poke me again and I'm telling the plant."),
            Phrase("*tail flicks*", "That was a no."),
        )
    private val fed =
        listOf(
            Phrase("Mrrrow. *burp*", "Compliments to the can."),
            Phrase("Prrrt! Nom.", "That was lunch. When is second lunch?"),
            Phrase("Mrrp. *licks lips*", "Notes of tuna, with a hint of bowl. Exquisite."),
            Phrase("Brrrt.", "I have eaten. You may now carry me everywhere."),
            Phrase("Mrow-nom.", "I left you a crumb. No I didn't."),
        )
    private val brushed =
        listOf(
            Phrase("Prrrr. *poses*", "I'm gorgeous. You just brought it out."),
            Phrase("Mrrrow!", "You missed a spot. It's all of me. Go again."),
            Phrase("Mrrp?", "Keep the fluff. Knit another me."),
            Phrase("Brrrrr-prrr.", "So shiny. The neighbors will need sunglasses."),
            Phrase("Prrrp. *shakes*", "I let you do that. Remember who's in charge."),
        )
    private val fullUp =
        listOf(
            Phrase("*sniff* Mrp.", "I shall allow it to remain there."),
            Phrase("*sniff sniff* Hmf.", "Is this the same as yesterday's? I noticed."),
            Phrase("Mrow. *looks away*", "I'm full. Admire me instead."),
            Phrase("*sniff* Pfft.", "Leave it. I might be hungry at 3 a.m."),
            Phrase("Mrrrp.", "The chef may go. I'm only here to inspect."),
        )
    private val leftAlone =
        listOf(
            Phrase("MROW! Mrow mrow MROW!", "WHERE have you BEEN? I aged. Look at me."),
            Phrase("Mrrow?", "Oh, you live here too? Lovely to meet you."),
            Phrase("Mrrrp! Mrrrp!", "I counted every minute. I can only count to four."),
            Phrase("Mew! *headbutt*", "I wasn't worried. The plant was worried."),
            Phrase("Mrow. Hmf.", "I sat by the door for ages. By coincidence."),
        )

    private val tooTired =
        listOf(
            Phrase("Mrrrr. *yawns*", "My legs have gone home without me. Maybe tomorrow."),
            Phrase("Mrp... no.", "The park can come here, if it likes."),
            Phrase("Mrrf.", "I walked to the bowl today. That was my walk."),
            Phrase("Yawwn-mrp.", "Out of energy. Please recharge the cat overnight."),
            Phrase("Mrow... *sits*", "I'd love to. From this exact spot."),
        )
    private val settingOff =
        listOf(
            Phrase("Mrrrow!", "Smell that? Everything. All at once."),
            Phrase("Brrrt! Brrrt!", "You point, I'll sniff. Mostly where you point."),
            Phrase("Mrow-mrow!", "Somebody lost something here. I can feel it in my whiskers."),
            Phrase("Mrrrp!", "Keep up. I know every bush by name."),
            Phrase("Prrrt?", "If it rustles, it's mine."),
        )
    private val broughtHome =
        listOf(
            Phrase("Mrrf! *drops it*", "I carried this with my FACE. For you."),
            Phrase("Mrrrow. Prrr.", "It's art. Put it where I can see it."),
            Phrase("Brrrt!", "I chose it myself. The others were beneath me."),
            Phrase("Mrow! *nudges it*", "It has a little spit on it. That's how you know it's mine."),
            Phrase("Prrrp.", "One souvenir. No, I will not say where I got it."),
        )
    private val broughtRare =
        listOf(
            Phrase("MROW! Mrow-mrow!", "Do you know how RARE this is? Neither do I. Very!"),
            Phrase("Mrrrrow...", "Nobody touch it. Nobody breathe on it. Look at it."),
            Phrase("Prrrrrrr!", "I'm going to be in a museum. This can come too."),
            Phrase("Brrrt! *struts*", "Tell everyone. Start with the neighbor's dog."),
            Phrase("Mrrrp-hah!", "They laughed when I sniffed there. Nobody's laughing now."),
        )
    private val broughtNothing =
        listOf(
            Phrase("Mrow. *shrugs*", "I found a smell. It didn't fit in my mouth."),
            Phrase("Mrrp.", "The park was empty. I checked all of it. Some of it."),
            Phrase("Mrrrr.", "The real treasure is me. You already have that."),
            Phrase("Mew.", "I had something. It had wings. We parted as friends."),
            Phrase("Pfft. Mrow.", "I left it all there for next time. That's planning."),
        )

    private val gaveFind =
        listOf(
            Phrase("Mrrrp! *beams*", "For you. I wrapped it myself."),
            Phrase("Prrrt?", "You were gone, so I went shopping."),
            Phrase("Mew! Mew!", "Open it! Oh, you did. Do you like it?"),
            Phrase("Prrrr.", "I had it all day and only chewed it once."),
            Phrase("Mrow. *pushes it closer*", "It's a present. Presents mean snacks."),
        )
    private val gaveSock =
        listOf(
            Phrase("Mrrp! *beams*", "A sock! You had one just like it."),
            Phrase("Prrrt.", "I caught it myself. It was asleep in the laundry."),
            Phrase("Mew?", "There were two. I'm not saying where the other one is."),
            Phrase("Prrrr-mrow.", "It smells of you. That's why it's the best one."),
            Phrase("Mrrrow!", "The hole was there. Then I made it better."),
        )
    private val wokenInBowl =
        listOf(
            Phrase("MROW.", "This room is taken."),
            Phrase("Mrrrf...", "I was dreaming about dinner. From the inside."),
            Phrase("Mrp?! *glares*", "It's a bed with a fish on it. Obviously mine."),
            Phrase("Meh-eh-eh.", "It was empty. I filled it."),
            Phrase("Mrow. *climbs out*", "Fine. Now there's room for food. Hint."),
        )
    private val plantFell =
        listOf(
            Phrase("Mrow?", "It was like that when I got here."),
            Phrase("Mew. *looks away*", "Plants get tired too."),
            Phrase("Mrrp.", "It started it."),
            Phrase("Prrrt?", "What plant? Oh, that plant."),
            Phrase("Mrrr-ow.", "I was testing it. It failed."),
        )
    private val untangled =
        listOf(
            Phrase("MRRROW!", "The curtain attacked me. I nearly had it."),
            Phrase("Pfft! *shakes a paw*", "I meant to be in there. I was resting."),
            Phrase("Mrow-ow.", "Nobody saw that. You saw nothing."),
            Phrase("Mrrp! *licks a shoulder*", "I've been in there since breakfast. Is it still breakfast?"),
            Phrase("Mew...", "It looked so easy to climb."),
        )

    override fun on(occasion: Occasion): List<Phrase> =
        when (occasion) {
            Occasion.Asleep -> asleep
            Occasion.Fed -> fed
            Occasion.Brushed -> brushed
            Occasion.FullUp -> fullUp
            Occasion.LeftAlone -> leftAlone
            Occasion.TooTired -> tooTired
            Occasion.SettingOff -> settingOff
            Occasion.BroughtHome -> broughtHome
            Occasion.BroughtRare -> broughtRare
            Occasion.BroughtNothing -> broughtNothing
            Occasion.GaveFind -> gaveFind
            Occasion.GaveSock -> gaveSock
            Occasion.WokenInBowl -> wokenInBowl
            Occasion.PlantFell -> plantFell
            Occasion.Untangled -> untangled
        }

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
