package com.clawstack.hermitcloud.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.clawstack.hermitcloud.BuildConfig
import com.clawstack.hermitcloud.data.local.AppSettings
import com.clawstack.hermitcloud.data.remote.models.MeResponseDto
import com.clawstack.hermitcloud.di.AppContainer
import com.clawstack.hermitcloud.ui.theme.LocalHermitColors
import kotlinx.coroutines.launch

/**
 * Right-side slide-in drawer rendered inside MainActivity's root Box strictly beneath LockScreen.
 * Hosts Account / Storage Quota (or Local-First Connect CTA), Lock Shell, Disconnect,
 * 4 Settings destinations, and Trash Bin.
 */
@Composable
fun ProfileSlideDrawer(
    visible: Boolean,
    container: AppContainer,
    appSettings: AppSettings,
    onDismiss: () -> Unit,
    onConnectServer: () -> Unit,
    onNavigateProfile: () -> Unit,
    onNavigateAppearance: () -> Unit,
    onNavigateSecurity: () -> Unit,
    onNavigateServerBackup: () -> Unit,
    onNavigateTrash: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalHermitColors.current
    val scope = rememberCoroutineScope()
    val hasActiveSession by container.hasActiveSession.collectAsState()
    val hasPin = remember(visible) { container.deviceVault.hasPinConfigured() }
    var me by remember { mutableStateOf<MeResponseDto?>(null) }

    LaunchedEffect(visible, hasActiveSession) {
        if (visible && hasActiveSession) {
            runCatching { container.apiClient.getMe() }.onSuccess { me = it }
        } else if (!hasActiveSession) {
            me = null
        }
    }

    val displayName = me?.displayName?.takeIf { it.isNotBlank() }
        ?: container.deviceVault.getDisplayName()
    val username = me?.username ?: container.deviceVault.getUsername()
    val serverUrl = container.deviceVault.getServerUrl()
    val initials = if (hasActiveSession) computeProfileInitials(displayName, username) else null

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.52f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(max = 328.dp)
                    .fillMaxWidth(0.86f)
                    .background(colors.bgBase)
                    .border(1.dp, colors.borderSubtle)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .systemBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Vault & Settings",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textMain,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close drawer", tint = colors.textSecondary)
                    }
                }

                // Account / Local-First Header Card
                val cardShape = RoundedCornerShape(14.dp)
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(colors.bgSurface)
                        .border(1.dp, colors.borderSubtle, cardShape)
                        .padding(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(
                                    if (!initials.isNullOrBlank()) colors.primaryAccent.copy(alpha = 0.18f)
                                    else colors.bgElevated
                                )
                                .border(
                                    1.dp,
                                    if (!initials.isNullOrBlank()) colors.primaryAccent else colors.borderSubtle,
                                    CircleShape
                                )
                        ) {
                            if (!initials.isNullOrBlank()) {
                                Text(
                                    text = initials,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primaryAccent
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.PersonOutline,
                                    contentDescription = null,
                                    tint = colors.textSecondary
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (hasActiveSession) {
                                    displayName?.ifBlank { "@${username ?: "owner"}" } ?: "@${username ?: "owner"}"
                                } else {
                                    "Local-First Mode"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textMain,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (hasActiveSession) {
                                    "@${username ?: "owner"} · ${serverUrl ?: "Connected"}"
                                } else {
                                    "On-device gallery · No server connected"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (!hasActiveSession) {
                        Button(
                            onClick = {
                                onDismiss()
                                onConnectServer()
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primaryAccent),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Connect Server", fontWeight = FontWeight.SemiBold)
                        }
                    } else {
                        val quotaBytes = me?.quotaBytes ?: 0L
                        val usedBytes = me?.usedBytes ?: 0L
                        if (quotaBytes > 0L) {
                            val usedMb = usedBytes / (1024f * 1024f)
                            val quotaGb = quotaBytes / (1024f * 1024f * 1024f)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "%.1f MB / %.1f GB".format(usedMb, quotaGb),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                                LinearProgressIndicator(
                                    progress = { (usedBytes.toFloat() / quotaBytes.toFloat()).coerceIn(0f, 1f) },
                                    color = colors.primaryAccent,
                                    trackColor = colors.bgElevated,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                )
                            }
                        }
                    }
                }

                // Sovereign Quick Actions
                if (hasActiveSession || hasPin) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                container.vaultLockManager.lockVaultNow()
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Lock Shell")
                        }
                        if (hasActiveSession) {
                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        container.apiClient.logout()
                                        container.performLogoutOrWipe(panicWipe = false)
                                        onDismiss()
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                            ) {
                                Text("Disconnect", color = colors.danger)
                            }
                        }
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = colors.borderSubtle)

                DrawerNavRow(
                    icon = Icons.Default.Person,
                    tint = colors.primaryAccent,
                    title = "Profile & Storage Quota",
                    subtitle = if (hasActiveSession) "@${username ?: "owner"}" else "Connect server to manage",
                    onClick = { onDismiss(); onNavigateProfile() }
                )
                DrawerNavRow(
                    icon = Icons.Default.Palette,
                    tint = colors.primaryAccent,
                    title = "Appearance & Grid",
                    subtitle = "${appSettings.themeMode.name} · ${appSettings.themeAccent.label}",
                    onClick = { onDismiss(); onNavigateAppearance() }
                )
                DrawerNavRow(
                    icon = Icons.Default.Security,
                    tint = colors.primaryAccent,
                    title = "Security & Auto-Lock",
                    subtitle = "Biometrics, 6-digit PIN & Panic Wipe",
                    onClick = { onDismiss(); onNavigateSecurity() }
                )
                DrawerNavRow(
                    icon = Icons.Default.CloudUpload,
                    tint = colors.primaryAccent,
                    title = "Server & Camera Auto-Backup",
                    subtitle = when {
                        !hasActiveSession -> "Local-only · Tap to connect"
                        appSettings.autoBackupEnabled -> "Connected · Auto-Backup ON"
                        else -> "Connected · Photo Picker only"
                    },
                    onClick = { onDismiss(); onNavigateServerBackup() }
                )
                DrawerNavRow(
                    icon = Icons.Default.DeleteOutline,
                    tint = colors.danger,
                    title = "Trash Bin",
                    subtitle = "60-day Cloud · 30-day Device OS Trash",
                    onClick = { onDismiss(); onNavigateTrash() }
                )

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "HermitCloud Mobile v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) · Zero ML · AGPL-3.0",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
            }
        }
    }
}

@Composable
private fun DrawerNavRow(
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
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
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
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = colors.textMuted)
    }
}
