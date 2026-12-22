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
