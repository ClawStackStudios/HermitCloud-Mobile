package com.clawstack.hermitcloud.ui.screens.albums

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.clawstack.hermitcloud.data.media.LocalThumbnailLoader
import com.clawstack.hermitcloud.data.remote.models.ShareRecordDto
import com.clawstack.hermitcloud.data.repository.DeviceFolderSummary
import com.clawstack.hermitcloud.di.AppContainer
import com.clawstack.hermitcloud.ui.theme.LocalHermitColors
import kotlinx.coroutines.launch

private enum class AlbumsTab {
    FOLDERS,
    ALBUMS,
    SHARES
}

@Composable
fun AlbumsScreen(
    container: AppContainer,
    onOpenAlbum: (String) -> Unit,
    onOpenDeviceFolder: (String) -> Unit,
    onOpenTrash: () -> Unit
) {
    val colors = LocalHermitColors.current
    val scope = rememberCoroutineScope()
    val hasActiveSession by container.hasActiveSession.collectAsState()
    val deviceFolders by container.localMediaRepository.observeDeviceFolders().collectAsState(initial = emptyList())
    val albums by container.vaultRepository.observeAlbums().collectAsState(initial = emptyList())
    val trashed by container.vaultRepository.observeTrashedAssets().collectAsState(initial = emptyList())

    var selectedTab by remember { mutableStateOf(AlbumsTab.FOLDERS) }
    var shares by remember { mutableStateOf<List<ShareRecordDto>>(emptyList()) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }
    var newDescription by remember { mutableStateOf("") }

    fun reloadShares() {
        if (!hasActiveSession) {
            shares = emptyList()
            return
        }
        scope.launch {
            runCatching {
                shares = container.apiClient.listShares().filter { it.revokedAt == null }
            }
        }
    }

    LaunchedEffect(selectedTab, hasActiveSession) {
        if (selectedTab == AlbumsTab.SHARES) reloadShares()
    }

    Scaffold(
        containerColor = colors.bgBase,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            if (selectedTab == AlbumsTab.ALBUMS && hasActiveSession) {
                FloatingActionButton(
                    onClick = { showCreateDialog = true },
                    containerColor = colors.primaryAccent,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Create Virtual Album")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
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
                        text = "Library & Folders",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.textMain
                    )
                    Text(
                        text = "Device folders, virtual cloud albums, Trash Bin & #fragment shares",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
            }
            HorizontalDivider(thickness = 1.dp, color = colors.borderSubtle)

            val trashShape = RoundedCornerShape(14.dp)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)
                    .clip(trashShape)
                    .background(colors.bgSurface)
                    .border(1.dp, colors.borderSubtle, trashShape)
                    .clickable(onClick = onOpenTrash)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Trash Bin",
                    tint = if (trashed.isNotEmpty()) colors.danger else colors.textSecondary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (trashed.isNotEmpty()) "Trash Bin (${trashed.size})" else "Trash Bin",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textMain
                    )
                    Text(
                        text = "60-day Cloud Trash · 30-day Local OS Trash",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = colors.textMuted
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                TabChipButton(
                    label = "Folders (${deviceFolders.size})",
                    selected = selectedTab == AlbumsTab.FOLDERS,
                    onClick = { selectedTab = AlbumsTab.FOLDERS },
                    modifier = Modifier.weight(1f)
                )
                TabChipButton(
                    label = "Albums (${albums.size})",
                    selected = selectedTab == AlbumsTab.ALBUMS,
                    onClick = { selectedTab = AlbumsTab.ALBUMS },
                    modifier = Modifier.weight(1f)
                )
                TabChipButton(
                    label = "Shares",
                    selected = selectedTab == AlbumsTab.SHARES,
                    onClick = { selectedTab = AlbumsTab.SHARES },
                    modifier = Modifier.weight(1f)
                )
            }

            when (selectedTab) {
                AlbumsTab.FOLDERS -> {
                    if (deviceFolders.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "No device folders visible yet. Grant media permission in Photos.",
                                color = colors.textMuted,
                                modifier = Modifier.padding(24.dp)
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(deviceFolders, key = { it.bucketId }) { folder ->
                                DeviceFolderRow(
                                    folder = folder,
                                    thumbnailLoader = container.localThumbnailLoader,
                                    onClick = { onOpenDeviceFolder(folder.bucketId) }
                                )
                            }
                        }
                    }
                }
                AlbumsTab.ALBUMS -> {
                    if (!hasActiveSession) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "Connect a HermitCloud server in Settings to sync virtual cloud albums.",
                                color = colors.textMuted,
                                modifier = Modifier.padding(24.dp)
                            )
                        }
                    } else if (albums.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("No virtual albums yet — tap + to create one.", color = colors.textMuted)
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(albums, key = { it.id }) { album ->
                                val shape = RoundedCornerShape(12.dp)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(shape)
                                        .background(colors.bgSurface)
                                        .border(1.dp, colors.borderSubtle, shape)
                                        .clickable { onOpenAlbum(album.id) }
                                        .padding(16.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Collections,
                                        contentDescription = null,
                                        tint = colors.primaryAccent
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = album.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textMain
                                        )
                                        Text(
                                            text = "${album.assetCount} item(s)" +
                                                if (album.description.isNotBlank()) " · ${album.description}" else "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.ChevronRight,
                                        contentDescription = null,
                                        tint = colors.textMuted
                                    )
                                }
                            }
                        }
                    }
                }
                AlbumsTab.SHARES -> {
                    if (shares.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("No active zero-knowledge share links.", color = colors.textMuted)
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(shares, key = { it.id }) { share ->
                                val shape = RoundedCornerShape(12.dp)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(shape)
                                        .background(colors.bgSurface)
                                        .border(1.dp, colors.borderSubtle, shape)
                                        .padding(16.dp)
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, tint = colors.agentAccent)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = share.titlePublic.ifBlank { "/s/${share.token.take(10)}…" },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textMain
                                        )
                                        Text(
                                            text = "${share.viewCount} views · #fragment key never stored on server",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                runCatching { container.apiClient.revokeShare(share.id) }
                                                reloadShares()
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Revoke Share", tint = colors.danger)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Create Virtual Album") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        label = { Text("Album Title *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newDescription,
                        onValueChange = { newDescription = it },
                        label = { Text("Description (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val title = newTitle.trim()
                        val desc = newDescription.trim()
                        if (title.isNotBlank()) {
                            showCreateDialog = false
                            newTitle = ""
                            newDescription = ""
                            scope.launch {
                                runCatching {
                                    container.apiClient.createAlbum(title = title, description = desc)
                                    container.vaultRepository.syncVault()
                                }
                            }
                        }
                    }
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun TabChipButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalHermitColors.current
    val shape = RoundedCornerShape(10.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 42.dp)
            .clip(shape)
            .background(if (selected) colors.primaryAccent else colors.bgSurface)
            .border(1.dp, if (selected) colors.primaryAccent else colors.borderSubtle, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else colors.textSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun DeviceFolderRow(
    folder: DeviceFolderSummary,
    thumbnailLoader: LocalThumbnailLoader,
    onClick: () -> Unit
) {
    val colors = LocalHermitColors.current
    val shape = RoundedCornerShape(12.dp)
    var coverBitmap by remember(folder.coverMediaStoreKey) {
        mutableStateOf<Bitmap?>(
            folder.coverMediaStoreKey?.let { thumbnailLoader.getCachedBitmap(it) }
        )
    }

    LaunchedEffect(folder.coverMediaStoreKey, folder.coverUri) {
        val key = folder.coverMediaStoreKey
        val uri = folder.coverUri
        if (coverBitmap == null && key != null && uri != null) {
            coverBitmap = thumbnailLoader.loadThumbnail(key, uri, folder.coverIsVideo)
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.bgSurface)
            .border(1.dp, colors.borderSubtle, shape)
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.bgElevated)
                .border(1.dp, colors.borderSubtle, RoundedCornerShape(8.dp))
        ) {
            if (coverBitmap != null) {
                Image(
                    bitmap = coverBitmap!!.asImageBitmap(),
                    contentDescription = folder.bucketName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Folder,
                    contentDescription = null,
                    tint = colors.primaryAccent
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = folder.bucketName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.textMain
            )
            Text(
                text = "${folder.itemCount} item(s) on device",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = colors.textMuted
        )
    }
}
