package org.screenloop.controller.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import org.screenloop.controller.R

private val DmSans = FontFamily(
    Font(R.font.dm_sans_regular, FontWeight.Normal),
    Font(R.font.dm_sans_medium, FontWeight.Medium),
    Font(R.font.dm_sans_semibold, FontWeight.SemiBold),
    Font(R.font.dm_sans_bold, FontWeight.Bold),
)

private val JetBrainsMono = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
    Font(R.font.jetbrains_mono_semibold, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
)

private val baseline = Typography()

private fun TextStyle.forApp(weight: FontWeight? = null): TextStyle = copy(
    fontFamily = DmSans,
    fontWeight = weight ?: this.fontWeight,
)

val AppTypography = Typography(
    displayLarge = baseline.displayLarge.forApp(),
    displayMedium = baseline.displayMedium.forApp(),
    displaySmall = baseline.displaySmall.forApp(),
    headlineLarge = baseline.headlineLarge.forApp(FontWeight.SemiBold),
    headlineMedium = baseline.headlineMedium.forApp(FontWeight.SemiBold),
    headlineSmall = baseline.headlineSmall.forApp(FontWeight.SemiBold),
    titleLarge = baseline.titleLarge.forApp(FontWeight.SemiBold),
    titleMedium = baseline.titleMedium.forApp(FontWeight.SemiBold),
    titleSmall = baseline.titleSmall.forApp(FontWeight.SemiBold),
    bodyLarge = baseline.bodyLarge.forApp(FontWeight.Normal),
    bodyMedium = baseline.bodyMedium.forApp(FontWeight.Normal),
    bodySmall = baseline.bodySmall.forApp(FontWeight.Normal),
    labelLarge = baseline.labelLarge.forApp(FontWeight.Medium),
    labelMedium = baseline.labelMedium.forApp(FontWeight.Medium),
    labelSmall = baseline.labelSmall.forApp(FontWeight.Medium),
)

/** Estilo monospace del tema para campos de IP y PIN. */
val Typography.monoBodyLarge: TextStyle
    get() = bodyLarge.copy(fontFamily = JetBrainsMono)

/** Estilo monospace del tema para direcciones IP y metadatos. */
val Typography.monoBodySmall: TextStyle
    get() = bodySmall.copy(fontFamily = JetBrainsMono)
