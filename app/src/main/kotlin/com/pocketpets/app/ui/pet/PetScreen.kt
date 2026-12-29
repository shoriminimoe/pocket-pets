package com.pocketpets.app.ui.pet

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.pocketpets.app.R
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.Mood
import com.pocketpets.app.domain.Pet
import com.pocketpets.app.domain.behavior.CatBehavior
import com.pocketpets.app.domain.behavior.CatBehaviorRules
import com.pocketpets.app.domain.behavior.CatState
import com.pocketpets.app.domain.behavior.HideRules
import com.pocketpets.app.domain.behavior.HidingPlace
import com.pocketpets.app.domain.behavior.Position
import com.pocketpets.app.domain.behavior.Surprise
import com.pocketpets.app.domain.behavior.Waiting
import com.pocketpets.app.domain.park.Find
import com.pocketpets.app.domain.speech.Phrase
import com.pocketpets.app.sound.SoundCue
import com.pocketpets.app.sound.SoundPlayer
import com.pocketpets.app.ui.inventory.DpRect
import com.pocketpets.app.ui.inventory.DragController
import com.pocketpets.app.ui.inventory.DropTarget
import com.pocketpets.app.ui.inventory.InventoryTray
import com.pocketpets.app.ui.inventory.Item
import com.pocketpets.app.ui.inventory.dropTargetAt
import com.pocketpets.app.ui.inventory.icon
import com.pocketpets.app.ui.inventory.previewCenterFor
import com.pocketpets.app.ui.park.icon
import com.pocketpets.app.ui.pixel.PixelIconButton
import com.pocketpets.app.ui.pixel.PixelImage
import com.pocketpets.app.ui.pixel.artDp
import com.pocketpets.app.ui.pixel.clicking
import com.pocketpets.app.ui.pixel.drawArt
import com.pocketpets.app.ui.pixel.nineSlice
import com.pocketpets.app.ui.pixel.rememberArt
import com.pocketpets.app.ui.pixel.rememberPixelScale
import com.pocketpets.app.ui.shelf.Treasures
import com.pocketpets.app.ui.sprite.Direction
import com.pocketpets.app.ui.sprite.rememberSpriteFrame
import com.pocketpets.app.ui.sprite.srcOffsetFor
import com.pocketpets.app.ui.theme.Gold
import com.pocketpets.app.ui.theme.GoldLight
import com.pocketpets.app.ui.theme.InkSoft
import com.pocketpets.app.ui.theme.Orange
import com.pocketpets.app.ui.theme.OrangeLight
import com.pocketpets.app.ui.theme.Rose
import com.pocketpets.app.ui.theme.RoseLight
import com.pocketpets.app.ui.theme.Sky
import com.pocketpets.app.ui.theme.SkyLight
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow

/** How long the cat basks after being petted. */
private const val LOVED_MS = 2600L

/** How long a hiding place shakes after it is tapped. */
private const val SHAKE_MS = 400L

