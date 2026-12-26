package com.pocketpets.app.ui.pet

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.pocketpets.app.R
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.behavior.CatState
import com.pocketpets.app.domain.behavior.HideGame
import com.pocketpets.app.domain.behavior.HidingPlace
import com.pocketpets.app.domain.behavior.Position
import com.pocketpets.app.ui.pixel.rememberArt
import com.pocketpets.app.ui.sprite.Direction
import com.pocketpets.app.ui.sprite.SpriteAnimation
import com.pocketpets.app.ui.sprite.SpriteSheet
import com.pocketpets.app.ui.sprite.rememberSpriteFrame
import com.pocketpets.app.ui.sprite.srcOffsetFor
import com.pocketpets.app.ui.theme.Eyelid
import com.pocketpets.app.ui.theme.Ink
import kotlin.math.roundToInt

/** Size of a cell on the giveaway sheets, in art pixels. */
const val TELL_SIZE = 32

/** The eyes must be shut before the cat leaves, 400 ms after it starts counting. */
private const val LID_MS = 300

/** How far the line where the lids meet sags in the middle, in art pixels. */
private const val LID_SAG = 14

/** Comes into view in two steps, then keeps moving for longer than any giveaway lasts. */
private val TELL_CELLS = listOf(0, 1) + List(12) { listOf(2, 2, 3) }.flatten()

/** What shows of a cat hiding in [place]. The sheets are documented in tools/generate_cat.py. */
fun tellFor(
    place: HidingPlace,
    stage: GrowthStage,
): SpriteAnimation {
    val resId =
        when (stage) {
            GrowthStage.BABY -> R.drawable.tell_baby_ginger
            GrowthStage.JUVENILE -> R.drawable.tell_juvenile_ginger
            GrowthStage.ADULT -> R.drawable.tell_adult_ginger
        }
    val row =
        when (place) {
            HidingPlace.Plant -> 0
            HidingPlace.LeftCurtain, HidingPlace.RightCurtain -> 1
            HidingPlace.Cubby -> 2
        }
    return SpriteAnimation(SpriteSheet(resId, TELL_SIZE, TELL_SIZE, rows = 3, cols = 4), row, TELL_CELLS, frameMs = 90)
}

/** Top-left of the giveaway's cell. All but the eyes are drawn behind the hiding place, which covers the rest. */
fun tellAt(
    layout: HabitatLayout,
    place: HidingPlace,
): ArtPoint =
    when (place) {
        HidingPlace.Plant -> ArtPoint(layout.plant.x + 36, layout.plant.y + 34)
        HidingPlace.LeftCurtain -> ArtPoint(layout.leftCurtain.x + 6, layout.floorTop - 26)
        HidingPlace.RightCurtain -> ArtPoint(layout.rightCurtain.x + 2, layout.floorTop - 26)
        HidingPlace.Cubby -> ArtPoint(layout.catTree.x + 6, layout.catTree.y + 42)
    }

/** The giveaway to draw now. */
class Tell(
    val place: HidingPlace,
    val image: ImageBitmap,
    val srcOffset: IntOffset,
)

/** Null while nothing gives the cat away. Each giveaway starts from its first cell. */
@Composable
fun rememberTell(
    hide: HideGame?,
    stage: GrowthStage,
): Tell? {
    val until = hide?.tellUntil ?: return null
    val animation = tellFor(hide.place, stage)
    val image = rememberArt(animation.sheet.resId)
    val step = key(until) { rememberSpriteFrame(animation) }
    return Tell(hide.place, image, srcOffsetFor(step, animation, Direction.SOUTH))
}

/**
 * The rows of a [column] that the player still sees, with the eyes [closed] by
 * this much, from 0 to 1. The lids meet in a line that sags in the middle.
 */
