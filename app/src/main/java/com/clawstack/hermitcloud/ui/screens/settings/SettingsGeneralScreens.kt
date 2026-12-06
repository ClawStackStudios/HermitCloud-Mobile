package com.clawstack.hermitcloud.ui.screens.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.clawstack.hermitcloud.data.local.ThemeAccent
import com.clawstack.hermitcloud.data.local.ThemeMode
import com.clawstack.hermitcloud.ui.theme.LocalHermitColors

@Composable
fun SettingsSubPageScaffold(
    title: String,
    onBackClick: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalHermitColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgBase)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.bgSurface)
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            IconButton(onClick = onBackClick) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = colors.textMain)
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textMain
            )
        }
        HorizontalDivider(thickness = 1.dp, color = colors.borderSubtle)
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(16.dp),
            content = content
        )
    }
}

@Composable
fun SettingsProfileScreen(
    viewModel: SettingsViewModel,
    onBackClick: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val colors = LocalHermitColors.current
    var displayName by remember(state.me?.displayName) {
        mutableStateOf(state.me?.displayName ?: "")
    }

    SettingsSubPageScaffold(title = "Profile & Quota", onBackClick = onBackClick) {
        val me = state.me
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.bgSurface)
                .border(1.dp, colors.borderSubtle, RoundedCornerShape(12.dp))
                .padding(16.dp)
        ) {
            Text("Sovereign Peer Identity", fontWeight = FontWeight.SemiBold, color = colors.textMain)
            Text(
                text = "@${me?.username ?: viewModel.container.deviceVault.getUsername() ?: "owner"}",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.primaryAccent
            )
            Text(
                text = "UUID: ${me?.uuid ?: viewModel.container.deviceVault.getOwnerUuid() ?: "—"}",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted
            )

            val usedMb = (me?.usedBytes ?: 0L) / (1024f * 1024f)
            val quotaBytes = me?.quotaBytes ?: 0L
            val quotaLabel = if (quotaBytes > 0L) {
                "%.1f MB / %.1f GB".format(usedMb, quotaBytes / (1024f * 1024f * 1024f))
            } else {
                "%.1f MB encrypted blobs stored (Unlimited peer quota)".format(usedMb)
            }
            Text("Storage: $quotaLabel", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
            if (quotaBytes > 0L) {
                LinearProgressIndicator(
                    progress = { ((me?.usedBytes ?: 0L).toFloat() / quotaBytes.toFloat()).coerceIn(0f, 1f) },
                    color = colors.primaryAccent,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        OutlinedTextField(
            value = displayName,
            onValueChange = { displayName = it },
            label = { Text("Display Name (Layer-2 MetadataGuard Encrypted)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = { viewModel.updateDisplayName(displayName) },
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) {
            Text("Save Profile")
        }

        if (!state.statusMessage.isNullOrBlank()) {
            Text(state.statusMessage!!, style = MaterialTheme.typography.bodySmall, color = colors.success)
        }
    }
}

@Composable
fun SettingsAppearanceScreen(
    viewModel: SettingsViewModel,
    onBackClick: () -> Unit
) {
    val settings by viewModel.appSettings.collectAsState()
    val colors = LocalHermitColors.current

    SettingsSubPageScaffold(title = "Appearance & Grid", onBackClick = onBackClick) {
        Text("Theme Polarity", fontWeight = FontWeight.SemiBold, color = colors.textMain)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            for (mode in ThemeMode.entries) {
                val selected = settings.themeMode == mode
                OutlinedButton(
                    onClick = { viewModel.setThemeMode(mode) },
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (selected) colors.primaryAccent.copy(alpha = 0.16f) else colors.bgSurface
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(mode.name, color = if (selected) colors.primaryAccent else colors.textSecondary)
                }
            }
        }

        Text("Reef Accent Swatch", fontWeight = FontWeight.SemiBold, color = colors.textMain)
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            for (accent in ThemeAccent.entries) {
                val swatchColor = Color(accent.hex)
                val selected = settings.themeAccent == accent
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(swatchColor)
                        .border(if (selected) 3.dp else 1.dp, if (selected) colors.textMain else colors.borderSubtle, CircleShape)
                        .clickable { viewModel.setThemeAccent(accent) }
                )
            }
        }

        SwitchRowCard(
            title = "Material You Dynamic Color (Android 12+)",
            subtitle = "Use wallpaper-derived palette instead of Reef Modernist swatches",
            checked = settings.dynamicColors,
            onCheckedChange = viewModel::setDynamicColors
        )

        SwitchRowCard(
            title = "Compact 4-Column Photo Grid",
            subtitle = "Display 4 thumbnails per row instead of 3",
            checked = settings.compactGrid,
            onCheckedChange = viewModel::setCompactGrid
        )
    }
}

@Composable
fun SettingsServerBackupScreen(
    viewModel: SettingsViewModel,
    onBackClick: () -> Unit,
    onOpenTrash: () -> Unit = {},
    onConnectServer: () -> Unit = {}
) {
    val settings by viewModel.appSettings.collectAsState()
    val state by viewModel.uiState.collectAsState()
    val hasActiveSession by viewModel.container.hasActiveSession.collectAsState()
    val trashed by viewModel.container.vaultRepository.observeTrashedAssets().collectAsState(initial = emptyList())
    val colors = LocalHermitColors.current
    val context = LocalContext.current

    var showFolderDialog by remember { mutableStateOf(false) }
    var deviceBuckets by remember {
        mutableStateOf<List<com.clawstack.hermitcloud.data.media.DeviceMediaBucket>>(emptyList())
    }

    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val hasFullMedia = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            grants[Manifest.permission.READ_MEDIA_IMAGES] == true ||
                grants[Manifest.permission.READ_MEDIA_VIDEO] == true
        } else {
            grants[Manifest.permission.READ_EXTERNAL_STORAGE] == true
        }
        val hasPartialOnly = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            !hasFullMedia &&
            grants["android.permission.READ_MEDIA_VISUAL_USER_SELECTED"] == true

        if (hasFullMedia) {
            viewModel.configureAutoBackup(
                context = context,
                enabled = true,
                wifiOnly = settings.autoBackupWifiOnly,
                chargingOnly = settings.autoBackupChargingOnly
            )
            if (settings.autoBackupAllFolders || settings.autoBackupBucketIds.isNotEmpty()) {
                viewModel.triggerBackupNow(context)
            } else {
                deviceBuckets = com.clawstack.hermitcloud.data.media.MediaDiscoveryScanner.listDeviceBuckets(context)
                showFolderDialog = true
                viewModel.setStatusMessage("Select at least one folder to back up.")
            }
        } else if (hasPartialOnly) {
            viewModel.setStatusMessage(
                "Partial photo access granted — select 'Allow all' in App Settings for automatic Camera Roll backup."
            )
        } else {
            viewModel.setStatusMessage("Media permission denied — Auto-Backup remains disabled.")
        }
    }

    val workInfos by androidx.work.WorkManager.getInstance(context)
        .getWorkInfosForUniqueWorkFlow(com.clawstack.hermitcloud.data.repository.AutoBackupWorker.IMMEDIATE_WORK_NAME)
        .collectAsState(initial = emptyList())

    SettingsSubPageScaffold(title = "Server & Auto-Backup", onBackClick = onBackClick) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.bgSurface)
                .border(1.dp, colors.borderSubtle, RoundedCornerShape(12.dp))
                .padding(16.dp)
        ) {
            Text(
                text = if (hasActiveSession) "Bound Carapace Endpoint" else "Local-Only Mode (No Server Connected)",
                fontWeight = FontWeight.SemiBold,
                color = colors.textMain
            )
            Text(
                text = if (hasActiveSession) {
                    "${viewModel.container.deviceVault.getServerUrl() ?: "Connected"} · @${viewModel.container.deviceVault.getUsername() ?: "owner"}"
                } else {
                    "Browse local device photos with zero account required. Connect a HermitCloud server anytime for zero-knowledge backup."
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (hasActiveSession) colors.primaryAccent else colors.textSecondary
            )
            if (hasActiveSession) {
                Text(
                    text = "Auto-backed up items on this device: ${state.backedUpMediaCount}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                OutlinedButton(
                    onClick = { viewModel.signOut {} },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Disconnect Server (Stay Local)", color = colors.danger)
                }
            } else {
                Button(
                    onClick = onConnectServer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Connect HermitCloud Server")
                }
            }
            val activeWork = workInfos.firstOrNull()
            if (activeWork != null) {
                val done = activeWork.progress.getInt(com.clawstack.hermitcloud.data.repository.AutoBackupWorker.KEY_DONE, 0)
                val total = activeWork.progress.getInt(com.clawstack.hermitcloud.data.repository.AutoBackupWorker.KEY_TOTAL, 0)
                val label = when {
                    activeWork.state == androidx.work.WorkInfo.State.RUNNING && total > 0 ->
                        "Syncing: $done / $total encrypted"
                    activeWork.state == androidx.work.WorkInfo.State.RUNNING -> "Scanning Camera Roll…"
                    activeWork.state == androidx.work.WorkInfo.State.ENQUEUED -> "Waiting for network/battery constraints…"
                    else -> "Status: ${activeWork.state.name}"
                }
                Text(label, style = MaterialTheme.typography.labelSmall, color = colors.primaryAccent)
            }
        }

        if (!state.statusMessage.isNullOrBlank()) {
            Text(
                text = state.statusMessage!!,
                style = MaterialTheme.typography.bodySmall,
                color = colors.primaryAccent
            )
        }

        SwitchRowCard(
            title = "Trust Self-Signed Home-Lab TLS",
            subtitle = "Allow private LAN / Tailscale X.509 certificates",
            checked = settings.allowSelfSignedCerts,
            onCheckedChange = viewModel::setAllowSelfSignedCerts
        )

        SwitchRowCard(
            title = "Opt-In Background Camera Auto-Backup",
            subtitle = if (hasActiveSession) {
                "Encrypt & upload Camera Roll photos & videos via WorkManager (HMAC deduplicated)"
            } else {
                "Connect a HermitCloud server above first to enable encrypted backup"
            },
            checked = settings.autoBackupEnabled,
            onCheckedChange = { enable ->
                if (enable && !hasActiveSession) {
                    viewModel.setStatusMessage("Connect a HermitCloud server above first to enable Auto-Backup.")
                } else if (enable) {
                    val perms = when {
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                            Manifest.permission.READ_MEDIA_IMAGES,
                            Manifest.permission.READ_MEDIA_VIDEO,
                            "android.permission.READ_MEDIA_VISUAL_USER_SELECTED",
                            Manifest.permission.ACCESS_MEDIA_LOCATION
                        )
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                            Manifest.permission.READ_MEDIA_IMAGES,
                            Manifest.permission.READ_MEDIA_VIDEO,
                            Manifest.permission.ACCESS_MEDIA_LOCATION
                        )
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> arrayOf(
                            Manifest.permission.READ_EXTERNAL_STORAGE,
                            Manifest.permission.ACCESS_MEDIA_LOCATION
                        )
                        else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                    }
                    viewModel.container.vaultLockManager.suppressNextBackgroundLockOnce()
                    mediaPermissionLauncher.launch(perms)
                } else {
                    viewModel.configureAutoBackup(context, false, settings.autoBackupWifiOnly, settings.autoBackupChargingOnly)
                }
            }
        )

        if (settings.autoBackupEnabled) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        if (settings.autoBackupAllFolders || settings.autoBackupBucketIds.isNotEmpty()) {
                            viewModel.triggerBackupNow(context)
                        } else {
                            deviceBuckets = com.clawstack.hermitcloud.data.media.MediaDiscoveryScanner.listDeviceBuckets(context)
                            showFolderDialog = true
                            viewModel.setStatusMessage("Select at least one folder (or All Device Folders) first.")
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text("Back Up Now")
                }
                OutlinedButton(
                    onClick = {
                        deviceBuckets = com.clawstack.hermitcloud.data.media.MediaDiscoveryScanner.listDeviceBuckets(context)
                        showFolderDialog = true
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    val count = settings.autoBackupBucketIds.size
                    val label = when {
                        settings.autoBackupAllFolders -> "Folders: All"
                        count == 0 -> "Folders: None"
                        else -> "Folders ($count)"
                    }
                    Text(label)
                }
            }

            SwitchRowCard(
                title = "Include Videos in Auto-Backup",
                subtitle = "Stream 4 MiB HC01 encrypted chunks in constant RAM",
                checked = settings.autoBackupIncludeVideos,
                onCheckedChange = viewModel::setAutoBackupIncludeVideos
            )
            SwitchRowCard(
                title = "Unmetered Wi-Fi Only",
                subtitle = "Pause background encrypted uploads on cellular data",
                checked = settings.autoBackupWifiOnly,
                onCheckedChange = { wifi ->
                    viewModel.configureAutoBackup(context, true, wifi, settings.autoBackupChargingOnly)
                }
            )
            SwitchRowCard(
                title = "Require Device Charging",
                subtitle = "Only run background encryption batches when plugged in",
                checked = settings.autoBackupChargingOnly,
                onCheckedChange = { chg ->
                    viewModel.configureAutoBackup(context, true, settings.autoBackupWifiOnly, chg)
                }
            )
        }

        TrashRetentionCard(
            retentionDays = settings.trashRetentionDays,
            onSelectDays = { viewModel.setTrashRetentionDays(it) },
            trashCount = trashed.size,
            onOpenTrash = onOpenTrash
        )
    }

    if (showFolderDialog) {
        BackupFolderPickerDialog(
            context = context,
            settings = settings,
            deviceBuckets = deviceBuckets,
            viewModel = viewModel,
            onDismiss = { showFolderDialog = false }
        )
    }
}

@Composable
fun SwitchRowCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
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
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = colors.textMain)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
