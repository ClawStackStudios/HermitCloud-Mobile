package com.clawstack.hermitcloud.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.clawstack.hermitcloud.data.repository.UploadJobState
import com.clawstack.hermitcloud.ui.theme.LocalHermitColors

@Composable
fun UploadProgressBanner(
    jobs: List<UploadJobState>,
    onDismissCompleted: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (jobs.isEmpty()) return
    val colors = LocalHermitColors.current
    val activeCount = jobs.count { it.status == "hashing" || it.status == "encrypting" || it.status == "uploading" }
    val doneCount = jobs.count { it.status == "done" }
    val dupCount = jobs.count { it.status == "duplicate" }
    val errCount = jobs.count { it.status == "error" }
    val head = jobs.first()

    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.bgSurface)
            .border(1.dp, colors.borderStrong, shape)
            .padding(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Default.CloudUpload,
                contentDescription = "Zero-knowledge upload",
                tint = colors.primaryAccent,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (activeCount > 0) {
                        "Encrypting & uploading ($activeCount in flight)…"
                    } else {
                        "Batch complete · $doneCount sealed · $dupCount deduped" +
                            if (errCount > 0) " · $errCount failed" else ""
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textMain,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${head.fileName} (${head.status})",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (head.status == "error") colors.danger else colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (activeCount == 0) {
                IconButton(onClick = onDismissCompleted, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss upload banner",
                        tint = colors.textMuted
                    )
                }
            }
        }

        if (activeCount > 0) {
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { (head.progressPct.coerceIn(0, 100)) / 100f },
                color = colors.primaryAccent,
                trackColor = colors.bgElevated,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
            )
        }
    }
}
