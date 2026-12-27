package com.pocketpets.app.ui.select

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.Pet
import com.pocketpets.app.domain.PetName
import com.pocketpets.app.ui.pixel.NameField
import com.pocketpets.app.ui.pixel.PixelButton

/** Takes the place of the list of pets while [pet] gets another name. */
@Composable
internal fun RenamePet(
    pet: Pet,
    stage: GrowthStage,
    onSave: (String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var name by rememberSaveable { mutableStateOf(pet.name) }
    val isValid = PetName.isValid(name)
    val focus = remember { FocusRequester() }
    LaunchedEffect(focus) { focus.requestFocus() }
    BackHandler(onBack = onCancel)
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Rename ${pet.name}", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Portrait(stage, pet.coat)
        NameField(
            name,
            onNameChange = { name = it },
            modifier = Modifier.focusRequester(focus),
            keyboardActions = KeyboardActions(onDone = { if (isValid) onSave(name) }),
        )
        PixelButton("Save", onClick = { onSave(name) }, modifier = Modifier.fillMaxWidth(), enabled = isValid)
        PixelButton("Never mind", onClick = onCancel, modifier = Modifier.fillMaxWidth(), quiet = true)
    }
}
