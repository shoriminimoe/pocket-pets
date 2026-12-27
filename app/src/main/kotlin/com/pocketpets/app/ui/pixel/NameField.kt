package com.pocketpets.app.ui.pixel

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pocketpets.app.R
import com.pocketpets.app.ui.theme.InkSoft
import com.pocketpets.app.ui.theme.Rose

/** Where a pet's name is typed. The cursor starts behind the name that is already there. */
@Composable
fun NameField(
    name: String,
    onNameChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val style = MaterialTheme.typography.titleMedium
    var typed by remember { mutableStateOf(TextFieldValue(name, TextRange(name.length))) }
    BasicTextField(
        value = if (typed.text == name) typed else TextFieldValue(name, TextRange(name.length)),
        onValueChange = {
            typed = it
            if (it.text != name) onNameChange(it.text)
        },
        modifier = modifier.fillMaxWidth().semantics { contentDescription = "Name, 1 to 20 characters" },
        singleLine = true,
        textStyle = style.copy(textAlign = TextAlign.Center),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = keyboardActions,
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
