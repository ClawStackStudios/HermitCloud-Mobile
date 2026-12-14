package com.clawstack.hermitcloud.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.clawstack.hermitcloud.data.local.entities.NotificationEntity
import com.clawstack.hermitcloud.di.AppContainer
import com.clawstack.hermitcloud.ui.theme.LocalHermitColors
import kotlinx.coroutines.launch

private enum class NotificationFilter(val label: String) {
    ALL("All"),
    UNREAD("Unread"),
    SHARES("Shares"),
    SECURITY_SYSTEM("Security & System")
}

/**
 * In-window floating Reef Modernist Notification Bell modal rendered inside MainActivity's
 * root Box strictly beneath LockScreen (never a separate OS Dialog window).
 */
@Composable
fun NotificationsModal(
    visible: Boolean,
    container: AppContainer,
    onDismiss: () -> Unit,
    onNavigateTarget: (targetType: String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalHermitColors.current
    val scope = rememberCoroutineScope()
    val hasActiveSession by container.hasActiveSession.collectAsState()
    val items by remember(hasActiveSession) {
        container.notificationRepository.observeNotifications()
    }.collectAsState(initial = emptyList())
    var activeFilter by remember { mutableStateOf(NotificationFilter.ALL) }

    LaunchedEffect(visible, hasActiveSession) {
        if (visible && hasActiveSession) {
            container.notificationRepository.syncNotifications()
        }
    }

    val filteredItems = remember(items, activeFilter) {
        when (activeFilter) {
            NotificationFilter.ALL -> items
            NotificationFilter.UNREAD -> items.filter { it.readAt == null }
            NotificationFilter.SHARES -> items.filter { it.category == "share" }
            NotificationFilter.SECURITY_SYSTEM -> items.filter { it.category == "security" || it.category == "system" }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.56f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        AnimatedVisibility(
            visible = visible,
            enter = fadeIn() + scaleIn(initialScale = 0.96f),
            exit = fadeOut() + scaleOut(targetScale = 0.96f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .systemBarsPadding()
                .padding(horizontal = 14.dp, vertical = 56.dp)
        ) {
            val cardShape = RoundedCornerShape(16.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .heightIn(max = 540.dp)
                    .clip(cardShape)
                    .background(colors.bgBase)
                    .border(1.dp, colors.borderSubtle, cardShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.bgSurface)
                        .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Notifications,
                        contentDescription = null,
                        tint = colors.agentAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Notifications",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.textMain,
                        modifier = Modifier.weight(1f)
                    )
                    if (items.any { it.readAt == null }) {
                        TextButton(onClick = {
                            scope.launch { container.notificationRepository.markAllRead() }
                        }) {
                            Text("Mark all read", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    if (items.isNotEmpty()) {
                        TextButton(onClick = {
                            scope.launch { container.notificationRepository.clearAll() }
                        }) {
                            Text("Clear", color = colors.danger, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close notifications", tint = colors.textSecondary)
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = colors.borderSubtle)

                // Filter Chips
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    for (filter in NotificationFilter.entries) {
                        val selected = activeFilter == filter
                        val chipShape = RoundedCornerShape(8.dp)
                        Box(
                            modifier = Modifier
                                .clip(chipShape)
                                .background(
                                    if (selected) colors.primaryAccent.copy(alpha = 0.16f)
                                    else colors.bgSurface
                                )
                                .border(
                                    1.dp,
                                    if (selected) colors.primaryAccent else colors.borderSubtle,
                                    chipShape
                                )
                                .clickable { activeFilter = filter }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = filter.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) colors.primaryAccent else colors.textSecondary
                            )
                        }
                    }
                }

                // Body
                if (!hasActiveSession) {
                    EmptyNotificationsState(
                        title = "Local-First Mode",
                        subtitle = "Connect a HermitCloud server to receive share view milestones, 60-day Trash purge notices, and quota alerts."
                    )
                } else if (filteredItems.isEmpty()) {
                    EmptyNotificationsState(
                        title = "You're all caught up",
                        subtitle = "No notifications in ${activeFilter.label}."
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(filteredItems, key = { it.id }) { item ->
                            NotificationRow(
                                item = item,
                                onClick = {
                                    scope.launch { container.notificationRepository.markRead(item.id) }
                                    onDismiss()
                                    onNavigateTarget(item.targetType)
                                },
                                onDismissRow = {
                                    scope.launch { container.notificationRepository.deleteNotification(item.id) }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationRow(
    item: NotificationEntity,
    onClick: () -> Unit,
    onDismissRow: () -> Unit
) {
    val colors = LocalHermitColors.current
    val isUnread = item.readAt == null
    val shape = RoundedCornerShape(12.dp)
    val accent = when (item.category) {
        "share" -> colors.primaryAccent
        "security" -> colors.agentAccent
        else -> colors.textSecondary
    }
    val icon = when (item.kind) {
        "SHARE_VIEW_MILESTONE" -> Icons.Default.Share
        "TRASH_AUTO_PURGED" -> Icons.Default.DeleteSweep
        "STORAGE_QUOTA_WARNING", "QUOTA_UPDATED" -> Icons.Default.Storage
        "NEW_SESSION_LOGIN" -> Icons.Default.Security
        else -> Icons.Default.Notifications
    }

    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (isUnread) colors.bgSurface else colors.bgElevated)
            .border(
                1.dp,
                if (isUnread) accent.copy(alpha = 0.55f) else colors.borderSubtle,
                shape
            )
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.14f))
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (isUnread) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                }
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isUnread) FontWeight.SemiBold else FontWeight.Medium,
                    color = colors.textMain,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = item.message,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.createdAt.take(10),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted
            )
        }
        IconButton(onClick = onDismissRow, modifier = Modifier.size(28.dp)) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Dismiss notification",
                tint = colors.textMuted,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun EmptyNotificationsState(title: String, subtitle: String) {
    val colors = LocalHermitColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 36.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.NotificationsOff,
            contentDescription = null,
            tint = colors.textMuted,
            modifier = Modifier.size(36.dp)
        )
        Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = colors.textMain)
        Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
    }
}