@Composable
fun PetScreen(
    vm: PetViewModel,
    onOpenSettings: () -> Unit,
    onOpenSelector: () -> Unit,
    modifier: Modifier = Modifier,
    sounds: SoundPlayer = SoundPlayer.Silent,
    treasures: Treasures = Treasures(),
    onOpenShelf: () -> Unit = {},
    onGoOut: () -> Unit = {},
) {
    val justFound by vm.justFound.collectAsStateWithLifecycle()
    val opened by vm.opened.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    PlaySounds(vm.sounds, sounds)
    LifecycleStartEffect(vm) {
        vm.onShown()
        onStopOrDispose {}
    }
    val pet = state.pet
    val shelf = remember(treasures, pet?.id) { treasures.shelfOf(pet?.id) }
    val frame = rememberAmbientFrame()
    val dragController = remember { DragController() }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val scale = rememberPixelScale()
        val density = LocalDensity.current
        val bottomInset = WindowInsets.safeDrawing.getBottom(density) / scale
        val layout =
            remember(constraints, scale, density, bottomInset, state.stage) {
                HabitatLayout(
                    // Round up so the art always reaches the screen edge.
                    width = (constraints.maxWidth + scale - 1) / scale,
                    height = (constraints.maxHeight + scale - 1) / scale,
                    dpPerArt = scale / density.density,
                    stage = state.stage,
                    bottomInset = bottomInset,
                )
            }
        LaunchedEffect(layout) {
            vm.setHabitat(layout.catBounds, layout.anchors, layout.bowlBounds, layout.defaultBowlPosition, layout.home, layout.hunter)
        }
        val bowl = state.world.bowlPosition?.let(layout::art) ?: layout.defaultBowl

        var pettings by remember { mutableIntStateOf(0) }
        var loved by remember { mutableStateOf(false) }
        LaunchedEffect(pettings) {
            if (pettings == 0) return@LaunchedEffect
            loved = true
            delay(LOVED_MS)
            loved = false
        }

        val poops = remember(layout, pet?.id) { pet?.let { layout.poopSpots(it.id) }.orEmpty() }.take(pet?.poopCount ?: 0)

        // The place that was just tapped, for as long as it shakes.
        var shaking by remember { mutableStateOf<HidingPlace?>(null) }
        var taps by remember { mutableIntStateOf(0) }
        LaunchedEffect(taps) {
            delay(SHAKE_MS)
            shaking = null
        }
        val onHidingPlaceTapped = { place: HidingPlace ->
            val cat = vm.behaviorFlow.value
            if (cat.hide == null || HideRules.canLook(cat)) {
                shaking = place
                taps++
            }
            vm.onHidingPlaceTapped(place)
        }
        // A lead that was tapped in vain sways instead.
        var leadSways by remember { mutableStateOf(false) }
        var tugs by remember { mutableIntStateOf(0) }
        LaunchedEffect(tugs) {
            delay(SHAKE_MS)
            leadSways = false
        }
        Scene(state, layout, bowl, poops, dragController.inFlight?.item, loved, shaking, frame, scale, shelf, justFound, leadSways, opened)

        val behavior = state.behavior
        if (pet != null && behavior != null) {
            // In their own box so zIndex only orders these against each other.
            Box(Modifier.fillMaxSize()) {
                WallTarget(layout.shelfTarget, shelfLabel(shelf), onClickLabel = "Open the cabinet", onClick = clicking(onOpenShelf))
                WallTarget(layout.leadTarget, "Lead", onClickLabel = "Go for a walk") {
                    if (vm.onLeadTapped()) {
                        onGoOut()
                    } else {
                        leadSways = true
                        tugs++
                    }
                }
                val surprise = state.world.surprise?.kind
                HidingTargets(layout, isPlaying = behavior.hide != null, closed = surprise?.place, onTap = onHidingPlaceTapped)
                if (surprise != null && behavior.hide == null) {
                    SurpriseTarget(surprise, pet.name, layout, bowl) {
                        if (surprise == Surprise.Curtain) {
                            shaking = surprise.place
                            taps++
                        }
                        vm.onSurpriseTapped()
                    }
                }
                opened?.let { OpenedGift(it, layout, bowl) }
                if (behavior.state.canBeTouched) {
                    CatTouchTarget(
                        pet = pet,
                        mood = state.mood,
                        layout = layout,
                        behavior = behavior,
                        onHold = {
                            vm.onCatHeld()
                            if (!vm.isPlaying) pettings++
                        },
                        // The cat's touch area is bigger than the cat, and shouldn't get in the way of what is behind it.
                        onTap = { at ->
                            val beside = layout.hidingPlaceBeside(vm.behaviorFlow.value.position, at)
                            if (beside == null) vm.talk() else onHidingPlaceTapped(beside)
                        },
                        onTalk = vm::talk,
                    )
                }
                if (surprise != Surprise.Bowl) {
                    BowlTouchTarget(
                        layout = layout,
                        bowl = bowl,
                        onDrag = { dx, dy ->
                            val from = vm.world.value.bowlPosition ?: layout.defaultBowlPosition
                            vm.onBowlMoved(Position(from.x + dx, from.y + dy))
                        },
                        onDragEnd = vm::onBowlDragEnded,
                    )
                }
            }
            Eyelids(shut = behavior.state == CatState.Counting, layout, scale)
            CatSpeechBubble(state.activePhrase, vm::dismissPhrase, layout.art(behavior.position), state.stage, scale)
            BuzzWhenCaught(behavior.state)
        }

        Hud(state, frame, onOpenSettings, onOpenSelector)

        val haptics = LocalHapticFeedback.current
        if (pet != null) {
            DraggableTray(
                layout = layout,
                bowl = bowl,
                cat = behavior?.position,
                poops = poops,
                controller = dragController,
                onDrop = { target ->
                    // Lighter than picking it up. Yarn on the floor hasn't done anything yet.
                    if (target !is DropTarget.Floor) haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                    when (target) {
                        DropTarget.Bowl -> {
                            vm.onFoodDroppedOnBowl()
                        }

                        is DropTarget.Poop -> {
                            vm.onScoopDroppedOnPoop(target.index)
                        }

                        is DropTarget.Floor -> {
                            vm.onToyDropped(layout.playSpot(target.position))
                        }

                        DropTarget.Cat -> {
                            vm.onBrushDroppedOnCat()
                            pettings++
                        }
                    }
                },
                onPickUp = vm::onItemPickedUp,
                onMousePickUp = { vm.onMousePickedUp(rodTipFor(it)) },
                onMouseMove = { vm.onMouseMoved(rodTipFor(it)) },
                onMouseRelease = vm::onMouseReleased,
                modifier = Modifier.align(Alignment.BottomCenter).height(artDp(layout.trayHeight)),
            )
        }

        // The in-flight item, lifted above the finger so it stays visible.
        dragController.inFlight?.takeIf { it.item != Item.Mouse }?.let { drag ->
            val half = artDp(16)
            PixelImage(
                drag.item.icon,
                contentDescription = null,
                modifier = Modifier.offset(x = drag.position.x.dp - half, y = drag.position.y.dp - half),
            )
        }
        behavior?.lure?.let { MouseInHand(it, layout.dpPerArt) }
    }
}

