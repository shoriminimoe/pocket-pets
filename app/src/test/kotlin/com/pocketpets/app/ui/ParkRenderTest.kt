package com.pocketpets.app.ui

import com.pocketpets.app.domain.Coat
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.TimeOfDay
import com.pocketpets.app.domain.behavior.Position
import com.pocketpets.app.domain.park.Distraction
import com.pocketpets.app.domain.park.Find
import com.pocketpets.app.domain.park.Fishing
import com.pocketpets.app.domain.park.ParkMap
import com.pocketpets.app.domain.park.Shadow
import com.pocketpets.app.domain.park.Spot
import com.pocketpets.app.domain.park.Walk
import com.pocketpets.app.domain.park.WalkState
import com.pocketpets.app.ui.park.ParkLayout
import com.pocketpets.app.ui.park.ParkScene
import com.pocketpets.app.ui.pet.rememberAmbientFrame
import com.pocketpets.app.ui.sprite.Direction
import org.junit.Test
import org.robolectric.annotation.Config

/** Pictures of the park. */
class ParkRenderTest : ScreenTest() {
    private fun walk(
        at: Position,
        state: WalkState = WalkState.Waiting,
        facing: Direction = Direction.SOUTH,
        carrying: Find? = null,
    ) = Walk(
        petId = 1,
        hidden = emptyMap(),
        decoy = Spot.Bush,
        distractions = emptyMap(),
        sureFind = null,
        at = at,
        facing = facing,
        state = state,
        carrying = carrying,
    )

    private fun scene(
        name: String,
        walk: Walk,
        stage: GrowthStage = GrowthStage.ADULT,
        time: TimeOfDay = TimeOfDay.DAY,
        signs: Set<Spot> = emptySet(),
        layout: ParkLayout = ParkLayout(180, 400, 6 / 2.625f),
        scale: Int = 6,
        coat: Coat = Coat.Ginger,
    ) = render(name) {
        ParkScene(layout, walk, stage, coat, time, layout.viewFor(walk.at), signs, rememberAmbientFrame(), scale)
    }

    @Test fun `the park at every time of day`() {
        for (time in TimeOfDay.entries) {
            scene("park_gate_$time", walk(Position(60f, 128f), WalkState.Trotting, Direction.EAST), time = time)
            scene("park_pond_$time", walk(ParkMap.stand.getValue(Spot.Reeds)), time = time)
            scene("park_tree_$time", walk(ParkMap.stand.getValue(Spot.HollowTree)), time = time)
        }
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun `the park in landscape`() =
        scene("park_landscape", walk(ParkMap.stand.getValue(Spot.Log)), layout = ParkLayout(800, 360, 1f), scale = 2)

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun `the park on a small phone`() =
        scene("park_small", walk(ParkMap.stand.getValue(Spot.Log)), layout = ParkLayout(180, 320, 2f), scale = 4)

    @Test fun `every stage carries things every way`() {
        val finds = listOf(Find.Feather to Direction.EAST, Find.Marble to Direction.WEST, Find.PaperBoat to Direction.SOUTH)
        for (stage in GrowthStage.entries) {
            for ((find, facing) in finds) {
                scene("park_carry_${stage}_$facing", walk(Position(300f, 170f), WalkState.Trotting, facing, find), stage)
            }
        }
    }

    @Test fun `every stage searches, with what it has beside it`() {
        for (stage in GrowthStage.entries) {
            val at = ParkMap.stand.getValue(Spot.Leaves)
            scene("park_search_$stage", walk(at, WalkState.Searching, carrying = Find.TennisBall).copy(target = Spot.Leaves), stage)
        }
    }

    @Test fun `a place gives a sign`() = scene("park_sign", walk(Position(90f, 180f)), signs = setOf(Spot.Bush, Spot.Flowers))

    @Test fun `a butterfly catches the cat's eye`() {
        scene("park_startled", walk(Position(200f, 130f), WalkState.Startled, Direction.EAST))
        val chasing = walk(Position(200f, 140f), WalkState.Chasing, Direction.EAST)
        scene("park_chasing", chasing.copy(chased = Distraction(null), way = listOf(Position(300f, 170f))))
    }

    @Test fun `showing off, and choosing`() {
        scene("park_found", walk(ParkMap.stand.getValue(Spot.Bench), WalkState.Found, carrying = Find.StarStone))
        val choosing = walk(ParkMap.stand.getValue(Spot.Bench), WalkState.Choosing, carrying = Find.Feather)
        scene("park_choosing", choosing.copy(offered = Find.Marble))
    }

    private fun fishing(
        state: WalkState,
        elapsed: Float,
        swipedAt: Float? = null,
        caught: Shadow? = null,
        carrying: Find? = null,
        offered: Find? = null,
    ) = walk(ParkMap.stand.getValue(Spot.Pond), state, Direction.EAST, carrying).copy(
        target = Spot.Pond,
        offered = offered,
        fishing = Fishing(shoal, elapsed, swipedAt, caught),
    )

    private val shoal = listOf(Shadow(2f, null), Shadow(3f, Find.Koi), Shadow(5f, null))

    @Test fun `every stage fishes`() {
        for (stage in GrowthStage.entries) {
            scene("pond_crouch_$stage", fishing(WalkState.Fishing, 2.2f), stage)
            scene("pond_miss_$stage", fishing(WalkState.Swiping, 1.4f, swipedAt = 1.1f), stage)
            scene("pond_wet_$stage", fishing(WalkState.Wet, 2f, swipedAt = 1.1f, carrying = Find.Feather), stage)
            scene("pond_hit_$stage", fishing(WalkState.Swiping, 2.35f, swipedAt = 2f, caught = shoal[0]), stage)
            scene("pond_eat_$stage", fishing(WalkState.Eating, 3f, swipedAt = 2f, caught = shoal[0], carrying = Find.Feather), stage)
            val koi = fishing(WalkState.Choosing, 3.6f, swipedAt = 3f, caught = shoal[1], carrying = Find.Feather, offered = Find.Koi)
            scene("pond_koi_$stage", koi, stage)
        }
    }

    @Test fun `shadows show at every time of day`() {
        for (time in TimeOfDay.entries) scene("pond_shadow_$time", fishing(WalkState.Fishing, 2.7f), time = time)
    }

    @Test fun `a fish is carried without its bowl`() {
        for (fish in Find.entries.filter { it.fish }) {
            scene("pond_carry_$fish", walk(Position(240f, 130f), WalkState.GoingHome, Direction.WEST, fish))
        }
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun `fishing in landscape`() = scene("pond_landscape", fishing(WalkState.Fishing, 2.2f), layout = ParkLayout(800, 360, 1f), scale = 2)
}
