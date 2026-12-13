package com.clawstack.hermitcloud.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.clawstack.hermitcloud.ui.theme.LocalHermitColors

data class FloatingNavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

/**
 * Floating 3-tab Reef Modernist navigation pill paired with a detached circular Search FAB.
 * Anchored strictly to navigationBarsPadding() (never imePadding()) and auto-hidden in multi-select.
 */
@Composable
fun FloatingBottomNavRow(
    tabs: List<FloatingNavTab>,
    currentRoute: String?,
    visible: Boolean,
    searchActive: Boolean,
    onSelectTab: (String) -> Unit,
    onToggleSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalHermitColors.current

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            val pillShape = RoundedCornerShape(32.dp)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp)
                    .clip(pillShape)
                    .background(colors.bgSurface.copy(alpha = 0.95f))
                    .border(1.dp, colors.borderSubtle, pillShape)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                for (tab in tabs) {
                    val selected = currentRoute == tab.route
                    val itemShape = RoundedCornerShape(24.dp)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(itemShape)
                            .background(
                                if (selected) colors.primaryAccent.copy(alpha = 0.16f)
                                else androidx.compose.ui.graphics.Color.Transparent
                            )
                            .clickable { onSelectTab(tab.route) }
                            .padding(horizontal = 8.dp)
                    ) {
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = tab.label,
                            tint = if (selected) colors.primaryAccent else colors.textMuted,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) colors.textMain else colors.textMuted,
                            maxLines = 1
                        )
                    }
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(
                        if (searchActive) colors.primaryAccent.copy(alpha = 0.18f)
                        else colors.bgSurface.copy(alpha = 0.95f)
                    )
                    .border(
                        width = 1.dp,
                        color = if (searchActive) colors.primaryAccent else colors.borderSubtle,
                        shape = CircleShape
                    )
                    .clickable(onClick = onToggleSearch)
            ) {
                Icon(
                    imageVector = if (searchActive) Icons.Default.Close else Icons.Default.Search,
                    contentDescription = if (searchActive) "Close search" else "Search",
                    tint = if (searchActive) colors.primaryAccent else colors.textMain,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
