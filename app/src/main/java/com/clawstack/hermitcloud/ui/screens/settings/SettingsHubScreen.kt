package com.clawstack.hermitcloud.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.clawstack.hermitcloud.BuildConfig
import com.clawstack.hermitcloud.ui.theme.LocalHermitColors

@Composable
fun SettingsHubScreen(
    viewModel: SettingsViewModel,
    onNavigateProfile: () -> Unit,
    onNavigateAppearance: () -> Unit,
    onNavigateSecurity: () -> Unit,
    onNavigateServerBackup: () -> Unit,
    onNavigateLobsterKeys: () -> Unit,
    onLoggedOut: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val settings by viewModel.appSettings.collectAsState()
    val hasActiveSession by viewModel.container.hasActiveSession.collectAsState()
    val hasPin = viewModel.container.deviceVault.hasPinConfigured()
    val colors = LocalHermitColors.current

    val username = state.me?.username ?: viewModel.container.deviceVault.getUsername() ?: "owner"
    val serverUrl = viewModel.container.deviceVault.getServerUrl() ?: "Local-Only"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgBase)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.bgSurface)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textMain
                )
                Text(
                    text = if (hasActiveSession) "@$username · $serverUrl" else "Local-Only Gallery · No server connected",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.borderSubtle)

        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            SettingsNavRow(
                icon = Icons.Default.Person,
                tint = colors.primaryAccent,
                title = "Profile & Storage Quota",
                subtitle = if (hasActiveSession) {
                    state.me?.displayName?.ifBlank { "@$username" } ?: "@$username"
                } else {
                    "Connect a server to manage cloud profile & quota"
                },
                onClick = onNavigateProfile
            )
            SettingsNavRow(
                icon = Icons.Default.Palette,
                tint = colors.primaryAccent,
                title = "Appearance & Grid",
                subtitle = "${settings.themeMode.name} · ${settings.themeAccent.label}",
                onClick = onNavigateAppearance
            )
            SettingsNavRow(
                icon = Icons.Default.Security,
                tint = colors.primaryAccent,
                title = "Security & Auto-Lock",
                subtitle = "Biometrics, 6-digit PIN, FLAG_SECURE & Panic Wipe",
                onClick = onNavigateSecurity
            )
            SettingsNavRow(
                icon = Icons.Default.CloudUpload,
                tint = colors.primaryAccent,
                title = "Server & Camera Auto-Backup",
                subtitle = when {
                    !hasActiveSession -> "Local-only mode · Tap to connect server"
                    settings.autoBackupEnabled -> "Connected · Auto-Backup ON"
                    else -> "Connected · Manual Photo Picker only"
                },
                onClick = onNavigateServerBackup
            )
            SettingsNavRow(
                icon = Icons.Default.Key,
                tint = colors.agentAccent,
                title = "LobsterKeys©™ (lb-)",
                subtitle = if (hasActiveSession) {
                    "${state.lobsterKeys.count { it.revokedAt == null }} active Layer-2 agent keys"
                } else {
                    "Connect a server in Server & Auto-Backup to manage keys"
                },
                onClick = onNavigateLobsterKeys
            )

            Spacer(modifier = Modifier.height(8.dp))

            if (hasActiveSession || hasPin) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { viewModel.container.vaultLockManager.lockVaultNow() },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Lock Shell")
                    }
                    if (hasActiveSession) {
                        OutlinedButton(
                            onClick = { viewModel.signOut(onLoggedOut) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Disconnect", color = colors.danger)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "HermitCloud Mobile v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) · ClawStack Studios©™ · Zero ML · AGPL-3.0",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted
            )
        }
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val colors = LocalHermitColors.current
    val shape = RoundedCornerShape(12.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.bgSurface)
            .border(1.dp, colors.borderSubtle, shape)
            .clickable(onClick = onClick)
            .padding(16.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.textMain
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = colors.textMuted)
    }
}
