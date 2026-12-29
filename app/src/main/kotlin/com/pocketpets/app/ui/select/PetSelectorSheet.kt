package com.pocketpets.app.ui.select

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.pocketpets.app.R
import com.pocketpets.app.domain.Coat
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.NewHomes
import com.pocketpets.app.domain.Pet
import com.pocketpets.app.ui.pet.CatAnimations
import com.pocketpets.app.ui.pet.CatEffects
import com.pocketpets.app.ui.pet.stageLabel
import com.pocketpets.app.ui.pixel.PixelButton
import com.pocketpets.app.ui.pixel.PixelIconButton
import com.pocketpets.app.ui.pixel.PixelImage
import com.pocketpets.app.ui.pixel.artDp
import com.pocketpets.app.ui.pixel.clicking
import com.pocketpets.app.ui.pixel.nineSlice
import com.pocketpets.app.ui.pixel.rememberPixelScale
import com.pocketpets.app.ui.sprite.AnimatedSprite
import com.pocketpets.app.ui.theme.Cream
import com.pocketpets.app.ui.theme.InkSoft

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PetSelectorSheet(
    vm: PetSelectorViewModel,
    onSelect: () -> Unit,
    onAdopt: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState()
    val pets by vm.pets.collectAsState(initial = emptyList())
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RectangleShape,
        containerColor = Cream,
    ) {
        PetSheet(
            pets = pets,
            stageOf = vm::stageOf,
            ageInDays = vm::ageInDays,
            onSelect = { pet ->
                vm.select(pet.id)
                onSelect()
            },
            onAdopt = onAdopt,
            onRename = { pet, name -> vm.rename(pet.id, name) },
            onRelease = { vm.release(it.id) },
            onNobodyLeft = onDismiss,
        )
    }
}

/** What the sheet shows about one pet, in place of the list. */
private enum class Page { Options, Rename, Release }

/** The list of pets, or a page about one of them. */
@Composable
internal fun PetSheet(
    pets: List<Pet>,
    stageOf: (Pet) -> GrowthStage,
    ageInDays: (Pet) -> Int,
    onSelect: (Pet) -> Unit,
    onAdopt: () -> Unit,
    onRename: (Pet, String) -> Unit,
    onRelease: (Pet) -> Unit,
    onNobodyLeft: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var chosen by rememberSaveable { mutableStateOf<Long?>(null) }
    var page by rememberSaveable { mutableStateOf(Page.Options) }
    var farewell by rememberSaveable { mutableStateOf<Farewell?>(null) }
    var isLeaving by rememberSaveable { mutableStateOf(false) }

    // Saving a release takes a moment, and until then the pet is still among them.
    val here = pets.filter { it.id != farewell?.petId }
    val pet = here.firstOrNull { it.id == chosen }
    val gone = farewell
    if (gone != null && isLeaving) {
        // With nobody left there is no list to go on to.
        Goodbye(gone, onDone = { if (here.isEmpty()) onNobodyLeft() else isLeaving = false }, modifier)
    } else if (pet == null) {
        val onOptions = { it: Pet ->
            chosen = it.id
            page = Page.Options
        }
        PetList(here, stageOf, ageInDays, onSelect, onAdopt, onOptions, modifier)
    } else {
        val toOptions = { page = Page.Options }
        when (page) {
            Page.Options -> {
                PetOptions(
                    pet,
                    stageOf(pet),
                    onRename = { page = Page.Rename },
                    onRelease = { page = Page.Release },
                    onBack = { chosen = null },
                    modifier,
                )
            }

            Page.Rename -> {
                RenamePet(
                    pet,
                    stageOf(pet),
                    onSave = {
                        onRename(pet, it)
                        toOptions()
                    },
                    onCancel = toOptions,
                    modifier,
                )
            }

            Page.Release -> {
                ReleasePet(
                    pet,
                    stageOf(pet),
                    onRelease = {
                        farewell = Farewell(pet.id, pet.name, stageOf(pet), pet.coat, NewHomes.lineFor(pet.name))
                        isLeaving = true
                        chosen = null
                        onRelease(pet)
                    },
                    onKeep = toOptions,
                    modifier,
                )
            }
        }
    }
}

@Composable
internal fun PetList(
    pets: List<Pet>,
    stageOf: (Pet) -> GrowthStage,
    ageInDays: (Pet) -> Int,
    onSelect: (Pet) -> Unit,
    onAdopt: () -> Unit,
    onOptions: (Pet) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Your pets", style = MaterialTheme.typography.titleLarge)
        pets.forEach { pet ->
            PetRow(pet, stageOf(pet), ageInDays(pet), onClick = { onSelect(pet) }, onOptions = { onOptions(pet) })
        }
        PixelButton("Adopt new pet", onClick = onAdopt, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun PetRow(
    pet: Pet,
    stage: GrowthStage,
    days: Int,
    onClick: () -> Unit,
    onOptions: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .nineSlice(if (pet.isActive) R.drawable.ui_card_active else R.drawable.ui_card)
                .clickable(onClick = clicking(onClick))
                .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Portrait(stage, pet.coat)
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    pet.name,
                    modifier = Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (pet.isActive) PixelImage(R.drawable.ic_star, contentDescription = "Current pet")
            }
            val details = MaterialTheme.typography.labelLarge
            Text("${stageLabel(stage)} ${pet.coat.label} ${pet.species.name.lowercase()}", style = details, color = InkSoft)
            Text(ageLabel(days), style = details, color = InkSoft)
        }
        PixelIconButton(R.drawable.ic_more, contentDescription = "Options for ${pet.name}", onClick = onOptions)
    }
}

/** Head-and-ears crop of the pet's idle animation. */
@Composable
internal fun Portrait(
    stage: GrowthStage,
    coat: Coat,
) {
    AnimatedSprite(
        CatAnimations.forStage(stage, coat).sit,
        rememberPixelScale(),
        modifier = Modifier.size(artDp(PORTRAIT)),
        cropOffset = IntOffset(16, CatEffects.headTop(stage) - 2),
        cropSize = IntSize(PORTRAIT, PORTRAIT),
    )
}

private const val PORTRAIT = 30

private fun ageLabel(days: Int): String =
    when (days) {
        0 -> "new today"
        1 -> "1 day old"
        else -> "$days days old"
    }
