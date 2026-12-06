package com.clawstack.hermitcloud.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.clawstack.hermitcloud.data.local.ThumbnailCacheManager
import com.clawstack.hermitcloud.data.media.LocalThumbnailLoader
import com.clawstack.hermitcloud.data.repository.GalleryItem
import com.clawstack.hermitcloud.data.repository.SyncStatus
import com.clawstack.hermitcloud.ui.theme.LocalHermitColors

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GalleryThumbTile(
    item: GalleryItem,
    localThumbnailLoader: LocalThumbnailLoader,
    remoteThumbnailCache: ThumbnailCacheManager,
    shellKey: ByteArray?,
    isSelected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalHermitColors.current
    val local = item.localItem
    val remote = item.remoteAsset

    var bitmap by remember(item.id, shellKey) {
        mutableStateOf<Bitmap?>(
            when {
                local != null -> localThumbnailLoader.getCachedBitmap(local.mediaStoreKey)
                remote != null -> remoteThumbnailCache.getCachedBitmap(remote.id)
                else -> null
            }
        )
    }

    val placeholderBitmap: Bitmap? = remember(item.id, remote?.privateExif, shellKey) {
        if (local == null && remote != null && shellKey != null) {
            remoteThumbnailCache.decodePlaceholderBitmap(
                assetId = remote.id,
                wrappedFek = remote.wrappedFek,
                privateExif = remote.privateExif,
                shellKey = shellKey
            )
        } else {
            null
        }
    }

    LaunchedEffect(item.id, local?.uri, remote?.thumbBlobId, shellKey) {
        if (bitmap == null) {
            bitmap = when {
                local != null -> localThumbnailLoader.loadThumbnail(
                    mediaStoreKey = local.mediaStoreKey,
                    uri = local.uri,
                    isVideo = local.isVideo
                )
                remote != null && shellKey != null -> remoteThumbnailCache.loadDecryptedThumbnail(
                    assetId = remote.id,
                    thumbBlobId = remote.thumbBlobId,
                    wrappedFek = remote.wrappedFek,
                    shellKey = shellKey
                )
                else -> null
            }
        }
    }

    val shape = RoundedCornerShape(8.dp)
    val borderColor = if (isSelected) colors.primaryAccent else colors.borderSubtle
    val borderWidth = if (isSelected) 2.dp else 1.dp

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(colors.bgElevated)
            .border(borderWidth, borderColor, shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        val activeBitmap = bitmap ?: placeholderBitmap
        if (activeBitmap != null) {
            Image(
                bitmap = activeBitmap.asImageBitmap(),
                contentDescription = item.fileName.ifBlank { "Gallery media" },
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Medium,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (local != null) Icons.Default.Photo else Icons.Default.Lock,
                    contentDescription = if (local != null) "Loading media" else "Sealed thumbnail",
                    tint = colors.textMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Top-Left: Favorite heart (moved from Bottom-Start to leave room for cloud badge)
        if (item.isFavorite) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(5.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.52f))
            ) {
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = "Favorite",
                    tint = Color(0xFFF43F5E),
                    modifier = Modifier.size(13.dp)
                )
            }
        }

        // Bottom-Left: Cloud Sync Status Badge (CloudOff = not uploaded, CloudDone = backed up)
        val isBackedUp = item.syncStatus != SyncStatus.LOCAL_ONLY
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(5.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.62f))
        ) {
            Icon(
                imageVector = if (isBackedUp) Icons.Default.CloudDone else Icons.Default.CloudOff,
                contentDescription = if (isBackedUp) "Backed up to HermitCloud" else "Local only (not uploaded)",
                tint = if (isBackedUp) colors.primaryAccent else Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(13.dp)
            )
        }

        // Bottom-Right: Video duration pill
        if (item.isVideo) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Video",
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(modifier = Modifier.width(2.dp))
                Text(
                    text = formatGalleryDurationMs(item.durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
            }
        }

        // Top-Right: Selection overlay
        if (selectionMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (isSelected) colors.primaryAccent.copy(alpha = 0.22f)
                        else Color.Black.copy(alpha = 0.14f)
                    )
            )
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = if (isSelected) "Selected" else "Select",
                tint = if (isSelected) colors.primaryAccent else Color.White.copy(alpha = 0.78f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
            )
        }
    }
}

private fun formatGalleryDurationMs(durationMs: Long?): String {
    val totalSec = ((durationMs ?: 0L) / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%d:%02d".format(mins, secs)
}
