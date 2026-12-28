package com.pocketpets.app.ui.nav

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pocketpets.app.R
import com.pocketpets.app.ui.pet.EmptyRoom
import com.pocketpets.app.ui.pixel.artDp
import com.pocketpets.app.ui.pixel.nineSlice
import com.pocketpets.app.ui.theme.InkSoft

/** All there is to see while this version of the app can't read the pets. It must not offer anything that writes. */
@Composable
fun PetsAreSafeScreen(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize()) {
        EmptyRoom()
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(artDp(6)),
            verticalArrangement = Arrangement.Center,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().nineSlice(R.drawable.ui_panel).padding(artDp(10)),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Your pets are safe", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                Text(
                    "But this version of the app can't open their door. " +
                        "Install the newest version, and you'll find them as you left them.",
                    color = InkSoft,
                    textAlign = TextAlign.Center,
                )
                Text("Please don't uninstall this one first: your pets would be gone.", textAlign = TextAlign.Center)
            }
        }
    }
}