internal fun openRows(
    closed: Float,
    column: Int,
    width: Int,
    height: Int,
): IntRange {
    val side = 2 * (column + 0.5f) / width - 1
    val meet = height / 2 + LID_SAG * (1 - side * side)
    return (closed * meet).roundToInt() until height - (closed * (height - meet)).roundToInt()
}

/** The player's own eyelids, over the room. */
@Composable
fun Eyelids(
    shut: Boolean,
    layout: HabitatLayout,
    scale: Int,
    modifier: Modifier = Modifier,
) {
    val closed by animateFloatAsState(if (shut) 1f else 0f, tween(LID_MS, easing = LinearEasing), label = "eyelids")
    if (closed == 0f) return
    val height = layout.floorBottom
    Canvas(modifier.fillMaxSize()) {
        fun column(
            x: Int,
            rows: IntRange,
            lashes: Boolean = false,
        ) = drawRect(
            if (lashes) Ink else Eyelid,
            Offset((x * scale).toFloat(), (rows.first * scale).toFloat()),
            Size(scale.toFloat(), (rows.count() * scale).toFloat()),
        )
        for (x in 0 until layout.width) {
            val open = openRows(closed, x, layout.width, height)
            column(x, 0 until open.first)
            column(x, open.last + 1 until height)
        }
        for (x in 0 until layout.width) {
            // The edge of the upper lid, with a lash every so often.
            val edge = openRows(closed, x, layout.width, height).first
            val lash = if (x % LASH_GAP in 0..2) LASH_LENGTH - x % LASH_GAP * 2 else 3
            column(x, edge - 2 until edge - 2 + lash, lashes = true)
        }
    }
}

private const val LASH_GAP = 12
private const val LASH_LENGTH = 11

private val HidingPlace.label
    get() =
        when (this) {
            HidingPlace.Plant -> "Plant"
            HidingPlace.LeftCurtain -> "Left curtain"
            HidingPlace.RightCurtain -> "Right curtain"
            HidingPlace.Cubby -> "Cat tree cubby"
        }

/** Where to twinkle now, so the player finds out about the game: another hiding place for a second every half minute. */
fun hidingHint(
    layout: HabitatLayout,
    second: Int,
): ArtPoint? {
    if (second % HINT_EVERY != HINT_AT) return null
    val place = HidingPlace.entries[second / HINT_EVERY % HidingPlace.entries.size]
    val target = layout.hidingTargets.getValue(place)
    val middle = layout.art(Position((target.left + target.right) / 2, (target.top + target.bottom) / 2))
    return ArtPoint(middle.x - 13, middle.y - 5)
}

private const val HINT_EVERY = 30
private const val HINT_AT = 3

/** False while the cat is out of sight, when even a screen reader mustn't find it. */
val CatState.canBeTouched: Boolean get() = this !in UNTOUCHABLE

/** Out of sight, or stuck, when a tap on the cat is a tap on what it is stuck in. */
private val UNTOUCHABLE = setOf(CatState.Counting, CatState.Hidden, CatState.InBowl, CatState.Tangled)

/** What the player taps to start a game and to look for the cat. [closed] is out of order. */
@Composable
fun HidingTargets(
    layout: HabitatLayout,
    isPlaying: Boolean,
    closed: HidingPlace?,
    onTap: (HidingPlace) -> Unit,
) {
    for ((place, target) in layout.hidingTargets) {
        if (place == closed && !isPlaying) continue
        Box(
            Modifier
                // During a game nothing else is worth tapping, so not even the bowl gets in the way.
                .zIndex(if (isPlaying) Float.MAX_VALUE else 0f)
                .offset { IntOffset(target.left.dp.roundToPx(), target.top.dp.roundToPx()) }
                .size((target.right - target.left).dp, (target.bottom - target.top).dp)
                .semantics { contentDescription = place.label }
                .clickable(
                    interactionSource = null,
                    indication = null,
                    onClickLabel = if (isPlaying) "Look here" else "Play hide and seek",
                ) { onTap(place) },
        )
    }
}
