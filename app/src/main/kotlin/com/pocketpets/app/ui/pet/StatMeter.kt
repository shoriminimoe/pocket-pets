package com.pocketpets.app.ui.pet

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import com.pocketpets.app.R
import com.pocketpets.app.ui.pixel.PixelImage
import com.pocketpets.app.ui.pixel.artDp
import com.pocketpets.app.ui.pixel.nineSlice
import com.pocketpets.app.ui.pixel.rememberPixelScale
import com.pocketpets.app.ui.theme.Rose
import com.pocketpets.app.ui.theme.RoseLight

private const val LOW = 25f

/** Icon plus a glossy bar. Low stats turn red and the icon blinks. */
@Composable
fun StatMeter(
    @DrawableRes icon: Int,
    label: String,
    value: Float,
    color: Color,
    highlight: Color,
    frame: Int,
    modifier: Modifier = Modifier,
) {
    val scale = rememberPixelScale()
    val low = value < LOW
    val dimmed = low && frame / (AMBIENT_FPS / 2) % 2 == 1
    Row(
        modifier =
            modifier.clearAndSetSemantics {
                contentDescription = "$label ${value.toInt()}%"
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..100f)
            },
        horizontalArrangement = Arrangement.spacedBy(artDp(1)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelImage(icon, contentDescription = null, alpha = if (dimmed) 0.35f else 1f)
        Canvas(Modifier.weight(1f).height(artDp(8)).nineSlice(R.drawable.ui_bar)) {
            val px = scale.toFloat()
            val room = (size.width / px).toInt() - 4
            // A living stat always shows at least a sliver.
            val filled = (room * value / 100f).toInt().coerceIn(if (value > 0f) 1 else 0, room)
            val base = if (low) Rose else color
            drawRect(base, Offset(2 * px, 2 * px), Size(filled * px, 4 * px))
            drawRect(if (low) RoseLight else highlight, Offset(2 * px, 2 * px), Size(filled * px, px))
            drawRect(Color.Black, Offset(2 * px, 5 * px), Size(filled * px, px), alpha = 0.18f)
        }
    }
}
