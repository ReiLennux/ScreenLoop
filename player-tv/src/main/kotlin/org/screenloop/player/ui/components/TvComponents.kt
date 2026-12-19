package org.screenloop.player.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.screenloop.player.ui.theme.PlayerTheme
import org.screenloop.player.ui.theme.monoHeadlineMedium

enum class TvButtonVariant {
    Primary,
    Tonal,
    Outlined,
    Danger,
}

enum class TvButtonSize {
    Regular,
    Compact,
}

enum class TvCardVariant {
    Flat,
    Tonal,
}

/**
 * Botón de TV con variantes semánticas y anillo de foco de 2 dp compartido.
 * El foco hace bringIntoView dentro del scroll que lo contiene.
 */
@Composable
fun TvActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: TvButtonVariant = TvButtonVariant.Tonal,
    size: TvButtonSize = TvButtonSize.Regular,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    alignStart: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    var focused by remember { mutableStateOf(false) }
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()

    val containerColor = when {
        !enabled -> colors.surfaceContainerHigh
        focused -> colors.primary
        else -> when (variant) {
            TvButtonVariant.Primary -> colors.primary
            TvButtonVariant.Tonal -> colors.primaryContainer
            TvButtonVariant.Outlined -> colors.surfaceContainerHigh
            TvButtonVariant.Danger -> colors.errorContainer
        }
    }
    val contentColor = when {
        !enabled -> colors.onSurfaceVariant.copy(alpha = 0.5f)
        focused -> colors.onPrimary
        else -> when (variant) {
            TvButtonVariant.Primary -> colors.onPrimary
            TvButtonVariant.Tonal -> colors.onPrimaryContainer
            TvButtonVariant.Outlined -> colors.onSurface
            TvButtonVariant.Danger -> colors.onErrorContainer
        }
    }
    val border = when {
        !enabled -> null
        focused -> BorderStroke(2.dp, colors.onSurface)
        variant == TvButtonVariant.Outlined -> BorderStroke(1.dp, colors.outlineVariant)
        else -> null
    }
    val compact = size == TvButtonSize.Compact
    val contentPadding = if (compact) {
        PaddingValues(horizontal = 14.dp, vertical = 8.dp)
    } else {
        PaddingValues(horizontal = 20.dp, vertical = 12.dp)
    }

    Button(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = if (compact) 40.dp else 50.dp)
            .bringIntoViewRequester(bringIntoViewRequester)
            .onFocusChanged { state ->
                focused = state.isFocused
                if (state.isFocused) {
                    scope.launch {
                        runCatching { bringIntoViewRequester.bringIntoView() }
                    }
                }
            },
        enabled = enabled,
        shape = shape,
        border = border,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = colors.surfaceContainerHigh,
            disabledContentColor = colors.onSurfaceVariant.copy(alpha = 0.5f),
        ),
        contentPadding = contentPadding,
    ) {
        Row(
            modifier = if (alignStart) Modifier.fillMaxWidth() else Modifier,
            horizontalArrangement = if (alignStart) Arrangement.Start else Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(if (compact) 18.dp else 20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Tarjeta base de sección: plana o tonal, con cabecera opcional y sin scroll
 * propio para que toda la pantalla use un único scroll.
 */
@Composable
fun SettingsSectionCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    supportingText: String? = null,
    icon: ImageVector? = null,
    variant: TvCardVariant = TvCardVariant.Tonal,
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val container = if (variant == TvCardVariant.Tonal) {
        colors.surfaceContainerHigh
    } else {
        colors.surfaceContainer
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = container,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (title != null || supportingText != null || icon != null || action != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (icon != null) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(colors.primaryContainer, MaterialTheme.shapes.medium),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = colors.onPrimaryContainer,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        if (title != null) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.onSurface,
                            )
                        }
                        if (supportingText != null) {
                            Text(
                                text = supportingText,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                    action?.invoke()
                }
            }
            content()
        }
    }
}

/** Fila de acciones que envuelve botones a otra línea cuando falta ancho. */
@Composable
fun TvActionFlow(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        content()
    }
}

