package com.clawstack.hermitcloud.ui.screens.timeline

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.clawstack.hermitcloud.data.local.entities.AlbumEntity

@Composable
internal fun TimelineAlbumPickerDialog(
    albums: List<AlbumEntity>,
    onSelectAlbum: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to Virtual Album") },
        text = {
            if (albums.isEmpty()) {
                Text("No albums yet — create an album in the Albums tab first.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (album in albums) {
                        TextButton(
                            onClick = { onSelectAlbum(album.id) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("${album.title} (${album.assetCount})")
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
internal fun ConnectVaultPromptDialog(
    onConnectServer: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Connect a HermitCloud Vault") },
        text = {
            Text("You are browsing in Local-First mode. Connect a self-hosted HermitCloud server to encrypt and back up photos & videos.")
        },
        confirmButton = {
            Button(onClick = onConnectServer) {
                Text("Connect Server")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Not Now") }
        }
    )
}
