package com.pocketpets.app.ui.adopt

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.pocketpets.app.domain.Coat
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.Mood
import com.pocketpets.app.domain.behavior.CatState
import com.pocketpets.app.ui.pet.CatAnimations
import com.pocketpets.app.ui.pet.CatEffects
import com.pocketpets.app.ui.pet.HabitatLayout
import com.pocketpets.app.ui.pet.rememberAmbientFrame
import com.pocketpets.app.ui.pixel.PixelImage
import com.pocketpets.app.ui.pixel.artDp
import com.pocketpets.app.ui.pixel.drawArt
import com.pocketpets.app.ui.pixel.rememberArt
import com.pocketpets.app.ui.pixel.rememberPixelScale
import com.pocketpets.app.ui.sprite.AnimatedSprite
import com.pocketpets.app.ui.sprite.SpriteAnimation

/** Three kittens looking out of a box. A tap picks one: it sits up, purring, and hearts rise. */
@Composable
internal fun LitterInABox(
    litter: List<Coat>,
    picked: Coat?,
    onPick: (Coat) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale = rememberPixelScale()
    val box = LitterBox.forScale(scale / LocalDensity.current.density)
    Box(modifier.size(artDp(box.width), artDp(LitterBox.HEIGHT)).selectableGroup()) {
        PixelImage(box.back, contentDescription = null, modifier = Modifier.align(Alignment.BottomCenter))
        litter.forEachIndexed { i, coat -> key(coat) { Kitten(coat, coat == picked, box, i, scale) } }
        PixelImage(box.front, contentDescription = null, modifier = Modifier.align(Alignment.BottomCenter))
        litter.forEachIndexed { i, coat ->
            Box(
                Modifier
                    .offset(x = artDp(box.targetOf(i)))
                    .size(artDp(box.apart), artDp(LitterBox.HEIGHT))
                    .selectable(coat == picked, interactionSource = null, indication = null, role = Role.RadioButton) { onPick(coat) }
                    .semantics { contentDescription = "${coat.label.replaceFirstChar(Char::uppercase)} kitten" },
            )
        }
    }
}

@Composable
private fun Kitten(
    coat: Coat,
    picked: Boolean,
    box: LitterBox,
    index: Int,
    scale: Int,
) {
    val set = CatAnimations.forStage(GrowthStage.BABY, coat)
    val animation = remember(coat, picked, index) { if (picked) set.loved else set.sit.startingAt(index * 11) }
    val at = box.cellOf(index, picked)
    val cell = Modifier.offset(artDp(at.x), artDp(at.y)).size(artDp(HabitatLayout.CELL))
    AnimatedSprite(animation, scale, cell)
    if (picked) {
        val frame = rememberAmbientFrame()
        val hearts =
            CatEffects
                .particles(CatState.Proud, Mood.HAPPY, GrowthStage.BABY, loved = false, frame)
                .map { it to rememberArt(it.resId) }
        Canvas(cell) { for ((p, image) in hearts) drawArt(image, p.x, p.y, scale, alpha = p.alpha) }
    }
}

/** The same loop from another step on, so that a litter doesn't blink all at once. */
private fun SpriteAnimation.startingAt(step: Int) = copy(cells = cells.drop(step % cells.size) + cells.take(step % cells.size))
