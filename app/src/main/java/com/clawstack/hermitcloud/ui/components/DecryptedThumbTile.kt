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
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lock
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
import com.clawstack.hermitcloud.data.local.entities.AssetEntity
import com.clawstack.hermitcloud.ui.theme.LocalHermitColors

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DecryptedThumbTile(
    asset: AssetEntity,
    thumbnailCache: ThumbnailCacheManager,
    shellKey: ByteArray?,
    isSelected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalHermitColors.current
    var fullBitmap by remember(asset.id, shellKey) {
        mutableStateOf(thumbnailCache.getCachedBitmap(asset.id))
    }

    val placeholderBitmap: Bitmap? = remember(asset.id, asset.privateExif, shellKey) {
        if (shellKey != null) {
            thumbnailCache.decodePlaceholderBitmap(
                assetId = asset.id,
                wrappedFek = asset.wrappedFek,
                privateExif = asset.privateExif,
                shellKey = shellKey
            )
        } else {
            null
        }
    }

    LaunchedEffect(asset.id, asset.thumbBlobId, shellKey) {
        if (fullBitmap == null && shellKey != null) {
            fullBitmap = thumbnailCache.loadDecryptedThumbnail(
                assetId = asset.id,
                thumbBlobId = asset.thumbBlobId,
                wrappedFek = asset.wrappedFek,
                shellKey = shellKey
            )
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
        val activeBitmap = fullBitmap ?: placeholderBitmap
        if (activeBitmap != null) {
            Image(
                bitmap = activeBitmap.asImageBitmap(),
                contentDescription = asset.fileName.ifBlank { "Encrypted photo" },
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
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Sealed thumbnail",
                    tint = colors.textMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Video duration pill
        if (asset.mediaKind == "video") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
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
                    text = formatDurationMs(asset.durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
            }
        }

        // Favorite heart indicator (TopStart to leave BottomStart clear for sync/trash badges)
        if (asset.isFavorite) {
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

        // Multi-select overlay
        if (selectionMode || isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(
                        if (isSelected) colors.primaryAccent else Color.Black.copy(alpha = 0.45f)
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.8f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Selected",
                        tint = Color(0xFF041318),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

fun formatDurationMs(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%d:%02d".format(mins, secs)
}
