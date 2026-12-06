package com.clawstack.hermitcloud.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.clawstack.hermitcloud.data.media.LocalTrashHelper
import com.clawstack.hermitcloud.data.repository.GalleryItem
import com.clawstack.hermitcloud.ui.theme.LocalHermitColors

@Composable
fun TrashConfirmDialog(
    items: List<GalleryItem>,
    onConfirm: (alsoDeleteDeviceCopies: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalHermitColors.current
    val hasRemote = items.any { it.remoteAsset != null }
    val hasLocalOnly = items.any { it.remoteAsset == null && it.localItem != null }
    val hasSyncedOnDevice = items.any { it.remoteAsset != null && it.localItem != null }
    val supportsOsTrash = LocalTrashHelper.supportsOsTrash()

    var alsoDeleteFromDevice by remember(items) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move ${items.size} item(s) to Trash?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (hasRemote) {
                    Text(
                        text = "Cloud copies move to HermitCloud Trash for 60 days before automatic purge.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                if (hasLocalOnly) {
                    Text(
                        text = if (supportsOsTrash) {
                            "Local-only files move to Android System Trash for 30 days."
                        } else {
                            "Warning: Android 10 and below do not have a system Trash — local-only files will be permanently deleted from your device."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (supportsOsTrash) colors.textSecondary else colors.danger
                    )
                }
                if (hasSyncedOnDevice) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { alsoDeleteFromDevice = !alsoDeleteFromDevice }
                    ) {
                        Checkbox(
                            checked = alsoDeleteFromDevice,
                            onCheckedChange = { alsoDeleteFromDevice = it }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (supportsOsTrash) {
                                "Also move local device copy to Android Trash (30 days)"
                            } else {
                                "Also permanently delete local copy from device storage"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMain
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = colors.danger),
                onClick = { onConfirm(alsoDeleteFromDevice) }
            ) {
                Text(if (!supportsOsTrash && (hasLocalOnly || alsoDeleteFromDevice)) "Delete" else "Move to Trash")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
