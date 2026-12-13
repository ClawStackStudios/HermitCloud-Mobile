package com.clawstack.hermitcloud.ui.screens.albums

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.clawstack.hermitcloud.data.media.LocalThumbnailLoader
import com.clawstack.hermitcloud.data.repository.DeviceFolderSummary
import com.clawstack.hermitcloud.ui.theme.LocalHermitColors

@Composable
internal fun TabChipButton(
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
internal fun DeviceFolderRow(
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
