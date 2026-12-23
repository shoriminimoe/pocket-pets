package com.pocketpets.app.ui.inventory

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import com.pocketpets.app.R
import com.pocketpets.app.ui.pixel.PixelImage
import com.pocketpets.app.ui.pixel.artDp
import com.pocketpets.app.ui.pixel.nineSlice

/** The sprite for an item, both in the tray and while it is being dragged. */
@get:DrawableRes
val Item.icon: Int
    get() =
        when (this) {
            Item.Food -> R.drawable.food
            Item.Scoop -> R.drawable.scoop
            Item.Toy -> R.drawable.toy
            Item.Brush -> R.drawable.brush
            Item.Mouse -> R.drawable.mouse_toy
        }

/**
 * Bottom-of-screen wooden tray with one layout-only slot per [Item].
 * Each slot reports its screen-relative rect (in dp) via [onSlotPositionChange]
 * so the parent screen can resolve a touch-down back to the picked-up
 * item without owning the gesture handler itself. The slot of the item [inHand]
 * is shown empty.
 */
@Composable
fun InventoryTray(
    onSlotPositionChange: (Item, DpRect) -> Unit,
    modifier: Modifier = Modifier,
    inHand: Item? = null,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .nineSlice(R.drawable.ui_tray)
                .padding(start = artDp(3), top = artDp(6), end = artDp(3)),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.Top,
    ) {
        for (item in Item.entries) {
            TraySlot(item = item, empty = item == inHand, onSlotPositionChange = onSlotPositionChange)
        }
    }
}

@Composable
private fun TraySlot(
    item: Item,
    empty: Boolean,
    onSlotPositionChange: (Item, DpRect) -> Unit,
) {
    val density = LocalDensity.current
    Box(
        modifier =
            Modifier
                .size(width = artDp(34), height = artDp(40))
                .nineSlice(R.drawable.ui_slot)
                .onGloballyPositioned { coords ->
                    val px = coords.boundsInRoot()
                    val rect =
                        with(density) { DpRect(px.left.toDp().value, px.top.toDp().value, px.right.toDp().value, px.bottom.toDp().value) }
                    onSlotPositionChange(item, rect)
                },
        contentAlignment = Alignment.Center,
    ) {
        PixelImage(item.icon, contentDescription = item.name, alpha = if (empty) 0.25f else 1f)
    }
}
