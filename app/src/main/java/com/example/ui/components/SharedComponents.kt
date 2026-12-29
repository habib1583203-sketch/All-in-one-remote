package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.compat.DeviceCompatibilitySnapshot
import com.example.core.contracts.PlatformArchitectureCatalog
import com.example.core.i18n.MultilingualTextPolicy
import com.example.data.model.CommandStatus
import com.example.data.model.CompatibilityStatus
import com.example.ui.theme.LuxuryGoldLinearBrush
import com.example.ui.theme.LuxuryGoldSubtleTintDark
import com.example.ui.theme.LuxuryGoldSubtleTintLight
import com.example.ui.theme.isDarkLuxury
import com.example.ui.theme.statusColors

enum class StatusTone {
    SUCCESS,
    WARNING,
    ERROR,
    INFO,
    GOLD
}

/**
 * Centers content at an optimal max-width for tablets and foldables while keeping full-width fluidity on phones.
 */
@Composable
fun ResponsiveContentSlot(
    modifier: Modifier = Modifier,
    maxWidthDp: Int = 920,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = maxWidthDp.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content
        )
    }
}

@Composable
fun LuxuryCard(
    modifier: Modifier = Modifier,
    highlightBorder: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val isDark = MaterialTheme.isDarkLuxury
    val borderColor = if (highlightBorder) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val borderWidth = if (highlightBorder) 1.25.dp else 1.dp
    val elevation = if (isDark) 0.dp else 2.dp
    val containerColor = MaterialTheme.colorScheme.surfaceContainer

    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = containerColor,
            border = BorderStroke(borderWidth, borderColor),
            shadowElevation = elevation,
            tonalElevation = if (highlightBorder) 2.dp else 0.dp,
            content = content
        )
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = containerColor,
            border = BorderStroke(borderWidth, borderColor),
            shadowElevation = elevation,
            tonalElevation = if (highlightBorder) 2.dp else 0.dp,
            content = content
        )
    }
}

@Composable
fun LuxuryGoldHeroCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val isDark = MaterialTheme.isDarkLuxury
    val gradient = if (isDark) LuxuryGoldSubtleTintDark else LuxuryGoldSubtleTintLight
    val border = Brush.linearGradient(
        listOf(
            MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
            MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)
        )
    )
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = Color.Transparent,
            border = BorderStroke(1.25.dp, border),
            shadowElevation = if (isDark) 0.dp else 3.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(gradient)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content
            )
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = Color.Transparent,
            border = BorderStroke(1.25.dp, border),
            shadowElevation = if (isDark) 0.dp else 3.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(gradient)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content
            )
        }
    }
}

@Composable
fun GoldIconTile(
    icon: ImageVector,
    contentDescription: String? = null,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
    highlighted: Boolean = false,
    modifier: Modifier = Modifier
) {
    val container = if (highlighted) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val tint = if (highlighted) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.primary
    }
    Surface(
        modifier = modifier.size(size),
        shape = RoundedCornerShape(14.dp),
        color = container,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = if (highlighted) 0.9f else 0.32f))
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
fun AnimatedConnectionDot(
    isOnline: Boolean,
    size: Dp = 9.dp,
    modifier: Modifier = Modifier
) {
    val sc = MaterialTheme.statusColors
    val infiniteTransition = rememberInfiniteTransition(label = "conn_dot")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isOnline) 0.38f else 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100),
            repeatMode = RepeatMode.Reverse
        ),
        label = "conn_alpha"
    )
    Box(
        modifier = modifier
            .size(size)
            .alpha(pulseAlpha)
            .clip(CircleShape)
            .background(if (isOnline) sc.successFg else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f))
    )
}

