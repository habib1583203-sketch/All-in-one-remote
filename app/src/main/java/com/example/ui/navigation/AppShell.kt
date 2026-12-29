package com.example.ui.navigation

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.SettingsRemote
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.AiOverlayMode
import com.example.data.model.AppLanguage
import java.util.Locale
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.ui.components.AllInOneTopBar
import com.example.ui.components.DeviceCompatibilityDialog
import com.example.ui.components.FloatingAiAssistantOverlay
import com.example.ui.components.SensitiveConfirmationDialog
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.ActiveScreenShareBanner
import com.example.experience.DashboardStateBuilder
import com.example.ui.screens.ActivityScreen
import com.example.ui.screens.AiVoiceScreen
import com.example.ui.screens.BackupSecurityScreen
import com.example.ui.screens.ConnectionDiagnosticsScreen
import com.example.ui.screens.DeviceDetailsScreen
import com.example.ui.screens.DevicePairingScreen
import com.example.ui.screens.DevicesScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.LanguageThemeScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.RoomsFavoritesScreen
import com.example.ui.screens.ScreenShareScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.UniversalRemoteScreen
import com.example.ui.screens.UpdateAvailableDialog
import com.example.ui.viewmodel.MainViewModel
import com.example.update.UpdateUiState

/**
 * Phase 01 Primary Navigation — strictly 4 sections:
 * Remote (start screen), Devices, AI, and Activity.
 * Settings, Diagnostics, Compatibility, Updates, and About live in the top-right three-dot menu.
 */
enum class MainDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val barWeight: Float
) {
    REMOTE("remote", R.string.nav_remote, Icons.Filled.SettingsRemote, Icons.Outlined.SettingsRemote, 1f),
    DEVICES("devices", R.string.nav_devices, Icons.Filled.Devices, Icons.Outlined.Devices, 1f),
    AI("ai", R.string.nav_ai, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, 1f),
    ACTIVITY("activity", R.string.nav_activity, Icons.Filled.History, Icons.Outlined.History, 1f)
}

private enum class AppSubScreen {
    NONE,
    HOME_DASHBOARD,
    DEVICE_DETAILS,
    ROOMS_FAVORITES,
    NOTIFICATIONS,
    SETTINGS,
    BACKUP_SECURITY,
    DIAGNOSTICS,
    LANGUAGE_THEME,
    ABOUT,
    DEVICE_PAIRING,
    SCREEN_SHARE
}

