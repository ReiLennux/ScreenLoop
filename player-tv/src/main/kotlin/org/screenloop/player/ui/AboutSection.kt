package org.screenloop.player.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.screenloop.player.BuildConfig
import org.screenloop.player.R
import org.screenloop.player.ui.components.SettingsSectionCard
import org.screenloop.player.ui.components.TvActionButton
import org.screenloop.player.ui.components.TvActionFlow
import org.screenloop.player.ui.components.TvButtonSize
import org.screenloop.player.ui.components.TvButtonVariant
import org.screenloop.player.ui.components.TvSettingRow

private const val REPOSITORY_URL = "https://github.com/ReiLennux/ScreenLoop"
private const val ISSUES_URL = "$REPOSITORY_URL/issues"
private const val PRIVACY_URL = "https://reilennux.github.io/ScreenLoop/privacidad.html"

/**
 * Sección de ajustes con información de la app, autoría y créditos.
 */
@Composable
internal fun AboutSection() {
    val context = LocalContext.current
    val versionName = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: BuildConfig.VERSION_NAME
    }
    val colors = MaterialTheme.colorScheme

    SettingsSectionCard(
        title = stringResource(R.string.about_header_title),
        icon = Icons.Default.Info,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BrandLogo(modifier = Modifier.size(88.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.onSurface,
                )
                Text(
                    text = "v$versionName",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary,
                )
                Text(
                    text = stringResource(R.string.about_author),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
        }
        Text(
            text = stringResource(R.string.about_description),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.about_local_note),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }

    SettingsSectionCard(
        title = stringResource(R.string.about_info_title),
        icon = Icons.Default.Info,
    ) {
        TvSettingRow(
            title = stringResource(R.string.about_version),
            supportingText = "v$versionName",
        )
        HorizontalDivider(color = colors.outlineVariant)
        TvSettingRow(
            title = stringResource(R.string.about_author_label),
            supportingText = stringResource(R.string.about_author_name),
        )
        HorizontalDivider(color = colors.outlineVariant)
        TvSettingRow(
            title = stringResource(R.string.about_license),
            supportingText = stringResource(R.string.about_license_value),
        )
        HorizontalDivider(color = colors.outlineVariant)
        TvSettingRow(
            title = stringResource(R.string.about_source),
            supportingText = stringResource(R.string.about_source_url),
        )
    }

    SettingsSectionCard(
        title = stringResource(R.string.about_credits_title),
        icon = Icons.Default.Star,
    ) {
        Text(
            text = stringResource(R.string.about_credits_body),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
        )
        TvActionFlow(modifier = Modifier.fillMaxWidth()) {
            TvActionButton(
                label = stringResource(R.string.action_view_source),
                icon = Icons.Default.Link,
                variant = TvButtonVariant.Primary,
                size = TvButtonSize.Compact,
                onClick = { openLink(context, REPOSITORY_URL) },
            )
            TvActionButton(
                label = stringResource(R.string.action_report_issue),
                variant = TvButtonVariant.Outlined,
                size = TvButtonSize.Compact,
                onClick = { openLink(context, ISSUES_URL) },
            )
            TvActionButton(
                label = stringResource(R.string.action_privacy_policy),
                icon = Icons.Default.Lock,
                variant = TvButtonVariant.Outlined,
                size = TvButtonSize.Compact,
                onClick = { openLink(context, PRIVACY_URL) },
            )
        }
    }
}

@Composable
private fun BrandLogo(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF10152B), Color(0xFF0A0A0C)),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = stringResource(R.string.about_logo_cd),
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp),
        )
    }
}

private fun openLink(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    runCatching { context.startActivity(intent) }
        .onFailure {
            Toast.makeText(context, R.string.error_no_browser, Toast.LENGTH_SHORT).show()
        }
}
