package com.clawstack.hermitcloud.ui.screens.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.clawstack.hermitcloud.data.media.LocalTrashHelper
import com.clawstack.hermitcloud.data.remote.models.FacetsResponseDto
import com.clawstack.hermitcloud.di.AppContainer
import com.clawstack.hermitcloud.ui.components.DecryptedThumbTile
import com.clawstack.hermitcloud.ui.components.TrashBadgePill
import com.clawstack.hermitcloud.ui.components.VaultTopBar
import com.clawstack.hermitcloud.ui.components.computeProfileInitials
import com.clawstack.hermitcloud.ui.components.computeRemainingTrashDays
import com.clawstack.hermitcloud.ui.theme.LocalHermitColors
import kotlinx.coroutines.launch

private enum class ExploreCategory(val label: String) {
    FAVORITES("Favorites"),
    VIDEOS("Videos"),
    CAMERAS("Cameras"),
    TAGS("#Tags"),
    ARCHIVE("Archive"),
    TRASH("Trash")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    container: AppContainer,
    compactGrid: Boolean,
    showSearch: Boolean = false,
    unreadCount: Int = 0,
    onOpenAsset: (String) -> Unit,
    onOpenProfile: () -> Unit = {},
    onOpenNotifications: () -> Unit = {}
) {
    val colors = LocalHermitColors.current
    val scope = rememberCoroutineScope()
    val hasActiveSession by container.hasActiveSession.collectAsState()
    val isLocked by container.vaultLockManager.isLocked.collectAsState()
    val shellKey = remember(isLocked) { container.deviceVault.getUnlockedShellKey() }

    val favorites by container.vaultRepository.observeFavoriteAssets().collectAsState(initial = emptyList())
    val library by container.vaultRepository.observeLibraryAssets().collectAsState(initial = emptyList())
    val archived by container.vaultRepository.observeArchivedAssets().collectAsState(initial = emptyList())
    val trashed by container.vaultRepository.observeTrashedAssets().collectAsState(initial = emptyList())
    val appSettings by container.settingsRepository.settingsFlow.collectAsState(
        initial = container.settingsRepository.latestSnapshot
    )

    var activeCategory by remember { mutableStateOf(ExploreCategory.FAVORITES) }
    var facets by remember { mutableStateOf(FacetsResponseDto()) }
    var selectedCamera by remember { mutableStateOf<String?>(null) }
    var selectedTag by remember { mutableStateOf<String?>(null) }
    var confirmEmptyTrash by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var isRefreshing by remember { mutableStateOf(false) }

    LaunchedEffect(showSearch) {
        if (!showSearch && searchQuery.isNotEmpty()) searchQuery = ""
    }

    LaunchedEffect(Unit) {
        runCatching {
            facets = container.apiClient.getFacets()
        }
    }

    val displayedAssets = remember(activeCategory, favorites, library, archived, trashed, selectedCamera, selectedTag, searchQuery) {
        val base = when (activeCategory) {
            ExploreCategory.FAVORITES -> favorites
            ExploreCategory.VIDEOS -> library.filter { it.mediaKind == "video" }
            ExploreCategory.CAMERAS -> {
                val cam = selectedCamera ?: facets.cameras.firstOrNull()?.camera
                if (cam.isNullOrBlank()) library.filter { it.cameraLabel.isNotBlank() }
                else library.filter { it.cameraLabel == cam }
            }
            ExploreCategory.TAGS -> {
                val tag = selectedTag ?: facets.tags.firstOrNull()?.tag
                if (tag.isNullOrBlank()) library.filter { container.vaultRepository.decodeTags(it.tagsJson).isNotEmpty() }
                else library.filter { container.vaultRepository.decodeTags(it.tagsJson).contains(tag) }
            }
            ExploreCategory.ARCHIVE -> archived
            ExploreCategory.TRASH -> trashed
        }
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) base
        else base.filter {
            it.fileName.lowercase().contains(q) ||
                it.cameraLabel.lowercase().contains(q) ||
                it.tagsJson.lowercase().contains(q)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.bgBase)
            .statusBarsPadding()
    ) {
        val initials = if (hasActiveSession) {
            computeProfileInitials(
                displayName = container.deviceVault.getDisplayName(),
                username = container.deviceVault.getUsername()
            )
        } else null
        VaultTopBar(
            title = "Explore Vault",
            subtitle = "Deterministic EXIF facets, #tags & quarantine — Zero ML",
            initials = initials,
            unreadCount = unreadCount,
            onBellClick = onOpenNotifications,
            onProfileClick = onOpenProfile
        )

        if (showSearch) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Filter by filename, camera, or #tags…") },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        // Category pills
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            for (cat in ExploreCategory.entries) {
                val selected = activeCategory == cat
                val shape = RoundedCornerShape(8.dp)
                Box(
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .clip(shape)
                        .background(if (selected) colors.primaryAccent.copy(alpha = 0.18f) else colors.bgSurface)
                        .border(1.dp, if (selected) colors.primaryAccent else colors.borderSubtle, shape)
                        .clickable { activeCategory = cat }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = cat.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) colors.primaryAccent else colors.textSecondary
                    )
                }
            }
        }

        // Secondary Camera / Tag sub-filters
        if (activeCategory == ExploreCategory.CAMERAS && facets.cameras.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                for (c in facets.cameras) {
                    AssistChip(
                        onClick = { selectedCamera = c.camera },
                        label = { Text("${c.camera} (${c.count})") }
                    )
                }
            }
        } else if (activeCategory == ExploreCategory.TAGS && facets.tags.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                for (t in facets.tags) {
                    AssistChip(
                        onClick = { selectedTag = t.tag },
                        label = { Text("#${t.tag} (${t.count})") }
                    )
                }
            }
        }

        // Trash Quarantine Controls & Retention Banner
        if (activeCategory == ExploreCategory.TRASH) {
            Text(
                text = "Cloud Trash copies stay recoverable for 60 days; local Android System Trash (API 30+) keeps device copies for 30 days. Tap any item to restore.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            if (trashed.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                container.vaultRepository.batchAssets(trashed.map { it.id }, "restore")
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

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = {
                scope.launch {
                    isRefreshing = true
                    container.localMediaRepository.notifyMediaChanged()
                    if (hasActiveSession) {
                        runCatching { container.vaultRepository.syncVault() }
                        runCatching { facets = container.apiClient.getFacets() }
                        runCatching { container.apiClient.getMe() }
                        runCatching { container.notificationRepository.syncNotifications() }
                    }
                    isRefreshing = false
                }
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (displayedAssets.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No items in ${activeCategory.label}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMuted
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(if (compactGrid) 4 else 3),
                    contentPadding = PaddingValues(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(displayedAssets, key = { it.id }) { asset ->
                        Box {
                            DecryptedThumbTile(
                                asset = asset,
                                thumbnailCache = container.thumbnailCache,
                                shellKey = shellKey,
                                isSelected = false,
                                selectionMode = false,
                                onClick = {
                                    if (activeCategory == ExploreCategory.TRASH) {
                                        scope.launch {
                                            container.vaultRepository.batchAssets(listOf(asset.id), "restore")
                                        }
                                    } else if (activeCategory == ExploreCategory.ARCHIVE) {
                                        scope.launch {
                                            container.vaultRepository.batchAssets(listOf(asset.id), "unarchive")
                                        }
                                    } else {
                                        onOpenAsset(asset.id)
                                    }
                                },
                                onLongClick = {}
                            )
                            if (activeCategory == ExploreCategory.TRASH) {
                                TrashBadgePill(
                                    isCloud = true,
                                    daysLeft = computeRemainingTrashDays(asset.trashedAt, LocalTrashHelper.CLOUD_TRASH_DAYS),
                                    modifier = Modifier.align(Alignment.BottomStart)
                                )
                            }
                        }
                    }
                }
            }
        }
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
                        scope.launch { container.vaultRepository.emptyTrash() }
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
