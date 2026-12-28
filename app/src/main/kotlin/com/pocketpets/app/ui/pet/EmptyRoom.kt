package com.pocketpets.app.ui.pet

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import com.pocketpets.app.domain.TimeOfDay
import com.pocketpets.app.ui.pixel.rememberPixelScale

/** The living room by day with nobody in it, to put a panel on. */
@Composable
fun EmptyRoom(modifier: Modifier = Modifier) {
    val frame = rememberAmbientFrame()
    val scale = rememberPixelScale()
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxSize()) {
        val layout =
            remember(constraints, scale, density) {
                HabitatLayout(
                    width = (constraints.maxWidth + scale - 1) / scale,
                    height = (constraints.maxHeight + scale - 1) / scale,
                    dpPerArt = scale / density.density,
                )
            }
        val room = rememberRoomArt(layout, TimeOfDay.DAY)
        Canvas(Modifier.fillMaxSize()) {
            drawRoom(room, frame, scale)
            drawRoomLight(room, frame, scale)
        }
    }
}
