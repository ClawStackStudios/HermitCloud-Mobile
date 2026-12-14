package com.clawstack.hermitcloud.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.clawstack.hermitcloud.ui.theme.LocalHermitColors
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Compact bottom-start badge showing CloudDone (60-day Cloud Vault Trash) or
 * CloudOff (30-day Android OS Trash) alongside remaining retention days.
 */
@Composable
fun TrashBadgePill(
    isCloud: Boolean,
    daysLeft: Int?,
    modifier: Modifier = Modifier
) {
    val colors = LocalHermitColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = modifier
            .padding(5.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color.Black.copy(alpha = 0.65f))
            .padding(horizontal = 5.dp, vertical = 2.dp)
    ) {
        Icon(
            imageVector = if (isCloud) Icons.Default.CloudDone else Icons.Default.CloudOff,
            contentDescription = if (isCloud) "Cloud Vault Trash (60-day retention)" else "Device Storage Trash (30-day retention)",
            tint = if (isCloud) colors.primaryAccent else Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(12.dp)
        )
        if (daysLeft != null) {
            Text(
                text = "${daysLeft}d",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White
            )
        }
    }
}

fun computeRemainingTrashDays(trashedAtIso: String?, retentionDays: Int): Int? {
    if (trashedAtIso.isNullOrBlank()) return null
    return runCatching {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val clean = trashedAtIso.substringBefore(".").removeSuffix("Z")
        val trashedMs = fmt.parse(clean)?.time ?: return null
        val elapsedDays = TimeUnit.MILLISECONDS.toDays((System.currentTimeMillis() - trashedMs).coerceAtLeast(0L)).toInt()
        (retentionDays - elapsedDays).coerceAtLeast(0)
    }.getOrNull()
}