/** Plays [cues] as long as the app is on screen. */
@Composable
internal fun PlaySounds(
    cues: Flow<SoundCue>,
    player: SoundPlayer,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(cues, player, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { cues.collect(player::play) }
    }
}

/** The player feels the cat grab the mouse, or jump out of its hiding place or the curtain. */
@Composable
private fun BuzzWhenCaught(state: CatState) {
    val haptics = LocalHapticFeedback.current
    val caught = state == CatState.Caught || state == CatState.Found || state == CatState.TumbledOut
    LaunchedEffect(caught) {
        if (caught) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }
}

/** A sprite in the room; things with a higher [baseline] are nearer the viewer. */
private class SceneSprite(
    val baseline: Int,
    val draw: DrawScope.() -> Unit,
)

/** Where to draw the cat: over [CatBehavior.position], as high as it has leapt. */
private val CatBehavior.liftedPosition get() = Position(position.x, position.y - lift)

/** The room and everything in it, drawn on one canvas in depth order. */
@Composable
private fun Scene(
    state: PetUiState,
    layout: HabitatLayout,
    bowlAt: ArtPoint,
    poops: List<ArtPoint>,
    dragging: Item?,
    loved: Boolean,
    shaking: HidingPlace?,
    frame: Int,
    scale: Int,
    shelf: List<Find?>,
    justFound: Find?,
    leadSways: Boolean,
    opened: Waiting?,
) {
    val finds = shelf.map { find -> find?.let { rememberArt(it.icon) } }
    val lead = rememberArt(R.drawable.lead)
    val room = rememberRoomArt(layout, state.timeOfDay)
    val bedBack = rememberArt(R.drawable.bed_back)
    val bedFront = rememberArt(R.drawable.bed_front)
    val furniture =
        listOf(
            Triple(rememberArt(R.drawable.curtain_left), layout.leftCurtain, HidingPlace.LeftCurtain),
            Triple(rememberArt(R.drawable.curtain_right), layout.rightCurtain, HidingPlace.RightCurtain),
            Triple(rememberArt(R.drawable.plant), layout.plant, HidingPlace.Plant),
            Triple(rememberArt(R.drawable.cat_tree), layout.catTree, HidingPlace.Cubby),
        )
    val poop = rememberArt(R.drawable.poop)
    val yarn = rememberArt(R.drawable.yarn)
    val shadow = rememberArt(if (state.stage == GrowthStage.BABY) R.drawable.shadow_small else R.drawable.shadow)
    val sparkle = rememberArt(R.drawable.fx_sparkle)

    val behavior = state.behavior
    val catState = behavior?.state ?: CatState.Idle
    // The world empties the bowl as the meal starts; show food until it ends.
    val foodInBowl = state.world.bowlFilled || catState == CatState.Eating
    val bowl = rememberArt(if (foodInBowl) R.drawable.bowl_full else R.drawable.bowl)
    val catFacing = behavior?.facing ?: Direction.SOUTH
    val moving = behavior != null && (behavior.position != behavior.target || behavior.hide?.behind == true)
    val trotting = CatBehaviorRules.isEager(state.mood, state.world)
    val animation = CatAnimations.forState(catState, state.stage, state.coat, state.mood, loved, catFacing, moving, trotting)
    val catSheet = rememberArt(animation.sheet.resId)
    val catFrame = rememberSpriteFrame(animation)
    val facing = CatAnimations.facingFor(catState, catFacing)
    val particles =
        CatEffects.particles(catState, state.mood, state.stage, loved, frame).map { it to rememberArt(it.resId) }
    val tell = rememberTell(behavior?.hide, state.stage, state.coat)
    val surprise = state.world.surprise
    val fallenPlant = rememberArt(R.drawable.plant_fallen)
    val tangled = rememberArt(R.drawable.curtain_tangled)
    val tail = rememberArt(tellFor(HidingPlace.Plant, state.stage, state.coat).sheet.resId)
    val leaf = rememberArt(R.drawable.gift)
    val underLeaf = rememberArt(opened?.gift?.icon ?: R.drawable.sock)
    val openedAt = remember(opened) { frame }
    val isInBowl = catState == CatState.InBowl || catState == CatState.Woken

    Canvas(Modifier.fillMaxSize()) {
        drawRoom(room, frame, scale)
        drawArt(lead, layout.lead.x + if (leadSways) frame % 2 * 2 - 1 else 0, layout.lead.y, scale)
        for ((find, at) in finds.zip(layout.shelfPlaces)) if (find != null) drawArt(find, at.x, at.y, scale)

        val sprites = mutableListOf<SceneSprite>()

        fun add(
            image: ImageBitmap,
            at: ArtPoint,
            baseline: Int,
            srcOffset: IntOffset = IntOffset.Zero,
            srcSize: IntSize = IntSize(image.width, image.height),
        ) {
            sprites += SceneSprite(baseline) { drawArt(image, at.x, at.y, scale, srcOffset, srcSize) }
        }

        for ((image, at, place) in furniture) {
            if (place == surprise?.kind?.place) continue
            val shake = if (place == shaking) frame % 2 * 2 - 1 else 0
            val shaken = ArtPoint(at.x + shake, at.y)
            val isCurtain = place == HidingPlace.LeftCurtain || place == HidingPlace.RightCurtain
            if (isCurtain && place == tell?.place) {
                // Only the lower half stirs.
                val still = image.height / 2
                add(image, shaken, layout.hidingBaseline(place), srcSize = IntSize(image.width, still))
                add(
                    image,
                    ArtPoint(shaken.x + frame / 2 % 2, shaken.y + still),
                    layout.hidingBaseline(place),
                    IntOffset(0, still),
                    IntSize(image.width, image.height - still),
                )
            } else {
                add(image, shaken, layout.hidingBaseline(place))
            }
        }
        if (tell != null && tell.place != HidingPlace.Cubby) {
            val justBehind = layout.hidingBaseline(tell.place) - 1
            add(tell.image, tellAt(layout, tell.place), justBehind, tell.srcOffset, IntSize(TELL_SIZE, TELL_SIZE))
        }
        when (surprise?.kind) {
            Surprise.Gift -> {
                val at = layout.giftAt(bowlAt)
                add(leaf, at, at.y + HabitatLayout.GIFT_HEIGHT)
            }

            Surprise.Plant -> {
                add(fallenPlant, layout.fallenPlant, layout.hidingBaseline(HidingPlace.Plant))
            }

            Surprise.Curtain -> {
                val isShaking = shaking == HidingPlace.LeftCurtain
                val size = IntSize(TANGLED_WIDTH, TANGLED_HEIGHT)
                val cell = tangledCell(surprise.taps, isShaking, frame)
                val baseline = layout.hidingBaseline(HidingPlace.LeftCurtain)
                val flick = if (isShaking) frame % 2 else frame / 6 % 2
                add(tail, layout.tangledTail, baseline - 1, IntOffset((2 + flick) * TELL_SIZE, 0), IntSize(TELL_SIZE, TELL_SIZE))
                add(tangled, layout.tangledCurtain, baseline, IntOffset(cell * TANGLED_WIDTH, 0), size)
            }

            Surprise.Bowl, null -> {}
        }
        add(bedBack, layout.bed, layout.bed.y + 14)
        add(bedFront, layout.bed, layout.bed.y + 34)
        if (!isInBowl) add(bowl, bowlAt, bowlAt.y + HabitatLayout.BOWL_BASELINE)
        poops.forEachIndexed { i, spot ->
            val step = (frame / 3 + i) % 4
            add(poop, spot, spot.y + 21, IntOffset(step * HabitatLayout.POOP_WIDTH, 0), IntSize(HabitatLayout.POOP_WIDTH, 22))
        }
        state.world.toy?.let { toy ->
            val at = layout.toyAt(toy)
            val roll = if (catState == CatState.Playing) frame / 2 % 4 else 0
            val size = HabitatLayout.YARN_SIZE
            add(yarn, at, at.y + size, IntOffset(roll * size, 0), IntSize(size, size))
        }
        if (state.pet != null && behavior != null && isInBowl) {
            // The bowl is part of the drawing.
            val cell = IntSize(HabitatLayout.CELL, HabitatLayout.CELL)
            val asleep = srcOffsetFor(catFrame, animation, facing)
            add(catSheet, layout.catInBowl(bowlAt), bowlAt.y + HabitatLayout.BOWL_BASELINE, asleep, cell)
        } else if (state.pet != null && behavior != null && catState != CatState.Hidden && catState != CatState.Tangled) {
            // A leaping cat rises off the floor, but keeps its shadow and its place in the depth order there.
            val at = layout.art(behavior.position)
            val inAir = layout.art(behavior.liftedPosition)
            val feet = at.y + HabitatLayout.FEET_Y
            val behind = behavior.hide?.takeIf { it.behind }?.let { layout.hidingBaseline(it.place) - 1 }
            sprites +=
                SceneSprite(minOf(feet, behind ?: feet)) {
                    if (catState != CatState.Lying && behind == null) {
                        drawArt(shadow, at.x + (HabitatLayout.CELL - shadow.width) / 2, at.y + 56, scale)
                    }
                    drawArt(
                        catSheet,
                        inAir.x,
                        inAir.y,
                        scale,
                        srcOffsetFor(catFrame, animation, facing),
                        IntSize(HabitatLayout.CELL, HabitatLayout.CELL),
                    )
                }
        }
        sprites.sortBy { it.baseline }
        sprites.forEach { it.draw(this) }

        drawRoomLight(room, frame, scale)

        // Eyes shine in the dark.
        if (tell?.place == HidingPlace.Cubby) {
            val at = tellAt(layout, tell.place)
            drawArt(tell.image, at.x, at.y, scale, tell.srcOffset, IntSize(TELL_SIZE, TELL_SIZE))
        }

        // Feedback stays above the lighting so it reads at night too.
        if (behavior != null && state.pet != null) {
            val at = if (isInBowl) layout.catInBowl(bowlAt) else layout.art(behavior.liftedPosition)
            for ((p, image) in particles) drawArt(image, at.x + p.x, at.y + p.y, scale, alpha = p.alpha)
        }
        if (opened != null) {
            val at = layout.giftAt(bowlAt)
            val age = frame - openedAt
            drawArt(underLeaf, at.x + 10, at.y + 6 - minOf(age * 2, 8), scale)
            val flying = leafAfter(age)
            if (flying.alpha > 0f) drawArt(leaf, at.x + flying.x, at.y + flying.y, scale, alpha = flying.alpha)
        }
        val hints =
            dropHints(dragging, bowlAt, poops, behavior?.let { layout.art(it.position) }, state.stage) +
                listOfNotNull(
                    hidingHint(layout, frame / AMBIENT_FPS).takeIf {
                        behavior?.hide == null && dragging == null &&
                            surprise == null
                    },
                )
        val newFind = shelf.indexOf(justFound).takeIf { justFound != null }?.let(layout.shelfPlaces::getOrNull)
        for (spot in hints + listOfNotNull(newFind?.let { ArtPoint(it.x - 4, it.y + 2) })) {
            repeat(3) { i ->
                val x = spot.x + listOf(-2, 22, 10)[i]
                val y = spot.y + listOf(2, 8, -5)[i]
                drawArt(sparkle, x, y, scale, IntOffset((frame / 2 + i) % 4 * 7, 0), IntSize(7, 7))
            }
        }
    }
}