@Composable
fun AllInOneAppShell(
    viewModel: MainViewModel,
    showSplashOnStart: Boolean = false
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val homes by viewModel.homes.collectAsStateWithLifecycle()
    val rooms by viewModel.rooms.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    val customLayouts by viewModel.customLayouts.collectAsStateWithLifecycle()
    val history by viewModel.commandHistory.collectAsStateWithLifecycle()
    val automations by viewModel.automations.collectAsStateWithLifecycle()
    val automationRuns by viewModel.automationRuns.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val securityLogs by viewModel.securityLogs.collectAsStateWithLifecycle()
    val plugins by viewModel.plugins.collectAsStateWithLifecycle()
    val hardware by viewModel.hardware.collectAsStateWithLifecycle()
    val deviceCompatibility by viewModel.deviceCompatibility.collectAsStateWithLifecycle()
    val startupMetrics by viewModel.startupMetrics.collectAsStateWithLifecycle()
    val diagnostics by viewModel.diagnostics.collectAsStateWithLifecycle()
    val selectedDeviceId by viewModel.selectedDeviceId.collectAsStateWithLifecycle()
    val inFlightCommandKeys by viewModel.inFlightCommandKeys.collectAsStateWithLifecycle()
    val diagnosingDeviceIds by viewModel.diagnosingDeviceIds.collectAsStateWithLifecycle()
    val deviceDiagnosticReports by viewModel.deviceDiagnosticReports.collectAsStateWithLifecycle()
    val lastResult by viewModel.lastCommandResult.collectAsStateWithLifecycle()
    val pendingConfirm by viewModel.pendingConfirmation.collectAsStateWithLifecycle()
    val discovered by viewModel.discoveredDevices.collectAsStateWithLifecycle()
    val discoveryStatus by viewModel.discoveryStatus.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val activeChallenge by viewModel.activeChallenge.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val aiUseOffline by viewModel.aiModeUseOffline.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val pendingAttachment by viewModel.pendingAttachment.collectAsStateWithLifecycle()
    val aiOverlayMode by viewModel.aiOverlayMode.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val aiErrorCategory by viewModel.aiErrorCategory.collectAsStateWithLifecycle()
    val clarificationCandidates by viewModel.clarificationCandidates.collectAsStateWithLifecycle()
    val pendingAiConfirmation by viewModel.pendingAiConfirmation.collectAsStateWithLifecycle()
    val activeRoutineProgress by viewModel.activeRoutineProgress.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val cloudUser by viewModel.cloudUser.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val syncAudit by viewModel.syncAudit.collectAsStateWithLifecycle()
    val backupStatus by viewModel.backupStatus.collectAsStateWithLifecycle()
    val lastBackupTimestampMs by viewModel.lastBackupTimestampMs.collectAsStateWithLifecycle()
    val lastSyncError by viewModel.lastSyncError.collectAsStateWithLifecycle()
    val restorePreview by viewModel.restorePreview.collectAsStateWithLifecycle()
    val isRestoringPreview by viewModel.isRestoringPreview.collectAsStateWithLifecycle()
    val recentBackupRecords by viewModel.recentBackupRecords.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val updateHistory by viewModel.updateHistory.collectAsStateWithLifecycle()
    val lastUpdateCheckMillis by viewModel.lastUpdateCheckMillis.collectAsStateWithLifecycle()
    val showUpdatePopup by viewModel.showUpdatePopup.collectAsStateWithLifecycle()
    val companionState by viewModel.companionState.collectAsStateWithLifecycle()
    val ecosystemPingStatus by viewModel.ecosystemPingStatus.collectAsStateWithLifecycle()
    val wifiScanState by viewModel.wifiScanState.collectAsStateWithLifecycle()
    val discoveryState by viewModel.discoveryState.collectAsStateWithLifecycle()
    val activeRemoteSessions by viewModel.activeRemoteSessions.collectAsStateWithLifecycle()
    val irHardwareStatus by viewModel.irHardwareStatus.collectAsStateWithLifecycle()
    val protocolAdapters by viewModel.protocolAdapters.collectAsStateWithLifecycle()
    val screenShareState by viewModel.screenShareState.collectAsStateWithLifecycle()
    val driverDiagnostics by viewModel.driverDiagnostics.collectAsStateWithLifecycle()
    val protocolReports by viewModel.protocolReports.collectAsStateWithLifecycle()
    val dashboardSnapshot = remember(devices, sessions, history, driverDiagnostics, discoveryStatus, settings.offlineMode, hardware.hasWifi, hardware.isOnline) {
        DashboardStateBuilder.build(
            devices = devices,
            sessions = sessions,
            history = history,
            driverDiagnostics = driverDiagnostics,
            discoveryStatus = discoveryStatus,
            isOfflineMode = settings.offlineMode,
            hasNetwork = hardware.hasWifi || hardware.isOnline
        )
    }

    val layoutDirection = if (settings.language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    val baseContext = LocalContext.current
    val baseConfig = LocalConfiguration.current
    val (localizedContext, localizedConfig) = remember(baseContext, baseConfig, settings.language) {
        if (settings.language == AppLanguage.ENGLISH) {
            baseContext to baseConfig
        } else {
            val locale = when (settings.language) {
                AppLanguage.URDU -> Locale.forLanguageTag("ur")
                AppLanguage.PASHTO -> Locale.forLanguageTag("ps")
                AppLanguage.ENGLISH -> Locale.ENGLISH
            }
            val cfg = Configuration(baseConfig).apply {
                setLocale(locale)
                setLayoutDirection(locale)
            }
            val resCtx = baseContext.createConfigurationContext(cfg)
            val wrapped = object : ContextWrapper(baseContext) {
                override fun getResources(): Resources = resCtx.resources
            }
            wrapped to cfg
        }
    }
    var splashFinished by rememberSaveable { mutableStateOf(!showSplashOnStart) }
    var currentTab by remember { mutableStateOf(MainDestination.REMOTE) }
    var activeSubScreen by remember { mutableStateOf(AppSubScreen.NONE) }
    var detailDeviceId by remember { mutableStateOf<String?>(null) }
    var pairingInitialDeviceId by remember { mutableStateOf<String?>(null) }
    var showCompatibilityDialog by remember { mutableStateOf(false) }
    var devicesInitialTab by remember { mutableIntStateOf(0) }
    var activityInitialTab by remember { mutableIntStateOf(0) }
    var settingsInitialTab by remember { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearSnackbar()
        }
    }

    CompositionLocalProvider(
        LocalLayoutDirection provides layoutDirection,
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedConfig
    ) {
        if (!splashFinished) {
            SplashScreen(onFinished = { splashFinished = true })
            return@CompositionLocalProvider
        }

        if (!settings.onboardingCompleted) {
            OnboardingScreen(
                settings = settings,
                hardware = hardware,
                onSelectLanguage = viewModel::setLanguage,
                onSelectTheme = viewModel::setThemeMode,
                onContinue = viewModel::completeOnboarding
            )
            return@CompositionLocalProvider
        }

        BackHandler(enabled = activeSubScreen != AppSubScreen.NONE) {
            activeSubScreen = AppSubScreen.NONE
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp
            val inSubScreen = activeSubScreen != AppSubScreen.NONE
            val unreadNotificationCount = notifications.count { !it.isRead }
            val topBarTitle = when (activeSubScreen) {
                AppSubScreen.HOME_DASHBOARD -> stringResource(R.string.home_dashboard_title)
                AppSubScreen.DEVICE_DETAILS -> devices.firstOrNull { it.id == detailDeviceId }?.name ?: stringResource(R.string.wifi_device_details)
                AppSubScreen.ROOMS_FAVORITES -> stringResource(R.string.rooms_favorites_title)
                AppSubScreen.NOTIFICATIONS -> stringResource(R.string.notifications_title)
                AppSubScreen.SETTINGS -> stringResource(R.string.menu_settings)
                AppSubScreen.BACKUP_SECURITY -> stringResource(R.string.backup_security_title)
                AppSubScreen.DIAGNOSTICS -> stringResource(R.string.menu_diagnostics)
                AppSubScreen.LANGUAGE_THEME -> stringResource(R.string.language_theme_title)
                AppSubScreen.ABOUT -> stringResource(R.string.about_app_title)
                AppSubScreen.DEVICE_PAIRING -> stringResource(R.string.device_pairing_title)
                AppSubScreen.SCREEN_SHARE -> stringResource(R.string.screen_share_title)
                AppSubScreen.NONE -> when (currentTab) {
                    MainDestination.REMOTE -> stringResource(R.string.app_name)
                    MainDestination.DEVICES -> stringResource(R.string.nav_devices)
                    MainDestination.AI -> stringResource(R.string.ai_assistant)
                    MainDestination.ACTIVITY -> stringResource(R.string.nav_activity)
                }
            }
            val topBarSubtitle = if (!inSubScreen && currentTab == MainDestination.REMOTE) {
                stringResource(R.string.hero_subtitle)
            } else {
                null
            }

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    Column(Modifier.fillMaxWidth()) {
                        AllInOneTopBar(
                            title = topBarTitle,
                            subtitle = topBarSubtitle,
                            showBackButton = inSubScreen,
                            unreadNotificationCount = unreadNotificationCount,
                            onBack = { activeSubScreen = AppSubScreen.NONE },
                            onOpenHomeDashboard = { activeSubScreen = AppSubScreen.HOME_DASHBOARD },
                            onOpenNotifications = { activeSubScreen = AppSubScreen.NOTIFICATIONS },
                            onOpenRoomsFavorites = { activeSubScreen = AppSubScreen.ROOMS_FAVORITES },
                            onOpenSettings = {
                                settingsInitialTab = 0
                                activeSubScreen = AppSubScreen.SETTINGS
                            },
                            onOpenScreenShare = {
                                viewModel.refreshScreenShareReceivers()
                                activeSubScreen = AppSubScreen.SCREEN_SHARE
                            },
                            onOpenDiagnostics = {
                                viewModel.refreshHardware()
                                viewModel.refreshStartupMetrics()
                                activeSubScreen = AppSubScreen.DIAGNOSTICS
                            },
                            onOpenBackupSecurity = { activeSubScreen = AppSubScreen.BACKUP_SECURITY },
                            onOpenLanguageTheme = { activeSubScreen = AppSubScreen.LANGUAGE_THEME },
                            onOpenCompatibility = {
                                viewModel.refreshHardware()
                                showCompatibilityDialog = true
                            },
                            onOpenUpdates = {
                                settingsInitialTab = 5
                                activeSubScreen = AppSubScreen.SETTINGS
                            },
                            onOpenAbout = { activeSubScreen = AppSubScreen.ABOUT }
                        )
                        if (screenShareState.isSharingActive && activeSubScreen != AppSubScreen.SCREEN_SHARE) {
                            ActiveScreenShareBanner(
                                state = screenShareState,
                                onStopSharing = viewModel::stopScreenSharing,
                                onOpenDetails = {
                                    viewModel.refreshScreenShareReceivers()
                                    activeSubScreen = AppSubScreen.SCREEN_SHARE
                                }
                            )
                        }
                    }
                },
                bottomBar = {
                    if (!useRail && !inSubScreen) {
                        AllInOneBottomBar(
                            currentTab = currentTab,
                            onSelect = { dest ->
                                if (dest != MainDestination.DEVICES) devicesInitialTab = 0
                                if (dest != MainDestination.ACTIVITY) activityInitialTab = 0
                                if (dest == MainDestination.AI) {
                                    viewModel.setAiOverlayMode(AiOverlayMode.COLLAPSED)
                                }
                                currentTab = dest
                            }
                        )
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail && !inSubScreen) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 8.dp)
                        ) {
                            MainDestination.entries.forEach { dest ->
                                val selected = currentTab == dest
                                val label = stringResource(dest.labelRes)
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        if (dest != MainDestination.DEVICES) devicesInitialTab = 0
                                        if (dest != MainDestination.ACTIVITY) activityInitialTab = 0
                                        if (dest == MainDestination.AI) {
                                            viewModel.setAiOverlayMode(AiOverlayMode.COLLAPSED)
                                        }
                                        currentTab = dest
                                    },
                                    icon = {
                                        Icon(
                                            if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = label,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier.testTag("rail_${dest.route}")
                                )
                            }
                        }
                        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        when (activeSubScreen) {
                            AppSubScreen.HOME_DASHBOARD -> HomeDashboardScreen(
                                settings = settings,
                                hardware = hardware,
                                homes = homes,
                                devices = devices,
                                sessions = sessions,
                                automations = automations,
                                history = history,
                                notifications = notifications,
                                updateState = updateState,
                                installedVersion = viewModel.installedVersionName,
                                aiUseOffline = aiUseOffline,
                                companionActive = companionState.hasActiveSession,
                                onSelectHome = viewModel::setActiveHome,
                                onOpenRemote = { d ->
                                    viewModel.selectDevice(d.id)
                                    activeSubScreen = AppSubScreen.NONE
                                    currentTab = MainDestination.REMOTE
                                },
                                onQuickPower = { d -> viewModel.sendCommand(d, "POWER") },
                                onRunAutomation = viewModel::runAutomation,
                                onNavigateDevices = {
                                    devicesInitialTab = 0
                                    activeSubScreen = AppSubScreen.NONE
                                    currentTab = MainDestination.DEVICES
                                },
                                onNavigateAi = {
                                    activeSubScreen = AppSubScreen.NONE
                                    currentTab = MainDestination.AI
                                },
                                onNavigateAutomation = {
                                    activityInitialTab = 0
                                    activeSubScreen = AppSubScreen.NONE
                                    currentTab = MainDestination.ACTIVITY
                                },
                                onOpenNotifications = { activeSubScreen = AppSubScreen.NOTIFICATIONS },
                                onOpenUpdates = {
                                    settingsInitialTab = 5
                                    activeSubScreen = AppSubScreen.SETTINGS
                                },
                                onOpenEcosystemHub = {
                                    devicesInitialTab = 5
                                    activeSubScreen = AppSubScreen.NONE
                                    currentTab = MainDestination.DEVICES
                                },
                                onOpenWifiScanner = {
                                    devicesInitialTab = 2
                                    activeSubScreen = AppSubScreen.NONE
                                    currentTab = MainDestination.DEVICES
                                },
                                userName = cloudUser?.displayName?.takeIf { it.isNotBlank() } ?: "Control Owner",
                                rooms = rooms,
                                onOpenSettings = {
                                    settingsInitialTab = 0
                                    activeSubScreen = AppSubScreen.SETTINGS
                                },
                                onOpenRooms = { activeSubScreen = AppSubScreen.ROOMS_FAVORITES }
                            )

                            AppSubScreen.DEVICE_DETAILS -> {
                                val targetDevice = devices.firstOrNull { it.id == detailDeviceId } ?: devices.firstOrNull()
                                if (targetDevice == null) {
                                    activeSubScreen = AppSubScreen.NONE
                                } else {
                                    DeviceDetailsScreen(
                                        device = targetDevice,
                                        rooms = rooms,
                                        activeSession = sessions.firstOrNull { it.deviceId == targetDevice.id && it.isActive },
                                        diagnosticReport = deviceDiagnosticReports[targetDevice.id],
                                        isDiagnosing = targetDevice.id in diagnosingDeviceIds,
                                        onBack = { activeSubScreen = AppSubScreen.NONE },
                                        onOpenRemote = { d ->
                                            viewModel.selectDevice(d.id)
                                            activeSubScreen = AppSubScreen.NONE
                                            currentTab = MainDestination.REMOTE
                                        },
                                        onTestConnection = viewModel::diagnoseAndReconnectDevice,
                                        onToggleFavorite = viewModel::toggleFavorite,
                                        onRenameDevice = viewModel::renameDevice,
                                        onAssignRoom = viewModel::assignDeviceRoom,
                                        onPairDevice = { d ->
                                            pairingInitialDeviceId = d.id
                                            viewModel.createPairingChallenge(d)
                                            activeSubScreen = AppSubScreen.DEVICE_PAIRING
                                        },
                                        onRevokeSession = viewModel::revokeSession,
                                        onDeleteDevice = { d ->
                                            viewModel.deleteDevice(d)
                                            activeSubScreen = AppSubScreen.NONE
                                        }
                                    )
                                }
                            }

                            AppSubScreen.ROOMS_FAVORITES -> RoomsFavoritesScreen(
                                rooms = rooms,
                                devices = devices,
                                onBack = { activeSubScreen = AppSubScreen.NONE },
                                onCreateRoom = { name -> viewModel.addRoom(settings.activeHomeId, name) },
                                onRenameRoom = viewModel::renameRoom,
                                onDeleteEmptyRoom = viewModel::deleteEmptyRoom,
                                onOpenRemote = { d ->
                                    viewModel.selectDevice(d.id)
                                    activeSubScreen = AppSubScreen.NONE
                                    currentTab = MainDestination.REMOTE
                                },
                                onQuickPower = { d -> viewModel.sendCommand(d, "POWER") },
                                onToggleFavorite = viewModel::toggleFavorite,
                                onOpenDeviceDetails = { d ->
                                    detailDeviceId = d.id
                                    activeSubScreen = AppSubScreen.DEVICE_DETAILS
                                }
                            )

                            AppSubScreen.NOTIFICATIONS -> NotificationsScreen(
                                notifications = notifications,
                                onBack = { activeSubScreen = AppSubScreen.NONE },
                                onMarkAllRead = viewModel::markAllNotificationsRead,
                                onClearAll = viewModel::clearNotifications
                            )

                            AppSubScreen.BACKUP_SECURITY -> BackupSecurityScreen(
                                settings = settings,
                                sessions = sessions,
                                securityLogs = securityLogs,
                                cloudUser = cloudUser,
                                syncStatus = syncStatus,
                                pendingSyncCount = pendingSyncCount,
                                backupStatus = backupStatus,
                                lastBackupTimestampMs = lastBackupTimestampMs,
                                recentBackupRecords = recentBackupRecords,
                                restorePreview = restorePreview,
                                isRestoringPreview = isRestoringPreview,
                                onBack = { activeSubScreen = AppSubScreen.NONE },
                                onCloudSignedIn = viewModel::onCloudSignedIn,
                                onSignOutCloud = viewModel::signOutCloud,
                                onPushCloud = viewModel::pushToCloud,
                                onPullCloud = viewModel::pullFromCloud,
                                onCreateCloudBackup = viewModel::createCloudBackupNow,
                                onPrepareRestorePreview = viewModel::prepareCloudRestorePreview,
                                onApplyRestorePreview = viewModel::applyCloudRestore,
                                onDismissRestorePreview = viewModel::dismissRestorePreview,
                                onToggleTwoStep = viewModel::setTwoStepSensitive,
                                onSetRetentionDays = viewModel::setRetentionDays,
                                onRevokeSession = viewModel::revokeSession,
                                onDisconnectAll = viewModel::disconnectAll,
                                onWipeData = viewModel::wipeAllData,
                                onExportBackup = viewModel::buildEncryptedBackup,
                                onImportBackup = viewModel::restoreEncryptedBackup,
                                onNotifyUser = viewModel::showMessage
                            )

                            AppSubScreen.DIAGNOSTICS -> ConnectionDiagnosticsScreen(
                                settings = settings,
                                hardware = hardware,
                                devices = devices,
                                sessions = sessions,
                                driverDiagnostics = driverDiagnostics,
                                screenShareState = screenShareState,
                                cloudUser = cloudUser,
                                syncStatus = syncStatus,
                                pendingSyncCount = pendingSyncCount,
                                backupStatus = backupStatus,
                                lastBackupTimestampMs = lastBackupTimestampMs,
                                startupMetrics = startupMetrics,
                                discoveryStatus = discoveryStatus,
                                onBack = { activeSubScreen = AppSubScreen.NONE },
                                onRunFullTest = {
                                    viewModel.refreshHardware()
                                    viewModel.refreshStartupMetrics()
                                    viewModel.refreshDriverDiagnostics()
                                    viewModel.showMessage("Full subsystem diagnostics refreshed.")
                                }
                            )

                            AppSubScreen.LANGUAGE_THEME -> LanguageThemeScreen(
                                settings = settings,
                                onBack = { activeSubScreen = AppSubScreen.NONE },
                                onSelectTheme = viewModel::setThemeMode,
                                onSelectLanguage = viewModel::setLanguage,
                                onToggleHighContrast = viewModel::setHighContrast
                            )

                            AppSubScreen.ABOUT -> AboutScreen(
                                versionName = viewModel.installedVersionName,
                                versionCode = viewModel.installedVersionCode,
                                onBack = { activeSubScreen = AppSubScreen.NONE }
                            )

                            AppSubScreen.DEVICE_PAIRING -> DevicePairingScreen(
                                devices = devices,
                                discovered = discovered,
                                isScanning = isScanning,
                                discoveryStatus = discoveryStatus,
                                activeChallenge = activeChallenge,
                                initialTargetDevice = devices.firstOrNull { it.id == pairingInitialDeviceId },
                                onBack = { activeSubScreen = AppSubScreen.NONE },
                                onScanWifi = viewModel::scanWifiMdns,
                                onScanBluetooth = viewModel::scanBluetoothBonded,
                                onAddDiscovered = viewModel::addDiscoveredDevice,
                                onRequestPairing = viewModel::createPairingChallenge,
                                onApprovePairing = viewModel::approvePairing,
                                onDismissChallenge = viewModel::dismissChallenge,
                                onNotifyUser = viewModel::showMessage
                            )

                            AppSubScreen.SCREEN_SHARE -> ScreenShareScreen(
                                snapshot = screenShareState,
                                hasWifi = hardware.hasWifi,
                                onBack = { activeSubScreen = AppSubScreen.NONE },
                                onRefreshReceivers = viewModel::refreshScreenShareReceivers,
                                onSelectRole = viewModel::selectScreenShareRole,
                                onSelectReceiver = viewModel::selectScreenShareReceiver,
                                onRotatePin = viewModel::rotateScreenSharePin,
                                onAuthorizePairing = viewModel::authorizeScreenSharePairing,
                                onPrepareConsent = viewModel::prepareScreenShareConsent,
                                onConsentGranted = viewModel::onScreenShareConsentGranted,
                                onConsentDenied = viewModel::onScreenShareConsentDenied,
                                onStopSharing = viewModel::stopScreenSharing,
                                onNotifyUser = viewModel::showMessage,
                                onRequestKeyFrame = viewModel::requestScreenShareKeyFrame,
                                onStartReceiverListening = { viewModel.startScreenShareReceiverListening() },
                                onStopReceiverListening = viewModel::stopScreenShareReceiverListening,
                                onAttachReceiverSurface = viewModel::attachScreenShareReceiverSurface
                            )

                            AppSubScreen.SETTINGS -> SettingsScreen(
                                settings = settings,
                                homes = homes,
                                devices = devices,
                                sessions = sessions,
                                history = history,
                                notifications = notifications,
                                securityLogs = securityLogs,
                                plugins = plugins,
                                diagnostics = diagnostics,
                                initialTab = settingsInitialTab,
                                onSelectTheme = viewModel::setThemeMode,
                                onSelectLanguage = viewModel::setLanguage,
                                onToggleHighContrast = viewModel::setHighContrast,
                                onToggleOffline = viewModel::setOfflineMode,
                                onToggleLowBandwidth = viewModel::setLowBandwidthMode,
                                onToggleAi = viewModel::setAiEnabled,
                                onToggleTts = viewModel::setTtsEnabled,
                                onToggleHaptics = viewModel::setHapticsEnabled,
                                onToggleTwoStep = viewModel::setTwoStepSensitive,
                                onSelectRole = viewModel::setActiveRole,
                                onSetRetentionDays = viewModel::setRetentionDays,
                                onAddHome = viewModel::addHome,
                                onRefreshDiagnostics = viewModel::refreshHardware,
                                onRevokeSession = viewModel::revokeSession,
                                onDisconnectAll = viewModel::disconnectAll,
                                onMarkNotifsRead = viewModel::markAllNotificationsRead,
                                onClearNotifs = viewModel::clearNotifications,
                                onTogglePlugin = viewModel::togglePlugin,
                                onWipeData = viewModel::wipeAllData,
                                onExportBackup = viewModel::buildEncryptedBackup,
                                onImportBackup = viewModel::restoreEncryptedBackup,
                                onNotifyUser = viewModel::showMessage,
                                cloudUser = cloudUser,
                                syncStatus = syncStatus,
                                pendingSyncCount = pendingSyncCount,
                                syncAudit = syncAudit,
                                onCloudSignedIn = viewModel::onCloudSignedIn,
                                onSignOutCloud = viewModel::signOutCloud,
                                onDeleteCloudAccount = viewModel::deleteCloudAccount,
                                onPushCloud = viewModel::pushToCloud,
                                onPullCloud = viewModel::pullFromCloud,
                                onFlushQueue = viewModel::flushOfflineQueue,
                                backupStatus = backupStatus,
                                lastBackupTimestampMs = lastBackupTimestampMs,
                                lastSyncError = lastSyncError,
                                restorePreview = restorePreview,
                                isRestoringPreview = isRestoringPreview,
                                recentBackupRecords = recentBackupRecords,
                                onCreateCloudBackup = viewModel::createCloudBackupNow,
                                onPrepareRestorePreview = viewModel::prepareCloudRestorePreview,
                                onApplyRestorePreview = viewModel::applyCloudRestore,
                                onDismissRestorePreview = viewModel::dismissRestorePreview,
                                onCancelCloudSync = viewModel::cancelCloudSync,
                                installedVersion = viewModel.installedVersionName,
                                installedVersionCode = viewModel.installedVersionCode,
                                configuredUpdateRepo = viewModel.configuredUpdateRepo,
                                lastUpdateCheckMillis = lastUpdateCheckMillis,
                                updateState = updateState,
                                updateHistory = updateHistory,
                                onCheckUpdates = { viewModel.checkForUpdates(manual = true) },
                                onDownloadUpdate = viewModel::downloadAndVerifyUpdate,
                                onInstallVerifiedUpdate = viewModel::installVerifiedUpdate,
                                onToggleAutoUpdate = viewModel::setAutoUpdateEnabled,
                                onSelectUpdateFrequencyHours = viewModel::setUpdateFrequencyHours,
                                deviceCompatibility = deviceCompatibility,
                                startupMetrics = startupMetrics,
                                hardware = hardware,
                                driverDiagnostics = driverDiagnostics,
                                onSelectHome = viewModel::setActiveHome,
                                onOpenBackupSecurity = { activeSubScreen = AppSubScreen.BACKUP_SECURITY },
                                onOpenDiagnosticsScreen = {
                                    viewModel.refreshHardware()
                                    viewModel.refreshStartupMetrics()
                                    activeSubScreen = AppSubScreen.DIAGNOSTICS
                                },
                                onOpenLanguageTheme = { activeSubScreen = AppSubScreen.LANGUAGE_THEME },
                                onOpenRoomsScreen = { activeSubScreen = AppSubScreen.ROOMS_FAVORITES },
                                onOpenNotificationsScreen = { activeSubScreen = AppSubScreen.NOTIFICATIONS },
                                onOpenAboutScreen = { activeSubScreen = AppSubScreen.ABOUT }
                            )

                            AppSubScreen.NONE -> when (currentTab) {
                                MainDestination.REMOTE -> UniversalRemoteScreen(
                                    devices = devices,
                                    selectedDeviceId = selectedDeviceId,
                                    customLayouts = customLayouts,
                                    hardware = hardware,
                                    hapticsEnabled = settings.hapticsEnabled,
                                    lastResult = lastResult,
                                    sessions = sessions,
                                    wifiScanState = wifiScanState,
                                    irStatus = irHardwareStatus,
                                    protocolAdapters = protocolAdapters,
                                    activeRemoteSessions = activeRemoteSessions,
                                    onSelectDevice = viewModel::selectDevice,
                                    onSendCommand = { d, a, p -> viewModel.sendCommand(d, a, p) },
                                    onSaveCustomLayout = viewModel::saveCustomLayout,
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onDisconnectDevice = viewModel::disconnectDevice,
                                    onDisconnectAll = viewModel::disconnectAll,
                                    onOpenDevices = { currentTab = MainDestination.DEVICES },
                                    onOpenWifiScanner = {
                                        devicesInitialTab = 2
                                        currentTab = MainDestination.DEVICES
                                    },
                                    dashboardSnapshot = dashboardSnapshot,
                                    recentCommands = history.take(5),
                                    onOpenDrivers = {
                                        devicesInitialTab = 7
                                        currentTab = MainDestination.DEVICES
                                    },
                                    inFlightCommandKeys = inFlightCommandKeys,
                                    isDiagnosingSelected = (selectedDeviceId ?: devices.firstOrNull()?.id) in diagnosingDeviceIds,
                                    onReconnectDevice = viewModel::diagnoseAndReconnectDevice
                                )

                                MainDestination.DEVICES -> DevicesScreen(
                                    devices = devices,
                                    rooms = rooms,
                                    profiles = profiles,
                                    groups = groups,
                                    discovered = discovered,
                                    discoveryStatus = discoveryStatus,
                                    isScanning = isScanning,
                                    activeChallenge = activeChallenge,
                                    initialTab = devicesInitialTab,
                                    companionState = companionState,
                                    savedWebDashboardUrl = settings.webDashboardUrl,
                                    ecosystemPingStatus = ecosystemPingStatus,
                                    cloudEmail = cloudUser?.email,
                                    sessions = sessions,
                                    onOpenRemote = { d ->
                                        viewModel.selectDevice(d.id)
                                        currentTab = MainDestination.REMOTE
                                    },
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onDeleteDevice = viewModel::deleteDevice,
                                    onAddFromProfile = viewModel::addDeviceFromProfile,
                                    onCreateGroup = viewModel::createGroup,
                                    onDeleteGroup = viewModel::deleteGroup,
                                    onScanWifi = viewModel::scanWifiMdns,
                                    onScanSsdp = viewModel::scanSsdp,
                                    onScanBluetooth = viewModel::scanBluetoothBonded,
                                    onScanBle = viewModel::scanBle,
                                    onAddDiscovered = viewModel::addDiscoveredDevice,
                                    onRequestPairing = viewModel::createPairingChallenge,
                                    onApprovePairing = viewModel::approvePairing,
                                    onDismissPairing = viewModel::dismissChallenge,
                                    onRevokeSession = viewModel::revokeSession,
                                    onRotateCompanionPin = viewModel::rotateCompanionPin,
                                    onToggleCompanionScope = viewModel::toggleCompanionScope,
                                    onApproveCompanionSession = viewModel::approveCompanionSession,
                                    onConnectCompanionWss = viewModel::connectCompanionWss,
                                    onMediaProjectionGranted = viewModel::onCompanionMediaProjectionGranted,
                                    onMediaProjectionDenied = viewModel::onCompanionMediaProjectionDenied,
                                    onCompanionSafFilePicked = viewModel::onCompanionSafFilePicked,
                                    onStopCompanionSession = viewModel::stopCompanionSession,
                                    onSaveWebUrl = viewModel::saveWebDashboardUrl,
                                    onTestEndpoint = viewModel::testEcosystemEndpoint,
                                    onNotifyUser = viewModel::showMessage,
                                    wifiScanState = wifiScanState,
                                    onRefreshWifiInfo = viewModel::refreshWifiNetworkSnapshot,
                                    onScanWifiNetworkNow = { viewModel.scanWifiNetworkNow() },
                                    onStopScanWifiNow = viewModel::stopWifiScanNow,
                                    onSetWifiScannerLifecycleActive = viewModel::setWifiScannerLifecycleActive,
                                    onSetWifiAutoRefresh = viewModel::setWifiAutoRefreshInterval,
                                    onWifiSearchChange = viewModel::updateWifiSearchQuery,
                                    onWifiStatusFilterChange = viewModel::updateWifiStatusFilter,
                                    onWifiTypeFilterChange = viewModel::updateWifiTypeFilter,
                                    onWifiSortChange = viewModel::updateWifiSortBy,
                                    onSelectWifiDetailDevice = viewModel::openWifiDeviceDetail,
                                    onImportWifiDevice = viewModel::importScannedWifiDevice,
                                    onImportAndPairWifiDevice = { viewModel.importAndRequestPairing(it) },
                                    onPrefillWebDashboardFromWifi = viewModel::prefillWebDashboardFromWifi,
                                    discoveryState = discoveryState,
                                    onRefreshUniversalDiscovery = viewModel::refreshUniversalDiscovery,
                                    onStartUniversalDiscovery = viewModel::startUniversalDiscovery,
                                    onStopUniversalDiscovery = viewModel::stopUniversalDiscovery,
                                    onSelectDiscoverySection = viewModel::setDiscoverySectionFilter,
                                    onSelectDiscoveryDetailDevice = viewModel::openUniversalDiscoveryDetail,
                                    onForgetPairedDevice = viewModel::forgetPairedBluetoothDevice,
                                    onOpenScreenShare = {
                                        viewModel.refreshScreenShareReceivers()
                                        activeSubScreen = AppSubScreen.SCREEN_SHARE
                                    },
                                    driverDiagnostics = driverDiagnostics,
                                    protocolReports = protocolReports,
                                    manufacturerProfiles = viewModel.manufacturerProfiles,
                                    onToggleDriverEnabled = viewModel::toggleDriverEnabled,
                                    onRefreshDriverDiagnostics = viewModel::refreshDriverDiagnostics,
                                    onAddRoom = { name -> viewModel.addRoom(settings.activeHomeId, name) },
                                    onRenameRoom = viewModel::renameRoom,
                                    onDeleteEmptyRoom = viewModel::deleteEmptyRoom,
                                    onRenameDevice = viewModel::renameDevice,
                                    onAssignDeviceRoom = viewModel::assignDeviceRoom,
                                    diagnosingDeviceIds = diagnosingDeviceIds,
                                    deviceDiagnosticReports = deviceDiagnosticReports,
                                    onDiagnoseReconnect = viewModel::diagnoseAndReconnectDevice,
                                    onOpenDeviceDetails = { d ->
                                        detailDeviceId = d.id
                                        activeSubScreen = AppSubScreen.DEVICE_DETAILS
                                    },
                                    onOpenPairingScreen = { d ->
                                        pairingInitialDeviceId = d.id
                                        viewModel.createPairingChallenge(d)
                                        activeSubScreen = AppSubScreen.DEVICE_PAIRING
                                    }
                                )

                            MainDestination.AI -> AiVoiceScreen(
                                settings = settings,
                                hardware = hardware,
                                aiState = aiState,
                                useOfflineMode = aiUseOffline,
                                voiceState = voiceState,
                                chatMessages = chatMessages,
                                pendingAttachment = pendingAttachment,
                                isCompactOverlay = false,
                                onToggleOfflineMode = viewModel::toggleAiOfflineMode,
                                onSubmitPrompt = viewModel::submitAiRequest,
                                onFallbackOffline = viewModel::runWithOfflineEngine,
                                onStartVoice = viewModel::startVoiceCapture,
                                onStopVoice = viewModel::stopVoiceCapture,
                                onExecutePlanned = viewModel::runPlannedCommand,
                                onAttachImageUri = viewModel::attachImageUri,
                                onClearAttachment = viewModel::clearPendingAttachment,
                                onClearChat = viewModel::clearChatConversation,
                                onSpeakText = viewModel::speakText,
                                aiErrorCategory = aiErrorCategory,
                                clarificationCandidates = clarificationCandidates,
                                pendingAiConfirmation = pendingAiConfirmation,
                                automations = automations,
                                activeRoutineProgress = activeRoutineProgress,
                                onSelectClarificationDevice = viewModel::selectClarificationDevice,
                                onConfirmAiCommand = viewModel::confirmAiCommand,
                                onDismissAiCommand = viewModel::dismissAiCommand,
                                onRunDiagnostics = { viewModel.runAiTroubleshooting() },
                                onRunRoutine = { viewModel.runOrchestratedRoutine(it, userConfirmed = false) },
                                onToggleRoutine = viewModel::toggleAutomation,
                                onCancelRoutine = viewModel::cancelActiveRoutine,
                                onVoicePermissionDenied = viewModel::reportVoicePermissionDenied,
                                onCancelAllVoice = viewModel::cancelAllVoice
                            )

                                MainDestination.ACTIVITY -> ActivityScreen(
                                    homeId = settings.activeHomeId,
                                    devices = devices,
                                    automations = automations,
                                    runs = automationRuns,
                                    history = history,
                                    notifications = notifications,
                                    securityLogs = securityLogs,
                                    initialTab = activityInitialTab,
                                    onRunAutomation = viewModel::runAutomation,
                                    onToggleAutomation = viewModel::toggleAutomation,
                                    onSaveAutomation = viewModel::saveAutomation,
                                    onDeleteAutomation = viewModel::deleteAutomation,
                                    onMarkNotificationsRead = viewModel::markAllNotificationsRead,
                                    onClearNotifications = viewModel::clearNotifications,
                                    driverDiagnostics = driverDiagnostics,
                                    protocolReports = protocolReports,
                                    manufacturerProfiles = viewModel.manufacturerProfiles,
                                    onToggleDriverEnabled = viewModel::toggleDriverEnabled,
                                    onRefreshDriverDiagnostics = viewModel::refreshDriverDiagnostics,
                                    sessions = sessions,
                                    onDeleteHistoryEntry = viewModel::deleteCommandHistoryEntry,
                                    onClearCommandHistory = viewModel::clearCommandHistory
                                )
                            }
                        }
                    }
                }
            }

            // Window-level draggable floating "AI" button (zero SYSTEM_ALERT_WINDOW permission)
            if (!inSubScreen && currentTab != MainDestination.AI) {
                FloatingAiAssistantOverlay(
                    mode = aiOverlayMode,
                    savedXFraction = settings.aiFabXFraction,
                    savedYFraction = settings.aiFabYFraction,
                    bottomInsetPaddingDp = if (useRail) 20 else 86,
                    onPositionChanged = viewModel::saveAiFabPosition,
                    onOpenCompact = { viewModel.setAiOverlayMode(AiOverlayMode.COMPACT) },
                    onClose = { viewModel.setAiOverlayMode(AiOverlayMode.COLLAPSED) }
                ) {
                    AiVoiceScreen(
                        settings = settings,
                        hardware = hardware,
                        aiState = aiState,
                        useOfflineMode = aiUseOffline,
                        voiceState = voiceState,
                        chatMessages = chatMessages,
                        pendingAttachment = pendingAttachment,
                        isCompactOverlay = true,
                        onToggleOfflineMode = viewModel::toggleAiOfflineMode,
                        onSubmitPrompt = viewModel::submitAiRequest,
                        onFallbackOffline = viewModel::runWithOfflineEngine,
                        onStartVoice = viewModel::startVoiceCapture,
                        onStopVoice = viewModel::stopVoiceCapture,
                        onExecutePlanned = viewModel::runPlannedCommand,
                        onAttachImageUri = viewModel::attachImageUri,
                        onClearAttachment = viewModel::clearPendingAttachment,
                        onClearChat = viewModel::clearChatConversation,
                        onSpeakText = viewModel::speakText,
                        aiErrorCategory = aiErrorCategory,
                        clarificationCandidates = clarificationCandidates,
                        pendingAiConfirmation = pendingAiConfirmation,
                        onSelectClarificationDevice = viewModel::selectClarificationDevice,
                        onConfirmAiCommand = viewModel::confirmAiCommand,
                        onDismissAiCommand = viewModel::dismissAiCommand,
                        onVoicePermissionDenied = viewModel::reportVoicePermissionDenied,
                        onCancelAllVoice = viewModel::cancelAllVoice,
                        onExpand = {
                            viewModel.setAiOverlayMode(AiOverlayMode.COLLAPSED)
                            activeSubScreen = AppSubScreen.NONE
                            currentTab = MainDestination.AI
                        },
                        onMinimize = { viewModel.setAiOverlayMode(AiOverlayMode.COLLAPSED) },
                        onClose = { viewModel.setAiOverlayMode(AiOverlayMode.COLLAPSED) }
                    )
                }
            }
        }

        // Global 2-Step Confirmation Gate for Sensitive Actions
        pendingConfirm?.let { pending ->
            SensitiveConfirmationDialog(
                title = stringResource(R.string.confirm_sensitive_title),
                message = pending.reason,
                onConfirm = viewModel::confirmPendingAction,
                onDismiss = viewModel::dismissPendingAction
            )
        }

        if (showCompatibilityDialog) {
            DeviceCompatibilityDialog(
                snapshot = deviceCompatibility,
                onDismiss = { showCompatibilityDialog = false }
            )
        }

        // Non-intrusive update popup
        val currentUpdateState = updateState
        if (pendingConfirm == null && showUpdatePopup && currentUpdateState is UpdateUiState.UpdateAvailable) {
            UpdateAvailableDialog(
                release = currentUpdateState.release,
                installedVersion = currentUpdateState.installedVersion,
                onOpenUpdateCenter = {
                    viewModel.dismissUpdateDialog()
                    settingsInitialTab = 5
                    activeSubScreen = AppSubScreen.SETTINGS
                },
                onRemindLater = { viewModel.dismissUpdateDialog(currentUpdateState.release.versionName) }
            )
        }
    }
}

/**
 * Clean 4-item Material 3 bottom navigation bar preserving >= 48dp accessible touch targets.
 */
@Composable
internal fun AllInOneBottomBar(
    currentTab: MainDestination,
    onSelect: (MainDestination) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(NavigationBarDefaults.windowInsets)
                    .heightIn(min = 68.dp)
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .selectableGroup(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MainDestination.entries.forEach { dest ->
                    val selected = currentTab == dest
                    val label = stringResource(dest.labelRes)
                    val contentColor = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Column(
                        modifier = Modifier
                            .weight(dest.barWeight)
                            .widthIn(min = 48.dp)
                            .heightIn(min = 56.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .selectable(
                                selected = selected,
                                onClick = { onSelect(dest) },
                                role = Role.Tab
                            )
                            .padding(vertical = 4.dp)
                            .testTag("nav_${dest.route}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(52.dp)
                                .height(30.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else Color.Transparent
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                contentDescription = label,
                                tint = contentColor,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Text(
                            text = label,
                            color = contentColor,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                letterSpacing = 0.sp
                            ),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }
        }
    }
}
