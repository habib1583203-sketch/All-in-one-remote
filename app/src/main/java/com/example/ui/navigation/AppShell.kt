package com.example.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SettingsRemote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.SensitiveConfirmationDialog
import com.example.ui.screens.AiVoiceScreen
import com.example.ui.screens.AutomationScreen
import com.example.ui.screens.DevicesScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.UniversalRemoteScreen
import com.example.ui.screens.UpdateAvailableDialog
import com.example.ui.viewmodel.MainViewModel
import com.example.update.UpdateUiState

enum class MainDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home),
    DEVICES("devices", R.string.nav_devices, Icons.Filled.Devices, Icons.Outlined.Devices),
    REMOTE("remote", R.string.nav_remote, Icons.Filled.SettingsRemote, Icons.Outlined.SettingsRemote),
    AI("ai", R.string.nav_ai, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    AUTOMATION("automation", R.string.nav_automation, Icons.Filled.Bolt, Icons.Outlined.Bolt),
    SETTINGS("settings", R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings)
}

@Composable
fun AllInOneAppShell(viewModel: MainViewModel) {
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
    val diagnostics by viewModel.diagnostics.collectAsStateWithLifecycle()
    val selectedDeviceId by viewModel.selectedDeviceId.collectAsStateWithLifecycle()
    val lastResult by viewModel.lastCommandResult.collectAsStateWithLifecycle()
    val pendingConfirm by viewModel.pendingConfirmation.collectAsStateWithLifecycle()
    val discovered by viewModel.discoveredDevices.collectAsStateWithLifecycle()
    val discoveryStatus by viewModel.discoveryStatus.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val activeChallenge by viewModel.activeChallenge.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val aiUseOffline by viewModel.aiModeUseOffline.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val cloudUser by viewModel.cloudUser.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val syncAudit by viewModel.syncAudit.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val updateHistory by viewModel.updateHistory.collectAsStateWithLifecycle()
    val lastUpdateCheckMillis by viewModel.lastUpdateCheckMillis.collectAsStateWithLifecycle()
    val showUpdatePopup by viewModel.showUpdatePopup.collectAsStateWithLifecycle()
    val companionState by viewModel.companionState.collectAsStateWithLifecycle()
    val ecosystemPingStatus by viewModel.ecosystemPingStatus.collectAsStateWithLifecycle()

    val layoutDirection = if (settings.language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    var currentTab by remember { mutableStateOf(MainDestination.HOME) }
    var devicesInitialTab by remember { mutableStateOf(0) }
    var settingsInitialTab by remember { mutableStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearSnackbar()
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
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

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 700.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp
                        ) {
                            MainDestination.entries.forEach { dest ->
                                val selected = currentTab == dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        if (dest != MainDestination.DEVICES) devicesInitialTab = 0
                                        if (dest != MainDestination.SETTINGS) settingsInitialTab = 0
                                        currentTab = dest
                                    },
                                    icon = {
                                        Icon(
                                            if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes), maxLines = 1) },
                                    modifier = Modifier.testTag("nav_${dest.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                            MainDestination.entries.forEach { dest ->
                                val selected = currentTab == dest
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = {
                                        if (dest != MainDestination.DEVICES) devicesInitialTab = 0
                                        if (dest != MainDestination.SETTINGS) settingsInitialTab = 0
                                        currentTab = dest
                                    },
                                    icon = {
                                        Icon(
                                            if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(dest.labelRes)) },
                                    modifier = Modifier.testTag("rail_${dest.route}")
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        when (currentTab) {
                            MainDestination.HOME -> HomeDashboardScreen(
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
                                onSelectHome = viewModel::setActiveHome,
                                onOpenRemote = { d ->
                                    viewModel.selectDevice(d.id)
                                    currentTab = MainDestination.REMOTE
                                },
                                onQuickPower = { d -> viewModel.sendCommand(d, "POWER", "TOGGLE") },
                                onRunAutomation = viewModel::runAutomation,
                                onNavigateDevices = { currentTab = MainDestination.DEVICES },
                                onNavigateAi = { currentTab = MainDestination.AI },
                                onNavigateAutomation = { currentTab = MainDestination.AUTOMATION },
                                onOpenNotifications = {
                                    settingsInitialTab = 3
                                    currentTab = MainDestination.SETTINGS
                                },
                                onOpenUpdates = {
                                    settingsInitialTab = 5
                                    currentTab = MainDestination.SETTINGS
                                },
                                onOpenEcosystemHub = {
                                    devicesInitialTab = 4
                                    currentTab = MainDestination.DEVICES
                                }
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
                                onNotifyUser = viewModel::showMessage
                            )
                            MainDestination.REMOTE -> UniversalRemoteScreen(
                                devices = devices,
                                selectedDeviceId = selectedDeviceId,
                                customLayouts = customLayouts,
                                hardware = hardware,
                                hapticsEnabled = settings.hapticsEnabled,
                                lastResult = lastResult,
                                onSelectDevice = viewModel::selectDevice,
                                onSendCommand = { d, a, p -> viewModel.sendCommand(d, a, p) },
                                onSaveCustomLayout = viewModel::saveCustomLayout,
                                onOpenDevices = { currentTab = MainDestination.DEVICES }
                            )
                            MainDestination.AI -> AiVoiceScreen(
                                settings = settings,
                                hardware = hardware,
                                aiState = aiState,
                                useOfflineMode = aiUseOffline,
                                voiceState = voiceState,
                                onToggleOfflineMode = viewModel::toggleAiOfflineMode,
                                onSubmitPrompt = viewModel::submitAiRequest,
                                onFallbackOffline = viewModel::runWithOfflineEngine,
                                onStartVoice = viewModel::startVoiceCapture,
                                onStopVoice = viewModel::stopVoiceCapture,
                                onExecutePlanned = viewModel::runPlannedCommand
                            )
                            MainDestination.AUTOMATION -> AutomationScreen(
                                homeId = settings.activeHomeId,
                                devices = devices,
                                automations = automations,
                                runs = automationRuns,
                                onRunAutomation = viewModel::runAutomation,
                                onToggleAutomation = viewModel::toggleAutomation,
                                onSaveAutomation = viewModel::saveAutomation,
                                onDeleteAutomation = viewModel::deleteAutomation
                            )
                            MainDestination.SETTINGS -> SettingsScreen(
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
                                onSelectUpdateFrequencyHours = viewModel::setUpdateFrequencyHours
                            )
                        }
                    }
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

        // Non-intrusive update popup (never overlaps sensitive confirmation dialogs or active remote sessions)
        val currentUpdateState = updateState
        if (pendingConfirm == null && showUpdatePopup && currentUpdateState is UpdateUiState.UpdateAvailable) {
            UpdateAvailableDialog(
                release = currentUpdateState.release,
                installedVersion = currentUpdateState.installedVersion,
                onOpenUpdateCenter = {
                    viewModel.dismissUpdateDialog()
                    settingsInitialTab = 5
                    currentTab = MainDestination.SETTINGS
                },
                onRemindLater = { viewModel.dismissUpdateDialog(currentUpdateState.release.versionName) }
            )
        }
    }
}
