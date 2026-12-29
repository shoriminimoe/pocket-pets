package com.pocketpets.app.ui.select

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pocketpets.app.domain.Coat
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.Pet
import com.pocketpets.app.ui.pixel.PixelButton
import java.io.Serializable

/** What the player can change about [pet]. */
@Composable
internal fun PetOptions(
    pet: Pet,
    stage: GrowthStage,
    onRename: () -> Unit,
    onRelease: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) = AboutPet(pet.name, stage, pet.coat, onBack, modifier) {
    PixelButton("Rename", onClick = onRename, modifier = Modifier.fillMaxWidth())
    PixelButton("Release", onClick = onRelease, modifier = Modifier.fillMaxWidth())
    PixelButton("Back", onClick = onBack, modifier = Modifier.fillMaxWidth(), quiet = true)
}

/** Asks before [pet] leaves for good. Keeping it is the easy answer. */
@Composable
internal fun ReleasePet(
    pet: Pet,
    stage: GrowthStage,
    onRelease: () -> Unit,
    onKeep: () -> Unit,
    modifier: Modifier = Modifier,
) = AboutPet("Release ${pet.name}?", stage, pet.coat, onKeep, modifier) {
    Text("${pet.name} will move to a new home, for good. This can't be undone.", textAlign = TextAlign.Center)
    PixelButton("Keep ${pet.name}", onClick = onKeep, modifier = Modifier.fillMaxWidth())
    PixelButton("Release", onClick = onRelease, modifier = Modifier.fillMaxWidth(), quiet = true)
}

/** A pet that has been released, and [line] about its new home. By now it isn't in the list of pets any more. */
internal data class Farewell(
    val petId: Long,
    val name: String,
    val stage: GrowthStage,
    val coat: Coat,
    val line: String,
) : Serializable

@Composable
internal fun Goodbye(
    farewell: Farewell,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) = AboutPet("Goodbye, ${farewell.name}!", farewell.stage, farewell.coat, onDone, modifier) {
    Text(farewell.line, textAlign = TextAlign.Center)
    PixelButton("Wave goodbye", onClick = onDone, modifier = Modifier.fillMaxWidth())
}

/** A page about one pet in place of the list, with its portrait. */
@Composable
private fun AboutPet(
    title: String,
    stage: GrowthStage,
    coat: Coat,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    BackHandler(onBack = onBack)
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Portrait(stage, coat)
        content()
    }
}
