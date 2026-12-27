package com.pocketpets.app.ui.park

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.pocketpets.app.R
import com.pocketpets.app.domain.park.Find
import com.pocketpets.app.domain.park.FishRules
import com.pocketpets.app.domain.park.Fishing
import com.pocketpets.app.domain.park.Spot
import com.pocketpets.app.domain.park.Walk
import com.pocketpets.app.domain.park.WalkResult
import com.pocketpets.app.domain.park.WalkRules
import com.pocketpets.app.domain.park.WalkState
import com.pocketpets.app.sound.SoundPlayer
import com.pocketpets.app.ui.inventory.DpRect
import com.pocketpets.app.ui.pet.ArtPoint
import com.pocketpets.app.ui.pet.CatSpeechBubble
import com.pocketpets.app.ui.pet.PlaySounds
import com.pocketpets.app.ui.pet.rememberAmbientFrame
import com.pocketpets.app.ui.pixel.PixelButton
import com.pocketpets.app.ui.pixel.PixelIconButton
import com.pocketpets.app.ui.pixel.PixelImage
import com.pocketpets.app.ui.pixel.artDp
import com.pocketpets.app.ui.pixel.nineSlice
import com.pocketpets.app.ui.pixel.rememberPixelScale
import com.pocketpets.app.ui.theme.Ink
import com.pocketpets.app.ui.theme.InkSoft
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** How long the view takes to get back to the cat after looking around. */
private const val LOOK_BACK_MS = 400

/** For how long the card for a fish ignores taps meant for the pond. */
private const val HASTY_MS = 400L

@Composable
fun ParkScreen(
    vm: ParkViewModel,
    onHome: (WalkResult?) -> Unit,
    modifier: Modifier = Modifier,
    sounds: SoundPlayer = SoundPlayer.Silent,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    PlaySounds(vm.sounds, sounds)
    BackHandler(onBack = vm::onBack)
    val goHome by rememberUpdatedState(onHome)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(vm, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { vm.home.collect { goHome(it) } }
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val walk = state.walk ?: return@BoxWithConstraints
        val scale = rememberPixelScale()
        val density = LocalDensity.current
        val bottomInset = WindowInsets.safeDrawing.getBottom(density) / scale
        val layout =
            remember(constraints, scale, density, bottomInset) {
                ParkLayout(
                    // Round up so the art always reaches the screen edge.
                    width = (constraints.maxWidth + scale - 1) / scale,
                    height = (constraints.maxHeight + scale - 1) / scale,
                    dpPerArt = scale / density.density,
                    bottomInset = bottomInset,
                )
            }

        // How far the player looks ahead of the cat, or behind it, until it walks on.
        var look by remember(layout) { mutableIntStateOf(0) }
        val isWalking = walk.way.isNotEmpty()
        // A cat that is at the pond already doesn't have to walk there for another go.
        val needsTheView = isWalking || walk.fishing != null
        LaunchedEffect(needsTheView, layout) {
            if (needsTheView) animate(look.toFloat(), 0f, animationSpec = tween(LOOK_BACK_MS)) { value, _ -> look = value.roundToInt() }
        }
        val view = layout.viewFor(walk.at, look)
        ParkScene(layout, walk, state.stage, state.coat, state.timeOfDay, view, state.signs, rememberAmbientFrame(), scale)

        val isChoosing = walk.state == WalkState.Choosing
        if (walk.state == WalkState.Fishing) {
            FishingWater(walk.fishing, state.pet?.name ?: "the cat", vm::swipe)
        } else if (!isChoosing) {
            val at by rememberUpdatedState(walk.at)
            val lookAround =
                Modifier.pointerInput(layout, isWalking) {
                    if (isWalking) return@pointerInput
                    var dragged = 0f
                    detectHorizontalDragGestures { change, dx ->
                        change.consume()
                        dragged -= dx
                        val art = (dragged / scale).toInt()
                        dragged -= art * scale
                        look = layout.lookFor(at, layout.viewFor(at, look + art))
                    }
                }
            Places(vm, layout, walk, state.signs, view, scale, Modifier.then(lookAround))
        }
        val cell = layout.cell(walk.at)
        CatSpeechBubble(state.phrase, vm::dismissPhrase, ArtPoint(cell.x - view, cell.y), state.stage, scale)
        BuzzWhenFound(walk.state)

        val has = walk.carrying
        val offered = walk.offered
        val name = state.pet?.name ?: "The cat"
        if (isChoosing && offered != null) {
            if (walk.fishing != null) {
                TakeOrEat(name, offered, has, offered in state.owned, vm::choose)
            } else if (has != null) {
                KeepOrSwap(name, has, offered, state.owned, vm::choose)
            }
        }

        ParkHud(walk.searchesLeft, vm::goHome)
    }
}

/** Everything that can be tapped. Places that are out of view can be reached as actions of the park itself. */
@Composable
private fun Places(
    vm: ParkViewModel,
    layout: ParkLayout,
    walk: Walk,
    signs: Set<Spot>,
    view: Int,
    scale: Int,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier.fillMaxSize().semantics {
            contentDescription = "The park"
            customActions =
                Spot.entries.filter { it !in walk.searched }.map { spot ->
                    CustomAccessibilityAction(if (spot == Spot.Pond) "Fish in the pond" else "Search: ${spot.label.lowercase()}") {
                        vm.point(spot)
                        true
                    }
                }
        },
    ) {
        for ((spot, target) in layout.targets) {
            val isSearched = spot in walk.searched
            val label =
                when {
                    isSearched -> "${spot.label}, searched"
                    spot in signs -> "${spot.label}, rustling"
                    else -> spot.label
                }
            Place(target, label, if (spot == Spot.Pond) "Fish" else "Search", view * scale, isEnabled = !isSearched) { vm.point(spot) }
        }
        Place(layout.gateTarget, "Gate", "Go home", view * scale, onClick = vm::goHome)
    }
}

