package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.AppNotificationEntity
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.GoldIconTile
import com.example.ui.components.LuxuryCard
import com.example.ui.components.LuxuryGoldHeroCard
import com.example.ui.components.ResponsiveContentSlot
import com.example.ui.components.StatusPillBadge
import com.example.ui.components.StatusTone
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Screen 11 — Dedicated Notifications & System Alerts Screen.
 * Unread badge summary, All/Unread filters, Mark All Read, Clear All, and typed icon cards.
 */
@Composable
fun NotificationsScreen(
    notifications: List<AppNotificationEntity>,
    onBack: () -> Unit,
    onMarkAllRead: () -> Unit,
    onClearAll: () -> Unit
) {
    BackHandler(onBack = onBack)

    var unreadOnly by remember { mutableStateOf(false) }
    val unreadCount = remember(notifications) { notifications.count { !it.isRead } }
    val visibleList = remember(notifications, unreadOnly) {
        if (unreadOnly) notifications.filter { !it.isRead } else notifications
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("notifications_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ResponsiveContentSlot {
                LuxuryGoldHeroCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "System & Device Alerts",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (unreadCount == 0) "All notifications reviewed" else "$unreadCount unread alert(s)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPillBadge(
                            label = "$unreadCount Unread",
                            tone = if (unreadCount > 0) StatusTone.GOLD else StatusTone.SUCCESS
                        )
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !unreadOnly,
                            onClick = { unreadOnly = false },
                            label = { Text("All (${notifications.size})") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        FilterChip(
                            selected = unreadOnly,
                            onClick = { unreadOnly = true },
                            label = { Text("Unread ($unreadCount)") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onMarkAllRead,
                            enabled = unreadCount > 0,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("notifications_mark_read_btn")
                        ) {
                            Icon(Icons.Filled.DoneAll, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Mark All Read", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onClearAll,
                            enabled = notifications.isNotEmpty(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("notifications_clear_btn")
                        ) {
                            Icon(Icons.Filled.DeleteSweep, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Clear All", maxLines = 1)
                        }
                    }
                }
            }
        }

        if (visibleList.isEmpty()) {
            item {
                ResponsiveContentSlot {
                    EmptyStatePanel(
                        icon = Icons.Filled.Notifications,
                        title = if (notifications.isEmpty()) "All Clear" else "No Unread Notifications",
                        body = "Device connections, pairing approvals, automation outcomes, backup events, and update alerts appear here."
                    )
                }
            }
        } else {
            items(visibleList, key = { it.id }) { alert ->
                ResponsiveContentSlot {
                    LuxuryCard(highlightBorder = !alert.isRead) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            GoldIconTile(
                                icon = iconForNotification(alert.title, alert.severity),
                                highlighted = !alert.isRead,
                                size = 40.dp,
                                iconSize = 20.dp
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        if (!alert.isRead) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary)
                                            )
                                        }
                                        Text(
                                            text = alert.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = if (alert.isRead) FontWeight.Medium else FontWeight.Bold
                                        )
                                    }
                                    StatusPillBadge(
                                        label = alert.severity,
                                        tone = when (alert.severity.uppercase()) {
                                            "ERROR" -> StatusTone.ERROR
                                            "WARNING" -> StatusTone.WARNING
                                            "SUCCESS" -> StatusTone.SUCCESS
                                            else -> StatusTone.INFO
                                        }
                                    )
                                }
                                Text(
                                    text = alert.body,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = formatNotificationTime(alert.timestamp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

private fun iconForNotification(title: String, severity: String): ImageVector {
    val t = title.lowercase()
    return when {
        "security" in t || "pair" in t || "pin" in t -> Icons.Filled.Security
        "backup" in t || "cloud" in t || "restore" in t -> Icons.Filled.Backup
        "update" in t -> Icons.Filled.SystemUpdate
        "automation" in t || "scene" in t -> Icons.Filled.Bolt
        "wifi" in t || "connect" in t -> Icons.Filled.Wifi
        severity.equals("ERROR", ignoreCase = true) -> Icons.Filled.ErrorOutline
        else -> Icons.Filled.Notifications
    }
}

private fun formatNotificationTime(millis: Long): String = runCatching {
    SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(millis))
}.getOrDefault("Recently")