private fun shelfLabel(shelf: List<Find?>): String =
    when (val count = shelf.count { it != null }) {
        0 -> "Empty shelf"
        1 -> "Shelf, 1 find"
        else -> "Shelf, $count finds"
    }

/** Something on the wall to tap. */
@Composable
private fun WallTarget(
    target: DpRect,
    label: String,
    onClickLabel: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .offset { IntOffset(target.left.dp.roundToPx(), target.top.dp.roundToPx()) }
            .size((target.right - target.left).dp, (target.bottom - target.top).dp)
            .semantics { contentDescription = label }
            .clickable(interactionSource = null, indication = null, onClickLabel = onClickLabel, onClick = onClick),
    )
}

/** Where to twinkle to show what the held item can be used on. */
private fun dropHints(
    dragging: Item?,
    bowl: ArtPoint,
    poops: List<ArtPoint>,
    cat: ArtPoint?,
    stage: GrowthStage,
): List<ArtPoint> =
    when (dragging) {
        Item.Food -> listOf(bowl)
        Item.Scoop -> poops
        Item.Brush -> listOfNotNull(cat?.let { ArtPoint(it.x + 20, it.y + CatEffects.headTop(stage)) })
        Item.Toy, Item.Mouse, null -> emptyList()
    }

@Composable
private fun CatTouchTarget(
    pet: Pet,
    mood: Mood,
    layout: HabitatLayout,
    behavior: CatBehavior,
    onHold: () -> Unit,
    onTap: (at: Position) -> Unit,
    onTalk: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val currentOnHold by rememberUpdatedState(onHold)
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnTalk by rememberUpdatedState(onTalk)
    val currentPosition by rememberUpdatedState(behavior.position)
    Box(
        Modifier
            .zIndex((layout.art(behavior.position).y + HabitatLayout.FEET_Y).toFloat())
            .offset {
                IntOffset(
                    behavior.position.x.dp
                        .roundToPx(),
                    behavior.position.y.dp
                        .roundToPx(),
                )
            }.size(artDp(HabitatLayout.CELL))
            .semantics {
                contentDescription = "${pet.name}, ${moodLabel(mood)}"
                onClick(label = "Talk") {
                    currentOnTalk()
                    true
                }
                onLongClick(label = "Pet") {
                    currentOnHold()
                    true
                }
            }.pointerInput(Unit) {
                detectTapGestures(
                    onLongPress = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentOnHold()
                    },
                    onTap = { currentOnTap(Position(currentPosition.x + it.x.toDp().value, currentPosition.y + it.y.toDp().value)) },
                )
            },
    )
}

