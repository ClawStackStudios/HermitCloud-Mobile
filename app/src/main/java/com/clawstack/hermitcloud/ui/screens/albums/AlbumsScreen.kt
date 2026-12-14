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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import com.clawstack.hermitcloud.ui.components.VaultTopBar
import com.clawstack.hermitcloud.ui.components.computeProfileInitials
import com.clawstack.hermitcloud.ui.theme.LocalHermitColors
import kotlinx.coroutines.launch

private enum class AlbumsTab {
    FOLDERS,
    ALBUMS,
    SHARES
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumsScreen(
    container: AppContainer,
    showSearch: Boolean = false,
    unreadCount: Int = 0,
    onOpenAlbum: (String) -> Unit,
    onOpenDeviceFolder: (String) -> Unit,
    onOpenTrash: () -> Unit,
    onOpenProfile: () -> Unit = {},
    onOpenNotifications: () -> Unit = {}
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
    var searchQuery by remember { mutableStateOf("") }
    var isRefreshing by remember { mutableStateOf(false) }

    LaunchedEffect(showSearch) {
        if (!showSearch && searchQuery.isNotEmpty()) searchQuery = ""
    }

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
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
        ) {
            val initials = if (hasActiveSession) {
                computeProfileInitials(
                    displayName = container.deviceVault.getDisplayName(),
                    username = container.deviceVault.getUsername()
                )
            } else null
            VaultTopBar(
                title = "Library & Folders",
                subtitle = "Device folders, virtual cloud albums, Trash Bin & #fragment shares",
                initials = initials,
                unreadCount = unreadCount,
                onAddClick = if (hasActiveSession) ({ showCreateDialog = true }) else null,
                addContentDescription = "Create Virtual Album",
                onBellClick = onOpenNotifications,
                onProfileClick = onOpenProfile
            )

            if (showSearch) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search folders, albums, or shares…") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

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

            val q = searchQuery.trim().lowercase()
            val filteredFolders = remember(deviceFolders, q) {
                if (q.isEmpty()) deviceFolders
                else deviceFolders.filter { it.bucketName.lowercase().contains(q) }
            }
            val filteredAlbums = remember(albums, q) {
                if (q.isEmpty()) albums
                else albums.filter {
                    it.title.lowercase().contains(q) || it.description.lowercase().contains(q)
                }
            }
            val filteredShares = remember(shares, q) {
                if (q.isEmpty()) shares
                else shares.filter { it.id.lowercase().contains(q) }
            }

            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = {
                    scope.launch {
                        isRefreshing = true
                        container.localMediaRepository.notifyMediaChanged()
                        if (hasActiveSession) {
                            runCatching { container.vaultRepository.syncVault() }
                            runCatching { container.apiClient.getMe() }
                            runCatching { container.notificationRepository.syncNotifications() }
                            if (selectedTab == AlbumsTab.SHARES) reloadShares()
                        }
                        isRefreshing = false
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (selectedTab) {
                AlbumsTab.FOLDERS -> {
                    if (filteredFolders.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = if (q.isNotEmpty()) "No matching device folders." else "No device folders visible yet. Grant media permission in Photos.",
                                color = colors.textMuted,
                                modifier = Modifier.padding(24.dp)
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filteredFolders, key = { it.bucketId }) { folder ->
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
                    } else if (filteredAlbums.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = if (q.isNotEmpty()) "No matching virtual albums." else "No virtual albums yet — tap + to create one.",
                                color = colors.textMuted
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filteredAlbums, key = { it.id }) { album ->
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
                    if (filteredShares.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = if (q.isNotEmpty()) "No matching share links." else "No active zero-knowledge share links.",
                                color = colors.textMuted
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filteredShares, key = { it.id }) { share ->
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
