package com.pocketpets.app.ui.pet

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.pocketpets.app.domain.behavior.Surprise
import com.pocketpets.app.domain.behavior.SurpriseRules
import com.pocketpets.app.domain.behavior.Waiting

/** Size of a cell on the sheet of the tangled curtain, in art pixels. */
const val TANGLED_WIDTH = 60
const val TANGLED_HEIGHT = 105

/** Something under a leaf, or what is left of the leaf, from where it lay. */
class Leaf(
    val x: Int,
    val y: Int,
    val alpha: Float,
)

private const val LEAF_GONE_AFTER = 10

/** The leaf of a gift that was opened this many [frames] ago. */
fun leafAfter(frames: Int): Leaf =
    Leaf(x = frames * 3, y = -frames * 5, alpha = (1f - frames.toFloat() / LEAF_GONE_AFTER).coerceAtLeast(0f))

/** Which drawing of the tangled curtain to show: 0 at rest, 1 and 2 wriggling, 3 about to burst. */
fun tangledCell(
    taps: Int,
    isShaking: Boolean,
    frame: Int,
): Int =
    when {
        taps >= SurpriseRules.CURTAIN_TAPS - 1 -> listOf(1, 3, 2, 3)[frame / 2 % 4]
        isShaking -> 1 + frame % 2
        else -> 0
    }

/** What the player taps to sort out the surprise. */
@Composable
fun SurpriseTarget(
    kind: Surprise,
    petName: String,
    layout: HabitatLayout,
    bowl: ArtPoint,
    onTap: () -> Unit,
) {
    val target = layout.surpriseTarget(kind, bowl)
    val (label, action) =
        when (kind) {
            Surprise.Gift -> "$petName has a present for you" to "Open it"
            Surprise.Bowl -> "$petName is asleep in the bowl" to "Wake up"
            Surprise.Plant -> "The plant has fallen over" to "Put it back"
            Surprise.Curtain -> "$petName is tangled up in the curtain" to "Help it out"
        }
    Box(
        Modifier
            // The cat's touch area reaches over its gift.
            .zIndex(Float.MAX_VALUE)
            .offset { IntOffset(target.left.dp.roundToPx(), target.top.dp.roundToPx()) }
            .size((target.right - target.left).dp, (target.bottom - target.top).dp)
            .semantics { contentDescription = label }
            .clickable(interactionSource = null, indication = null, onClickLabel = action, onClick = onTap),
    )
}

/** Tells a screen reader what was under the leaf. */
@Composable
fun OpenedGift(
    opened: Waiting,
    layout: HabitatLayout,
    bowl: ArtPoint,
) {
    val at = layout.surpriseTarget(Surprise.Gift, bowl)
    Box(
        Modifier
            .offset { IntOffset(at.left.dp.roundToPx(), at.top.dp.roundToPx()) }
            .size((at.right - at.left).dp, (at.bottom - at.top).dp)
            .semantics {
                contentDescription = "A present: ${opened.gift?.label ?: "one of your socks"}"
                liveRegion = LiveRegionMode.Polite
            },
    )
}