/** Hold and drag to move the bowl. [onDrag] gets the movement in dp. */
@Composable
private fun BowlTouchTarget(
    layout: HabitatLayout,
    bowl: ArtPoint,
    onDrag: (dx: Float, dy: Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val rect = layout.bowlRect(bowl)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    Box(
        Modifier
            .zIndex((bowl.y + HabitatLayout.BOWL_BASELINE).toFloat())
            .offset { IntOffset(rect.left.dp.roundToPx(), rect.top.dp.roundToPx()) }
            .size(artDp(HabitatLayout.BOWL_WIDTH), artDp(HabitatLayout.BOWL_HEIGHT))
            .semantics { contentDescription = "Food bowl" }
            .pointerInput(Unit) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
                    onDrag = { change, amount ->
                        change.consume()
                        currentOnDrag(amount.x.toDp().value, amount.y.toDp().value)
                    },
                    onDragEnd = { currentOnDragEnd() },
                    onDragCancel = { currentOnDragEnd() },
                )
            },
    )
}

@Composable
private fun Hud(
    state: PetUiState,
    frame: Int,
    onOpenSettings: () -> Unit,
    onOpenSelector: () -> Unit,
) {
    val pet = state.pet
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(horizontal = artDp(3), vertical = artDp(2))
                .nineSlice(R.drawable.ui_panel)
                // Touches stop here: the shelf may be behind it.
                .pointerInput(Unit) {}
                .padding(artDp(7)),
        verticalArrangement = Arrangement.spacedBy(artDp(3)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelIconButton(R.drawable.ic_menu, contentDescription = "Switch pet", onClick = onOpenSelector)
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    pet?.name ?: "—",
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (pet != null) {
                    Text(
                        "${stageLabel(state.stage)} · ${moodLabel(state.mood)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = InkSoft,
                        maxLines = 1,
                    )
                }
            }
            PixelIconButton(R.drawable.ic_settings, contentDescription = "Settings", onClick = onOpenSettings)
        }
        if (pet != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(artDp(3))) {
                val each = Modifier.weight(1f)
                StatMeter(R.drawable.ic_hunger, "Food", pet.stats.hunger, Orange, OrangeLight, frame, each)
                StatMeter(R.drawable.ic_clean, "Cleanliness", pet.stats.cleanliness, Sky, SkyLight, frame, each)
                StatMeter(R.drawable.ic_happy, "Happiness", pet.stats.happiness, Rose, RoseLight, frame, each)
                StatMeter(R.drawable.ic_energy, "Energy", pet.stats.energy, Gold, GoldLight, frame, each)
            }
        }
    }
}

