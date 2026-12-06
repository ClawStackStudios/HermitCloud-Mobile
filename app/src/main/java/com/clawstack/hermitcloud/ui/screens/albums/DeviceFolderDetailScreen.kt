package com.clawstack.hermitcloud.ui.screens.albums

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
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.clawstack.hermitcloud.data.local.entities.BackedUpMediaEntity
import com.clawstack.hermitcloud.data.repository.SyncStatus
import com.clawstack.hermitcloud.data.repository.UploadOutcome
import com.clawstack.hermitcloud.data.repository.mergeGalleryItems
import com.clawstack.hermitcloud.di.AppContainer
import com.clawstack.hermitcloud.ui.components.GalleryThumbTile
import com.clawstack.hermitcloud.ui.components.UploadProgressBanner
import com.clawstack.hermitcloud.ui.theme.LocalHermitColors
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

@Composable
fun DeviceFolderDetailScreen(
    container: AppContainer,
    bucketId: String,
    compactGrid: Boolean,
    onBackClick: () -> Unit,
    onOpenAsset: (String) -> Unit
) {
    val colors = LocalHermitColors.current
    val scope = rememberCoroutineScope()

    val hasActiveSession by container.hasActiveSession.collectAsState()
    val isLocked by container.vaultLockManager.isLocked.collectAsState()
    val shellKey = remember(isLocked) { container.deviceVault.getUnlockedShellKey() }
    val uploadJobs by container.mediaUploadManager.jobs.collectAsState()

    val folderMedia by container.localMediaRepository.observeFolderMedia(bucketId).collectAsState(initial = emptyList())
    val remoteAssets by container.vaultRepository.observeLibraryAssets().collectAsState(initial = emptyList())
    val localStates by container.localMediaRepository.observeLocalMediaStates().collectAsState(initial = emptyMap())

    val ownerUuid = remember(hasActiveSession) { container.deviceVault.getOwnerUuid() }
    val backedUpEntries by remember(ownerUuid) {
        if (ownerUuid != null) container.database.backedUpMediaDao().observeAllBackedUp(ownerUuid)
        else flowOf(emptyList())
    }.collectAsState(initial = emptyList())

    val folderItems = remember(folderMedia, remoteAssets, backedUpEntries, localStates) {
        val remoteById = remoteAssets.associateBy { it.id }
        val relevantRemotes = backedUpEntries
            .mapNotNull { it.remoteAssetId?.let { id -> remoteById[id] } }
        mergeGalleryItems(
            localMedia = folderMedia,
            remoteAssets = relevantRemotes,
            backedUpEntries = backedUpEntries,
            localStates = localStates
        ).filter { it.localItem != null }
    }

    val folderName = folderMedia.firstOrNull()?.bucketName?.ifBlank { "Device Folder" } ?: "Device Folder"
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var isUploading by remember { mutableStateOf(false) }

    val selectionMode = selectedIds.isNotEmpty()
    val selectedLocalItems = remember(selectedIds, folderItems) {
        folderItems.filter { it.id in selectedIds && it.syncStatus == SyncStatus.LOCAL_ONLY && it.localItem != null }
    }
    val unuploadedCount = remember(folderItems) {
        folderItems.count { it.syncStatus == SyncStatus.LOCAL_ONLY }
    }

    Scaffold(
        containerColor = colors.bgBase,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
        ) {
            if (selectionMode) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.bgSurface)
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    IconButton(onClick = { selectedIds = emptySet() }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear selection", tint = colors.textMain)
                    }
                    Text(
                        text = "${selectedIds.size} selected",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textMain,
                        modifier = Modifier.weight(1f)
                    )
                    if (unuploadedCount > 0) {
                        IconButton(
                            onClick = {
                                selectedIds = folderItems
                                    .filter { it.syncStatus == SyncStatus.LOCAL_ONLY }
                                    .map { it.id }
                                    .toSet()
                            }
                        ) {
                            Icon(
                                Icons.Default.SelectAll,
                                contentDescription = "Select all un-uploaded",
                                tint = colors.textSecondary
                            )
                        }
                    }
                    if (selectedLocalItems.isNotEmpty()) {
                        Button(
                            enabled = !isUploading,
                            onClick = {
                                if (!hasActiveSession) {
                                    statusBanner = "Connect to a HermitCloud server in Settings → Server & Auto-Backup to upload."
                                    return@Button
                                }
                                val owner = container.deviceVault.getOwnerUuid() ?: return@Button
                                scope.launch {
                                    isUploading = true
                                    var uploaded = 0
                                    var duplicates = 0
                                    val dao = container.database.backedUpMediaDao()
                                    runCatching {
                                        container.deviceVault.withEphemeralKeys { shellKey, dedupKey ->
                                            for (item in selectedLocalItems) {
                                                val local = item.localItem ?: continue
                                                when (
                                                    val out = container.mediaUploadManager.uploadSingleUri(
                                                        uri = local.uri,
                                                        shellKey = shellKey,
                                                        dedupKey = dedupKey,
                                                        fallbackModifiedMs = local.dateTakenMs
                                                    )
                                                ) {
                                                    is UploadOutcome.Uploaded -> {
                                                        uploaded += 1
                                                        dao.markBackedUp(
                                                            BackedUpMediaEntity(
                                                                mediaStoreKey = local.mediaStoreKey,
                                                                ownerUuid = owner,
                                                                dedupHmac = out.dedupHmac,
                                                                dateModifiedSec = local.dateModifiedSec,
                                                                backedUpAtMs = System.currentTimeMillis(),
                                                                remoteAssetId = out.remoteAssetId
                                                            )
                                                        )
                                                    }
                                                    is UploadOutcome.Duplicate -> {
                                                        duplicates += 1
                                                        dao.markBackedUp(
                                                            BackedUpMediaEntity(
                                                                mediaStoreKey = local.mediaStoreKey,
                                                                ownerUuid = owner,
                                                                dedupHmac = out.dedupHmac,
                                                                dateModifiedSec = local.dateModifiedSec,
                                                                backedUpAtMs = System.currentTimeMillis(),
                                                                remoteAssetId = out.remoteAssetId
                                                            )
                                                        )
                                                    }
                                                    is UploadOutcome.Failed -> Unit
                                                }
                                            }
                                        }
                                        if (uploaded > 0 || duplicates > 0) {
                                            container.vaultRepository.syncVault()
                                        }
                                        selectedIds = emptySet()
                                        statusBanner = "Encrypted $uploaded item(s)" +
                                            if (duplicates > 0) " · Linked $duplicates already in vault" else ""
                                    }.onFailure {
                                        statusBanner = it.message ?: "Upload failed"
                                    }
                                    isUploading = false
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primaryAccent),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Upload Selected (${selectedLocalItems.size})")
                        }
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.bgSurface)
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = colors.textMain)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = folderName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.textMain
                        )
                        Text(
                            text = "${folderItems.size} item(s) · $unuploadedCount un-uploaded · Long-press to select",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = colors.borderSubtle)

            UploadProgressBanner(
                jobs = uploadJobs,
                onDismissCompleted = container.mediaUploadManager::dismissCompletedJobs,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )

            if (!statusBanner.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.bgElevated)
                        .border(1.dp, colors.borderSubtle, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = statusBanner!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { statusBanner = null }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = colors.textMuted)
                    }
                }
            }

            if (folderItems.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No media found in this folder.", color = colors.textMuted)
                }
            } else {
                val columns = if (compactGrid) 4 else 3
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(folderItems, key = { it.id }) { item ->
                        val isSelected = item.id in selectedIds
                        GalleryThumbTile(
                            item = item,
                            localThumbnailLoader = container.localThumbnailLoader,
                            remoteThumbnailCache = container.thumbnailCache,
                            shellKey = shellKey,
                            isSelected = isSelected,
                            selectionMode = selectionMode,
                            onClick = {
                                if (selectionMode) {
                                    selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                } else {
                                    onOpenAsset(item.id)
                                }
                            },
                            onLongClick = {
                                selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                            }
                        )
                    }
                }
            }
        }
    }
}
