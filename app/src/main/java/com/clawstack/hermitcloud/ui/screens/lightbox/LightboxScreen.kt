package com.clawstack.hermitcloud.ui.screens.lightbox

import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaPlayer
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.clawstack.hermitcloud.crypto.PrivateAssetMeta
import com.clawstack.hermitcloud.data.local.entities.AssetEntity
import com.clawstack.hermitcloud.di.AppContainer
import com.clawstack.hermitcloud.ui.theme.AbyssalBaseDark
import com.clawstack.hermitcloud.ui.theme.AbyssalBorderDark
import com.clawstack.hermitcloud.ui.theme.AbyssalSurfaceDark
import com.clawstack.hermitcloud.ui.theme.OceanCyan
import kotlinx.coroutines.launch

@Composable
fun LightboxScreen(
    container: AppContainer,
    assetId: String,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var asset by remember { mutableStateOf<AssetEntity?>(null) }
    var fullBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var privateMeta by remember { mutableStateOf<PrivateAssetMeta?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var showInfoSheet by remember { mutableStateOf(false) }

    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(assetId) {
        isLoading = true
        val owner = container.deviceVault.getOwnerUuid()
        val shellKey = container.deviceVault.getUnlockedShellKey()
        if (owner != null) {
            val loaded = container.database.assetDao().getAssetById(owner, assetId)
            asset = loaded
            if (loaded != null && shellKey != null) {
                privateMeta = container.thumbnailCache.decryptAndCacheMeta(
                    assetId = loaded.id,
                    wrappedFek = loaded.wrappedFek,
                    privateExif = loaded.privateExif,
                    shellKey = shellKey
                )
                if (loaded.mediaKind != "video") {
                    fullBitmap = container.vaultRepository.loadFullPhotoBitmap(loaded)
                }
            }
        }
        isLoading = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AbyssalBaseDark)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        val current = asset
        if (isLoading) {
            CircularProgressIndicator(
                color = OceanCyan,
                modifier = Modifier.align(Alignment.Center)
            )
        } else if (current == null) {
            Text(
                text = "Asset unavailable or retracted",
                color = Color.White,
                modifier = Modifier.align(Alignment.Center)
            )
        } else if (current.mediaKind == "video") {
            EncryptedVideoPlayer(
                container = container,
                asset = current,
                modifier = Modifier.fillMaxSize()
            )
        } else if (fullBitmap != null) {
            Image(
                bitmap = fullBitmap!!.asImageBitmap(),
                contentDescription = current.fileName,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextScale = (scale * zoom).coerceIn(1f, 4f)
                            scale = nextScale
                            if (nextScale > 1f) {
                                offsetX += pan.x
                                offsetY += pan.y
                            } else {
                                offsetX = 0f
                                offsetY = 0f
                            }
                        }
                    }
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offsetX,
                        translationY = offsetY
                    )
            )
        } else {
            Text(
                text = "Unable to decrypt original stream",
                color = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.align(Alignment.Center)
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
            Text(
                text = current?.fileName ?: "",
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                modifier = Modifier.weight(1f)
            )
            if (current != null) {
                IconButton(
                    onClick = {
                        scope.launch {
                            val act = if (current.isFavorite) "unfavorite" else "favorite"
                            container.vaultRepository.batchAssets(listOf(current.id), act)
                            asset = current.copy(isFavorite = !current.isFavorite)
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
                        scope.launch {
                            container.vaultRepository.createZeroKnowledgeAssetShare(current)
                                .onSuccess { link ->
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, link)
                                    }
                                    context.startActivity(Intent.createChooser(send, "Share Zero-Knowledge Link"))
                                }
                        }
                    }
                ) {
                    Icon(Icons.Default.Share, contentDescription = "Zero-knowledge Share", tint = Color.White)
                }
                IconButton(onClick = { showInfoSheet = !showInfoSheet }) {
                    Icon(Icons.Default.Info, contentDescription = "EXIF & GPS Details", tint = OceanCyan)
                }
                IconButton(
                    onClick = {
                        scope.launch {
                            container.vaultRepository.batchAssets(listOf(current.id), "trash")
                            onBackClick()
                        }
                    }
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Move to Trash", tint = Color(0xFFEF4444))
                }
            }
        }

        // Slide-up Layer-1 Decrypted EXIF & GPS Sheet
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
                    text = "Decrypted Sovereign Metadata (Layer 1)",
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
                    Text("Camera: $cam", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
                }
                val optics = listOfNotNull(
                    privateMeta?.fNumber?.let { "f/$it" },
                    privateMeta?.exposureTime?.let { "${it}s" },
                    privateMeta?.iso?.let { "ISO $it" }
                ).joinToString(" · ")
                if (optics.isNotBlank()) {
                    Text("Optics: $optics", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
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
    }
}

@Composable
private fun EncryptedVideoPlayer(
    container: AppContainer,
    asset: AssetEntity,
    modifier: Modifier = Modifier
) {
    var isPlaying by remember { mutableStateOf(false) }
    val mediaPlayer = remember(asset.id) { MediaPlayer() }
    val dataSource = remember(asset.id) { container.vaultRepository.buildStreamingVideoDataSource(asset) }

    DisposableEffect(asset.id) {
        onDispose {
            runCatching {
                mediaPlayer.stop()
            }
            mediaPlayer.release()
            dataSource?.close()
        }
    }

    Box(modifier = modifier) {
        if (dataSource != null) {
            AndroidView(
                factory = { ctx ->
                    SurfaceView(ctx).apply {
                        holder.addCallback(object : SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: SurfaceHolder) {
                                runCatching {
                                    mediaPlayer.reset()
                                    mediaPlayer.setDataSource(dataSource)
                                    mediaPlayer.setDisplay(holder)
                                    mediaPlayer.setOnPreparedListener { mp ->
                                        mp.start()
                                        isPlaying = true
                                    }
                                    mediaPlayer.prepareAsync()
                                }
                            }

                            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}
                            override fun surfaceDestroyed(holder: SurfaceHolder) {}
                        })
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            FloatingActionButton(
                onClick = {
                    runCatching {
                        if (mediaPlayer.isPlaying) {
                            mediaPlayer.pause()
                            isPlaying = false
                        } else {
                            mediaPlayer.start()
                            isPlaying = true
                        }
                    }
                },
                containerColor = Color.Black.copy(alpha = 0.65f),
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp)
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play"
                )
            }
        } else {
            Text(
                text = "Encrypted video stream unavailable while retracted",
                color = Color.White,
                modifier = Modifier.align(Alignment.Center)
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
