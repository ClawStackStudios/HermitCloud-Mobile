package com.clawstack.hermitcloud.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.clawstack.hermitcloud.ui.theme.LocalHermitColors

/**
 * Shared Reef Modernist top bar across Photos, Explore, and Albums:
 * - Slot 1: Optional `[ + ]` Add Media / Create Album
 * - Slot 2: `[ Bell ]` Notifications with unread dot indicator
 * - Slot 3: `34.dp` Profile Initials Avatar (or PersonOutline in Local-First mode)
 */
@Composable
fun VaultTopBar(
    title: String,
    subtitle: String,
    initials: String?,
    unreadCount: Int,
    onBellClick: () -> Unit,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier,
    onAddClick: (() -> Unit)? = null,
    addContentDescription: String = "Add"
) {
    val colors = LocalHermitColors.current

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.bgSurface)
                .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textMain,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (onAddClick != null) {
                IconButton(onClick = onAddClick) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = addContentDescription,
                        tint = colors.primaryAccent
                    )
                }
            }

            Box(contentAlignment = Alignment.Center) {
                IconButton(onClick = onBellClick) {
                    Icon(
                        imageVector = if (unreadCount > 0) Icons.Filled.Notifications else Icons.Outlined.Notifications,
                        contentDescription = "Notifications",
                        tint = if (unreadCount > 0) colors.agentAccent else colors.textSecondary
                    )
                }
                if (unreadCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 10.dp, end = 10.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(colors.agentAccent)
                            .border(1.dp, colors.bgSurface, CircleShape)
                    )
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            val hasInitials = !initials.isNullOrBlank()
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(
                        if (hasInitials) colors.primaryAccent.copy(alpha = 0.18f)
                        else colors.bgElevated
                    )
                    .border(
                        width = 1.dp,
                        color = if (hasInitials) colors.primaryAccent else colors.borderSubtle,
                        shape = CircleShape
                    )
                    .clickable(onClick = onProfileClick)
            ) {
                if (hasInitials) {
                    Text(
                        text = initials!!,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.primaryAccent,
                        maxLines = 1
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.PersonOutline,
                        contentDescription = "Profile & Settings",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.borderSubtle)
    }
}

fun computeProfileInitials(displayName: String?, username: String?): String? {
    val source = displayName?.trim().takeUnless { it.isNullOrBlank() }
        ?: username?.trim().takeUnless { it.isNullOrBlank() }
        ?: return null
    val parts = source.split(Regex("\\s+")).filter { it.isNotBlank() }
    return if (parts.size >= 2) {
        "${parts.first().first().uppercaseChar()}${parts.last().first().uppercaseChar()}"
    } else {
        source.take(2).uppercase()
    }
}