@Composable
fun StatusPillBadge(
    label: String,
    tone: StatusTone,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    val sc = MaterialTheme.statusColors
    val (bg, fg) = when (tone) {
        StatusTone.SUCCESS -> sc.successBg to sc.successFg
        StatusTone.WARNING -> sc.warningBg to sc.warningFg
        StatusTone.ERROR -> sc.errorBg to sc.errorFg
        StatusTone.INFO -> sc.infoBg to sc.infoFg
        StatusTone.GOLD -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    }
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(0.75.dp, fg.copy(alpha = 0.38f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(13.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun CompatibilityBadge(statusKey: String, modifier: Modifier = Modifier) {
    val status = CompatibilityStatus.entries.firstOrNull { it.name == statusKey }
        ?: CompatibilityStatus.UNVERIFIED
    val (tone, icon) = when (status) {
        CompatibilityStatus.TESTED_SUPPORTED -> StatusTone.SUCCESS to Icons.Filled.CheckCircle
        CompatibilityStatus.LIMITED_SUPPORT -> StatusTone.WARNING to Icons.Filled.WarningAmber
        CompatibilityStatus.UNVERIFIED -> StatusTone.INFO to Icons.AutoMirrored.Filled.HelpOutline
        CompatibilityStatus.NOT_SUPPORTED -> StatusTone.ERROR to Icons.Filled.ErrorOutline
    }
    StatusPillBadge(
        label = status.displayLabel,
        tone = tone,
        icon = icon,
        modifier = modifier
    )
}

@Composable
fun CommandStatusPill(statusKey: String, modifier: Modifier = Modifier) {
    val status = CommandStatus.entries.firstOrNull { it.name == statusKey } ?: CommandStatus.SUBMITTED
    val tone = when (status) {
        CommandStatus.ACTION_CONFIRMED, CommandStatus.ACKNOWLEDGED -> StatusTone.SUCCESS
        CommandStatus.SENT -> StatusTone.WARNING
        CommandStatus.SUBMITTED -> StatusTone.INFO
        CommandStatus.ACTION_FAILED -> StatusTone.ERROR
    }
    StatusPillBadge(
        label = status.displayLabel,
        tone = tone,
        modifier = modifier
    )
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.size(8.dp))
            OutlinedButton(
                onClick = onAction,
                modifier = Modifier.heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
}

@Composable
fun BundledAssetImage(
    drawableRes: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val previewPainter = if (LocalInspectionMode.current) painterResource(drawableRes) else null
    AsyncImage(
        model = drawableRes,
        contentDescription = contentDescription,
        placeholder = previewPainter,
        error = previewPainter,
        contentScale = contentScale,
        modifier = modifier
    )
}

@Composable
fun EmptyStatePanel(
    icon: ImageVector,
    title: String,
    body: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    LuxuryCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun MetricPill(
    label: String,
    value: String,
    accent: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SensitiveConfirmationDialog(
    title: String,
    message: String,
    confirmLabel: String = "Confirm & Proceed",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Filled.Shield,
                contentDescription = null,
                tint = MaterialTheme.statusColors.warningFg
            )
        },
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_sensitive_button")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("cancel_sensitive_button")
            ) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Flagship Black & Champagne Gold top header bar with optional Home Dashboard / Notifications quick access
 * and top-right overflow menu housing Settings, Rooms, Screen Share, Backup, Diagnostics, Personalization,
 * Compatibility, Updates, and About.
 */
@Composable
fun AllInOneTopBar(
    title: String,
    subtitle: String? = null,
    showBackButton: Boolean = false,
    unreadNotificationCount: Int = 0,
    onBack: (() -> Unit)? = null,
    onOpenHomeDashboard: (() -> Unit)? = null,
    onOpenNotifications: (() -> Unit)? = null,
    onOpenRoomsFavorites: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenScreenShare: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
    onOpenBackupSecurity: () -> Unit = {},
    onOpenLanguageTheme: () -> Unit = {},
    onOpenCompatibility: () -> Unit = {},
    onOpenUpdates: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 58.dp)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showBackButton && onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("top_bar_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back_cd),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .padding(start = 8.dp, end = 10.dp)
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(LuxuryGoldLinearBrush)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!showBackButton) {
                    if (onOpenHomeDashboard != null) {
                        IconButton(
                            onClick = onOpenHomeDashboard,
                            modifier = Modifier.testTag("topbar_dashboard_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Dashboard,
                                contentDescription = stringResource(R.string.home_dashboard_title),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (onOpenNotifications != null) {
                        IconButton(
                            onClick = onOpenNotifications,
                            modifier = Modifier.testTag("topbar_notifications_button")
                        ) {
                            Box {
                                Icon(
                                    imageVector = Icons.Filled.Notifications,
                                    contentDescription = stringResource(R.string.notifications_title),
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                                if (unreadNotificationCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .align(Alignment.TopEnd)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                    )
                                }
                            }
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.testTag("overflow_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = stringResource(R.string.overflow_menu_cd),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        ) {
                            if (onOpenHomeDashboard != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.home_dashboard_title)) },
                                    leadingIcon = { Icon(Icons.Filled.Dashboard, null, tint = MaterialTheme.colorScheme.primary) },
                                    onClick = {
                                        menuExpanded = false
                                        onOpenHomeDashboard()
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("menu_home_dashboard")
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.rooms_favorites_title)) },
                                leadingIcon = { Icon(Icons.Filled.MeetingRoom, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    menuExpanded = false
                                    onOpenRoomsFavorites()
                                },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("menu_rooms_favorites")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.screen_share_title)) },
                                leadingIcon = { Icon(Icons.Filled.CastConnected, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    menuExpanded = false
                                    onOpenScreenShare()
                                },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("menu_screen_share")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.backup_security_title)) },
                                leadingIcon = { Icon(Icons.Filled.Backup, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    menuExpanded = false
                                    onOpenBackupSecurity()
                                },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("menu_backup_security")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_diagnostics)) },
                                leadingIcon = { Icon(Icons.Filled.Speed, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    menuExpanded = false
                                    onOpenDiagnostics()
                                },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("menu_diagnostics")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.language_theme_title)) },
                                leadingIcon = { Icon(Icons.Filled.Palette, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    menuExpanded = false
                                    onOpenLanguageTheme()
                                },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("menu_language_theme")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_settings)) },
                                leadingIcon = { Icon(Icons.Filled.Settings, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    menuExpanded = false
                                    onOpenSettings()
                                },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("menu_settings")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_compatibility)) },
                                leadingIcon = { Icon(Icons.Filled.Devices, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    menuExpanded = false
                                    onOpenCompatibility()
                                },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("menu_compatibility")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_updates)) },
                                leadingIcon = { Icon(Icons.Filled.SystemUpdate, null, tint = MaterialTheme.colorScheme.primary) },
                                onClick = {
                                    menuExpanded = false
                                    onOpenUpdates()
                                },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("menu_updates")
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.menu_about)) },
                                leadingIcon = { Icon(Icons.Filled.Info, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                                onClick = {
                                    menuExpanded = false
                                    onOpenAbout()
                                },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("menu_about")
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
fun DeviceCompatibilityDialog(
    snapshot: DeviceCompatibilitySnapshot,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Devices, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Device Compatibility", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${snapshot.oemBucket.displayName} • ${snapshot.model}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Android ${snapshot.androidVersionRelease} (API ${snapshot.apiLevel})\n" +
                        "RAM: ${snapshot.totalRamMb} MB • Tier: ${snapshot.performanceTier.label}\n" +
                        "Low-RAM flag: ${snapshot.isLowRamDevice}\n" +
                        "GMS: ${snapshot.gmsStatusLabel}\n" +
                        "Wi-Fi: ${snapshot.hasWifiHardware} • BT: ${snapshot.hasBluetooth} • IR: ${snapshot.hasIrEmitter}\n" +
                        "Camera: ${snapshot.hasCamera} • Mic: ${snapshot.hasMicrophone}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (snapshot.compatibilityNotes.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text("Honest Compatibility Notes", style = MaterialTheme.typography.labelLarge)
                    snapshot.compatibilityNotes.forEach { note ->
                        Text("• $note", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Close")
            }
        }
    )
}

@Composable
fun AboutPhaseOneDialog(
    versionName: String,
    versionCode: Int,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("ALL IN ONE REMOTE", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Version $versionName ($versionCode)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Visual identity: Graphite • Clean White • Champagne Gold\n" +
                        "UI language: ${MultilingualTextPolicy.DEFAULT_UI_LANGUAGE_NAME} (AI supports multilingual RTL/LTR responses)\n" +
                        "Package: Single Android APK (Main Remote + Built-in Companion Mode)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text("Architecture Modules (${PlatformArchitectureCatalog.modules.size})", style = MaterialTheme.typography.labelLarge)
                PlatformArchitectureCatalog.modules.forEach { mod ->
                    Text(
                        text = "${mod.number}. ${mod.name} — ${mod.phase01Status}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Close")
            }
        }
    )
}
