package com.pocketpets.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.pocketpets.app.R

/** Jersey 10, SIL Open Font License 1.1 (docs/licenses/Jersey10-OFL.txt). */
val PixelFont = FontFamily(Font(R.font.jersey_10))

private fun pixelStyle(
    size: TextUnit,
    line: TextUnit,
) = TextStyle(fontFamily = PixelFont, fontSize = size, lineHeight = line)

val PocketPetsTypography =
    Typography(
        headlineMedium = pixelStyle(42.sp, 44.sp),
        titleLarge = pixelStyle(32.sp, 34.sp),
        titleMedium = pixelStyle(26.sp, 28.sp),
        bodyLarge = pixelStyle(22.sp, 24.sp),
        bodyMedium = pixelStyle(20.sp, 22.sp),
        labelLarge = pixelStyle(20.sp, 22.sp),
        labelMedium = pixelStyle(18.sp, 20.sp),
    )
