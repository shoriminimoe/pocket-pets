package com.pocketpets.app.ui

import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.TimeOfDay
import com.pocketpets.app.domain.behavior.Position
import com.pocketpets.app.domain.park.Distraction
import com.pocketpets.app.domain.park.Find
import com.pocketpets.app.domain.park.ParkMap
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
    ) = render(name) {
        ParkScene(layout, walk, stage, time, layout.viewFor(walk.at), signs, rememberAmbientFrame(), scale)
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
}
