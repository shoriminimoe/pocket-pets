package com.pocketpets.app.ui.shelf

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pocketpets.app.R
import com.pocketpets.app.data.db.FindDao
import com.pocketpets.app.data.repo.FoundItem
import com.pocketpets.app.domain.park.Find
import com.pocketpets.app.ui.park.icon
import com.pocketpets.app.ui.pixel.PixelButton
import com.pocketpets.app.ui.pixel.PixelImage
import com.pocketpets.app.ui.pixel.artDp
import com.pocketpets.app.ui.pixel.clicking
import com.pocketpets.app.ui.pixel.nineSlice
import com.pocketpets.app.ui.theme.Cream
import com.pocketpets.app.ui.theme.Ink
import com.pocketpets.app.ui.theme.InkSoft
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** Everything the cats have found, and what of it stands on the shelf. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CabinetSheet(
    vm: ShelfViewModel,
    onDismiss: () -> Unit,
) {
    val items by vm.items.collectAsStateWithLifecycle()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RectangleShape,
        containerColor = Cream,
    ) {
        Cabinet(items, TimeZone.currentSystemDefault(), onPut = vm::put, onTakeOff = vm::takeOff)
    }
}

@Composable
internal fun Cabinet(
    items: List<FoundItem>,
    zone: TimeZone,
    onPut: (Find, Int) -> Unit,
    onTakeOff: (Find) -> Unit,
    modifier: Modifier = Modifier,
) {
    var chosen by rememberSaveable { mutableStateOf<Find?>(null) }
    var makingRoom by rememberSaveable { mutableStateOf(false) }
    val found = items.associateBy { it.find }
    val onShelf = items.filter { it.shelf != null }.sortedBy { it.shelf }
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("Treasures", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            Text("${found.size} of ${Find.entries.size} found", style = MaterialTheme.typography.labelLarge, color = InkSoft)
        }
        FindGrid {
            for (find in Find.entries) {
                if (find in found) {
                    FoundCell(find, find.title, isChosen = find == chosen) {
                        chosen = find
                        makingRoom = false
                    }
                } else {
                    MissingCell(find)
                }
            }
        }
        val item = found[chosen]
        when {
            item == null -> {
                Text(if (found.isEmpty()) "Take the cat to the park to find something." else "Tap one to see who found it.")
            }

            makingRoom -> {
                Text("Which one makes room?")
                FindGrid {
                    for (other in onShelf) {
                        FoundCell(other.find, "Swap with ${other.find.label}", isChosen = false) {
                            other.shelf?.let { onPut(item.find, it) }
                            makingRoom = false
                        }
                    }
                }
            }

            else -> {
                Text(foundLine(item, zone))
                if (item.shelf != null) {
                    PixelButton("Take off the shelf", onClick = { onTakeOff(item.find) }, modifier = Modifier.fillMaxWidth())
                } else {
                    val free = (0 until FindDao.SHELF_PLACES).firstOrNull { place -> onShelf.none { it.shelf == place } }
                    PixelButton(
                        "Put on the shelf",
                        onClick = { if (free != null) onPut(item.find, free) else makingRoom = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/** As many cells beside each other as fit. */
@Composable
private fun FindGrid(cells: @Composable () -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) { cells() }
}

@Composable
private fun FoundCell(
    find: Find,
    label: String,
    isChosen: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(cellSize())
            .nineSlice(if (isChosen) R.drawable.ui_card_active else R.drawable.ui_slot)
            .clickable(role = Role.Button, onClick = clicking(onClick))
            .semantics {
                contentDescription = label
                selected = isChosen
            },
        contentAlignment = Alignment.Center,
    ) { PixelImage(find.icon, contentDescription = null) }
}

/** Only the shape of something still to be found. */
@Composable
private fun MissingCell(find: Find) {
    Box(
        Modifier
            .size(cellSize())
            .nineSlice(R.drawable.ui_slot)
            .semantics(mergeDescendants = true) { contentDescription = "Not found yet" },
        contentAlignment = Alignment.Center,
    ) { PixelImage(find.icon, contentDescription = null, colorFilter = ColorFilter.tint(Ink)) }
}

@Composable
private fun cellSize() = maxOf(artDp(CELL), 48.dp)

private const val CELL = 21

private val Find.title get() = label.replaceFirstChar(Char::uppercase)

internal fun foundLine(
    item: FoundItem,
    zone: TimeZone,
): String {
    val date = item.foundAt.toLocalDateTime(zone).date
    val month =
        date.month.name
            .lowercase()
            .replaceFirstChar(Char::uppercase)
    val found = if (item.finder.isEmpty()) "Found" else "${item.finder} found it"
    return "${item.find.title}. $found on ${date.day} $month."
}
