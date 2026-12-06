package com.clawstack.hermitcloud.ui.screens.lightbox

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.clawstack.hermitcloud.crypto.PrivateAssetMeta
import com.clawstack.hermitcloud.data.local.entities.AssetEntity
import com.clawstack.hermitcloud.data.local.entities.BackedUpMediaEntity
import com.clawstack.hermitcloud.data.media.LocalTrashHelper
import com.clawstack.hermitcloud.data.repository.GalleryItem
import com.clawstack.hermitcloud.data.repository.SyncStatus
import com.clawstack.hermitcloud.data.repository.UploadOutcome
import com.clawstack.hermitcloud.data.repository.mergeGalleryItems
import com.clawstack.hermitcloud.di.AppContainer
import com.clawstack.hermitcloud.ui.components.TrashConfirmDialog
import com.clawstack.hermitcloud.ui.theme.AbyssalBaseDark
import com.clawstack.hermitcloud.ui.theme.AbyssalBorderDark
import com.clawstack.hermitcloud.ui.theme.AbyssalSurfaceDark
import com.clawstack.hermitcloud.ui.theme.OceanCyan
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

@Composable
fun LightboxScreen(
    container: AppContainer,
    assetId: String,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showTrashConfirm by remember { mutableStateOf(false) }

    val osTrashLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            container.localMediaRepository.notifyMediaChanged()
        }
    }

    val hasActiveSession by container.hasActiveSession.collectAsState()
    val localMedia by container.localMediaRepository.observeLocalMedia().collectAsState(initial = emptyList())
    val localStates by container.localMediaRepository.observeLocalMediaStates().collectAsState(initial = emptyMap())
    val libraryAssets by container.vaultRepository.observeLibraryAssets().collectAsState(initial = emptyList())

    val ownerUuid = remember(hasActiveSession) { container.deviceVault.getOwnerUuid() }
    val backedUpEntries by remember(ownerUuid) {
        if (ownerUuid != null) container.database.backedUpMediaDao().observeAllBackedUp(ownerUuid)
        else flowOf(emptyList())
    }.collectAsState(initial = emptyList())

    var fallbackAsset by remember { mutableStateOf<AssetEntity?>(null) }
    var lookupDone by remember(assetId) { mutableStateOf(false) }

    LaunchedEffect(assetId) {
        lookupDone = false
        val owner = container.deviceVault.getOwnerUuid()
        if (owner != null) {
            fallbackAsset = container.database.assetDao().getAssetById(owner, assetId)
        }
        lookupDone = true
    }

    val mergedItems = remember(localMedia, libraryAssets, backedUpEntries, localStates) {
        mergeGalleryItems(
            localMedia = localMedia,
            remoteAssets = libraryAssets,
            backedUpEntries = backedUpEntries,
            localStates = localStates
        )
    }

    val pagerItems = remember(mergedItems, fallbackAsset, assetId) {
        if (mergedItems.any { it.id == assetId }) {
            mergedItems
        } else if (fallbackAsset != null) {
            val f = fallbackAsset!!
            listOf(
                GalleryItem(
                    id = f.id,
                    syncStatus = SyncStatus.CLOUD_ONLY,
                    localItem = null,
                    remoteAsset = f,
                    capturedAtMs = f.capturedAtMs,
                    capturedYear = f.capturedYear,
                    capturedMonth = f.capturedMonth,
                    capturedDay = f.capturedDay,
                    isVideo = f.mediaKind == "video",
                    durationMs = f.durationMs,
                    fileName = f.fileName,
                    cameraLabel = f.cameraLabel,
                    tagsJson = f.tagsJson,
                    isFavorite = f.isFavorite,
                    width = f.width,
                    height = f.height,
                    sizeBytes = f.sizeBytes
                )
            )
        } else {
            mergedItems
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AbyssalBaseDark)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        if (!lookupDone && pagerItems.isEmpty()) {
            CircularProgressIndicator(
                color = OceanCyan,
                modifier = Modifier.align(Alignment.Center)
            )
            return@Box
        }

        if (pagerItems.isEmpty()) {
            Text(
                text = "Media unavailable",
                color = Color.White,
                modifier = Modifier.align(Alignment.Center)
            )
            return@Box
        }

        val initialIndex = remember(assetId, pagerItems.isNotEmpty()) {
            pagerItems.indexOfFirst { it.id == assetId }.coerceAtLeast(0)
        }
        val pagerState = rememberPagerState(
            initialPage = initialIndex.coerceAtMost((pagerItems.size - 1).coerceAtLeast(0)),
            pageCount = { pagerItems.size }
        )

        var currentPageScale by remember { mutableFloatStateOf(1f) }
        var showInfoSheet by remember { mutableStateOf(false) }
        var privateMeta by remember { mutableStateOf<PrivateAssetMeta?>(null) }
        var isUploadingSingle by remember { mutableStateOf(false) }

        val current = pagerItems.getOrNull(pagerState.currentPage)

        LaunchedEffect(pagerState.currentPage) {
            currentPageScale = 1f
        }

        LaunchedEffect(current?.id, current?.remoteAsset?.id) {
            privateMeta = null
            val remote = current?.remoteAsset ?: return@LaunchedEffect
            val shellKey = container.deviceVault.getUnlockedShellKey() ?: return@LaunchedEffect
            privateMeta = container.thumbnailCache.decryptAndCacheMeta(
                assetId = remote.id,
                wrappedFek = remote.wrappedFek,
                privateExif = remote.privateExif,
                shellKey = shellKey
            )
        }

        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            userScrollEnabled = currentPageScale <= 1.01f,
            key = { index -> pagerItems[index].id },
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val pageItem = pagerItems[page]
            LightboxMediaPage(
                container = container,
                item = pageItem,
                isActivePage = (page == pagerState.currentPage),
                onScaleChanged = { newScale ->
                    if (page == pagerState.currentPage) {
                        currentPageScale = newScale
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Top Overlay Controls
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            IconButton(onClick = onBackClick) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = current?.fileName ?: "",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 1
                )
                if (pagerItems.size > 1) {
                    Text(
                        text = "${pagerState.currentPage + 1} / ${pagerItems.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                }
            }
            if (current != null) {
                val isBackedUp = current.syncStatus != SyncStatus.LOCAL_ONLY
                if (!isBackedUp && hasActiveSession && current.localItem != null) {
                    IconButton(
                        enabled = !isUploadingSingle,
                        onClick = {
                            val local = current.localItem
                            val owner = container.deviceVault.getOwnerUuid() ?: return@IconButton
                            scope.launch {
                                isUploadingSingle = true
                                container.deviceVault.withEphemeralKeys { shellKey, dedupKey ->
                                    when (
                                        val out = container.mediaUploadManager.uploadSingleUri(
                                            uri = local.uri,
                                            shellKey = shellKey,
                                            dedupKey = dedupKey,
                                            fallbackModifiedMs = local.dateTakenMs
                                        )
                                    ) {
                                        is UploadOutcome.Uploaded -> container.database.backedUpMediaDao().markBackedUp(
                                            BackedUpMediaEntity(
                                                mediaStoreKey = local.mediaStoreKey,
                                                ownerUuid = owner,
                                                dedupHmac = out.dedupHmac,
                                                dateModifiedSec = local.dateModifiedSec,
                                                backedUpAtMs = System.currentTimeMillis(),
                                                remoteAssetId = out.remoteAssetId
                                            )
                                        )
                                        is UploadOutcome.Duplicate -> container.database.backedUpMediaDao().markBackedUp(
                                            BackedUpMediaEntity(
                                                mediaStoreKey = local.mediaStoreKey,
                                                ownerUuid = owner,
                                                dedupHmac = out.dedupHmac,
                                                dateModifiedSec = local.dateModifiedSec,
                                                backedUpAtMs = System.currentTimeMillis(),
                                                remoteAssetId = out.remoteAssetId
                                            )
                                        )
                                        is UploadOutcome.Failed -> Unit
                                    }
                                }
                                container.vaultRepository.syncVault()
                                isUploadingSingle = false
                            }
                        }
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = "Back Up Now", tint = OceanCyan)
                    }
                } else {
                    Icon(
                        imageVector = if (isBackedUp) Icons.Default.CloudDone else Icons.Default.CloudOff,
                        contentDescription = if (isBackedUp) "Backed up" else "Local only",
                        tint = if (isBackedUp) OceanCyan else Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.padding(horizontal = 6.dp).size(20.dp)
                    )
                }

                IconButton(
                    onClick = {
                        scope.launch {
                            val remote = current.remoteAsset
                            val local = current.localItem
                            if (remote != null) {
                                val act = if (current.isFavorite) "unfavorite" else "favorite"
                                container.vaultRepository.batchAssets(listOf(remote.id), act)
                            } else if (local != null) {
                                container.localMediaRepository.toggleFavorite(local.mediaStoreKey)
                            }
                        }
                    }
                ) {
                    Icon(
                        imageVector = if (current.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "Toggle Favorite",
                        tint = if (current.isFavorite) Color(0xFFF43F5E) else Color.White
                    )
                }

                IconButton(
                    onClick = {
                        val remote = current.remoteAsset
                        val local = current.localItem
                        if (remote != null) {
                            scope.launch {
                                container.vaultRepository.createZeroKnowledgeAssetShare(remote)
                                    .onSuccess { link ->
                                        val send = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, link)
                                        }
                                        context.startActivity(Intent.createChooser(send, "Share Zero-Knowledge Link"))
                                    }
                            }
                        } else if (local != null) {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = local.mimeType
                                putExtra(Intent.EXTRA_STREAM, local.uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(send, "Share Media"))
                        }
                    }
                ) {
                    Icon(Icons.Default.Share, contentDescription = "Share", tint = Color.White)
                }

                IconButton(onClick = { showInfoSheet = !showInfoSheet }) {
                    Icon(Icons.Default.Info, contentDescription = "Details", tint = OceanCyan)
                }

                IconButton(onClick = { showTrashConfirm = true }) {
                    Icon(Icons.Default.Delete, contentDescription = "Move to Trash", tint = Color(0xFFEF4444))
                }
            }
        }

        // Slide-up Metadata Sheet
        if (showInfoSheet && current != null) {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(16.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(AbyssalSurfaceDark)
                    .border(1.dp, AbyssalBorderDark, RoundedCornerShape(14.dp))
                    .padding(16.dp)
            ) {
                Text(
                    text = if (current.remoteAsset != null) {
                        "Decrypted Sovereign Metadata (Layer 1)"
                    } else {
                        "Local Media Metadata (On-Device)"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = OceanCyan
                )
                Text(
                    text = "${current.capturedYear}-${"%02d".format(current.capturedMonth)}-${"%02d".format(current.capturedDay)} · ${current.width}×${current.height} · ${formatBytes(current.sizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White
                )
                val cam = listOfNotNull(privateMeta?.make, privateMeta?.model)
                    .joinToString(" ")
                    .ifBlank { current.cameraLabel }
                if (cam.isNotBlank()) {
                    Text(
                        text = if (current.remoteAsset != null) "Camera: $cam" else "Folder: $cam",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
                val optics = listOfNotNull(
                    privateMeta?.fNumber?.let { "f/$it" },
                    privateMeta?.exposureTime?.let { "${it}s" },
                    privateMeta?.iso?.let { "ISO $it" }
                ).joinToString(" · ")
                if (optics.isNotBlank()) {
                    Text(
                        text = "Optics: $optics",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
                if (privateMeta?.latitude != null && privateMeta?.longitude != null) {
                    Text(
                        text = "GPS (Client-Only E2EE): %.5f, %.5f".format(privateMeta!!.latitude, privateMeta!!.longitude),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF10B981)
                    )
                }
            }
        }

        if (showTrashConfirm && current != null) {
            TrashConfirmDialog(
                items = listOf(current),
                onDismiss = { showTrashConfirm = false },
                onConfirm = { alsoDeleteDevice ->
                    showTrashConfirm = false
                    val removingLast = pagerItems.size <= 1
                    val remoteId = current.remoteAsset?.id
                    val localUri = current.localItem?.uri
                    val shouldTrashLocal = localUri != null && (remoteId == null || alsoDeleteDevice)
                    scope.launch {
                        if (remoteId != null) {
                            container.vaultRepository.batchAssets(listOf(remoteId), "trash")
                        }
                        if (shouldTrashLocal && localUri != null) {
                            val sender = LocalTrashHelper.createTrashIntentSender(context, listOf(localUri), trashed = true)
                            if (sender != null) {
                                container.vaultLockManager.suppressNextBackgroundLockOnce()
                                osTrashLauncher.launch(IntentSenderRequest.Builder(sender).build())
                            } else {
                                LocalTrashHelper.deleteLegacyLocalUris(context, listOf(localUri))
                                container.localMediaRepository.notifyMediaChanged()
                            }
                        }
                        if (removingLast) onBackClick()
                    }
                }
            )
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "%.1f KB".format(kb)
    val mb = kb / 1024.0
    return "%.2f MB".format(mb)
}
