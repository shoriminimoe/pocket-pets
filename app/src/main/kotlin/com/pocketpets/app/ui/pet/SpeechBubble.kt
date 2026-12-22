package com.pocketpets.app.ui.pet

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.pocketpets.app.R
import com.pocketpets.app.domain.speech.Phrase
import com.pocketpets.app.ui.pixel.PixelImage
import com.pocketpets.app.ui.pixel.artDp
import com.pocketpets.app.ui.pixel.nineSlice
import com.pocketpets.app.ui.theme.Ink
import kotlinx.coroutines.delay

/** Result of [computeSpeechBubblePlacement]: where to draw the bubble and where its tail attaches. */
data class SpeechBubblePlacement(
    /** Bubble's top-left x in the same coordinate space as `catX` / `screenWidth`. */
    val bubbleX: Float,
    /** Bubble's top-left y in the same coordinate space as `catY`. */
    val bubbleY: Float,
    /** Tail anchor x, expressed in the bubble's own local coordinate space (0..bubbleWidth). */
    val tailX: Float,
)

/**
 * Pure-function placement for the cat's speech bubble.
 *
 * Horizontally: centers a [bubbleWidth]-wide bubble over the cat's horizontal
 * center ([catX] + [catWidth] / 2), then clamps the bubble within
 * [[horizontalPadding], [screenWidth] - [horizontalPadding]]. The tail's x is
 * re-anchored toward the cat's center so it still points at the cat after the
 * clamp, and is itself kept within [[tailMargin], [bubbleWidth] - [tailMargin]]
 * so the tail never spills past the bubble's rounded corners. Degenerate case:
 * when the bubble is wider than the available width, it's centered (which lets
 * it spill equally on both sides — the only visually reasonable choice) and
 * the tail pins to the bubble's center.
 *
 * Vertically: positions the bubble so the tail tip's y lands at
 * [catY] - [tailTipGap] regardless of [bubbleHeight]. This keeps the tail
 * pointing at the same spot above the cat's head whether the bubble is one
 * line tall or wrapped to several lines after horizontal clamping (issue #37).
 */
fun computeSpeechBubblePlacement(
    catX: Float,
    catY: Float,
    catWidth: Float,
    bubbleWidth: Float,
    bubbleHeight: Float,
    screenWidth: Float,
    horizontalPadding: Float,
    tailMargin: Float,
    tailTipGap: Float,
): SpeechBubblePlacement {
    val catCenter = catX + catWidth / 2f
    val available = screenWidth - 2f * horizontalPadding
    val bubbleX =
        if (bubbleWidth >= available) {
            (screenWidth - bubbleWidth) / 2f
        } else {
            val naive = catCenter - bubbleWidth / 2f
            val minX = horizontalPadding
            val maxX = screenWidth - horizontalPadding - bubbleWidth
            naive.coerceIn(minX, maxX)
        }
    val rawTail = catCenter - bubbleX
    val tailLo = tailMargin.coerceAtMost(bubbleWidth / 2f)
    val tailHi = (bubbleWidth - tailMargin).coerceAtLeast(bubbleWidth / 2f)
    val tailX = rawTail.coerceIn(tailLo, tailHi)
    val bubbleY = catY - tailTipGap - bubbleHeight
    return SpeechBubblePlacement(bubbleX = bubbleX, bubbleY = bubbleY, tailX = tailX)
}

/**
 * Speech bubble with typewriter text. Tapping it swaps between cat and
 * translation, and stops it from dismissing itself.
 *
 * [tailX] is where the tail should point, in pixels from the bubble's left.
 */
@Composable
fun SpeechBubble(
    phrase: Phrase?,
    onDismiss: () -> Unit,
    tailX: () -> Int,
    modifier: Modifier = Modifier,
    autoDismissMs: Long = 4000,
) {
    var translated by remember(phrase) { mutableStateOf(false) }
    var paused by remember(phrase) { mutableStateOf(false) }
    // Keeps the words on screen while the bubble fades out.
    var lastPhrase by remember { mutableStateOf(phrase) }
    if (phrase != null) lastPhrase = phrase
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    LaunchedEffect(phrase) {
        if (phrase == null) return@LaunchedEffect
        var elapsed = 0L
        val tick = 100L
        while (elapsed < autoDismissMs) {
            delay(tick)
            if (!paused) elapsed += tick
        }
        currentOnDismiss()
    }

    AnimatedVisibility(visible = phrase != null, modifier = modifier, enter = scaleIn(initialScale = 0.6f), exit = fadeOut()) {
        val shown = lastPhrase ?: return@AnimatedVisibility
        val text = if (translated) shown.translation else shown.animal
        Column {
            Box(
                modifier =
                    Modifier
                        .widthIn(max = 260.dp)
                        .nineSlice(R.drawable.ui_bubble)
                        .clickable {
                            paused = true
                            translated = !translated
                        }.padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                TypewriterText(text)
            }
            PixelImage(
                R.drawable.ui_bubble_tail,
                contentDescription = null,
                // Overlap the border so the tail opens into the bubble.
                modifier =
                    Modifier
                        .offset(y = -artDp(2))
                        .offset { IntOffset(tailX(), 0) },
            )
        }
    }
}

/** Reveals [text] letter by letter; the layout is full-size from the start. */
@Composable
private fun TypewriterText(text: String) {
    var visible by remember(text) { mutableIntStateOf(0) }
    LaunchedEffect(text) {
        while (visible < text.length) {
            delay(28)
            visible++
        }
    }
    Text(
        text =
            buildAnnotatedString {
                append(text.take(visible))
                withStyle(SpanStyle(color = Color.Transparent)) { append(text.drop(visible)) }
            },
        modifier = Modifier.semantics { contentDescription = text },
        color = Ink,
    )
}
