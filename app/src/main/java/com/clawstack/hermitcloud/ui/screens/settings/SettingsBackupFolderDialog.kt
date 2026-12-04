package com.clawstack.hermitcloud.ui.screens.settings

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.clawstack.hermitcloud.data.local.AppSettings
import com.clawstack.hermitcloud.data.media.DeviceMediaBucket
import com.clawstack.hermitcloud.ui.theme.LocalHermitColors

@Composable
fun TrashRetentionCard(
    retentionDays: Int,
    onSelectDays: (Int) -> Unit,
    trashCount: Int = 0,
    onOpenTrash: (() -> Unit)? = null
) {
    val colors = LocalHermitColors.current
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.bgSurface)
            .border(1.dp, colors.borderSubtle, RoundedCornerShape(14.dp))
            .padding(14.dp)
    ) {
        Text(
            text = "Trash Bin Retention",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = colors.textMain
        )
        Text(
            text = "Deleting photos in HermitCloud never deletes files on your device. Server copies move to Trash and are permanently removed after the selected retention period.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            listOf(30, 60, 90).forEach { days ->
                val selected = retentionDays == days
                FilterChip(
                    selected = selected,
                    onClick = { onSelectDays(days) },
                    label = { Text("$days days") },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        if (onOpenTrash != null) {
            OutlinedButton(
                onClick = onOpenTrash,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (trashCount > 0) "Open Trash Bin ($trashCount)" else "Open Trash Bin")
            }
        }
    }
}

@Composable
fun BackupFolderPickerDialog(
    context: Context,
    settings: AppSettings,
    deviceBuckets: List<DeviceMediaBucket>,
    viewModel: SettingsViewModel,
    onDismiss: () -> Unit
) {
    val colors = LocalHermitColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Backup Folders") },
        text = {
            if (deviceBuckets.isEmpty()) {
                Text("No local media folders detected yet.")
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.setAutoBackupAllFolders(context, !settings.autoBackupAllFolders)
                            }
                            .padding(vertical = 4.dp)
                    ) {
                        Text(
                            text = "Back up ALL device folders",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = settings.autoBackupAllFolders,
                            onCheckedChange = { viewModel.setAutoBackupAllFolders(context, it) }
                        )
                    }
                    Text(
                        text = if (settings.autoBackupAllFolders) {
                            "All folders are backed up. Tap any folder below to switch to per-folder mode."
                        } else {
                            "Only checked folders will be backed up. If none are checked, auto-backup stays paused."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    for (bucket in deviceBuckets.take(20)) {
                        val checked = settings.autoBackupBucketIds.contains(bucket.bucketId)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.toggleAutoBackupBucket(context, bucket.bucketId) }
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { viewModel.toggleAutoBackupBucket(context, bucket.bucketId) }
                            )
                            Text(
                                text = "${bucket.bucketName} (${bucket.itemCount})",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}
