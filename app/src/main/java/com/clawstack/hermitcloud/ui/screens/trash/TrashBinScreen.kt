package com.clawstack.hermitcloud.ui.screens.trash

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.clawstack.hermitcloud.data.local.entities.AssetEntity
import com.clawstack.hermitcloud.di.AppContainer
import com.clawstack.hermitcloud.ui.components.DecryptedThumbTile
import com.clawstack.hermitcloud.ui.theme.LocalHermitColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

@Composable
fun TrashBinScreen(
    container: AppContainer,
    compactGrid: Boolean,
    onBackClick: () -> Unit
) {
    val colors = LocalHermitColors.current
    val scope = rememberCoroutineScope()
    val isLocked by container.vaultLockManager.isLocked.collectAsState()
    val shellKey = remember(isLocked) { container.deviceVault.getUnlockedShellKey() }

    val trashed by container.vaultRepository.observeTrashedAssets().collectAsState(initial = emptyList())
    val appSettings by container.settingsRepository.settingsFlow.collectAsState(
        initial = container.settingsRepository.latestSnapshot
    )

    var selectedIds by remember { mutableStateOf(emptySet<String>()) }
    var focusedAsset by remember { mutableStateOf<AssetEntity?>(null) }
    var confirmEmptyTrash by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val selectionMode = selectedIds.isNotEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgBase)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.bgSurface)
                .padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            IconButton(
                onClick = {
                    if (selectionMode) selectedIds = emptySet() else onBackClick()
                }
            ) {
                Icon(
                    imageVector = if (selectionMode) Icons.Default.Close else Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = if (selectionMode) "Clear selection" else "Back",
                    tint = colors.textMain
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (selectionMode) "${selectedIds.size} Selected" else "Trash Bin",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textMain
                )
                Text(
                    text = "${trashed.size} server item(s) · Auto-purges after ${appSettings.trashRetentionDays} days",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
            if (selectionMode) {
                TextButton(
                    onClick = {
                        val ids = selectedIds.toList()
                        selectedIds = emptySet()
                        scope.launch {
                            container.vaultRepository.batchAssets(ids, "restore")
                            statusBanner = "Restored ${ids.size} item(s) to Library"
                        }
                    }
                ) {
                    Text("Restore")
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.borderSubtle)

        // Device-photo safety + retention chips
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Text(
                text = "Local device photos are never deleted — only server vault copies move here. " +
                    "Tap an item to restore or purge, or long-press to multi-select.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Keep for:",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textSecondary
                )
                listOf(30, 60, 90).forEach { days ->
                    FilterChip(
                        selected = appSettings.trashRetentionDays == days,
                        onClick = {
                            scope.launch {
                                container.settingsRepository.setTrashRetentionDays(days)
                                runCatching {
                                    container.apiClient.updateProfile(trashRetentionDays = days)
                                }.onSuccess {
                                    statusBanner = "Trash retention updated to $days days"
                                }.onFailure {
                                    statusBanner = "Saved locally; server sync pending"
                                }
                            }
                        },
                        label = { Text("${days}d") }
                    )
                }
            }

            if (statusBanner != null) {
                Text(
                    text = statusBanner!!,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.primaryAccent
                )
            }

            if (trashed.isNotEmpty() && !selectionMode) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = {
                            val ids = trashed.map { it.id }
                            scope.launch {
                                container.vaultRepository.batchAssets(ids, "restore")
                                statusBanner = "Restored ${ids.size} item(s) to Library"
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Restore All")
                    }
                    Button(
                        onClick = { confirmEmptyTrash = true },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.danger),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Empty Trash")
                    }
                }
            }
        }

        if (trashed.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = null,
                        tint = colors.textMuted,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = "Trash Bin is empty",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textMain
                    )
                    Text(
                        text = "Photos deleted from your vault stay recoverable here for ${appSettings.trashRetentionDays} days.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (compactGrid) 4 else 3),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(trashed, key = { it.id }) { asset ->
                    val daysLeft = computeRemainingTrashDays(asset.trashedAt, appSettings.trashRetentionDays)
                    Box {
                        DecryptedThumbTile(
                            asset = asset,
                            thumbnailCache = container.thumbnailCache,
                            shellKey = shellKey,
                            isSelected = selectedIds.contains(asset.id),
                            selectionMode = selectionMode,
                            onClick = {
                                if (selectionMode) {
                                    selectedIds = if (selectedIds.contains(asset.id)) {
                                        selectedIds - asset.id
                                    } else {
                                        selectedIds + asset.id
                                    }
                                } else {
                                    focusedAsset = asset
                                }
                            },
                            onLongClick = {
                                selectedIds = selectedIds + asset.id
                            }
                        )
                        if (daysLeft != null) {
                            Text(
                                text = "${daysLeft}d left",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(4.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.Black.copy(alpha = 0.65f))
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    focusedAsset?.let { asset ->
        val daysLeft = computeRemainingTrashDays(asset.trashedAt, appSettings.trashRetentionDays)
        AlertDialog(
            onDismissRequest = { focusedAsset = null },
            title = { Text("Trashed Server Copy") },
            text = {
                val expiryText = if (daysLeft != null) {
                    "Auto-purges from server in $daysLeft day(s)."
                } else {
                    "Auto-purges after ${appSettings.trashRetentionDays} days."
                }
                Text("$expiryText Your local device photo is untouched.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        focusedAsset = null
                        scope.launch {
                            container.vaultRepository.batchAssets(listOf(asset.id), "restore")
                            statusBanner = "Restored to Library"
                        }
                    }
                ) {
                    Text("Restore")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            focusedAsset = null
                            scope.launch {
                                container.vaultRepository.permanentlyDeleteAsset(asset.id)
                                statusBanner = "Permanently removed from server vault"
                            }
                        }
                    ) {
                        Text("Delete Forever", color = colors.danger)
                    }
                    TextButton(onClick = { focusedAsset = null }) {
                        Text("Cancel")
                    }
                }
            }
        )
    }

    if (confirmEmptyTrash) {
        AlertDialog(
            onDismissRequest = { confirmEmptyTrash = false },
            title = { Text("Permanently Purge Server Trash?") },
            text = {
                Text("This permanently removes ${trashed.size} item(s) and their encrypted blobs from your server vault. Your local device photos are never deleted.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmEmptyTrash = false
                        scope.launch {
                            container.vaultRepository.emptyTrash()
                            statusBanner = "Server Trash emptied"
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.danger)
                ) {
                    Text("Purge Forever")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmEmptyTrash = false }) { Text("Cancel") }
            }
        )
    }
}

private fun computeRemainingTrashDays(trashedAtIso: String?, retentionDays: Int): Long? {
    if (trashedAtIso.isNullOrBlank()) return null
    val trimmed = trashedAtIso.substringBefore('.').removeSuffix("Z")
    val trashedMs = runCatching {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        sdf.parse(trimmed)?.time
    }.getOrNull() ?: return null
    val expiresMs = trashedMs + TimeUnit.DAYS.toMillis(retentionDays.toLong())
    val remainingMs = (expiresMs - System.currentTimeMillis()).coerceAtLeast(0L)
    return TimeUnit.MILLISECONDS.toDays(remainingMs)
}
