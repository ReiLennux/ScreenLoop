package org.screenloop.player.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.screenloop.player.R

private const val TvFontScale = 1.15f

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

private fun TextStyle.forTv(weight: FontWeight? = null): TextStyle = copy(
    fontFamily = DmSans,
    fontWeight = weight ?: this.fontWeight,
    fontSize = (fontSize.value * TvFontScale).sp,
    lineHeight = (lineHeight.value * TvFontScale).sp,
)

val AppTypography = Typography(
    displayLarge = baseline.displayLarge.forTv(),
    displayMedium = baseline.displayMedium.forTv(),
    displaySmall = baseline.displaySmall.forTv(),
    headlineLarge = baseline.headlineLarge.forTv(FontWeight.Bold),
    headlineMedium = baseline.headlineMedium.forTv(FontWeight.Bold),
    headlineSmall = baseline.headlineSmall.forTv(FontWeight.Bold),
    titleLarge = baseline.titleLarge.forTv(FontWeight.SemiBold),
    titleMedium = baseline.titleMedium.forTv(FontWeight.SemiBold),
    titleSmall = baseline.titleSmall.forTv(FontWeight.SemiBold),
    bodyLarge = baseline.bodyLarge.forTv(FontWeight.Normal),
    bodyMedium = baseline.bodyMedium.forTv(FontWeight.Normal),
    bodySmall = baseline.bodySmall.forTv(FontWeight.Normal),
    labelLarge = baseline.labelLarge.forTv(FontWeight.SemiBold),
    labelMedium = baseline.labelMedium.forTv(FontWeight.Medium),
    labelSmall = baseline.labelSmall.forTv(FontWeight.Normal),
)

/** Estilo monospace del tema para direcciones IP y PIN. */
val Typography.monoHeadlineMedium: TextStyle
    get() = headlineMedium.copy(fontFamily = JetBrainsMono)

/** Estilo monospace del tema para direcciones IP. */
val Typography.monoTitleMedium: TextStyle
    get() = titleMedium.copy(fontFamily = JetBrainsMono)

/** Estilo monospace del tema para notas y diagnósticos. */
val Typography.monoLabelSmall: TextStyle
    get() = labelSmall.copy(fontFamily = JetBrainsMono)

/** Escala un estilo de la tipografía del tema según el tamaño de la pantalla. */
fun TextStyle.scaled(scale: Float): TextStyle = copy(
    fontSize = (fontSize.value * scale).sp,
    lineHeight = (lineHeight.value * scale).sp,
)
