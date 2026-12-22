package com.pocketpets.app.ui.pet

import android.content.res.Resources
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.pocketpets.app.R
import com.pocketpets.app.domain.TimeOfDay
import com.pocketpets.app.ui.pixel.decodeArt
import com.pocketpets.app.ui.pixel.drawArt
import com.pocketpets.app.ui.pixel.rememberArt

/** Ambient animation runs at a deliberately low, console-like frame rate. */
const val AMBIENT_FPS = 12

/** Frame counter for ambient motion, [AMBIENT_FPS] steps a second. */
@Composable
fun rememberAmbientFrame(): Int {
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        var start = -1L
        while (true) {
            withFrameMillis { now ->
                if (start < 0) start = now
                frame = ((now - start) * AMBIENT_FPS / 1000).toInt()
            }
        }
    }
    return frame
}

/** Images and lighting for one room layout at one time of day. */
class RoomArt(
    val layout: HabitatLayout,
    val time: TimeOfDay,
    val shell: ImageBitmap,
    val sky: ImageBitmap,
    val clouds: ImageBitmap?,
    val glow: ImageBitmap,
)

@Composable
fun rememberRoomArt(
    layout: HabitatLayout,
    time: TimeOfDay,
): RoomArt {
    val resources = LocalResources.current
    val sky =
        rememberArt(
            when (time) {
                TimeOfDay.DAWN -> R.drawable.sky_dawn
                TimeOfDay.DAY -> R.drawable.sky_day
                TimeOfDay.DUSK -> R.drawable.sky_dusk
                TimeOfDay.NIGHT -> R.drawable.sky_night
            },
        )
    val clouds =
        when (time) {
            TimeOfDay.DAWN -> rememberArt(R.drawable.clouds_dawn)
            TimeOfDay.DAY -> rememberArt(R.drawable.clouds_day)
            TimeOfDay.DUSK -> rememberArt(R.drawable.clouds_dusk)
            TimeOfDay.NIGHT -> null
        }
    val shell = remember(layout.width, layout.height, layout.floorBottom, time, resources) { paintShell(resources, layout, time) }
    val glow = rememberArt(R.drawable.glow)
    return remember(layout, time, shell, sky, clouds, glow) { RoomArt(layout, time, shell, sky, clouds, glow) }
}

/**
 * Paints everything that never moves into one bitmap at art resolution, so a
 * frame only has to blit the room instead of redrawing a few hundred tiles.
 * The window panes stay transparent for the sky to show through.
 */
private fun paintShell(
    resources: Resources,
    layout: HabitatLayout,
    time: TimeOfDay,
): ImageBitmap {
    val out = ImageBitmap(layout.width, layout.height)
    val canvas = Canvas(out)
    val paint = Paint()

    fun put(
        @DrawableRes id: Int,
        at: ArtPoint,
    ) = canvas.drawImage(decodeArt(resources, id), Offset(at.x.toFloat(), at.y.toFloat()), paint)

    fun tile(
        @DrawableRes id: Int,
        top: Int,
        bottom: Int,
    ) {
        val image = decodeArt(resources, id)
        for (y in top until bottom step image.height) {
            for (x in 0 until layout.width step image.width) {
                val size = IntSize(image.width, minOf(image.height, bottom - y))
                canvas.drawImageRect(image, IntOffset.Zero, size, IntOffset(x, y), size, paint)
            }
        }
    }

    tile(R.drawable.wall, 0, layout.floorTop - 40)
    tile(R.drawable.crown, 0, 9)
    tile(R.drawable.wainscot, layout.floorTop - 40, layout.floorTop)
    tile(R.drawable.floor, layout.floorTop, layout.height)

    val pane = Rect(Offset(layout.window.x + 16f, layout.window.y + 12f), Size(48f, 47f))
    canvas.drawRect(pane, Paint().apply { blendMode = BlendMode.Clear })
    put(R.drawable.window, layout.window)
    put(R.drawable.picture, layout.picture)
    put(R.drawable.shelf, layout.shelf)
    put(if (time.isDark) R.drawable.night_light_on else R.drawable.night_light, layout.nightLight)
    put(R.drawable.plant, layout.plant)
    put(R.drawable.cat_tree, layout.catTree)
    put(R.drawable.rug, layout.rug)
    paintWindowLight(canvas, layout, time)
    return out
}

