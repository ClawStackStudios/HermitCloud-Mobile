package com.clawstack.hermitcloud.ui.screens.timeline

import android.content.Intent
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.clawstack.hermitcloud.ui.components.DecryptedThumbTile
import com.clawstack.hermitcloud.ui.components.UploadProgressBanner
import com.clawstack.hermitcloud.ui.theme.LocalHermitColors

@Composable
fun PhotosTimelineScreen(
    viewModel: TimelineViewModel,
    compactGrid: Boolean,
    onOpenAsset: (String) -> Unit,
    onRetractClick: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val uploadJobs by viewModel.container.mediaUploadManager.jobs.collectAsState()
    val isLocked by viewModel.container.vaultLockManager.isLocked.collectAsState()
    val colors = LocalHermitColors.current
    val context = LocalContext.current

    val shellKey = remember(isLocked) {
        viewModel.container.deviceVault.getUnlockedShellKey()
    }

    var showSearch by remember { mutableStateOf(false) }
    var showAlbumPicker by remember { mutableStateOf(false) }

    val safePickerLimit = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            minOf(50, MediaStore.getPickImagesMaxLimit()).coerceAtLeast(2)
        } else {
            50
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = safePickerLimit)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.uploadPickedUris(uris)
        }
    }

    LaunchedEffect(state.generatedShareUrl) {
        val link = state.generatedShareUrl
        if (!link.isNullOrBlank()) {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, link)
            }
            context.startActivity(Intent.createChooser(send, "Share Zero-Knowledge Vault Link"))
            viewModel.clearBanners()
        }
    }

    val allAssets = remember(state.dayGroups) { state.dayGroups.flatMap { it.assets } }
    val selectionMode = state.selectedIds.isNotEmpty()
    val columns = if (compactGrid) 4 else 3

    Scaffold(
        containerColor = colors.bgBase,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    viewModel.container.vaultLockManager.suppressNextBackgroundLockOnce()
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                    )
                },
                containerColor = colors.primaryAccent,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Encrypt & Upload Media")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
        ) {
            // Top Bar or Contextual Batch Bar
            if (selectionMode) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.bgSurface)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    IconButton(onClick = viewModel::clearSelection) {
                        Icon(Icons.Default.Close, contentDescription = "Clear selection", tint = colors.textMain)
                    }
                    Text(
                        text = "${state.selectedIds.size} selected",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textMain,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { viewModel.performBatchAction("favorite") }) {
                        Icon(Icons.Default.Favorite, contentDescription = "Favorite", tint = colors.primaryAccent)
                    }
                    IconButton(onClick = { showAlbumPicker = true }) {
                        Icon(Icons.Default.Collections, contentDescription = "Add to Album", tint = colors.textSecondary)
                    }
                    if (state.selectedIds.size == 1) {
                        IconButton(onClick = { viewModel.shareSelectedAsset(allAssets) }) {
                            Icon(Icons.Default.Share, contentDescription = "Zero-knowledge Share", tint = colors.agentAccent)
                        }
                    }
                    IconButton(onClick = { viewModel.performBatchAction("archive") }) {
                        Icon(Icons.Default.Archive, contentDescription = "Archive", tint = colors.textSecondary)
                    }
                    IconButton(onClick = { viewModel.performBatchAction("trash") }) {
                        Icon(Icons.Default.Delete, contentDescription = "Move to Trash", tint = colors.danger)
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.bgSurface)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "HermitCloud",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.textMain
                        )
                        Text(
                            text = if (state.onThisDayCount > 0) {
                                "${allAssets.size} items · ${state.onThisDayCount} On This Day"
                            } else {
                                "${allAssets.size} zero-knowledge memories"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary
                        )
                    }
                    IconButton(onClick = { showSearch = !showSearch }) {
                        Icon(Icons.Default.Search, contentDescription = "Search metadata", tint = colors.textSecondary)
                    }
                    IconButton(onClick = viewModel::refreshVault) {
                        Icon(Icons.Default.Refresh, contentDescription = "Sync vault", tint = colors.textSecondary)
                    }
                    IconButton(onClick = onRetractClick) {
                        Icon(Icons.Default.Lock, contentDescription = "Retract Shell", tint = colors.primaryAccent)
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = colors.borderSubtle)

            if (showSearch) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = viewModel::updateSearchQuery,
                    placeholder = { Text("Search filename, camera, or #tags…") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            // Year Scrubber Chips
            if (state.availableYears.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    YearFilterChip(
                        label = "All Years",
                        selected = state.selectedYear == null,
                        onClick = { viewModel.selectYear(null) }
                    )
                    for (yr in state.availableYears) {
                        YearFilterChip(
                            label = yr.toString(),
                            selected = state.selectedYear == yr,
                            onClick = { viewModel.selectYear(yr) }
                        )
                    }
                }
            }

            UploadProgressBanner(
                jobs = uploadJobs,
                onDismissCompleted = viewModel.container.mediaUploadManager::dismissCompletedJobs,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )

            if (!state.statusBanner.isNullOrBlank()) {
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
                        text = state.statusBanner!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = viewModel::clearBanners, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = colors.textMuted)
                    }
                }
            }

            if (state.dayGroups.isEmpty() && !state.isSyncing) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                        Icon(
                            imageVector = Icons.Default.PhotoLibrary,
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Your Sovereign Vault is Empty",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textMain
                        )
                        Text(
                            text = "Tap + to encrypt photos & videos client-side (HC01 4 MiB stream) before upload.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    for (group in state.dayGroups) {
                        item(
                            key = "hdr_${group.key}",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            Text(
                                text = group.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textSecondary,
                                modifier = Modifier.padding(top = 10.dp, bottom = 4.dp, start = 2.dp)
                            )
                        }
                        items(
                            items = group.assets,
                            key = { it.id }
                        ) { asset ->
                            val isSelected = state.selectedIds.contains(asset.id)
                            DecryptedThumbTile(
                                asset = asset,
                                thumbnailCache = viewModel.container.thumbnailCache,
                                shellKey = shellKey,
                                isSelected = isSelected,
                                selectionMode = selectionMode,
                                onClick = {
                                    if (selectionMode) {
                                        viewModel.toggleSelect(asset.id)
                                    } else {
                                        onOpenAsset(asset.id)
                                    }
                                },
                                onLongClick = { viewModel.toggleSelect(asset.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAlbumPicker) {
        AlertDialog(
            onDismissRequest = { showAlbumPicker = false },
            title = { Text("Add to Virtual Album") },
            text = {
                if (state.albums.isEmpty()) {
                    Text("No albums yet — create an album in the Albums tab first.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (album in state.albums) {
                            TextButton(
                                onClick = {
                                    viewModel.addSelectedToAlbum(album.id)
                                    showAlbumPicker = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("${album.title} (${album.assetCount})")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAlbumPicker = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun YearFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalHermitColors.current
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = Modifier
            .heightIn(min = 36.dp)
            .clip(shape)
            .background(if (selected) colors.primaryAccent.copy(alpha = 0.18f) else colors.bgSurface)
            .border(1.dp, if (selected) colors.primaryAccent else colors.borderSubtle, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) colors.primaryAccent else colors.textSecondary
        )
    }
}
