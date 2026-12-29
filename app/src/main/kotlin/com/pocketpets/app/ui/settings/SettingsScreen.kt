package com.pocketpets.app.ui.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pocketpets.app.BuildConfig
import com.pocketpets.app.R
import com.pocketpets.app.ui.pixel.PixelButton
import com.pocketpets.app.ui.pixel.PixelIconButton
import com.pocketpets.app.ui.pixel.PixelToggleRow
import com.pocketpets.app.ui.pixel.artDp
import com.pocketpets.app.ui.pixel.drawArt
import com.pocketpets.app.ui.pixel.nineSlice
import com.pocketpets.app.ui.pixel.rememberArt
import com.pocketpets.app.ui.pixel.rememberPixelScale
import com.pocketpets.app.ui.theme.InkSoft

@Composable
fun SettingsScreen(
    vm: SettingsViewModel,
    onBack: () -> Unit,
    onOpenLicences: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s by vm.settings.collectAsState()
    val sounds by vm.soundsOn.collectAsState()
    val vibration by vm.vibrationOn.collectAsState()
    Box(modifier.fillMaxSize()) {
        WallpaperBackground()
        val current = s ?: return@Box
        val soundsOn = sounds ?: return@Box
        val vibrationOn = vibration ?: return@Box
        Page("Settings", onBack) {
            Section("Sound and touch") {
                PixelToggleRow("Sounds", soundsOn, vm::setSoundsOn)
                PixelToggleRow("Vibration", vibrationOn, vm::setVibrationOn)
            }
            Section("Notifications") {
                PixelToggleRow("All notifications", current.masterOn, { vm.update(current.copy(masterOn = it)) })
                PixelToggleRow("Hungry alerts", current.hungryOn, { vm.update(current.copy(hungryOn = it)) })
                PixelToggleRow("Dirty alerts", current.dirtyOn, { vm.update(current.copy(dirtyOn = it)) })
                PixelToggleRow("Sad alerts", current.sadOn, { vm.update(current.copy(sadOn = it)) })
                Text(
                    "Quiet hours: ${current.quietStartHour}:00–${current.quietEndHour}:00",
                    modifier = Modifier.padding(top = 8.dp),
                    color = InkSoft,
                )
            }
            Section("About") {
                Text("Version ${BuildConfig.VERSION_NAME}", color = InkSoft)
                PixelButton(
                    "Licences",
                    onClick = onOpenLicences,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    quiet = true,
                )
            }
        }
    }
}

/** Panels below each other, under one with the [title] and the way back. */
@Composable
internal fun Page(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(artDp(3)),
        verticalArrangement = Arrangement.spacedBy(artDp(3)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().nineSlice(R.drawable.ui_panel).padding(artDp(7)),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PixelIconButton(R.drawable.ic_back, contentDescription = "Back", onClick = onBack)
            Text(title, style = MaterialTheme.typography.titleLarge)
        }
        content()
    }
}

@Composable
internal fun Section(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxWidth().nineSlice(R.drawable.ui_panel).padding(artDp(9))) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        content()
    }
}

@Composable
internal fun WallpaperBackground() {
    val wall = rememberArt(R.drawable.wall)
    val scale = rememberPixelScale()
    Canvas(Modifier.fillMaxSize()) {
        for (y in 0..size.height.toInt() / scale step wall.height) {
            for (x in 0..size.width.toInt() / scale step wall.width) drawArt(wall, x, y, scale)
        }
    }
}
