package com.clawstack.hermitcloud.ui.screens.trash

import android.app.Activity
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.clawstack.hermitcloud.data.local.entities.AssetEntity
import com.clawstack.hermitcloud.data.media.LocalTrashHelper
import com.clawstack.hermitcloud.data.repository.LocalMediaItem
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isLocked by container.vaultLockManager.isLocked.collectAsState()
    val shellKey = remember(isLocked) { container.deviceVault.getUnlockedShellKey() }

    val trashedCloud by container.vaultRepository.observeTrashedAssets().collectAsState(initial = emptyList())
    var trashedLocal by remember { mutableStateOf<List<LocalMediaItem>>(emptyList()) }
    var localRefreshTick by remember { mutableIntStateOf(0) }

    var selectedIds by remember { mutableStateOf(emptySet<String>()) }
    var focusedCloudAsset by remember { mutableStateOf<AssetEntity?>(null) }
    var focusedLocalItem by remember { mutableStateOf<LocalMediaItem?>(null) }
    var confirmEmptyTrash by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val osTrashLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            container.localMediaRepository.notifyMediaChanged()
            localRefreshTick += 1
        }
    }

    LaunchedEffect(localRefreshTick) {
        trashedLocal = container.localMediaRepository.queryTrashedLocalMedia()
    }

    val selectionMode = selectedIds.isNotEmpty()
    val totalCount = trashedCloud.size + trashedLocal.size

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
                    text = "${trashedCloud.size} cloud (60d) · ${trashedLocal.size} device (30d)",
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
                            statusBanner = "Restored ${ids.size} cloud item(s) to Library"
                        }
                    }
                ) {
                    Text("Restore")
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.borderSubtle)

        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            val policyText = if (LocalTrashHelper.supportsOsTrash()) {
                "Cloud Trash keeps server copies for 60 days. Device Trash (Android 11+) keeps local files for 30 days. " +
                    "Tap an item to restore or delete permanently."
            } else {
                "Cloud Trash keeps server copies for 60 days. Note: Android 10 and below permanently delete local files immediately without an OS Trash."
            }
            Text(
                text = policyText,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )

            if (statusBanner != null) {
                Text(
                    text = statusBanner!!,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.primaryAccent
                )
            }

            if (trashedCloud.isNotEmpty() || trashedLocal.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (selectionMode) {
                        OutlinedButton(
                            onClick = {
                                val ids = selectedIds.toList()
                                selectedIds = emptySet()
                                scope.launch {
                                    container.vaultRepository.batchAssets(ids, "restore")
                                    statusBanner = "Restored ${ids.size} cloud item(s)"
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Restore Selected")
                        }
                    }
                    if (trashedCloud.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { confirmEmptyTrash = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.danger),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Empty Cloud Trash")
                        }
                    }
                }
            }
        }

        if (totalCount == 0) {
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
                        text = "Cloud copies stay recoverable for 60 days; Android 11+ device trash stays recoverable for 30 days.",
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
                if (trashedCloud.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "hdr_cloud_trash") {
                        Text(
                            text = "Cloud Vault Trash · 60-day retention (${trashedCloud.size})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(vertical = 6.dp, horizontal = 2.dp)
                        )
                    }
                    items(trashedCloud, key = { "cloud_${it.id}" }) { asset ->
                        val daysLeft = computeRemainingTrashDays(asset.trashedAt, LocalTrashHelper.CLOUD_TRASH_DAYS)
                        Box {
                            DecryptedThumbTile(
                                asset = asset,
                                thumbnailCache = container.thumbnailCache,
                                shellKey = shellKey,
                                isSelected = selectedIds.contains(asset.id),
                                selectionMode = selectionMode,
                                onClick = {
                                    if (selectionMode) {
                                        selectedIds = if (selectedIds.contains(asset.id)) selectedIds - asset.id else selectedIds + asset.id
                                    } else {
                                        focusedCloudAsset = asset
                                    }
                                },
                                onLongClick = { selectedIds = selectedIds + asset.id }
                            )
                            if (daysLeft != null) {
                                TrashDaysBadge(daysLeft = daysLeft, modifier = Modifier.align(Alignment.BottomStart))
                            }
                        }
                    }
                }

                if (trashedLocal.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "hdr_local_trash") {
                        Text(
                            text = "Device Storage Trash · 30-day OS retention (${trashedLocal.size})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(top = 12.dp, bottom = 6.dp, start = 2.dp)
                        )
                    }
                    items(trashedLocal, key = { "local_${it.mediaStoreKey}" }) { item ->
                        val daysLeft = computeLocalRemainingDays(item.dateExpiresSec)
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.bgElevated)
                                .border(1.dp, colors.borderSubtle, RoundedCornerShape(8.dp))
                                .clickable { focusedLocalItem = item }
                        ) {
                            var bmp by remember(item.mediaStoreKey) {
                                mutableStateOf<Bitmap?>(container.localThumbnailLoader.getCachedBitmap(item.mediaStoreKey))
                            }
                            LaunchedEffect(item.mediaStoreKey, item.uri) {
                                if (bmp == null) {
                                    bmp = container.localThumbnailLoader.loadThumbnail(item.mediaStoreKey, item.uri, item.isVideo)
                                }
                            }
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp!!.asImageBitmap(),
                                    contentDescription = item.fileName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Photo,
                                    contentDescription = null,
                                    tint = colors.textMuted,
                                    modifier = Modifier.align(Alignment.Center).size(20.dp)
                                )
                            }
                            if (daysLeft != null) {
                                TrashDaysBadge(daysLeft = daysLeft, modifier = Modifier.align(Alignment.BottomStart))
                            }
                        }
                    }
                }
            }
        }
    }

    focusedCloudAsset?.let { asset ->
        val daysLeft = computeRemainingTrashDays(asset.trashedAt, LocalTrashHelper.CLOUD_TRASH_DAYS)
        AlertDialog(
            onDismissRequest = { focusedCloudAsset = null },
            title = { Text("Trashed Cloud Copy") },
            text = {
                val expiryText = if (daysLeft != null) {
                    "Auto-purges from server in $daysLeft day(s)."
                } else {
                    "Auto-purges after 60 days."
                }
                Text("$expiryText Restoring returns it to your cloud library.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        focusedCloudAsset = null
                        scope.launch {
                            container.vaultRepository.batchAssets(listOf(asset.id), "restore")
                            statusBanner = "Restored to Cloud Library"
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
                            focusedCloudAsset = null
                            scope.launch {
                                container.vaultRepository.permanentlyDeleteAsset(asset.id)
                                statusBanner = "Permanently removed from server vault"
                            }
                        }
                    ) {
                        Text("Delete Forever", color = colors.danger)
                    }
                    TextButton(onClick = { focusedCloudAsset = null }) { Text("Close") }
                }
            }
        )
    }

    focusedLocalItem?.let { item ->
        val daysLeft = computeLocalRemainingDays(item.dateExpiresSec)
        AlertDialog(
            onDismissRequest = { focusedLocalItem = null },
            title = { Text("Trashed Device File") },
            text = {
                val expiryText = if (daysLeft != null) {
                    "Android OS Trash will permanently remove this file in $daysLeft day(s)."
                } else {
                    "Android OS Trash keeps local items for 30 days."
                }
                Text(expiryText)
            },
            confirmButton = {
                Button(
                    onClick = {
                        focusedLocalItem = null
                        val sender = LocalTrashHelper.createTrashIntentSender(context, listOf(item.uri), trashed = false)
                        if (sender != null) {
                            container.vaultLockManager.suppressNextBackgroundLockOnce()
                            osTrashLauncher.launch(IntentSenderRequest.Builder(sender).build())
                        }
                    }
                ) {
                    Text("Restore to Device")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            focusedLocalItem = null
                            val sender = LocalTrashHelper.createPermanentDeleteIntentSender(context, listOf(item.uri))
                            if (sender != null) {
                                container.vaultLockManager.suppressNextBackgroundLockOnce()
                                osTrashLauncher.launch(IntentSenderRequest.Builder(sender).build())
                            }
                        }
                    ) {
                        Text("Delete Forever", color = colors.danger)
                    }
                    TextButton(onClick = { focusedLocalItem = null }) { Text("Close") }
                }
            }
        )
    }

    if (confirmEmptyTrash) {
        AlertDialog(
            onDismissRequest = { confirmEmptyTrash = false },
            title = { Text("Empty Cloud Trash?") },
            text = {
                Text("Permanently purge all ${trashedCloud.size} cloud item(s)? Local device photos will not be affected.")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = colors.danger),
                    onClick = {
                        confirmEmptyTrash = false
                        val ids = trashedCloud.map { it.id }
                        scope.launch {
                            for (id in ids) {
                                container.vaultRepository.permanentlyDeleteAsset(id)
                            }
                            statusBanner = "Cloud Trash emptied (${ids.size} purged)"
                        }
                    }
                ) {
                    Text("Empty Trash")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmEmptyTrash = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun TrashDaysBadge(daysLeft: Int, modifier: Modifier = Modifier) {
    Text(
        text = "${daysLeft}d left",
        style = MaterialTheme.typography.labelSmall,
        color = Color.White,
        modifier = modifier
            .padding(4.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color.Black.copy(alpha = 0.65f))
            .padding(horizontal = 5.dp, vertical = 2.dp)
    )
}

private fun computeRemainingTrashDays(trashedAtIso: String?, retentionDays: Int): Int? {
    if (trashedAtIso.isNullOrBlank()) return null
    return runCatching {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val clean = trashedAtIso.substringBefore(".").removeSuffix("Z")
        val trashedMs = fmt.parse(clean)?.time ?: return null
        val elapsedDays = TimeUnit.MILLISECONDS.toDays((System.currentTimeMillis() - trashedMs).coerceAtLeast(0L)).toInt()
        (retentionDays - elapsedDays).coerceAtLeast(0)
    }.getOrNull()
}

private fun computeLocalRemainingDays(dateExpiresSec: Long?): Int? {
    if (dateExpiresSec == null || dateExpiresSec <= 0L) return null
    val remainingSec = (dateExpiresSec - (System.currentTimeMillis() / 1000L)).coerceAtLeast(0L)
    return TimeUnit.SECONDS.toDays(remainingSec).toInt().coerceAtLeast(0)
}
