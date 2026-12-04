package com.clawstack.hermitcloud.ui.screens.albums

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
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.clawstack.hermitcloud.data.remote.models.ShareRecordDto
import com.clawstack.hermitcloud.di.AppContainer
import com.clawstack.hermitcloud.ui.theme.LocalHermitColors
import kotlinx.coroutines.launch

@Composable
fun AlbumsScreen(
    container: AppContainer,
    onOpenAlbum: (String) -> Unit,
    onOpenTrash: () -> Unit
) {
    val colors = LocalHermitColors.current
    val scope = rememberCoroutineScope()
    val albums by container.vaultRepository.observeAlbums().collectAsState(initial = emptyList())
    val trashed by container.vaultRepository.observeTrashedAssets().collectAsState(initial = emptyList())
    val appSettings by container.settingsRepository.settingsFlow.collectAsState(
        initial = container.settingsRepository.latestSnapshot
    )

    var showSharesTab by remember { mutableStateOf(false) }
    var shares by remember { mutableStateOf<List<ShareRecordDto>>(emptyList()) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }
    var newDescription by remember { mutableStateOf("") }

    fun reloadShares() {
        scope.launch {
            runCatching {
                shares = container.apiClient.listShares().filter { it.revokedAt == null }
            }
        }
    }

    LaunchedEffect(showSharesTab) {
        if (showSharesTab) reloadShares()
    }

    Scaffold(
        containerColor = colors.bgBase,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            if (!showSharesTab) {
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
                        text = "Albums & Shares",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.textMain
                    )
                    Text(
                        text = "Virtual collections, Trash Bin & zero-knowledge #fragment links",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                }
            }
            HorizontalDivider(thickness = 1.dp, color = colors.borderSubtle)

            // Prominent Quick-Access Trash Bin Card (Google Photos / Immich Library pattern)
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
                        text = "Server-only quarantine · Auto-purges after ${appSettings.trashRetentionDays} days",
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
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Button(
                    onClick = { showSharesTab = false },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (!showSharesTab) colors.primaryAccent else colors.bgSurface,
                        contentColor = if (!showSharesTab) MaterialTheme.colorScheme.onPrimary else colors.textSecondary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .border(1.dp, if (!showSharesTab) colors.primaryAccent else colors.borderSubtle, RoundedCornerShape(10.dp))
                ) {
                    Text("Virtual Albums (${albums.size})")
                }
                Button(
                    onClick = { showSharesTab = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (showSharesTab) colors.agentAccent else colors.bgSurface,
                        contentColor = if (showSharesTab) MaterialTheme.colorScheme.onSecondary else colors.textSecondary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .border(1.dp, if (showSharesTab) colors.agentAccent else colors.borderSubtle, RoundedCornerShape(10.dp))
                ) {
                    Text("Active Shares")
                }
            }

            if (!showSharesTab) {
                if (albums.isEmpty()) {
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
            } else {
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
