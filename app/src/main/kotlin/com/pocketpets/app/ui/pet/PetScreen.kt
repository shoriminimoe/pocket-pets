package com.pocketpets.app.ui.pet

import androidx.compose.foundation.Canvas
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
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.pocketpets.app.R
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.Mood
import com.pocketpets.app.domain.Pet
import com.pocketpets.app.domain.behavior.CatBehavior
import com.pocketpets.app.domain.behavior.CatState
import com.pocketpets.app.domain.behavior.Position
import com.pocketpets.app.domain.speech.Phrase
import com.pocketpets.app.ui.inventory.DpRect
import com.pocketpets.app.ui.inventory.DragController
import com.pocketpets.app.ui.inventory.DropTarget
import com.pocketpets.app.ui.inventory.InventoryTray
import com.pocketpets.app.ui.inventory.Item
import com.pocketpets.app.ui.inventory.dropTargetAt
import com.pocketpets.app.ui.inventory.icon
import com.pocketpets.app.ui.pixel.PixelIconButton
import com.pocketpets.app.ui.pixel.PixelImage
import com.pocketpets.app.ui.pixel.artDp
import com.pocketpets.app.ui.pixel.drawArt
import com.pocketpets.app.ui.pixel.nineSlice
import com.pocketpets.app.ui.pixel.rememberArt
import com.pocketpets.app.ui.pixel.rememberPixelScale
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

/** How long the cat basks after being petted. */
private const val LOVED_MS = 2600L

@Composable
fun PetScreen(
    vm: PetViewModel,
    onOpenSettings: () -> Unit,
    onOpenSelector: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by vm.state.collectAsState()
    val pet = state.pet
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
        LaunchedEffect(layout) { vm.setHabitat(layout.catBounds, layout.anchors, layout.home) }

        var pettings by remember { mutableIntStateOf(0) }
        var loved by remember { mutableStateOf(false) }
        LaunchedEffect(pettings) {
            if (pettings == 0) return@LaunchedEffect
            loved = true
            delay(LOVED_MS)
            loved = false
        }

        val poops = remember(layout, pet?.id) { pet?.let { layout.poopSpots(it.id) }.orEmpty() }.take(pet?.poopCount ?: 0)
        Scene(state, layout, poops, dragController.inFlight?.item, loved, frame, scale)

        val behavior = state.behavior
        if (pet != null && behavior != null) {
            CatTouchTarget(pet, state.mood, behavior) {
                vm.onCatHeld()
                pettings++
            }
            CatSpeechBubble(state.activePhrase, vm::dismissPhrase, layout, behavior, scale)
        }

        Hud(state, frame, onOpenSettings, onOpenSelector)

        if (pet != null) {
            DraggableTray(
                layout = layout,
                poops = poops,
                controller = dragController,
                onDrop = { target ->
                    when (target) {
                        DropTarget.Bowl -> vm.onFoodDroppedOnBowl()
                        is DropTarget.Poop -> vm.onScoopDroppedOnPoop(target.index)
                        is DropTarget.Floor -> vm.onToyDropped(layout.playSpot(target.position))
                    }
                },
                modifier = Modifier.align(Alignment.BottomCenter).height(artDp(layout.trayHeight)),
            )
        }

        // The in-flight item, centred under the finger.
        dragController.inFlight?.let { drag ->
            val half = artDp(16)
            PixelImage(
                drag.item.icon,
                contentDescription = null,
                modifier = Modifier.offset(x = drag.position.x.dp - half, y = drag.position.y.dp - half),
            )
        }
    }
}

/** A sprite in the room; things with a higher [baseline] are nearer the viewer. */
private class SceneSprite(
    val baseline: Int,
    val draw: DrawScope.() -> Unit,
)

/** The room and everything in it, drawn on one canvas in depth order. */
@Composable
private fun Scene(
    state: PetUiState,
    layout: HabitatLayout,
    poops: List<ArtPoint>,
    dragging: Item?,
    loved: Boolean,
    frame: Int,
    scale: Int,
) {
    val room = rememberRoomArt(layout, state.timeOfDay)
    val bedBack = rememberArt(R.drawable.bed_back)
    val bedFront = rememberArt(R.drawable.bed_front)
    val poop = rememberArt(R.drawable.poop)
    val yarn = rememberArt(R.drawable.yarn)
    val shadow = rememberArt(if (state.stage == GrowthStage.BABY) R.drawable.shadow_small else R.drawable.shadow)
    val sparkle = rememberArt(R.drawable.fx_sparkle)

    val behavior = state.behavior
    val catState = behavior?.state ?: CatState.Idle
    // The world empties the bowl as the meal starts; show food until it ends.
    val foodInBowl = state.world.bowlFilled || catState == CatState.Eating
    val bowl = rememberArt(if (foodInBowl) R.drawable.bowl_full else R.drawable.bowl)
    val animation = CatAnimations.forState(catState, state.stage, state.mood, loved)
    val catSheet = rememberArt(animation.sheet.resId)
    val catFrame = rememberSpriteFrame(animation)
    val facing = CatAnimations.facingFor(catState, behavior?.facing ?: Direction.SOUTH)
    val particles =
        CatEffects.particles(catState, state.mood, state.stage, loved, frame).map { it to rememberArt(it.resId) }

    Canvas(Modifier.fillMaxSize()) {
        drawRoom(room, frame, scale)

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

        add(bedBack, layout.bed, layout.bed.y + 14)
        add(bedFront, layout.bed, layout.bed.y + 34)
        add(bowl, layout.bowl, layout.bowl.y + 19)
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
        if (state.pet != null && behavior != null) {
            val at = layout.art(behavior.position)
            sprites +=
                SceneSprite(at.y + HabitatLayout.FEET_Y) {
                    if (catState != CatState.Lying) drawArt(shadow, at.x + (HabitatLayout.CELL - shadow.width) / 2, at.y + 56, scale)
                    drawArt(
                        catSheet,
                        at.x,
                        at.y,
                        scale,
                        srcOffsetFor(catFrame, animation, facing),
                        IntSize(HabitatLayout.CELL, HabitatLayout.CELL),
                    )
                }
        }
        sprites.sortBy { it.baseline }
        sprites.forEach { it.draw(this) }

        drawRoomLight(room, frame, scale)

        // Feedback stays above the lighting so it reads at night too.
        if (behavior != null && state.pet != null) {
            val at = layout.art(behavior.position)
            for ((p, image) in particles) drawArt(image, at.x + p.x, at.y + p.y, scale, alpha = p.alpha)
        }
        for (spot in dropHints(dragging, layout, poops)) {
            repeat(3) { i ->
                val x = spot.x + listOf(-2, 22, 10)[i]
                val y = spot.y + listOf(2, 8, -5)[i]
                drawArt(sparkle, x, y, scale, IntOffset((frame / 2 + i) % 4 * 7, 0), IntSize(7, 7))
            }
        }
    }
}