/**
 * Fila de ajuste reutilizable: icono, título, apoyo y acción opcional.
 * En contenedores estrechos apila la acción debajo del texto.
 */
@Composable
fun TvSettingRow(
    title: String,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    icon: ImageVector? = null,
    action: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        val stacked = maxWidth < 480.dp
        if (stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (icon != null) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    SettingRowText(
                        title = title,
                        supportingText = supportingText,
                        modifier = Modifier.weight(1f),
                    )
                }
                action?.invoke()
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                SettingRowText(
                    title = title,
                    supportingText = supportingText,
                    modifier = Modifier.weight(1f),
                )
                action?.invoke()
            }
        }
    }
}

@Composable
private fun SettingRowText(
    title: String,
    supportingText: String?,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = modifier) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = colors.onSurface,
        )
        if (supportingText != null) {
            Text(
                text = supportingText,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

/**
 * Grupo de opciones con FlowRow: los botones bajan a otra línea cuando falta
 * ancho en vez de forzar el mínimo intrínseco de un ButtonGroup.
 */
@Composable
fun <T> TvOptionGroup(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    firstItemFocusRequester: FocusRequester? = null,
) {
    val labels = mutableListOf<String>()
    for (option in options) {
        labels += label(option)
    }
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (index in options.indices) {
            val option = options[index]
            TvActionButton(
                label = labels[index],
                variant = if (option == selected) {
                    TvButtonVariant.Tonal
                } else {
                    TvButtonVariant.Outlined
                },
                modifier = if (index == 0 && firstItemFocusRequester != null) {
                    Modifier.focusRequester(firstItemFocusRequester)
                } else {
                    Modifier
                },
                onClick = { onSelect(option) },
            )
        }
    }
}

/**
 * Campo de texto tonal con etiqueta externa estática (sin label flotante que
 * choque con el borde) y bringIntoView al recibir foco.
 */
@Composable
fun TvTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
    isError: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (isError) colors.error else colors.onSurfaceVariant,
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewRequester(bringIntoViewRequester)
                .onFocusChanged { state ->
                    focused = state.isFocused
                    if (state.isFocused) {
                        scope.launch {
                            runCatching { bringIntoViewRequester.bringIntoView() }
                        }
                    }
                },
            enabled = enabled,
            singleLine = true,
            isError = isError,
            placeholder = if (placeholder != null) {
                {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.onSurfaceVariant,
                    )
                }
            } else {
                null
            },
            leadingIcon = if (leadingIcon != null) {
                {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = if (focused) colors.primary else colors.onSurfaceVariant,
                    )
                }
            } else {
                null
            },
            shape = MaterialTheme.shapes.medium,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = colors.surface,
                unfocusedContainerColor = colors.surface,
                disabledContainerColor = colors.surfaceContainerHigh,
                focusedBorderColor = colors.primary,
                unfocusedBorderColor = colors.outlineVariant,
                disabledBorderColor = colors.outlineVariant,
                cursorColor = colors.primary,
            ),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
        )
    }
}

/**
 * PIN en JetBrains Mono, una sola línea y con espacios no separables para que
 * nunca se parta en dos líneas.
 */
@Composable
fun TvPinDisplay(
    pin: String,
    modifier: Modifier = Modifier,
    prefix: String? = null,
) {
    val groupedPin = pin.chunked(3).joinToString("\u00A0")
    Text(
        text = if (prefix != null) "$prefix\u00A0$groupedPin" else groupedPin,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        style = MaterialTheme.typography.monoHeadlineMedium,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        modifier = modifier
            .background(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.medium,
            )
            .padding(horizontal = 14.dp, vertical = 6.dp),
    )
}

@Preview(name = "Opciones 186dp", widthDp = 186, heightDp = 320, showBackground = true)
@Composable
private fun TvOptionGroupNarrowPreview() {
    PlayerTheme {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            TvOptionGroup(
                options = listOf("Ajustar", "Llenar", "Rotar", "Ambiente"),
                selected = "Ambiente",
                label = { it },
                onSelect = {},
            )
        }
    }
}
