package com.pocketpets.app.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import com.pocketpets.app.R

/** The font's licence, which asks to come along with every copy of the font. */
@Composable
fun LicencesScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val licence =
        remember(resources) {
            paragraphsOf(resources.openRawResource(R.raw.jersey10_ofl).bufferedReader().use { it.readText() })
        }
    Box(modifier.fillMaxSize()) {
        WallpaperBackground()
        Page("Licences", onBack) {
            Section("The font, Jersey 10") {
                for (paragraph in licence) Text(paragraph, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

/** Undoes the line breaks of a licence, which are made for a wide screen, and drops its ruled lines. */
internal fun paragraphsOf(licence: String): List<String> {
    val paragraphs = mutableListOf<String>()
    var isOpen = false
    for (line in licence.lines().map(String::trim)) {
        if (line.all { it == '-' }) {
            isOpen = false
            continue
        }
        if (isOpen) paragraphs[paragraphs.lastIndex] += " $line" else paragraphs += line
        val isHeading = !isOpen && line.length < LONGEST_HEADING && line.none(Char::isLowerCase)
        isOpen = !isHeading
    }
    return paragraphs
}

/** In characters. A shorter line in capitals is a heading, a longer one is the start of a paragraph in capitals. */
private const val LONGEST_HEADING = 30