/**
 * The tray plus the gesture that carries an item out of it. The mouse isn't
 * dropped anywhere: the screen follows the finger, in dp, for as long as it is held.
 */
@Composable
private fun DraggableTray(
    layout: HabitatLayout,
    bowl: ArtPoint,
    cat: Position?,
    poops: List<ArtPoint>,
    controller: DragController,
    onDrop: (DropTarget) -> Unit,
    onPickUp: () -> Unit,
    onMousePickUp: (finger: Position) -> Unit,
    onMouseMove: (finger: Position) -> Unit,
    onMouseRelease: (cancelled: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val slotRects = remember { mutableStateMapOf<Item, DpRect>() }
    var trayOrigin by remember { mutableStateOf(Offset.Zero) }
    val haptics = LocalHapticFeedback.current
    // The gesture outlives recompositions, so read what may change through state.
    val currentLayout by rememberUpdatedState(layout)
    val currentBowl by rememberUpdatedState(bowl)
    val currentCat by rememberUpdatedState(cat)
    val currentPoops by rememberUpdatedState(poops)
    val currentOnDrop by rememberUpdatedState(onDrop)
    val currentOnPickUp by rememberUpdatedState(onPickUp)
    val currentOnMousePickUp by rememberUpdatedState(onMousePickUp)
    val currentOnMouseMove by rememberUpdatedState(onMouseMove)
    val currentOnMouseRelease by rememberUpdatedState(onMouseRelease)

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .onGloballyPositioned { trayOrigin = it.positionInRoot() }
                .pointerInput(Unit) {
                    fun toScreen(local: Offset) = Position((local.x + trayOrigin.x).toDp().value, (local.y + trayOrigin.y).toDp().value)

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val start = toScreen(down.position)
                        val item =
                            slotRects.entries.firstOrNull { (_, rect) -> rect.contains(start) }?.key
                                ?: return@awaitEachGesture
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        controller.start(item, previewCenterFor(start))
                        if (item == Item.Mouse) currentOnMousePickUp(start) else currentOnPickUp()
                        down.consume()

                        var released = false
                        try {
                            while (!released) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                // Compose reports a cancelled touch as a lifted finger that is already consumed.
                                if (!change.pressed && change.isConsumed) break
                                val finger = toScreen(change.position)
                                controller.move(previewCenterFor(finger))
                                if (item == Item.Mouse) currentOnMouseMove(finger)
                                change.consume()
                                released = !change.pressed
                            }
                        } finally {
                            // Also reached when the gesture is cancelled, so nothing is left in mid-air.
                            val ended = controller.end()
                            if (item == Item.Mouse) currentOnMouseRelease(!released)
                            if (released && ended != null) {
                                val room = currentLayout
                                dropTargetAt(
                                    position = ended.position,
                                    item = ended.item,
                                    playAreaRect = room.floor,
                                    bowlRect = room.bowlRect(currentBowl),
                                    poopRects = currentPoops.map(room::poopTarget),
                                    catRect = currentCat?.let(room::catRect) ?: DpRect(0f, 0f, -1f, -1f),
                                )?.let(currentOnDrop)
                            }
                        }
                    }
                },
    ) {
        InventoryTray(
            onSlotPositionChange = { item, rect -> slotRects[item] = rect },
            modifier = Modifier.fillMaxSize(),
            inHand = controller.inFlight?.item,
        )
    }
}

fun stageLabel(stage: GrowthStage): String =
    when (stage) {
        GrowthStage.BABY -> "Baby"
        GrowthStage.JUVENILE -> "Juvenile"
        GrowthStage.ADULT -> "Adult"
    }

private fun moodLabel(mood: Mood): String =
    when (mood) {
        Mood.IDLE -> "content"
        Mood.HAPPY -> "happy"
        Mood.HUNGRY -> "hungry"
        Mood.GROSSED_OUT -> "grossed out"
        Mood.SAD -> "sad"
        Mood.SLEEPY -> "sleepy"
    }
