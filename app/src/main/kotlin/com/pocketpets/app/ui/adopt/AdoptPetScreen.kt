package com.pocketpets.app.ui.adopt

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pocketpets.app.R
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.TimeOfDay
import com.pocketpets.app.sound.SoundCues
import com.pocketpets.app.sound.SoundPlayer
import com.pocketpets.app.ui.pet.HabitatLayout
import com.pocketpets.app.ui.pet.drawRoom
import com.pocketpets.app.ui.pet.drawRoomLight
import com.pocketpets.app.ui.pet.rememberAmbientFrame
import com.pocketpets.app.ui.pet.rememberRoomArt
import com.pocketpets.app.ui.pixel.NameField
import com.pocketpets.app.ui.pixel.PixelButton
import com.pocketpets.app.ui.pixel.artDp
import com.pocketpets.app.ui.pixel.nineSlice
import com.pocketpets.app.ui.pixel.rememberPixelScale
import com.pocketpets.app.ui.theme.InkSoft

@Composable
fun AdoptPetScreen(
    vm: AdoptViewModel,
    onAdopt: (Long) -> Unit,
    modifier: Modifier = Modifier,
    sounds: SoundPlayer = SoundPlayer.Silent,
) {
    val s by vm.state.collectAsState()
    Box(modifier.fillMaxSize()) {
        RoomBackground()
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(artDp(6)),
            verticalArrangement = Arrangement.spacedBy(artDp(4), Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LitterInABox(
                litter = s.litter,
                picked = s.picked,
                onPick = {
                    sounds.play(SoundCues.answer(GrowthStage.BABY))
                    vm.pick(it)
                },
            )
            Column(
                modifier = Modifier.fillMaxWidth().nineSlice(R.drawable.ui_panel).padding(artDp(10)),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Adopt a Pet", style = MaterialTheme.typography.headlineMedium)
                Text(
                    when (val coat = s.picked) {
                        null -> "Three kittens are looking for a home.\nWhich one is yours?"
                        else -> "The ${coat.label} one likes you.\nWhat will you call it?"
                    },
                    color = InkSoft,
                    textAlign = TextAlign.Center,
                )
                NameField(s.name, vm::setName)
                PixelButton("Adopt", onClick = { vm.adopt(onAdopt) }, enabled = s.canSubmit)
                PixelButton("Meet another litter", onClick = vm::meetAnotherLitter, quiet = true)
            }
        }
    }
}

@Composable
private fun RoomBackground() {
    val frame = rememberAmbientFrame()
    val scale = rememberPixelScale()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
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
