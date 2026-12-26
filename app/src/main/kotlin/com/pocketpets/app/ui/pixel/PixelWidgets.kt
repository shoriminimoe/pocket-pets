package com.pocketpets.app.ui.pixel

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.pocketpets.app.R
import com.pocketpets.app.ui.theme.Cream
import com.pocketpets.app.ui.theme.Ink

/** Called whenever a button, switch or menu row is used, on top of what that does. */
val LocalClickSound = staticCompositionLocalOf<() -> Unit> { {} }

/** [action], with a click. For anything that works like a button. */
@Composable
fun clicking(action: () -> Unit): () -> Unit {
    val click = LocalClickSound.current
    return {
        click()
        action()
    }
}

/** Chunky button whose face sinks onto its lip while pressed. A [quiet] one is for what matters less than the button beside it. */
@Composable
fun PixelButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    quiet: Boolean = false,
) {
    val scale = rememberPixelScale()
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val skin =
        when {
            !enabled -> R.drawable.ui_button_off
            quiet && pressed -> R.drawable.ui_button_quiet_pressed
            quiet -> R.drawable.ui_button_quiet
            pressed -> R.drawable.ui_button_pressed
            else -> R.drawable.ui_button
        }
    Box(
        modifier =
            modifier
                .heightIn(min = 52.dp)
                .nineSlice(skin)
                .clickable(interactions, indication = null, enabled = enabled, role = Role.Button, onClick = clicking(onClick))
                .padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            modifier = Modifier.offset { IntOffset(0, if (pressed && enabled) 0 else -scale) },
            style = MaterialTheme.typography.titleMedium,
            color = if (enabled && !quiet) Cream else Ink,
        )
    }
}

/** Square icon button; [contentDescription] names it for screen readers. */
@Composable
fun PixelIconButton(
    @DrawableRes icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale = rememberPixelScale()
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    Box(
        modifier =
            modifier
                .size(maxOf(artDp(21), 48.dp))
                .nineSlice(R.drawable.ui_icon_button)
                .clickable(interactions, indication = null, role = Role.Button, onClick = clicking(onClick))
                .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        PixelImage(icon, contentDescription = null, modifier = Modifier.offset { IntOffset(0, if (pressed) 0 else -scale) })
    }
}

/** A labelled on/off row; the whole row is the touch target. */
@Composable
fun PixelToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val click = LocalClickSound.current
    val onToggle = { on: Boolean ->
        click()
        onCheckedChange(on)
    }
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .toggleable(value = checked, role = Role.Switch, onValueChange = onToggle),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f).padding(end = 8.dp))
        PixelImage(if (checked) R.drawable.ui_toggle_on else R.drawable.ui_toggle_off, contentDescription = null)
    }
}
