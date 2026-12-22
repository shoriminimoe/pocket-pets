package com.pocketpets.app.ui.adopt

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pocketpets.app.R
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.TimeOfDay
import com.pocketpets.app.ui.pet.CatAnimations
import com.pocketpets.app.ui.pet.HabitatLayout
import com.pocketpets.app.ui.pet.drawRoom
import com.pocketpets.app.ui.pet.drawRoomLight
import com.pocketpets.app.ui.pet.rememberAmbientFrame
import com.pocketpets.app.ui.pet.rememberRoomArt
import com.pocketpets.app.ui.pixel.PixelButton
import com.pocketpets.app.ui.pixel.PixelImage
import com.pocketpets.app.ui.pixel.artDp
import com.pocketpets.app.ui.pixel.nineSlice
import com.pocketpets.app.ui.pixel.rememberPixelScale
import com.pocketpets.app.ui.sprite.AnimatedSprite
import com.pocketpets.app.ui.theme.InkSoft
import com.pocketpets.app.ui.theme.Rose

@Composable
fun AdoptPetScreen(
    vm: AdoptViewModel,
    onAdopt: (Long) -> Unit,
    modifier: Modifier = Modifier,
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
            KittenInABox()
            Column(
                modifier = Modifier.fillMaxWidth().nineSlice(R.drawable.ui_panel).padding(artDp(10)),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Adopt a Pet", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "This kitten is looking for a home. What will you call it?",
                    color = InkSoft,
                    textAlign = TextAlign.Center,
                )
                NameField(s.name, vm::setName)
                PixelButton("Adopt", onClick = { vm.adopt(onAdopt) }, enabled = s.canSubmit)
                Text("Cat (more species coming soon)", style = MaterialTheme.typography.labelMedium, color = InkSoft)
            }
        }
    }
}

@Composable
private fun NameField(
    name: String,
    onNameChange: (String) -> Unit,
) {
    val style = MaterialTheme.typography.titleMedium
    BasicTextField(
        value = name,
        onValueChange = onNameChange,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Name, 1 to 20 characters" },
        singleLine = true,
        textStyle = style.copy(textAlign = TextAlign.Center),
        cursorBrush = SolidColor(Rose),
        decorationBox = { field ->
            Box(
                Modifier.nineSlice(R.drawable.ui_card).padding(horizontal = 16.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (name.isEmpty()) Text("Name (1–20 characters)", color = InkSoft.copy(alpha = 0.7f))
                field()
            }
        },
    )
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

@Composable
private fun KittenInABox() {
    val scale = rememberPixelScale()
    Box(Modifier.size(artDp(68), artDp(66))) {
        PixelImage(R.drawable.box_back, contentDescription = null, modifier = Modifier.align(Alignment.BottomCenter))
        AnimatedSprite(
            CatAnimations.forStage(GrowthStage.BABY).sit,
            scale,
            modifier = Modifier.offset(x = artDp(3), y = artDp(-13)).size(artDp(HabitatLayout.CELL)),
        )
        PixelImage(
            R.drawable.box_front,
            contentDescription = "A kitten peeking out of a cardboard box",
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}