/** Where to twinkle to show what the held item can be used on. */
private fun dropHints(
    dragging: Item?,
    layout: HabitatLayout,
    poops: List<ArtPoint>,
): List<ArtPoint> =
    when (dragging) {
        Item.Food -> listOf(layout.bowl)
        Item.Scoop -> poops
        Item.Toy, null -> emptyList()
    }

@Composable
private fun CatTouchTarget(
    pet: Pet,
    mood: Mood,
    behavior: CatBehavior,
    onHold: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val currentOnHold by rememberUpdatedState(onHold)
    Box(
        Modifier
            .offset(x = behavior.position.x.dp, y = behavior.position.y.dp)
            .size(artDp(HabitatLayout.CELL))
            .semantics {
                contentDescription = "${pet.name}, ${moodLabel(mood)}"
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
                )
            },
    )
}

/** Places the bubble over the cat's head, kept on screen, tail on the cat. */
@Composable
private fun CatSpeechBubble(
    phrase: Phrase?,
    onDismiss: () -> Unit,
    layout: HabitatLayout,
    behavior: CatBehavior,
    scale: Int,
) {
    val cat = layout.art(behavior.position)
    val catCentre = (cat.x + HabitatLayout.CELL / 2) * scale
    var tailX by remember { mutableIntStateOf(0) }
    SpeechBubble(
        phrase = phrase,
        onDismiss = onDismiss,
        tailX = { tailX },
        modifier =
            Modifier.layout { measurable, constraints ->
                val bubble = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                val margin = 4 * scale
                val maxX = (constraints.maxWidth - bubble.width - margin).coerceAtLeast(margin)
                val x = (catCentre - bubble.width / 2).coerceIn(margin, maxX)
                val y = (cat.y + CatEffects.headTop(layout.stage)) * scale - bubble.height
                tailX = (catCentre - x - 4 * scale).coerceIn(margin, (bubble.width - 13 * scale).coerceAtLeast(margin))
                layout(constraints.maxWidth, constraints.maxHeight) { bubble.place(x, y.coerceAtLeast(margin)) }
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

/** The tray plus the gesture that carries an item out of it. */
@Composable
private fun DraggableTray(
    layout: HabitatLayout,
    poops: List<ArtPoint>,
    controller: DragController,
    onDrop: (DropTarget) -> Unit,
    modifier: Modifier = Modifier,
) {
    val slotRects = remember { mutableStateMapOf<Item, DpRect>() }
    var trayOrigin by remember { mutableStateOf(Offset.Zero) }
    val haptics = LocalHapticFeedback.current
    // The gesture outlives recompositions, so read what may change through state.
    val currentLayout by rememberUpdatedState(layout)
    val currentPoops by rememberUpdatedState(poops)
    val currentOnDrop by rememberUpdatedState(onDrop)

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .onGloballyPositioned { trayOrigin = it.positionInRoot() }
                .pointerInput(Unit) {
                    fun toScreen(local: Offset) = Position((local.x + trayOrigin.x).toDp().value, (local.y + trayOrigin.y).toDp().value)

                    detectDragGesturesAfterLongPress(
                        onDragStart = { local ->
                            val start = toScreen(local)
                            slotRects.entries.firstOrNull { (_, rect) -> rect.contains(start) }?.let { (item, _) ->
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                controller.start(item, start)
                            }
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            controller.move(toScreen(change.position))
                        },
                        onDragEnd = {
                            controller.end()?.let { ended ->
                                dropTargetAt(
                                    position = ended.position,
                                    item = ended.item,
                                    bounds = currentLayout.floor,
                                    bowlRect = currentLayout.bowlTarget,
                                    poopRects = currentPoops.map(currentLayout::poopTarget),
                                )?.let(currentOnDrop)
                            }
                        },
                        onDragCancel = { controller.end() },
                    )
                },
    ) {
        InventoryTray(
            onSlotPositionChange = { item, leftDp, topDp, sizeDp ->
                slotRects[item] = DpRect(leftDp, topDp, leftDp + sizeDp, topDp + sizeDp)
            },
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