@Composable
private fun Place(
    target: DpRect,
    label: String,
    onClickLabel: String,
    viewPx: Int,
    isEnabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .offset { IntOffset(target.left.dp.roundToPx() - viewPx, target.top.dp.roundToPx()) }
            .size((target.right - target.left).dp, (target.bottom - target.top).dp)
            .semantics { contentDescription = label }
            .clickable(
                interactionSource = null,
                indication = null,
                enabled = isEnabled,
                onClickLabel = onClickLabel,
                onClick = onClick,
            ),
    )
}

/** A paw print for each place the cat can still search, and the way home. */
@Composable
private fun ParkHud(
    searchesLeft: Int,
    onGoHome: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = artDp(3), vertical = artDp(2)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .nineSlice(R.drawable.ui_panel)
                .pointerInput(Unit) {}
                .padding(artDp(6))
                .semantics(mergeDescendants = true) {
                    contentDescription = if (searchesLeft == 1) "1 search left" else "$searchesLeft searches left"
                },
            horizontalArrangement = Arrangement.spacedBy(artDp(3)),
        ) {
            repeat(WalkRules.SEARCHES) { i ->
                PixelImage(if (i < searchesLeft) R.drawable.ic_paw else R.drawable.ic_paw_used, contentDescription = null)
            }
        }
        Spacer(Modifier.weight(1f))
        PixelIconButton(R.drawable.ic_home, contentDescription = "Go home", onClick = onGoHome)
    }
}

/** The cat has one mouth. Nothing else can be tapped until the player has chosen. */
@Composable
private fun KeepOrSwap(
    name: String,
    has: Find,
    offered: Find,
    owned: Set<Find>,
    onChoose: (swap: Boolean) -> Unit,
) {
    Card("$name can only carry one") {
        Choice(offered, "Swap for ${offered.withThe}", offered in owned) { onChoose(true) }
        Choice(has, "Keep ${has.withThe}", has in owned) { onChoose(false) }
    }
}

/** A special fish: one for the shelf, or for the cat. */
@Composable
private fun TakeOrEat(
    name: String,
    fish: Find,
    has: Find?,
    isOwned: Boolean,
    onChoose: (swap: Boolean) -> Unit,
) {
    // The card comes up right after a tap, and the next one may be on its way.
    var isHasty by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(HASTY_MS)
        isHasty = false
    }
    Card("$name caught a ${fish.label}!") {
        Row(horizontalArrangement = Arrangement.spacedBy(artDp(5)), verticalAlignment = Alignment.CenterVertically) {
            FindSlot(fish)
            Column {
                Ownership(isOwned)
                if (has != null) Text("Taking it home leaves ${has.withThe} behind.", style = MaterialTheme.typography.bodyMedium)
            }
        }
        PixelButton("Take ${fish.withThe} home", onClick = { if (!isHasty) onChoose(true) }, modifier = Modifier.fillMaxWidth())
        PixelButton("Eat ${fish.withThe}", onClick = { if (!isHasty) onChoose(false) }, modifier = Modifier.fillMaxWidth())
    }
}

/** In the middle of a darker park, which can't be tapped. */
@Composable
private fun Card(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        Modifier.fillMaxSize().background(Ink.copy(alpha = 0.45f)).pointerInput(Unit) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = artDp(6))
                .widthIn(max = 420.dp)
                .nineSlice(R.drawable.ui_panel)
                .padding(artDp(9)),
            verticalArrangement = Arrangement.spacedBy(artDp(5)),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun Choice(
    find: Find,
    label: String,
    isOwned: Boolean,
    onClick: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(artDp(5)), verticalAlignment = Alignment.CenterVertically) {
        FindSlot(find)
        Column(Modifier.weight(1f)) {
            Ownership(isOwned)
            PixelButton(label, onClick = onClick, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun FindSlot(find: Find) {
    Box(Modifier.size(maxOf(artDp(24), 48.dp)).nineSlice(R.drawable.ui_slot), contentAlignment = Alignment.Center) {
        PixelImage(find.icon, contentDescription = null)
    }
}

@Composable
private fun Ownership(isOwned: Boolean) {
    Text(if (isOwned) "Already at home" else "New", style = MaterialTheme.typography.labelLarge, color = InkSoft)
}

/** All of the park is one big button while the cat crouches. It works on touch, not on release, as a fish doesn't wait. */
@Composable
private fun FishingWater(
    fishing: Fishing?,
    name: String,
    onSwipe: () -> Unit,
) {
    val isThere = fishing != null && FishRules.inReach(fishing) != null
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown().also { onSwipe() }.consume() } }
            .semantics {
                contentDescription = if (isThere) "The pond, with a fish in front of $name" else "The pond"
                onClick("Swipe") {
                    onSwipe()
                    true
                }
            },
    )
}

@Composable
private fun BuzzWhenFound(state: WalkState) {
    val haptics = LocalHapticFeedback.current
    val hasFound = state == WalkState.Found || state == WalkState.Choosing || state == WalkState.Eating
    LaunchedEffect(hasFound) {
        if (hasFound) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }
}

private val Spot.label
    get() =
        when (this) {
            Spot.Bush -> "Bush"
            Spot.Bench -> "Bench"
            Spot.Flowers -> "Flowers"
            Spot.Log -> "Log"
            Spot.Reeds -> "Reeds"
            Spot.Leaves -> "Pile of leaves"
            Spot.Wall -> "Wall"
            Spot.HollowTree -> "Hollow tree"
            Spot.Pond -> "Pond"
        }