/** Slanted patches of light the window throws across the floor and rug. */
private fun paintWindowLight(
    canvas: Canvas,
    layout: HabitatLayout,
    time: TimeOfDay,
) {
    val paint = Paint().apply { color = time.beam }
    for (row in 0 until 2) {
        for (column in 0 until 2) {
            val top = layout.floorTop + 14 + row * 26
            for (y in 0 until 23) {
                val slant = (y + row * 26) / 2
                val x = layout.window.x + 24f + column * 27 + slant
                canvas.drawRect(Rect(Offset(x, (top + y).toFloat()), Size(24f, 1f)), paint)
            }
        }
    }
}

private val TimeOfDay.isDark get() = this == TimeOfDay.DUSK || this == TimeOfDay.NIGHT

private val TimeOfDay.beam
    get() =
        when (this) {
            TimeOfDay.DAWN -> Color(0x33FFD9A0)
            TimeOfDay.DAY -> Color(0x38FFF6D0)
            TimeOfDay.DUSK -> Color(0x3DFFA060)
            TimeOfDay.NIGHT -> Color(0x40A9C4FF)
        }

/** Multiplied over the whole scene. */
private val TimeOfDay.tint
    get() =
        when (this) {
            TimeOfDay.DAWN -> Color(0xFFFFEEE4)
            TimeOfDay.DAY -> Color.White
            TimeOfDay.DUSK -> Color(0xFFFFDCC8)
            TimeOfDay.NIGHT -> Color(0xFFA3A0E0)
        }

/** Sky and room. [frame] is the ambient frame; clouds drift one pixel at a time over a still landscape. */
fun DrawScope.drawRoom(
    room: RoomArt,
    frame: Int,
    scale: Int,
) {
    val paneX = room.layout.window.x + 16
    val paneY = room.layout.window.y + 12
    drawArt(room.sky, paneX, paneY, scale, srcSize = IntSize(48, 47))
    room.clouds?.let { clouds ->
        val drift = frame / AMBIENT_FPS % clouds.width
        val first = minOf(48, clouds.width - drift)
        drawArt(clouds, paneX, paneY, scale, IntOffset(drift, 0), IntSize(first, clouds.height))
        if (first < 48) {
            drawArt(clouds, paneX + first, paneY, scale, IntOffset.Zero, IntSize(48 - first, clouds.height))
        }
    }
    drawArt(room.shell, 0, 0, scale)
}

/** Lighting that goes over the room and everything in it. */
fun DrawScope.drawRoomLight(
    room: RoomArt,
    frame: Int,
    scale: Int,
) {
    if (room.time != TimeOfDay.DAY) drawRect(room.time.tint, blendMode = BlendMode.Multiply)
    if (room.time.isDark) {
        val light = room.layout.nightLight
        val strength = if (frame / AMBIENT_FPS % 4 < 2) 1f else 0.85f
        drawArt(room.glow, light.x - 25, light.y - 25, scale, alpha = strength, blendMode = BlendMode.Plus)
    } else {
        drawDust(room.layout, frame, scale)
    }
}

/** A few motes wandering through the sunbeam. */
private fun DrawScope.drawDust(
    layout: HabitatLayout,
    frame: Int,
    scale: Int,
) {
    repeat(7) { i ->
        val life = (frame + i * 23) % 160
        val x = layout.window.x + 22 + (i * 17) % 60 + life / 9
        val y = layout.floorTop - 30 + (i * 29) % 58 + life / 5
        val fade = minOf(life, 160 - life) / 80f
        drawRect(
            Color(0xFFFFFBD9),
            topLeft = Offset(x * scale.toFloat(), y * scale.toFloat()),
            size = Size(scale.toFloat(), scale.toFloat()),
            alpha = fade * 0.75f,
        )
    }
}
