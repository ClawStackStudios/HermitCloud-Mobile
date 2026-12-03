package com.clawstack.hermitcloud.ui.screens.albums

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.clawstack.hermitcloud.data.local.entities.AssetEntity
import com.clawstack.hermitcloud.data.remote.models.AlbumDetailDto
import com.clawstack.hermitcloud.di.AppContainer
import com.clawstack.hermitcloud.ui.components.DecryptedThumbTile
import com.clawstack.hermitcloud.ui.theme.LocalHermitColors
import kotlinx.coroutines.launch

@Composable
fun AlbumDetailScreen(
    container: AppContainer,
    albumId: String,
    compactGrid: Boolean,
    onBackClick: () -> Unit,
    onOpenAsset: (String) -> Unit
) {
    val colors = LocalHermitColors.current
    val scope = rememberCoroutineScope()
    val isLocked by container.vaultLockManager.isLocked.collectAsState()
    val shellKey = remember(isLocked) { container.deviceVault.getUnlockedShellKey() }

    var detail by remember { mutableStateOf<AlbumDetailDto?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(albumId) {
        isLoading = true
        runCatching {
            detail = container.apiClient.getAlbum(albumId)
        }
        isLoading = false
    }

    val ownerUuid = container.deviceVault.getOwnerUuid() ?: ""
    val mappedAssets = remember(detail, ownerUuid) {
        detail?.assets?.map { dto ->
            AssetEntity(
                id = dto.id,
                ownerUuid = ownerUuid,
                mediaKind = dto.mediaKind,
                width = dto.width,
                height = dto.height,
                durationMs = dto.durationMs,
                sizeBytes = dto.sizeBytes,
                capturedAtMs = dto.capturedAtMs,
                capturedYear = dto.capturedYear,
                capturedMonth = dto.capturedMonth,
                capturedDay = dto.capturedDay,
                fileName = dto.fileName,
                mimeType = dto.mimeType,
                cameraLabel = dto.cameraLabel,
                tagsJson = "[]",
                isFavorite = dto.isFavorite,
                archivedAt = dto.archivedAt,
                trashedAt = dto.trashedAt,
                origBlobId = dto.origBlobId,
                thumbBlobId = dto.thumbBlobId,
                wrappedFek = dto.wrappedFek,
                privateExif = dto.privateExif,
                updatedAt = dto.updatedAt
            )
        } ?: emptyList()
    }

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
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = detail?.album?.title ?: "Album",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textMain
                )
                Text(
                    text = "${mappedAssets.size} item(s)",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
            IconButton(
                onClick = {
                    scope.launch {
                        runCatching {
                            container.apiClient.deleteAlbum(albumId)
                            container.vaultRepository.syncVault()
                        }
                        onBackClick()
                    }
                }
            ) {
                Icon(Icons.Default.Delete, contentDescription = "Delete Virtual Album", tint = colors.danger)
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.borderSubtle)

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.primaryAccent)
            }
        } else if (mappedAssets.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("This album has no items yet.", color = colors.textMuted)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (compactGrid) 4 else 3),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(mappedAssets, key = { it.id }) { asset ->
                    DecryptedThumbTile(
                        asset = asset,
                        thumbnailCache = container.thumbnailCache,
                        shellKey = shellKey,
                        isSelected = false,
                        selectionMode = false,
                        onClick = { onOpenAsset(asset.id) },
                        onLongClick = {}
                    )
                }
            }
        }
    }
}
