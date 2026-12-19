package org.screenloop.player.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.screenloop.player.R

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

private fun dmStyle(size: Int, lineHeight: Int, weight: FontWeight): TextStyle = TextStyle(
    fontFamily = DmSans,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
)

/**
 * Escala tipográfica de TV pensada para 960x540 dp y lectura a 3 metros.
 * Los tamaños en sp respetan el escalado de fuente del sistema.
 */
val AppTypography = Typography(
    displayLarge = dmStyle(57, 64, FontWeight.Bold),
    displayMedium = dmStyle(45, 52, FontWeight.Bold),
    displaySmall = dmStyle(36, 44, FontWeight.Bold),
    headlineLarge = dmStyle(36, 44, FontWeight.Bold),
    headlineMedium = dmStyle(30, 38, FontWeight.Bold),
    headlineSmall = dmStyle(26, 34, FontWeight.Bold),
    titleLarge = dmStyle(24, 30, FontWeight.SemiBold),
    titleMedium = dmStyle(20, 26, FontWeight.SemiBold),
    titleSmall = dmStyle(18, 24, FontWeight.SemiBold),
    bodyLarge = dmStyle(18, 24, FontWeight.Normal),
    bodyMedium = dmStyle(16, 22, FontWeight.Normal),
    bodySmall = dmStyle(15, 20, FontWeight.Normal),
    labelLarge = dmStyle(16, 22, FontWeight.SemiBold),
    labelMedium = dmStyle(15, 20, FontWeight.Medium),
    labelSmall = dmStyle(14, 18, FontWeight.Normal),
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
