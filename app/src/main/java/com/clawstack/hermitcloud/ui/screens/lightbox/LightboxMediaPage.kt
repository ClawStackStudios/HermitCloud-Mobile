package com.clawstack.hermitcloud.ui.screens.lightbox

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.net.Uri
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.clawstack.hermitcloud.data.local.entities.AssetEntity
import com.clawstack.hermitcloud.data.repository.GalleryItem
import com.clawstack.hermitcloud.di.AppContainer
import com.clawstack.hermitcloud.ui.theme.OceanCyan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun LightboxMediaPage(
    container: AppContainer,
    item: GalleryItem,
    isActivePage: Boolean,
    onScaleChanged: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val local = item.localItem
    val remote = item.remoteAsset

    var originalBitmap by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(item.id) { mutableStateOf(false) }

    var scale by remember(item.id) { mutableFloatStateOf(1f) }
    var offsetX by remember(item.id) { mutableFloatStateOf(0f) }
    var offsetY by remember(item.id) { mutableFloatStateOf(0f) }

    LaunchedEffect(isActivePage) {
        if (!isActivePage && scale != 1f) {
            scale = 1f
            offsetX = 0f
            offsetY = 0f
            onScaleChanged(1f)
        }
    }

    LaunchedEffect(item.id, local?.uri, remote?.id) {
        if (!item.isVideo) {
            isLoading = true
            originalBitmap = when {
                local != null -> decodeSampledLocalBitmap(context, local.uri, maxDimPx = 2048)
                remote != null -> container.vaultRepository.loadDecryptedOriginal(remote).getOrNull()
                else -> null
            }
            isLoading = false
        }
    }

    Box(modifier = modifier) {
        if (item.isVideo) {
            when {
                local != null -> LocalVideoPlayer(
                    uri = local.uri,
                    isActivePage = isActivePage,
                    modifier = Modifier.fillMaxSize()
                )
                remote != null -> EncryptedVideoPlayer(
                    container = container,
                    asset = remote,
                    isActivePage = isActivePage,
                    modifier = Modifier.fillMaxSize()
                )
                else -> Text(
                    text = "Video source unavailable",
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
        } else if (isLoading && originalBitmap == null) {
            CircularProgressIndicator(
                color = OceanCyan,
                modifier = Modifier.align(Alignment.Center)
            )
        } else if (originalBitmap != null) {
            Image(
                bitmap = originalBitmap!!.asImageBitmap(),
                contentDescription = item.fileName,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(item.id) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1.05f) {
                                    scale = 1f
                                    offsetX = 0f
                                    offsetY = 0f
                                } else {
                                    scale = 2.5f
                                }
                                onScaleChanged(scale)
                            }
                        )
                    }
                    .pointerInput(item.id) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                val pointerCount = event.changes.count { it.pressed }
                                if (pointerCount >= 2 || scale > 1.01f) {
                                    val zoom = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    val nextScale = (scale * zoom).coerceIn(1f, 4f)
                                    scale = nextScale
                                    onScaleChanged(nextScale)
                                    if (nextScale > 1.01f) {
                                        offsetX += pan.x
                                        offsetY += pan.y
                                    } else {
                                        offsetX = 0f
                                        offsetY = 0f
                                    }
                                    event.changes.forEach { it.consume() }
                                }
                            } while (event.changes.any { it.pressed })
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
                text = if (local != null) "Unable to decode local image" else "Unable to decrypt original stream",
                color = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}

private suspend fun decodeSampledLocalBitmap(
    context: Context,
    uri: Uri,
    maxDimPx: Int
): Bitmap? = withContext(Dispatchers.IO) {
    runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        var sampleSize = 1
        while ((bounds.outWidth / sampleSize) > maxDimPx || (bounds.outHeight / sampleSize) > maxDimPx) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, opts)
        }
    }.getOrNull()
}

@Composable
private fun LocalVideoPlayer(
    uri: Uri,
    isActivePage: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isPlaying by remember { mutableStateOf(false) }
    val mediaPlayer = remember(uri) { MediaPlayer() }

    LaunchedEffect(isActivePage) {
        if (!isActivePage) {
            runCatching {
                if (mediaPlayer.isPlaying) {
                    mediaPlayer.pause()
                }
            }
            isPlaying = false
        }
    }

    DisposableEffect(uri) {
        onDispose {
            runCatching { mediaPlayer.stop() }
            mediaPlayer.release()
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            factory = { ctx ->
                SurfaceView(ctx).apply {
                    holder.addCallback(object : SurfaceHolder.Callback {
                        override fun surfaceCreated(holder: SurfaceHolder) {
                            runCatching {
                                mediaPlayer.reset()
                                mediaPlayer.setDataSource(context, uri)
                                mediaPlayer.setDisplay(holder)
                                mediaPlayer.setOnPreparedListener { mp ->
                                    if (isActivePage) {
                                        mp.start()
                                        isPlaying = true
                                    }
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
    }
}

@Composable
private fun EncryptedVideoPlayer(
    container: AppContainer,
    asset: AssetEntity,
    isActivePage: Boolean,
    modifier: Modifier = Modifier
) {
    var isPlaying by remember { mutableStateOf(false) }
    val mediaPlayer = remember(asset.id) { MediaPlayer() }
    val dataSource = remember(asset.id) { container.vaultRepository.buildStreamingVideoDataSource(asset) }

    LaunchedEffect(isActivePage) {
        if (!isActivePage) {
            runCatching {
                if (mediaPlayer.isPlaying) {
                    mediaPlayer.pause()
                }
            }
            isPlaying = false
        }
    }

    DisposableEffect(asset.id) {
        onDispose {
            runCatching { mediaPlayer.stop() }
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
                                        if (isActivePage) {
                                            mp.start()
                                            isPlaying = true
                                        }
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
                text = "Encrypted video stream unavailable while locked",
                color = Color.White,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }
}
