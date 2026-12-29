package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiErrorCategory
import com.example.ai.AiErrorClassifier
import com.example.ai.AiToolEnvironment
import com.example.ai.AiToolOrchestrator
import com.example.ai.AiTroubleshootingAssistant
import com.example.ai.CentralAiCommandOrchestrator
import com.example.ai.GeminiRemoteAi
import com.example.ai.ImageAttachmentLoader
import com.example.ai.MultiDeviceRoutineOrchestrator
import com.example.ai.MultiDeviceRoutineReport
import com.example.ai.NaturalLanguageIntentEngine
import com.example.ai.NlIntentKind
import com.example.ai.OrchestrationResult
import com.example.ai.OrchestrationStatus
import com.example.ai.PendingAiCommandConfirmation
import com.example.ai.TroubleshootingReport
import com.example.ai.VoiceController
import com.example.ai.VoiceUiState
import com.example.cloud.BackupStatus
import com.example.cloud.CloudBackupRecord
import com.example.cloud.CloudRestorePreview
import com.example.cloud.CloudSyncAudit
import com.example.cloud.CloudSyncRepository
import com.example.cloud.CloudSyncUiState
import com.example.cloud.CloudUserInfo
import com.example.cloud.GoogleAuthManager
import com.example.cloud.RestoreApplyMode
import com.example.cloud.friendlyCloudError
import com.example.companion.CompanionProtocolClient
import com.example.companion.CompanionScope
import com.example.companion.CompanionScreenShareService
import com.example.companion.CompanionSessionManager
import com.example.core.compat.DeviceCompatibility
import com.example.core.compat.DeviceCompatibilitySnapshot
import com.example.core.diagnostics.StartupMetrics
import com.example.core.diagnostics.StartupMetricsSnapshot
import com.example.discovery.BluetoothDiscoveryManager
import com.example.discovery.DeviceConnectionStateManager
import com.example.discovery.DeviceIdentificationEngine
import com.example.discovery.DeviceRepository
import com.example.discovery.DiscoveryConnectionState
import com.example.discovery.DiscoveryConnectionType
import com.example.discovery.DiscoveryCoordinator
import com.example.discovery.DiscoveryPairingState
import com.example.discovery.DiscoverySectionFilter
import com.example.discovery.DiscoverySnapshotState
import com.example.discovery.LanDiscoveryManager
import com.example.discovery.UnifiedDiscoveredDevice
import com.example.discovery.WifiDiscoveryManager
import com.example.data.local.AppDatabase
import com.example.data.local.AppNotificationEntity
import com.example.data.local.AppPreferences
import com.example.data.local.AppSettings
import com.example.data.local.AutomationEntity
import com.example.data.local.AutomationRunEntity
import com.example.data.local.CommandHistoryEntity
import com.example.data.local.CustomRemoteLayoutEntity
import com.example.data.local.DeviceEntity
import com.example.data.local.DeviceGroupEntity
import com.example.data.local.DeviceProfileEntity
import com.example.data.local.HomeEntity
import com.example.data.local.PluginEntity
import com.example.data.local.RoomEntity
import com.example.data.local.SecurityLogEntity
import com.example.data.local.TrustedSessionEntity
import com.example.data.model.AiOverlayMode
import com.example.data.model.AiPlanResult
import com.example.data.model.AiToolResult
import com.example.data.model.AppLanguage
import com.example.data.model.ChatAttachment
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRole
import com.example.data.model.CommandExecutionResult
import com.example.data.model.CommandSource
import com.example.data.model.DiscoveredDevice
import com.example.data.model.HardwareCapabilities
import com.example.data.model.PairingChallenge
import com.example.data.model.PeerRole
import com.example.data.model.PermissionScope
import com.example.data.model.PlannedCommand
import com.example.data.model.UserRole
import com.example.data.model.WifiDeviceType
import com.example.data.model.WifiLiveDevice
import com.example.data.model.WifiScanFilter
import com.example.data.model.WifiScanSort
import com.example.data.model.WifiScanState
import com.example.data.repository.RemoteRepository
import com.example.engine.CentralRemoteEngine
import com.example.engine.LocalCommandInterpreter
import com.example.engine.ProtocolAdapters
import com.example.engine.WifiLiveScanner
import com.example.engine.WifiScannerLogic
import com.example.intelligence.DeviceIntelligenceEngine
import com.example.intelligence.DriverDiagnosticReport
import com.example.intelligence.DriverRegistry
import com.example.intelligence.ManufacturerProfile
import com.example.intelligence.ManufacturerRegistry
import com.example.intelligence.ProtocolCapabilityReport
import com.example.intelligence.SecureCommandGuard
import com.example.remote.ActiveRemoteSession
import com.example.remote.AiRemoteCommandGateway
import com.example.remote.IrHardwareStatus
import com.example.remote.IrProfileManager
import com.example.remote.ProtocolAdapterDescriptor
import com.example.remote.ProtocolAdapterRegistry
import com.example.remote.UniversalRemoteControlEngine
import com.example.screenshare.LiveVideoPipelineController
import com.example.screenshare.MediaProjectionResourceManager
import com.example.screenshare.ScreenShareResourceHooks
import com.example.screenshare.ScreenShareRole
import com.example.screenshare.ScreenShareSessionCoordinator
import com.example.screenshare.ScreenShareTransportValidator
import com.example.screenshare.ScreenShareUiSnapshot
import com.example.screenshare.VideoHandshakeAuth
import com.example.security.SecurityCrypto
import com.example.ui.theme.AppThemeMode
import com.example.update.AppUpdateManager
import com.example.update.UpdateHistoryItem
import com.example.update.UpdateReleaseInfo
import com.example.update.UpdateUiState
import java.io.File
import java.net.URI
import androidx.credentials.CredentialManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val TAG = "MainViewModel"

sealed interface AiUiState {
    data object Idle : AiUiState
    data object Loading : AiUiState
    data class Streaming(val text: String, val model: String) : AiUiState
    data class Success(val text: String, val model: String, val plan: AiPlanResult? = null) : AiUiState
    data class Error(val message: String, val canFallbackOffline: Boolean = true) : AiUiState
}

data class PendingConfirmation(
    val device: DeviceEntity,
    val action: String,
    val parameter: String,
    val reason: String,
    val source: CommandSource
)

data class CompanionUiState(
    val pairingPin: String = "",
    val selectedScopes: Set<CompanionScope> = setOf(
        CompanionScope.SCREEN_SHARE_CONSENT,
        CompanionScope.REMOTE_ASSIST_VIEW
    ),
    val hasActiveSession: Boolean = false,
    val mediaProjectionActive: Boolean = false,
    val statusMessage: String = "Waiting for owner-approved Companion pairing.",
    val selectedFileName: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.getInstance(application)
    private val adapters = ProtocolAdapters(application)
    private val engine = CentralRemoteEngine(adapters)
    private val repository = RemoteRepository(db, engine)
    private val prefs = AppPreferences(application)
    private val geminiAi = GeminiRemoteAi()
    val voiceController = VoiceController(application)
    private val firebaseAuth: FirebaseAuth? by lazy {
        try { Firebase.auth } catch (_: Exception) { null }
    }
    private val cloudRepo: CloudSyncRepository? by lazy {
        try { CloudSyncRepository(application, db) } catch (_: Exception) { null }
    }
    private val updateManager: AppUpdateManager by lazy {
        AppUpdateManager(application)
    }
    private val companionSessionManager = CompanionSessionManager()
    private val companionProtocolClient = CompanionProtocolClient(companionSessionManager)
    private lateinit var liveVideoPipeline: LiveVideoPipelineController
    private val screenShareResourceManager = MediaProjectionResourceManager(
        hooks = ScreenShareResourceHooks(
            onReleaseEncoder = {
                if (::liveVideoPipeline.isInitialized) liveVideoPipeline.stopSender()
            },
            onCloseTransportSocket = {
                if (::liveVideoPipeline.isInitialized) liveVideoPipeline.stopSender()
                companionProtocolClient.disconnect()
            },
            onStopForegroundService = {
                ScreenShareTransportValidator.stopForegroundIndicator(getApplication())
            }
        )
    )
    private val screenShareCoordinator = ScreenShareSessionCoordinator(
        companionSessionManager = companionSessionManager,
        resourceManager = screenShareResourceManager
    )
    init {
        liveVideoPipeline = LiveVideoPipelineController(screenShareCoordinator)
    }
    private val wifiScanner = WifiLiveScanner(application)
    private val discoveryConnectionStateManager = DeviceConnectionStateManager()
    private val discoveryRepository = DeviceRepository()
    private val wifiDiscoveryManager = WifiDiscoveryManager(wifiScanner, discoveryConnectionStateManager)
    private val lanDiscoveryManager = LanDiscoveryManager(wifiDiscoveryManager)
    private val bluetoothDiscoveryManager = BluetoothDiscoveryManager(application, discoveryConnectionStateManager)
    private val discoveryCoordinator = DiscoveryCoordinator(
        wifiDiscoveryManager = wifiDiscoveryManager,
        lanDiscoveryManager = lanDiscoveryManager,
        bluetoothDiscoveryManager = bluetoothDiscoveryManager,
        repository = discoveryRepository,
        connectionStateManager = discoveryConnectionStateManager,
    )
    private val remoteEngine = UniversalRemoteControlEngine(
        discoveryRepository = discoveryRepository,
        devicesProvider = { devices.value },
        sessionsProvider = { sessions.value },
        hardwareProvider = { hardware.value },
        transport = { device, action, parameter, confirmed ->
            val s = settings.value
            repository.sendCommand(
                device = device,
                action = action,
                parameter = parameter,
                source = CommandSource.USER,
                role = s.activeRole,
                requireTwoStepSensitive = s.requireTwoStepSensitive,
                confirmationGranted = confirmed
            )
        }
    )
    val aiRemoteGateway = AiRemoteCommandGateway(
        engine = remoteEngine,
        devicesProvider = { devices.value },
        sessionsProvider = { sessions.value },
        hardwareProvider = { hardware.value }
    )

    val settings: StateFlow<AppSettings> = prefs.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val homes: StateFlow<List<HomeEntity>> = repository.homes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val rooms: StateFlow<List<RoomEntity>> = repository.rooms
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val profiles: StateFlow<List<DeviceProfileEntity>> = repository.profiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val devices: StateFlow<List<DeviceEntity>> = repository.devices
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val sessions: StateFlow<List<TrustedSessionEntity>> = repository.sessions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val groups: StateFlow<List<DeviceGroupEntity>> = repository.groups
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val customLayouts: StateFlow<List<CustomRemoteLayoutEntity>> = repository.customLayouts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val commandHistory: StateFlow<List<CommandHistoryEntity>> = repository.commandHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val automations: StateFlow<List<AutomationEntity>> = repository.automations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val automationRuns: StateFlow<List<AutomationRunEntity>> = repository.automationRuns
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val notifications: StateFlow<List<AppNotificationEntity>> = repository.notifications
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val securityLogs: StateFlow<List<SecurityLogEntity>> = repository.securityLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val plugins: StateFlow<List<PluginEntity>> = repository.plugins
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val voiceState: StateFlow<VoiceUiState> = voiceController.state

    private val _hardware = MutableStateFlow(adapters.inspectHardware())
    val hardware: StateFlow<HardwareCapabilities> = _hardware.asStateFlow()

    private val _deviceCompatibility = MutableStateFlow(
        DeviceCompatibility.inspect(application).also { snap ->
            StartupMetrics.recordDeviceMemory(snap.totalRamMb, snap.isLowRamDevice)
        }
    )
    val deviceCompatibility: StateFlow<DeviceCompatibilitySnapshot> = _deviceCompatibility.asStateFlow()

    private val _startupMetrics = MutableStateFlow(StartupMetrics.snapshot())
    val startupMetrics: StateFlow<StartupMetricsSnapshot> = _startupMetrics.asStateFlow()

    private val _diagnostics = MutableStateFlow(engine.diagnoseEnvironment())
    val diagnostics: StateFlow<List<String>> = _diagnostics.asStateFlow()

    private val _selectedDeviceId = MutableStateFlow<String?>("dev_living_tv")
    val selectedDeviceId: StateFlow<String?> = _selectedDeviceId.asStateFlow()

    private val _inFlightCommandKeys = MutableStateFlow<Set<String>>(emptySet())
    val inFlightCommandKeys: StateFlow<Set<String>> = _inFlightCommandKeys.asStateFlow()

    private val _diagnosingDeviceIds = MutableStateFlow<Set<String>>(emptySet())
    val diagnosingDeviceIds: StateFlow<Set<String>> = _diagnosingDeviceIds.asStateFlow()

    private val _deviceDiagnosticReports = MutableStateFlow<Map<String, String>>(emptyMap())
    val deviceDiagnosticReports: StateFlow<Map<String, String>> = _deviceDiagnosticReports.asStateFlow()

    private val _lastCommandResult = MutableStateFlow<CommandExecutionResult?>(null)
    val lastCommandResult: StateFlow<CommandExecutionResult?> = _lastCommandResult.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingConfirmation?> = _pendingConfirmation.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<DiscoveredDevice>>(emptyList())
    val discoveredDevices: StateFlow<List<DiscoveredDevice>> = _discoveredDevices.asStateFlow()

    private val _discoveryStatus = MutableStateFlow("Tap a discovery protocol to run a real device scan.")
    val discoveryStatus: StateFlow<String> = _discoveryStatus.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _activeChallenge = MutableStateFlow<PairingChallenge?>(null)
    val activeChallenge: StateFlow<PairingChallenge?> = _activeChallenge.asStateFlow()

    private val _aiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val aiState: StateFlow<AiUiState> = _aiState.asStateFlow()

    private val _aiModeUseOffline = MutableStateFlow(false)
    val aiModeUseOffline: StateFlow<Boolean> = _aiModeUseOffline.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _pendingAttachment = MutableStateFlow<ChatAttachment?>(null)
    val pendingAttachment: StateFlow<ChatAttachment?> = _pendingAttachment.asStateFlow()
    private var pendingAttachmentBitmap: Bitmap? = null

    private val _aiOverlayMode = MutableStateFlow(AiOverlayMode.COLLAPSED)
    val aiOverlayMode: StateFlow<AiOverlayMode> = _aiOverlayMode.asStateFlow()

    // Phase 05: Gemini AI, Central 11-step Command Orchestrator & Multi-Device Routine state
    private val _aiErrorCategory = MutableStateFlow<AiErrorCategory?>(null)
    val aiErrorCategory: StateFlow<AiErrorCategory?> = _aiErrorCategory.asStateFlow()

    private val _lastOrchestration = MutableStateFlow<OrchestrationResult?>(null)
    val lastOrchestration: StateFlow<OrchestrationResult?> = _lastOrchestration.asStateFlow()

    private val _pendingAiConfirmation = MutableStateFlow<PendingAiCommandConfirmation?>(null)
    val pendingAiConfirmation: StateFlow<PendingAiCommandConfirmation?> = _pendingAiConfirmation.asStateFlow()

    private val _clarificationCandidates = MutableStateFlow<List<DeviceEntity>>(emptyList())
    val clarificationCandidates: StateFlow<List<DeviceEntity>> = _clarificationCandidates.asStateFlow()

    private var lastAmbiguousPrompt: String? = null

    private val _troubleshootingReport = MutableStateFlow<TroubleshootingReport?>(null)
    val troubleshootingReport: StateFlow<TroubleshootingReport?> = _troubleshootingReport.asStateFlow()

    private val _lastRoutineReport = MutableStateFlow<MultiDeviceRoutineReport?>(null)
    val lastRoutineReport: StateFlow<MultiDeviceRoutineReport?> = _lastRoutineReport.asStateFlow()

    private var activeRoutineJob: Job? = null

    private val centralAiOrchestrator = CentralAiCommandOrchestrator(
        engine = remoteEngine,
        devicesProvider = { devices.value },
        sessionsProvider = { sessions.value },
        hardwareProvider = { hardware.value },
        roleProvider = { settings.value.activeRole },
        requireTwoStepSensitiveProvider = { settings.value.requireTwoStepSensitive }
    )

    private val routineOrchestrator = MultiDeviceRoutineOrchestrator(
        orchestrator = centralAiOrchestrator
    )
    val activeRoutineProgress: StateFlow<String?> = routineOrchestrator.activeProgress

    private val aiToolOrchestrator = AiToolOrchestrator(
        object : AiToolEnvironment {
            override fun devices(): List<DeviceEntity> = devices.value
            override fun sessions(): List<TrustedSessionEntity> = sessions.value
            override fun hardware(): HardwareCapabilities = hardware.value
            override fun wifiScanState(): WifiScanState = wifiScanState.value
            override suspend fun triggerWifiScan(): WifiScanState {
                scanWifiNetworkNow().join()
                return wifiScanState.value
            }
            override suspend fun requestDevicePairing(device: DeviceEntity): String {
                createPairingChallenge(device)
                return "Pairing challenge initiated for ${device.name}. Approve the PIN inside Devices."
            }
            override fun selectDevice(deviceId: String) {
                this@MainViewModel.selectDevice(deviceId)
            }
        }
    )

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _lastBackupPreview = MutableStateFlow<String?>(null)
    val lastBackupPreview: StateFlow<String?> = _lastBackupPreview.asStateFlow()

    // Phase 3: Google Sign-In & Firestore Cloud Sync state
    private val _cloudUser = MutableStateFlow<CloudUserInfo?>(null)
    val cloudUser: StateFlow<CloudUserInfo?> = _cloudUser.asStateFlow()

    private val _syncStatus = MutableStateFlow<CloudSyncUiState>(CloudSyncUiState.SignedOut)
    val syncStatus: StateFlow<CloudSyncUiState> = _syncStatus.asStateFlow()

    private val _pendingSyncCount = MutableStateFlow(0)
    val pendingSyncCount: StateFlow<Int> = _pendingSyncCount.asStateFlow()

    private val _syncAudit = MutableStateFlow<List<CloudSyncAudit>>(emptyList())
    val syncAudit: StateFlow<List<CloudSyncAudit>> = _syncAudit.asStateFlow()

    // Phase 06: Free Cloud & Database backup, restore preview, error & cancellation state
    private val _backupStatus = MutableStateFlow(BackupStatus.NEVER_BACKED_UP)
    val backupStatus: StateFlow<BackupStatus> = _backupStatus.asStateFlow()

    private val _lastBackupTimestampMs = MutableStateFlow(0L)
    val lastBackupTimestampMs: StateFlow<Long> = _lastBackupTimestampMs.asStateFlow()

    private val _lastSyncError = MutableStateFlow<String?>(null)
    val lastSyncError: StateFlow<String?> = _lastSyncError.asStateFlow()

    private val _restorePreview = MutableStateFlow<CloudRestorePreview?>(null)
    val restorePreview: StateFlow<CloudRestorePreview?> = _restorePreview.asStateFlow()

    private val _isRestoringPreview = MutableStateFlow(false)
    val isRestoringPreview: StateFlow<Boolean> = _isRestoringPreview.asStateFlow()

    private val _recentBackupRecords = MutableStateFlow<List<CloudBackupRecord>>(emptyList())
    val recentBackupRecords: StateFlow<List<CloudBackupRecord>> = _recentBackupRecords.asStateFlow()

    private var activeSyncJob: Job? = null

    // GitHub Releases In-App Update state
    private val _updateState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val updateState: StateFlow<UpdateUiState> = _updateState.asStateFlow()

    private val _updateHistory = MutableStateFlow<List<UpdateHistoryItem>>(emptyList())
    val updateHistory: StateFlow<List<UpdateHistoryItem>> = _updateHistory.asStateFlow()

    private val _lastUpdateCheckMillis = MutableStateFlow(0L)
    val lastUpdateCheckMillis: StateFlow<Long> = _lastUpdateCheckMillis.asStateFlow()

    private val _showUpdatePopup = MutableStateFlow(false)
    val showUpdatePopup: StateFlow<Boolean> = _showUpdatePopup.asStateFlow()

    // Integrated Android Companion Mode & Unified Ecosystem Hub state
    private val _companionState = MutableStateFlow(
        CompanionUiState(pairingPin = companionSessionManager.generatePairingPin())
    )
    val companionState: StateFlow<CompanionUiState> = _companionState.asStateFlow()

    private val _ecosystemPingStatus = MutableStateFlow<String?>(null)
    val ecosystemPingStatus: StateFlow<String?> = _ecosystemPingStatus.asStateFlow()

    // Live Authorized Wi-Fi Scanner state
    private val _wifiScanState = MutableStateFlow(WifiScanState())
    val wifiScanState: StateFlow<WifiScanState> = _wifiScanState.asStateFlow()

    // Phase 02 Universal Device Discovery state (local-only; never uploaded to Firebase)
    val discoveryState: StateFlow<DiscoverySnapshotState> = discoveryCoordinator.state

    // Phase 03 Universal Remote Control Engine state
    val activeRemoteSessions: StateFlow<Map<String, ActiveRemoteSession>> = remoteEngine.activeSessions
    private val _irHardwareStatus = MutableStateFlow(IrProfileManager.inspect(_hardware.value))
    val irHardwareStatus: StateFlow<IrHardwareStatus> = _irHardwareStatus.asStateFlow()
    private val _protocolAdapters = MutableStateFlow(ProtocolAdapterRegistry.inspectAll(_hardware.value))
    val protocolAdapters: StateFlow<List<ProtocolAdapterDescriptor>> = _protocolAdapters.asStateFlow()

    // Phase 04 Screen Sharing & Companion Receivers state
    val screenShareState: StateFlow<ScreenShareUiSnapshot> = screenShareCoordinator.snapshot

    // Phase 07 Global Device Intelligence & Future Drivers state
    private val driverRegistry = DriverRegistry.createDefaultBuiltIn(
        appVersionCode = updateManager.installedVersionCode().coerceAtLeast(1)
    )
    val commandGuard = SecureCommandGuard()
    private val _driverDiagnostics = MutableStateFlow<List<DriverDiagnosticReport>>(emptyList())
    val driverDiagnostics: StateFlow<List<DriverDiagnosticReport>> = _driverDiagnostics.asStateFlow()
    private val _protocolReports = MutableStateFlow<List<ProtocolCapabilityReport>>(
        DeviceIntelligenceEngine.auditAllProtocols(_hardware.value)
    )
    val protocolReports: StateFlow<List<ProtocolCapabilityReport>> = _protocolReports.asStateFlow()
    val manufacturerProfiles: List<ManufacturerProfile> = ManufacturerRegistry.allProfiles

    val installedVersionName: String get() = updateManager.installedVersionName()
    val installedVersionCode: Int get() = updateManager.installedVersionCode()
    val configuredUpdateRepo: String get() = updateManager.configuredRepository()

    private var syncAuditJob: Job? = null
    private var pendingQueueJob: Job? = null
    private var wifiScanJob: Job? = null
    private var wifiAutoRefreshJob: Job? = null

    private val authStateListener = FirebaseAuth.AuthStateListener { auth ->
        bindCloudSession(auth.currentUser)
    }

    init {
        // Defer non-critical platform IPC and seeding off the synchronous constructor path
        // so the initial local Compose tree can mount without blocking cold launch.
        viewModelScope.launch(Dispatchers.Default) {
            val bgStart = StartupMetrics.nowElapsedMs()
            try {
                wifiScanner.startObservingWifiCapabilities { refreshWifiNetworkSnapshot() }
                refreshWifiNetworkSnapshot()
                discoveryCoordinator.startObservingNetwork()
                discoveryCoordinator.refreshEnvironmentAndPaired(pairedAddressesSnapshot())
            } catch (t: Throwable) {
                StartupMetrics.recordStartupError("wifi_observer_init", t.message ?: t.javaClass.simpleName)
            } finally {
                StartupMetrics.recordBackgroundInit(StartupMetrics.nowElapsedMs() - bgStart)
                _startupMetrics.value = StartupMetrics.snapshot()
            }
        }
        viewModelScope.launch {
            repository.ensureSeeded()
            syncPairedDevicesIntoDiscoveryLocalOnly()
            refreshHardware()
            refreshUpdateCache()
            val s = settings.value
            if (updateManager.configuredRepository().isNotBlank() &&
                updateManager.shouldAutoCheck(s.autoUpdateEnabled, s.updateFrequencyHours) &&
                sessions.value.none { it.isActive }
            ) {
                checkForUpdates(manual = false)
            }
        }
        firebaseAuth?.let { auth ->
            auth.addAuthStateListener(authStateListener)
            bindCloudSession(auth.currentUser)
        }
        viewModelScope.launch {
            sessions.collect { currentSessions ->
                remoteEngine.syncSessions(devices.value, currentSessions)
            }
        }
        viewModelScope.launch {
            var lastHandledStop = CompanionScreenShareService.stopRequestSequence.value
            CompanionScreenShareService.stopRequestSequence.collect { seq ->
                if (seq > lastHandledStop) {
                    lastHandledStop = seq
                    screenShareCoordinator.stopSharing("Stopped from Android notification.")
                    _companionState.value = _companionState.value.copy(
                        hasActiveSession = false,
                        mediaProjectionActive = false,
                        statusMessage = "Screen sharing stopped from notification."
                    )
                }
            }
        }
    }

    private fun bindCloudSession(user: FirebaseUser?) {
        activeSyncJob?.cancel()
        activeSyncJob = null
        syncAuditJob?.cancel()
        pendingQueueJob?.cancel()
        // Always clear previous account's in-memory cloud data to prevent cross-account leakage
        _syncAudit.value = emptyList()
        _restorePreview.value = null
        _isRestoringPreview.value = false
        _lastSyncError.value = null
        _recentBackupRecords.value = emptyList()
        if (user == null) {
            _cloudUser.value = null
            _pendingSyncCount.value = 0
            _backupStatus.value = BackupStatus.NEVER_BACKED_UP
            _lastBackupTimestampMs.value = 0L
            _syncStatus.value = CloudSyncUiState.SignedOut
            return
        }
        _cloudUser.value = CloudUserInfo(
            uid = user.uid,
            displayName = user.displayName ?: user.email?.substringBefore("@") ?: "Remote User",
            email = user.email
        )
        _syncStatus.value = CloudSyncUiState.Idle
        val repo = cloudRepo ?: return
        _backupStatus.value = repo.getLastBackupStatus(user.uid)
        _lastBackupTimestampMs.value = repo.getLastBackupTimestampMs(user.uid)
        pendingQueueJob = viewModelScope.launch {
            repo.observePendingQueueCount(user.uid).collect { count ->
                _pendingSyncCount.value = count
            }
        }
        syncAuditJob = viewModelScope.launch {
            repo.observeSyncAudit(user.uid).collect { entries ->
                _syncAudit.value = entries
            }
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun selectDevice(id: String) {
        _selectedDeviceId.value = id
    }

    fun refreshHardware() {
        val hw = adapters.inspectHardware()
        _hardware.value = hw
        _irHardwareStatus.value = IrProfileManager.inspect(hw)
        _protocolAdapters.value = ProtocolAdapterRegistry.inspectAll(hw)
        remoteEngine.syncSessions(devices.value, sessions.value)
        val compat = DeviceCompatibility.inspect(getApplication())
        _deviceCompatibility.value = compat
        StartupMetrics.recordDeviceMemory(compat.totalRamMb, compat.isLowRamDevice)
        _startupMetrics.value = StartupMetrics.snapshot()
        _diagnostics.value = engine.diagnoseEnvironment(
            activeSessionCount = sessions.value.size,
            pendingOfflineSyncCount = _pendingSyncCount.value,
            isCloudSignedIn = _cloudUser.value != null,
            offlineModeEnabled = settings.value.offlineMode
        )
        refreshDriverDiagnostics()
    }

    fun refreshDriverDiagnostics() {
        val hw = _hardware.value
        driverRegistry.listEntries().forEach { entry ->
            if (entry.enabled) entry.driver.initialize(hw)
        }
        val lastByDevice = commandHistory.value
            .filter { it.status == "ACTION_CONFIRMED" || it.status == "SENT" }
            .groupBy { it.deviceId }
            .mapValues { (_, items) ->
                val latest = items.maxByOrNull { it.timestamp }
                (latest?.action ?: "") to (latest?.timestamp ?: 0L)
            }
        _protocolReports.value = DeviceIntelligenceEngine.auditAllProtocols(hw)
        _driverDiagnostics.value = DeviceIntelligenceEngine.buildDiagnostics(
            devices = devices.value,
            sessions = sessions.value,
            hardware = hw,
            driverRegistry = driverRegistry,
            lastCommandByDevice = lastByDevice
        )
    }

    fun toggleDriverEnabled(driverId: String, enabled: Boolean) {
        if (driverRegistry.setEnabled(driverId, enabled)) {
            refreshDriverDiagnostics()
            showMessage(if (enabled) "Driver enabled." else "Driver disabled safely.")
        }
    }

    fun refreshStartupMetrics() {
        _startupMetrics.value = StartupMetrics.snapshot()
    }

    // Preferences
    fun completeOnboarding() = viewModelScope.launch { prefs.setOnboardingCompleted(true) }
    fun setThemeMode(mode: AppThemeMode) = viewModelScope.launch { prefs.setThemeMode(mode) }
    fun setLanguage(lang: AppLanguage) = viewModelScope.launch { prefs.setLanguage(lang) }
    fun setHighContrast(enabled: Boolean) = viewModelScope.launch { prefs.setHighContrast(enabled) }
    fun setOfflineMode(enabled: Boolean) = viewModelScope.launch {
        prefs.setOfflineMode(enabled)
        if (enabled) _aiModeUseOffline.value = true
    }
    fun setLowBandwidthMode(enabled: Boolean) = viewModelScope.launch { prefs.setLowBandwidthMode(enabled) }
    fun setAiEnabled(enabled: Boolean) = viewModelScope.launch { prefs.setAiEnabled(enabled) }
    fun setTtsEnabled(enabled: Boolean) = viewModelScope.launch { prefs.setTtsEnabled(enabled) }
    fun setHapticsEnabled(enabled: Boolean) = viewModelScope.launch { prefs.setHapticsEnabled(enabled) }
    fun setTwoStepSensitive(enabled: Boolean) = viewModelScope.launch { prefs.setTwoStepSensitive(enabled) }
    fun setActiveRole(role: UserRole) = viewModelScope.launch { prefs.setActiveRole(role) }
    fun setActiveHome(homeId: String) = viewModelScope.launch {
        prefs.setActiveHomeId(homeId)
        val homeName = homes.value.firstOrNull { it.id == homeId }?.name ?: "selected location"
        showMessage("Active location set to $homeName.")
    }
    fun setRetentionDays(days: Int) = viewModelScope.launch {
        prefs.setRetentionDays(days)
        repository.purgeHistoryOlderThan(days)
        showMessage("Retention set to $days days. Older logs purged.")
    }

    fun toggleAiOfflineMode(useOffline: Boolean) {
        _aiModeUseOffline.value = useOffline
    }

    // Homes / Rooms / Devices / Groups
    fun addHome(name: String) = viewModelScope.launch {
        val clean = name.trim()
        if (clean.isNotBlank()) {
            repository.addHome(clean)
            showMessage("Location '$clean' added.")
        }
    }

    fun addRoom(homeId: String, name: String) = viewModelScope.launch {
        if (name.isNotBlank()) {
            repository.addRoom(homeId, name)
            showMessage("Room '${name.trim()}' created.")
        }
    }

    fun renameRoom(roomId: String, newName: String) = viewModelScope.launch {
        if (repository.renameRoom(roomId, newName)) {
            showMessage("Room renamed to '${newName.trim()}'.")
        } else {
            showMessage("Enter a valid room name.")
        }
    }

    fun deleteEmptyRoom(roomId: String) = viewModelScope.launch {
        if (repository.deleteEmptyRoom(roomId)) {
            showMessage("Empty room removed.")
        } else {
            showMessage("Cannot remove room while devices are still assigned to it.")
        }
    }

    fun renameDevice(deviceId: String, newName: String) = viewModelScope.launch {
        if (repository.renameDevice(deviceId, newName)) {
            showMessage("Device renamed to '${newName.trim()}'.")
        } else {
            showMessage("Enter a valid device name.")
        }
    }

    fun assignDeviceRoom(deviceId: String, roomId: String?) = viewModelScope.launch {
        repository.assignDeviceRoom(deviceId, roomId)
        val roomLabel = rooms.value.firstOrNull { it.id == roomId }?.name ?: "Unassigned"
        showMessage("Moved device to $roomLabel.")
    }

    fun deleteCommandHistoryEntry(id: String) = viewModelScope.launch {
        repository.deleteCommandHistoryEntry(id)
        showMessage("Command log entry deleted.")
    }

    fun clearCommandHistory() = viewModelScope.launch {
        repository.clearCommandHistory()
        showMessage("Command history cleared.")
    }

    fun addDeviceFromProfile(
        profile: DeviceProfileEntity,
        customName: String,
        roomId: String?,
        address: String
    ) = viewModelScope.launch {
        val created = repository.addDeviceFromProfile(
            profile = profile,
            customName = customName,
            homeId = settings.value.activeHomeId,
            roomId = roomId,
            address = address
        )
        _selectedDeviceId.value = created.id
        enqueueIfSignedIn { uid -> cloudRepo?.enqueueDeviceOp(uid, created) }
        showMessage("Added ${created.name} (${created.compatStatus})")
    }

    fun addDiscoveredDevice(peer: DiscoveredDevice) = viewModelScope.launch {
        val created = repository.addDiscoveredDevice(
            peer = peer,
            homeId = settings.value.activeHomeId,
            roomId = rooms.value.firstOrNull()?.id
        )
        _selectedDeviceId.value = created.id
        enqueueIfSignedIn { uid -> cloudRepo?.enqueueDeviceOp(uid, created) }
        showMessage("Added ${created.name}. Explicit PIN pairing is required before control.")
    }

    fun toggleFavorite(device: DeviceEntity) = viewModelScope.launch {
        val updated = device.copy(isFavorite = !device.isFavorite)
        repository.toggleFavorite(device.id, updated.isFavorite)
        enqueueIfSignedIn { uid -> cloudRepo?.enqueueDeviceOp(uid, updated) }
    }

    fun deleteDevice(device: DeviceEntity) = viewModelScope.launch {
        repository.deleteDevice(device.id)
        if (_selectedDeviceId.value == device.id) {
            _selectedDeviceId.value = devices.value.firstOrNull { it.id != device.id }?.id
        }
        enqueueIfSignedIn { uid -> cloudRepo?.enqueueRawOp(uid, "device", device.id, "DELETE") }
        showMessage("Removed ${device.name}")
    }

    fun saveCustomLayout(deviceId: String, buttons: List<String>) = viewModelScope.launch {
        repository.saveCustomLayout(deviceId, buttons)
        showMessage("Custom remote layout saved.")
    }

    fun createGroup(name: String, description: String, memberIds: List<String>) = viewModelScope.launch {
        if (name.isNotBlank() && memberIds.isNotEmpty()) {
            repository.upsertGroup(name, description, memberIds, settings.value.activeHomeId)
            val group = groups.value.firstOrNull { it.name == name }
            if (group != null) {
                enqueueIfSignedIn { uid -> cloudRepo?.enqueueGroupOp(uid, group) }
            }
            showMessage("Group '$name' created with ${memberIds.size} device(s).")
        }
    }

    fun deleteGroup(groupId: String) = viewModelScope.launch {
        repository.deleteGroup(groupId)
        enqueueIfSignedIn { uid -> cloudRepo?.enqueueRawOp(uid, "group", groupId, "DELETE") }
    }

    private fun enqueueIfSignedIn(action: suspend (String) -> Unit) {
        val uid = _cloudUser.value?.uid ?: return
        viewModelScope.launch {
            try { action(uid) } catch (_: Exception) { }
        }
    }

    // Discovery & Pairing
    fun scanWifiMdns() = viewModelScope.launch {
        _isScanning.value = true
        _discoveryStatus.value = "Scanning LAN via Android NsdManager (mDNS)..."
        val (list, note) = adapters.discoverWifiMdns()
        _discoveredDevices.value = (list + _discoveredDevices.value.filterNot { d -> list.any { it.id == d.id } })
        _discoveryStatus.value = note
        _isScanning.value = false
    }

    fun scanSsdp() = viewModelScope.launch {
        _isScanning.value = true
        _discoveryStatus.value = "Sending UPnP SSDP M-SEARCH multicast probe..."
        val (list, note) = adapters.discoverSsdp()
        _discoveredDevices.value = (list + _discoveredDevices.value.filterNot { d -> list.any { it.id == d.id } })
        _discoveryStatus.value = note
        _isScanning.value = false
    }

    fun scanBluetoothBonded() = viewModelScope.launch {
        _isScanning.value = true
        val (list, note) = adapters.listBondedBluetooth()
        _discoveredDevices.value = (list + _discoveredDevices.value.filterNot { d -> list.any { it.id == d.id } })
        _discoveryStatus.value = note
        _isScanning.value = false
    }

    fun scanBle() = viewModelScope.launch {
        _isScanning.value = true
        _discoveryStatus.value = "Scanning nearby Bluetooth LE advertisers..."
        val (list, note) = adapters.discoverBle()
        _discoveredDevices.value = (list + _discoveredDevices.value.filterNot { d -> list.any { it.id == d.id } })
        _discoveryStatus.value = note
        _isScanning.value = false
    }

    fun createPairingChallenge(device: DeviceEntity) {
        val role = when (device.protocol) {
            "WINDOWS_RECEIVER" -> PeerRole.WINDOWS_RECEIVER
            "ANDROID_COMPANION" -> PeerRole.ANDROID_COMPANION
            else -> PeerRole.APPLIANCE
        }
        val scopes = when (role) {
            PeerRole.WINDOWS_RECEIVER -> setOf(
                PermissionScope.VIEW, PermissionScope.INPUT, PermissionScope.MEDIA,
                PermissionScope.VOLUME, PermissionScope.CLIPBOARD, PermissionScope.FILE_TRANSFER
            )
            PeerRole.ANDROID_COMPANION -> setOf(
                PermissionScope.VIEW, PermissionScope.SCREEN_SHARE,
                PermissionScope.CLIPBOARD, PermissionScope.FILE_TRANSFER
            )
            else -> setOf(PermissionScope.VIEW, PermissionScope.MEDIA, PermissionScope.VOLUME, PermissionScope.CLIMATE)
        }
        _activeChallenge.value = SecurityCrypto.generatePairingChallenge(
            targetDeviceName = device.name,
            role = role,
            requestedScopes = scopes
        )
    }

    fun dismissChallenge() {
        _activeChallenge.value = null
    }

    fun approvePairing(
        device: DeviceEntity,
        scopes: Set<PermissionScope>,
        trustPermanently: Boolean,
        durationHours: Long
    ) = viewModelScope.launch {
        val challenge = _activeChallenge.value ?: return@launch
        repository.approvePairingSession(device, challenge, scopes, trustPermanently, durationHours)
        _activeChallenge.value = null
        showMessage("Pairing approved for ${device.name} (${scopes.size} scope(s)).")
    }

    fun revokeSession(session: TrustedSessionEntity) = viewModelScope.launch {
        repository.revokeSession(session)
        remoteEngine.disconnectDevice(session.deviceId)
        showMessage("Session disconnected for ${session.peerName}")
    }

    fun disconnectDevice(device: DeviceEntity) = viewModelScope.launch {
        val active = sessions.value.firstOrNull { it.isActive && it.deviceId == device.id }
        if (active != null) {
            repository.revokeSession(active)
        }
        remoteEngine.disconnectDevice(device.id)
        showMessage("Disconnected ${device.name}")
    }

    fun disconnectAll() = viewModelScope.launch {
        repository.disconnectAllSessions()
        remoteEngine.disconnectAll()
        showMessage("All sessions revoked.")
    }

    fun diagnoseAndReconnectDevice(device: DeviceEntity) = viewModelScope.launch {
        if (device.id in _diagnosingDeviceIds.value) return@launch
        _diagnosingDeviceIds.value = _diagnosingDeviceIds.value + device.id
        try {
            val hw = adapters.inspectHardware()
            _hardware.value = hw
            val hasSession = sessions.value.any { it.isActive && it.deviceId == device.id }
            val isIr = device.protocol.equals("INFRARED", ignoreCase = true) ||
                device.protocol.equals("EXTERNAL_IR", ignoreCase = true)
            val isBt = device.protocol.contains("BLUETOOTH", ignoreCase = true) ||
                device.protocol.equals("BLE", ignoreCase = true)

            val (online, stateLabel, report) = when {
                device.compatStatus == com.example.data.model.CompatibilityStatus.NOT_SUPPORTED.name -> {
                    Triple(
                        false,
                        "NOT_SUPPORTED",
                        "Unsupported device profile (${device.protocol}). Verified driver or bridge unavailable."
                    )
                }
                isIr -> {
                    if (hw.hasIrEmitter) {
                        Triple(
                            true,
                            "IR_READY",
                            "Built-in ConsumerIrManager emitter detected. Ready for one-way IR transmission (devices cannot report IR power state)."
                        )
                    } else {
                        Triple(
                            false,
                            "IR_UNAVAILABLE",
                            "No built-in IR blaster detected on this phone. Connect an external USB-C/Wi-Fi IR bridge or use Wi-Fi control."
                        )
                    }
                }
                isBt -> {
                    when {
                        !hw.hasBluetooth -> Triple(false, "UNAVAILABLE", "Bluetooth hardware unavailable on this device.")
                        !hw.isBluetoothEnabled -> Triple(false, "BT_DISABLED", "Bluetooth radio is turned off. Enable Bluetooth in Android settings.")
                        !device.isPaired || !hasSession -> Triple(false, "PAIRING_REQUIRED", "Bluetooth radio ready, but device pairing PIN & scopes have not been authorized yet.")
                        else -> Triple(true, "PAIRED_STANDBY", "Bluetooth adapter active with local session scopes; HID/BLE profile connects per active transport.")
                    }
                }
                else -> {
                    val clean = device.address.trim()
                        .removePrefix("https://")
                        .removePrefix("http://")
                        .substringBefore("/")
                    val host = clean.substringBefore(":", "").trim()
                    val port = clean.substringAfterLast(":", "").toIntOrNull()
                        ?: when (device.protocol) {
                            "WINDOWS_RECEIVER" -> 8443
                            "ANDROID_COMPANION" -> 9443
                            else -> 8002
                        }
                    when {
                        !hw.hasWifi && !hw.isOnline -> Triple(false, "NO_NETWORK", "Wi-Fi/LAN network is offline. Connect to your local Wi-Fi network first.")
                        host.isBlank() || host.contains("unpaired", ignoreCase = true) || host.contains("manual", ignoreCase = true) ->
                            Triple(false, "ENDPOINT_MISSING", "No LAN host/IP configured yet. Scan Wi-Fi or set host:port first.")
                        else -> {
                            val (reachable, latencyMs) = adapters.pingHost(host, port)
                            when {
                                reachable && device.isPaired && hasSession -> Triple(
                                    true,
                                    "CONNECTED",
                                    "TCP probe succeeded to $host:$port (${latencyMs}ms) with active authorized session."
                                )
                                reachable -> Triple(
                                    true,
                                    "REACHABLE_UNPAIRED",
                                    "Host reachable at $host:$port (${latencyMs}ms). Complete Pair PIN before sending commands."
                                )
                                else -> Triple(
                                    false,
                                    "UNREACHABLE",
                                    "TCP probe timed out for $host:$port (${latencyMs}ms). Check device power, subnet, firewall, or receiver service."
                                )
                            }
                        }
                    }
                }
            }

            repository.updateDeviceDiagnosticState(
                deviceId = device.id,
                online = online,
                connectionState = stateLabel,
                detail = report
            )
            _deviceDiagnosticReports.value = _deviceDiagnosticReports.value + (device.id to report)
            refreshDriverDiagnostics()
            showMessage("${device.name}: $report")
        } finally {
            _diagnosingDeviceIds.value = _diagnosingDeviceIds.value - device.id
        }
    }

    // Command Execution with 2-Step Gate
    fun sendCommand(
        device: DeviceEntity,
        action: String,
        parameter: String = "",
        source: CommandSource = CommandSource.USER,
        confirmed: Boolean = false
    ) = viewModelScope.launch {
        val actionKey = "${device.id}:${action.uppercase()}"
        if (!confirmed && actionKey in _inFlightCommandKeys.value) {
            return@launch
        }
        _inFlightCommandKeys.value = _inFlightCommandKeys.value + actionKey
        try {
            if (!confirmed) {
                val guardDecision = commandGuard.evaluate(
                    deviceId = device.id,
                    commandKey = action,
                    parameter = parameter,
                    isPaired = device.isPaired,
                    hasActiveSession = sessions.value.any { it.deviceId == device.id && it.isActive },
                    requiresPairing = false // Existing repository handles detailed pairing/2-step confirmation UX
                )
                if (!guardDecision.allowed) {
                    showMessage(guardDecision.reason)
                    return@launch
                }
            }
            val s = settings.value
            val result = repository.sendCommand(
                device = device,
                action = action,
                parameter = parameter,
                source = source,
                role = s.activeRole,
                requireTwoStepSensitive = s.requireTwoStepSensitive,
                confirmationGranted = confirmed
            )
            if (result.requiresUserConfirmation) {
                _pendingConfirmation.value = PendingConfirmation(
                    device = device,
                    action = action,
                    parameter = parameter,
                    reason = result.detail,
                    source = source
                )
            } else {
                if (result.status == com.example.data.model.CommandStatus.ACTION_CONFIRMED ||
                    result.status == com.example.data.model.CommandStatus.SENT
                ) {
                    commandGuard.recordSuccess(device.id)
                } else if (result.status == com.example.data.model.CommandStatus.ACTION_FAILED) {
                    commandGuard.recordFailure(device.id)
                }
                _lastCommandResult.value = result
                refreshDriverDiagnostics()
                showMessage("${result.status.displayLabel}: ${result.detail}")
            }
        } finally {
            _inFlightCommandKeys.value = _inFlightCommandKeys.value - actionKey
        }
    }

    fun confirmPendingAction() {
        val pending = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null
        sendCommand(pending.device, pending.action, pending.parameter, pending.source, confirmed = true)
    }

    fun dismissPendingAction() {
        _pendingConfirmation.value = null
    }

    fun runPlannedCommand(planned: PlannedCommand) {
        val target = devices.value.firstOrNull {
            it.name.equals(planned.targetDeviceName, ignoreCase = true)
        } ?: devices.value.firstOrNull {
            it.name.contains(planned.targetDeviceName, ignoreCase = true)
        }
        if (target == null) {
            showMessage("Target device '${planned.targetDeviceName}' not found.")
            return
        }
        sendCommand(target, planned.action, planned.parameter, source = CommandSource.AI)
    }

    // Conversational AI + Real Tool Orchestration + Photo Picker Vision + Offline Fallback + Voice
    fun setAiOverlayMode(mode: AiOverlayMode) {
        _aiOverlayMode.value = mode
    }

    fun saveAiFabPosition(xFraction: Float, yFraction: Float) {
        viewModelScope.launch {
            prefs.setAiFabPosition(xFraction, yFraction)
        }
    }

    fun attachImageUri(uri: Uri) {
        viewModelScope.launch {
            val result = ImageAttachmentLoader.load(getApplication(), uri)
            result.onSuccess { loaded ->
                pendingAttachmentBitmap = loaded.bitmap
                _pendingAttachment.value = loaded.attachment
            }.onFailure { err ->
                showMessage(err.localizedMessage ?: "Unable to attach image.")
            }
        }
    }

    fun clearPendingAttachment() {
        pendingAttachmentBitmap = null
        _pendingAttachment.value = null
    }

    fun clearChatConversation() {
        _chatMessages.value = emptyList()
        _aiState.value = AiUiState.Idle
        _aiErrorCategory.value = null
        _lastOrchestration.value = null
        _pendingAiConfirmation.value = null
        _clarificationCandidates.value = emptyList()
        _troubleshootingReport.value = null
        lastAmbiguousPrompt = null
        clearPendingAttachment()
    }

    fun speakText(text: String) {
        if (text.isNotBlank()) {
            voiceController.speak(text.take(400), settings.value.language)
        }
    }

    fun stopSpeaking() = voiceController.stopSpeaking()

    fun cancelAllVoice() = voiceController.cancelAll()

    fun reportVoicePermissionDenied() = voiceController.reportPermissionDenied()

    fun selectClarificationDevice(deviceId: String) {
        val device = devices.value.firstOrNull { it.id == deviceId } ?: return
        val pendingPrompt = lastAmbiguousPrompt
        _clarificationCandidates.value = emptyList()
        lastAmbiguousPrompt = null
        selectDevice(device.id)
        if (!pendingPrompt.isNullOrBlank()) {
            viewModelScope.launch {
                val res = centralAiOrchestrator.process(
                    rawPrompt = pendingPrompt,
                    selectedDeviceId = device.id,
                    executeIfAllowed = false,
                    userConfirmed = false
                )
                _lastOrchestration.value = res
                if (res.status == OrchestrationStatus.NEEDS_CONFIRMATION) {
                    _pendingAiConfirmation.value = res.confirmationRequest
                }
                _chatMessages.value = _chatMessages.value + ChatMessage(
                    id = "a_clar_${java.util.UUID.randomUUID().toString().take(8)}",
                    role = ChatRole.ASSISTANT,
                    text = res.summary,
                    modelLabel = "Central AI Orchestrator"
                )
            }
        }
    }

    fun confirmAiCommand() {
        val pending = _pendingAiConfirmation.value ?: return
        _pendingAiConfirmation.value = null
        viewModelScope.launch {
            val res = centralAiOrchestrator.executeConfirmed(
                deviceId = pending.deviceId,
                commandKey = pending.commandKey,
                parameter = pending.parameter,
                detectedLanguage = pending.detectedLanguage
            )
            _lastOrchestration.value = res
            _chatMessages.value = _chatMessages.value + ChatMessage(
                id = "a_exec_${java.util.UUID.randomUUID().toString().take(8)}",
                role = ChatRole.ASSISTANT,
                text = res.summary,
                modelLabel = "Central AI Orchestrator",
                isError = res.status == OrchestrationStatus.FAILED || res.status == OrchestrationStatus.REJECTED || res.status == OrchestrationStatus.UNSUPPORTED
            )
            showMessage(res.summary)
        }
    }

    fun dismissAiCommand() {
        val pending = _pendingAiConfirmation.value ?: return
        _pendingAiConfirmation.value = null
        _chatMessages.value = _chatMessages.value + ChatMessage(
            id = "a_canc_${java.util.UUID.randomUUID().toString().take(8)}",
            role = ChatRole.ASSISTANT,
            text = "Cancelled pending command for ${pending.deviceName} (${pending.commandKey}).",
            modelLabel = "Central AI Orchestrator"
        )
    }

    fun runAiTroubleshooting(targetDeviceId: String? = null) {
        val target = targetDeviceId?.let { id -> devices.value.firstOrNull { it.id == id } }
        val micGranted = ContextCompat.checkSelfPermission(
            getApplication(), android.Manifest.permission.RECORD_AUDIO
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val locGranted = ContextCompat.checkSelfPermission(
            getApplication(), android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val report = AiTroubleshootingAssistant.diagnose(
            hardware = hardware.value,
            wifiState = wifiScanState.value,
            devices = devices.value,
            sessions = sessions.value,
            screenShare = screenShareState.value,
            targetDevice = target,
            micPermissionGranted = micGranted,
            locationPermissionGranted = locGranted
        )
        _troubleshootingReport.value = report
        _chatMessages.value = _chatMessages.value + ChatMessage(
            id = "a_diag_${java.util.UUID.randomUUID().toString().take(8)}",
            role = ChatRole.ASSISTANT,
            text = report.headline,
            modelLabel = "AI Diagnostics (Real State)",
            toolResults = listOf(
                com.example.data.model.AiToolResult(
                    toolName = "troubleshoot_connection",
                    succeeded = true,
                    summary = report.headline,
                    details = AiTroubleshootingAssistant.toSummaryLines(report)
                )
            )
        )
    }

    fun renameDeviceAndRoom(deviceId: String, friendlyName: String, roomId: String?) {
        viewModelScope.launch {
            val updated = repository.updateDeviceIdentity(deviceId, friendlyName, roomId)
            if (updated != null) {
                showMessage("Updated '${updated.name}'.")
            } else {
                showMessage("Could not find device to rename.")
            }
        }
    }

    fun submitAiRequest(prompt: String, requestStructuredPlan: Boolean = true) {
        val trimmed = prompt.trim()
        val attachedMeta = _pendingAttachment.value
        val attachedBitmap = pendingAttachmentBitmap
        if (trimmed.isEmpty() && attachedBitmap == null) return

        val effectivePrompt = trimmed.ifEmpty { "Describe and identify what is shown in this image." }
        _aiErrorCategory.value = null
        val userMsg = ChatMessage(
            id = "u_${java.util.UUID.randomUUID().toString().take(8)}",
            role = ChatRole.USER,
            text = effectivePrompt,
            attachment = attachedMeta
        )
        val historyBeforeTurn = _chatMessages.value
        _chatMessages.value = historyBeforeTurn + userMsg
        clearPendingAttachment()

        // Phase 05: Pre-check multilingual NLU for ambiguity, confirmation-gated commands, or room rename
        if (attachedBitmap == null && requestStructuredPlan) {
            val parsedIntent = NaturalLanguageIntentEngine.parse(effectivePrompt, devices.value, selectedDeviceId.value)
            if (parsedIntent.kind == NlIntentKind.DEVICE_COMMAND) {
                viewModelScope.launch {
                    val res = centralAiOrchestrator.process(
                        rawPrompt = effectivePrompt,
                        selectedDeviceId = selectedDeviceId.value,
                        executeIfAllowed = false,
                        userConfirmed = false
                    )
                    _lastOrchestration.value = res
                    when (res.status) {
                        OrchestrationStatus.NEEDS_CLARIFICATION -> {
                            _clarificationCandidates.value = res.clarificationCandidates
                            lastAmbiguousPrompt = effectivePrompt
                        }
                        OrchestrationStatus.NEEDS_CONFIRMATION -> {
                            _clarificationCandidates.value = emptyList()
                            _pendingAiConfirmation.value = res.confirmationRequest
                        }
                        else -> {
                            _clarificationCandidates.value = emptyList()
                        }
                    }
                    _chatMessages.value = _chatMessages.value + ChatMessage(
                        id = "a_orch_${java.util.UUID.randomUUID().toString().take(8)}",
                        role = ChatRole.ASSISTANT,
                        text = res.summary,
                        modelLabel = "Central AI (${res.detectedLanguage.displayLabel})",
                        isError = res.status == OrchestrationStatus.REJECTED || res.status == OrchestrationStatus.UNSUPPORTED || res.status == OrchestrationStatus.FAILED
                    )
                    _aiState.value = AiUiState.Success(res.summary, "Central AI Orchestrator")
                }
                return
            }
            if (parsedIntent.kind == NlIntentKind.TROUBLESHOOT) {
                runAiTroubleshooting()
                return
            }
        }

        val s = settings.value
        val forceOffline = s.offlineMode || !s.aiEnabled || _aiModeUseOffline.value || !hardware.value.isOnline

        if (forceOffline) {
            if (!hardware.value.isOnline) _aiErrorCategory.value = AiErrorCategory.OFFLINE_MODE
            viewModelScope.launch {
                val localToolCalls = aiToolOrchestrator.inferLocalToolCalls(effectivePrompt)
                val toolResults = if (localToolCalls.isNotEmpty()) {
                    aiToolOrchestrator.execute(localToolCalls)
                } else emptyList()
                val offlinePlan = LocalCommandInterpreter.interpret(effectivePrompt, devices.value)
                val replyText = buildString {
                    if (toolResults.isNotEmpty()) {
                        append(toolResults.joinToString("\n") { it.summary })
                        if (offlinePlan.commands.isNotEmpty()) append("\n\n")
                    }
                    if (offlinePlan.commands.isNotEmpty() || toolResults.isEmpty()) {
                        append(offlinePlan.summary)
                    }
                    if (attachedMeta != null) {
                        append("\n\nNote: Image analysis requires online Gemini Cloud AI.")
                    }
                }
                val assistantMsg = ChatMessage(
                    id = "a_${java.util.UUID.randomUUID().toString().take(8)}",
                    role = ChatRole.ASSISTANT,
                    text = replyText,
                    modelLabel = offlinePlan.modelUsed,
                    toolResults = toolResults,
                    proposedCommands = offlinePlan.commands,
                    troubleshootingTip = offlinePlan.troubleshootingTip
                )
                _chatMessages.value = _chatMessages.value + assistantMsg
                _aiState.value = AiUiState.Success(replyText, offlinePlan.modelUsed, offlinePlan)
                if (s.ttsEnabled) voiceController.speak(replyText.take(280), s.language)
            }
            return
        }

        val streamingMsgId = "a_${java.util.UUID.randomUUID().toString().take(8)}"
        viewModelScope.launch {
            _aiState.value = AiUiState.Loading
            try {
                // Step 1: Infer local read-only tools + optional Gemini tool/command plan
                val localTools = aiToolOrchestrator.inferLocalToolCalls(effectivePrompt)
                val toolResults = mutableListOf<AiToolResult>()
                var plannedCommands: List<PlannedCommand> = emptyList()
                var planTip: String? = null

                if (attachedBitmap == null && requestStructuredPlan && localTools.isNotEmpty()) {
                    toolResults.addAll(aiToolOrchestrator.execute(localTools))
                }

                if (attachedBitmap == null && requestStructuredPlan) {
                    val isLikelyActionOrDeviceQuery = localTools.isNotEmpty() || listOf(
                        "turn ", "switch ", "power", "mute", "volume", "lock", "unlock",
                        "movie", "sleep", "away", "study", "good morning", "dim", "cool", "warm",
                        "fan", "tv", "ac", "pc", "light", "scan", "wifi", "wi-fi", "discover", "search"
                    ).any { it in effectivePrompt.lowercase() }
                    if (isLikelyActionOrDeviceQuery) {
                        val toolPlan = runCatching {
                            geminiAi.planToolsAndCommands(effectivePrompt, devices.value, s.language)
                        }.getOrNull()
                        if (toolPlan != null) {
                            plannedCommands = toolPlan.proposedCommands
                            planTip = toolPlan.troubleshootingTip
                            val newCalls = toolPlan.toolCalls.filter { tc ->
                                toolResults.none { it.toolName == tc.toolName }
                            }
                            if (newCalls.isNotEmpty()) {
                                toolResults.addAll(aiToolOrchestrator.execute(newCalls))
                            }
                        }
                    }
                }

                // Step 2: Stream conversational reply grounded on real history + tool outputs + optional image
                _chatMessages.value = _chatMessages.value + ChatMessage(
                    id = streamingMsgId,
                    role = ChatRole.ASSISTANT,
                    text = "",
                    modelLabel = "Streaming…",
                    isStreaming = true,
                    toolResults = toolResults,
                    proposedCommands = plannedCommands,
                    troubleshootingTip = planTip
                )

                val (answer, usedModel) = geminiAi.streamConversationTurn(
                    history = historyBeforeTurn,
                    userText = effectivePrompt,
                    attachedBitmap = attachedBitmap,
                    devices = devices.value,
                    toolResults = toolResults,
                    language = s.language,
                    onChunk = { partial ->
                        _aiState.value = AiUiState.Streaming(partial, "Streaming…")
                        _chatMessages.value = _chatMessages.value.map { msg ->
                            if (msg.id == streamingMsgId) msg.copy(text = partial) else msg
                        }
                    }
                )

                if (answer.isBlank()) {
                    _aiErrorCategory.value = AiErrorCategory.EMPTY_RESPONSE
                    _chatMessages.value = _chatMessages.value.map { msg ->
                        if (msg.id == streamingMsgId) {
                            msg.copy(
                                text = "Gemini returned an empty response. Please try again or use the Offline Engine.",
                                isStreaming = false,
                                isError = true
                            )
                        } else msg
                    }
                    _aiState.value = AiUiState.Error("Gemini returned an empty response.")
                } else {
                    _aiErrorCategory.value = null
                    _chatMessages.value = _chatMessages.value.map { msg ->
                        if (msg.id == streamingMsgId) {
                            msg.copy(
                                text = answer,
                                modelLabel = usedModel,
                                isStreaming = false,
                                toolResults = toolResults,
                                proposedCommands = plannedCommands,
                                troubleshootingTip = planTip
                            )
                        } else msg
                    }
                    _aiState.value = AiUiState.Success(
                        text = answer,
                        model = usedModel,
                        plan = if (plannedCommands.isNotEmpty()) {
                            AiPlanResult(answer, plannedCommands, false, usedModel, planTip)
                        } else null
                    )
                    if (s.ttsEnabled) voiceController.speak(answer.take(260), s.language)
                }
            } catch (e: TimeoutCancellationException) {
                val classified = AiErrorClassifier.classify(e)
                _aiErrorCategory.value = classified.category
                Log.e(TAG, "AI timed out (${classified.category.name})")
                _chatMessages.value = _chatMessages.value.filterNot { it.id == streamingMsgId } + ChatMessage(
                    id = streamingMsgId,
                    role = ChatRole.ASSISTANT,
                    text = classified.userMessage,
                    troubleshootingTip = classified.troubleshootingStep,
                    isError = true
                )
                _aiState.value = AiUiState.Error(classified.userMessage)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val classified = AiErrorClassifier.classify(e)
                _aiErrorCategory.value = classified.category
                Log.e(TAG, "Gemini AI request failed (${classified.category.name})")
                _chatMessages.value = _chatMessages.value.filterNot { it.id == streamingMsgId } + ChatMessage(
                    id = streamingMsgId,
                    role = ChatRole.ASSISTANT,
                    text = "${classified.category.label}: ${classified.userMessage}",
                    troubleshootingTip = classified.troubleshootingStep,
                    isError = true
                )
                _aiState.value = AiUiState.Error(classified.userMessage)
            }
        }
    }

    fun runWithOfflineEngine(prompt: String) {
        val offlinePlan = LocalCommandInterpreter.interpret(prompt, devices.value)
        _chatMessages.value = _chatMessages.value + ChatMessage(
            id = "a_off_${java.util.UUID.randomUUID().toString().take(8)}",
            role = ChatRole.ASSISTANT,
            text = offlinePlan.summary,
            modelLabel = offlinePlan.modelUsed,
            proposedCommands = offlinePlan.commands,
            troubleshootingTip = offlinePlan.troubleshootingTip
        )
        _aiState.value = AiUiState.Success(
            text = offlinePlan.summary,
            model = offlinePlan.modelUsed,
            plan = offlinePlan
        )
    }

    fun startVoiceCapture() {
        voiceController.startListening(settings.value.language) { spoken ->
            submitAiRequest(spoken, requestStructuredPlan = true)
        }
    }

    fun stopVoiceCapture() = voiceController.stopListening()

    // Automations
    fun runAutomation(automation: AutomationEntity) = viewModelScope.launch {
        val s = settings.value
        val run = repository.runAutomation(
            automation = automation,
            devicesList = devices.value,
            role = s.activeRole,
            requireTwoStepSensitive = s.requireTwoStepSensitive,
            confirmationGranted = false
        )
        showMessage("${automation.name}: ${run.status} — ${run.resultsSummary.take(80)}")
    }

    fun runOrchestratedRoutine(automation: AutomationEntity, userConfirmed: Boolean = false) {
        activeRoutineJob?.cancel()
        activeRoutineJob = viewModelScope.launch {
            val steps = routineOrchestrator.parseActionsSpec(
                automation.actionsSpec,
                devices.value.associateBy { it.id }
            )
            val report = routineOrchestrator.executeRoutine(
                routineName = automation.name,
                steps = steps,
                userConfirmed = userConfirmed
            )
            _lastRoutineReport.value = report
            _chatMessages.value = _chatMessages.value + ChatMessage(
                id = "a_rout_${java.util.UUID.randomUUID().toString().take(8)}",
                role = ChatRole.ASSISTANT,
                text = report.summary,
                modelLabel = "Routine Orchestrator",
                isError = report.overallStatus == com.example.ai.RoutineRunOverallStatus.FAILED,
                toolResults = listOf(
                    com.example.data.model.AiToolResult(
                        toolName = "multi_device_routine",
                        succeeded = report.overallStatus == com.example.ai.RoutineRunOverallStatus.COMPLETED,
                        requiresUserConfirmation = report.overallStatus == com.example.ai.RoutineRunOverallStatus.AWAITING_CONFIRMATION,
                        summary = report.summary,
                        details = report.stepOutcomes.map { "${it.request.deviceName} → ${it.request.commandKey}: ${it.status.name} — ${it.message}" }
                    )
                )
            )
            showMessage(report.summary)
        }
    }

    fun cancelActiveRoutine() {
        activeRoutineJob?.cancel()
        activeRoutineJob = null
        showMessage("Routine cancelled.")
    }

    fun toggleAutomation(automation: AutomationEntity) = viewModelScope.launch {
        val updated = automation.copy(isEnabled = !automation.isEnabled)
        repository.setAutomationEnabled(automation.id, updated.isEnabled)
        enqueueIfSignedIn { uid -> cloudRepo?.enqueueAutomationOp(uid, updated) }
    }

    fun saveAutomation(automation: AutomationEntity) = viewModelScope.launch {
        repository.saveAutomation(automation)
        enqueueIfSignedIn { uid -> cloudRepo?.enqueueAutomationOp(uid, automation) }
        showMessage("Automation '${automation.name}' saved.")
    }

    fun deleteAutomation(id: String) = viewModelScope.launch {
        repository.deleteAutomation(id)
        enqueueIfSignedIn { uid -> cloudRepo?.enqueueRawOp(uid, "automation", id, "DELETE") }
    }

    // Notifications / Plugins / Data
    fun markAllNotificationsRead() = viewModelScope.launch { repository.markNotificationsRead() }
    fun clearNotifications() = viewModelScope.launch { repository.clearNotifications() }
    fun togglePlugin(plugin: PluginEntity) = viewModelScope.launch {
        repository.setPluginEnabled(plugin.pluginId, !plugin.isEnabled)
    }

    fun wipeAllData() = viewModelScope.launch {
        repository.wipeAllUserData()
        showMessage("Local logs, history, and active sessions cleared.")
    }

    suspend fun buildEncryptedBackup(passphrase: String): Result<String> = runCatching {
        repository.exportEncryptedBackup(passphrase).also { encrypted ->
            _lastBackupPreview.value = encrypted
            if (_cloudUser.value != null) {
                cloudRepo?.recordBackupMeta(
                    deviceCount = devices.value.size,
                    automationCount = automations.value.size,
                    groupCount = groups.value.size,
                    encryptedPayload = encrypted
                )
            }
        }
    }

    suspend fun restoreEncryptedBackup(payload: String, passphrase: String): Result<Int> = runCatching {
        repository.importEncryptedBackup(payload, passphrase)
    }

    // Phase 3: Cloud Sync & Google Account Actions
    fun onCloudSignedIn(user: FirebaseUser) {
        bindCloudSession(user)
        viewModelScope.launch {
            val s = settings.value
            cloudRepo?.syncUserProfile(
                displayName = user.displayName ?: user.email?.substringBefore("@") ?: "Remote User",
                email = user.email,
                languageCode = s.language.code,
                themeMode = s.themeMode.name
            )
            showMessage("Signed in as ${user.email ?: user.displayName ?: "Google Account"}.")
        }
    }

    fun signOutCloud(credentialManager: CredentialManager) = viewModelScope.launch {
        GoogleAuthManager.signOut(credentialManager)
        bindCloudSession(null)
        showMessage("Signed out. Local offline control remains active.")
    }

    fun deleteCloudAccount(context: Context, credentialManager: CredentialManager) = viewModelScope.launch {
        val repo = cloudRepo ?: run {
            showMessage("Cloud service unavailable.")
            return@launch
        }
        _syncStatus.value = CloudSyncUiState.Syncing("Re-authenticating & deleting cloud data…")
        val result = GoogleAuthManager.deleteAccountWithFreshCredential(
            context = context,
            credentialManager = credentialManager,
            deleteCloudData = { uid -> repo.deleteAllUserCloudData(uid) }
        )
        result.onSuccess {
            bindCloudSession(null)
            showMessage("Cloud account and synced data deleted. Local devices preserved.")
        }.onFailure { err ->
            val msg = friendlyCloudError(err)
            _syncStatus.value = CloudSyncUiState.Error(msg)
            showMessage(msg)
        }
    }

    fun cancelCloudSync() {
        val job = activeSyncJob
        if (job != null && job.isActive) {
            job.cancel()
            activeSyncJob = null
            _syncStatus.value = if (_cloudUser.value != null) CloudSyncUiState.Idle else CloudSyncUiState.SignedOut
            showMessage("Cloud sync cancelled.")
        }
    }

    fun pushToCloud() {
        val repo = cloudRepo ?: return
        if (_cloudUser.value == null) {
            showMessage("Sign in with Google first to sync to the cloud.")
            return
        }
        activeSyncJob?.cancel()
        activeSyncJob = viewModelScope.launch {
            _lastSyncError.value = null
            _syncStatus.value = CloudSyncUiState.Syncing("Pushing local profiles & preferences…")
            try {
                val res = repo.pushAllLocalState(
                    settings = settings.value,
                    devices = devices.value,
                    groups = groups.value,
                    automations = automations.value
                )
                res.onSuccess { summary ->
                    _lastSyncError.value = null
                    _syncStatus.value = CloudSyncUiState.Success(summary)
                    showMessage(summary.message)
                }.onFailure { err ->
                    val msg = friendlyCloudError(err)
                    _lastSyncError.value = msg
                    _syncStatus.value = CloudSyncUiState.Error(msg)
                    showMessage(msg)
                }
            } catch (_: CancellationException) {
                _syncStatus.value = CloudSyncUiState.Idle
            }
        }
    }

    fun pullFromCloud() {
        val repo = cloudRepo ?: return
        if (_cloudUser.value == null) {
            showMessage("Sign in with Google first to pull cloud data.")
            return
        }
        activeSyncJob?.cancel()
        activeSyncJob = viewModelScope.launch {
            _lastSyncError.value = null
            _syncStatus.value = CloudSyncUiState.Syncing("Pulling your private cloud data…")
            try {
                val res = repo.pullCloudState { lang, theme, highContrast, lowBandwidth, twoStep, retention ->
                    prefs.setLanguage(lang)
                    prefs.setThemeMode(theme)
                    prefs.setHighContrast(highContrast)
                    prefs.setLowBandwidthMode(lowBandwidth)
                    prefs.setTwoStepSensitive(twoStep)
                    prefs.setRetentionDays(retention)
                }
                res.onSuccess { summary ->
                    _lastSyncError.value = null
                    _syncStatus.value = CloudSyncUiState.Success(summary)
                    showMessage(summary.message)
                }.onFailure { err ->
                    val msg = friendlyCloudError(err)
                    _lastSyncError.value = msg
                    _syncStatus.value = CloudSyncUiState.Error(msg)
                    showMessage(msg)
                }
            } catch (_: CancellationException) {
                _syncStatus.value = CloudSyncUiState.Idle
            }
        }
    }

    fun flushOfflineQueue() {
        val repo = cloudRepo ?: return
        if (_cloudUser.value == null) {
            showMessage("Sign in with Google first to flush queued changes.")
            return
        }
        activeSyncJob?.cancel()
        activeSyncJob = viewModelScope.launch {
            _lastSyncError.value = null
            _syncStatus.value = CloudSyncUiState.Syncing("Flushing offline sync queue…")
            try {
                val res = repo.flushOfflineQueue()
                res.onSuccess { summary ->
                    _lastSyncError.value = null
                    _syncStatus.value = CloudSyncUiState.Success(summary)
                    showMessage(summary.message)
                }.onFailure { err ->
                    val msg = friendlyCloudError(err)
                    _lastSyncError.value = msg
                    _syncStatus.value = CloudSyncUiState.Error(msg)
                    showMessage(msg)
                }
            } catch (_: CancellationException) {
                _syncStatus.value = CloudSyncUiState.Idle
            }
        }
    }

    fun createCloudBackupNow() {
        val repo = cloudRepo ?: return
        val user = _cloudUser.value ?: run {
            showMessage("Sign in with Google first to create a cloud backup.")
            return
        }
        activeSyncJob?.cancel()
        activeSyncJob = viewModelScope.launch {
            _lastSyncError.value = null
            _backupStatus.value = BackupStatus.BACKING_UP
            _syncStatus.value = CloudSyncUiState.Syncing("Creating verified cloud backup…")
            try {
                val res = repo.createCloudBackup(
                    settings = settings.value,
                    devices = devices.value,
                    groups = groups.value,
                    automations = automations.value
                )
                res.onSuccess { record ->
                    _backupStatus.value = BackupStatus.CONFIRMED
                    _lastBackupTimestampMs.value = record.createdAtMs
                    _lastSyncError.value = null
                    val msg = "Backup confirmed: ${record.deviceCount} device(s), ${record.groupCount} group(s), ${record.automationCount} automation(s)."
                    _syncStatus.value = CloudSyncUiState.Success(
                        com.example.cloud.SyncSummary(
                            pushedCount = record.deviceCount + record.groupCount + record.automationCount,
                            message = msg
                        )
                    )
                    repo.fetchRecentBackupMeta(5).onSuccess { _recentBackupRecords.value = it }
                    showMessage(msg)
                }.onFailure { err ->
                    val msg = friendlyCloudError(err)
                    _backupStatus.value = BackupStatus.FAILED
                    _lastSyncError.value = msg
                    _syncStatus.value = CloudSyncUiState.Error(msg)
                    showMessage(msg)
                }
            } catch (_: CancellationException) {
                _backupStatus.value = repo.getLastBackupStatus(user.uid)
                _syncStatus.value = CloudSyncUiState.Idle
            }
        }
    }

    fun prepareCloudRestorePreview() {
        val repo = cloudRepo ?: return
        if (_cloudUser.value == null) {
            showMessage("Sign in with Google first to preview cloud backup restore.")
            return
        }
        activeSyncJob?.cancel()
        activeSyncJob = viewModelScope.launch {
            _lastSyncError.value = null
            _syncStatus.value = CloudSyncUiState.Syncing("Validating cloud backup before restore…")
            try {
                val res = repo.buildCloudRestorePreview()
                res.onSuccess { preview ->
                    _restorePreview.value = preview
                    _backupStatus.value = if (preview.isValid) BackupStatus.RESTORE_PREVIEW_READY else BackupStatus.CORRUPTED
                    _syncStatus.value = CloudSyncUiState.Idle
                    if (!preview.isValid) {
                        _lastSyncError.value = preview.validationError
                    }
                }.onFailure { err ->
                    val msg = friendlyCloudError(err)
                    _lastSyncError.value = msg
                    _syncStatus.value = CloudSyncUiState.Error(msg)
                    showMessage(msg)
                }
            } catch (_: CancellationException) {
                _syncStatus.value = CloudSyncUiState.Idle
            }
        }
    }

    fun applyCloudRestore(mode: RestoreApplyMode) {
        val repo = cloudRepo ?: return
        val preview = _restorePreview.value ?: return
        if (_isRestoringPreview.value) return
        activeSyncJob?.cancel()
        activeSyncJob = viewModelScope.launch {
            _isRestoringPreview.value = true
            _syncStatus.value = CloudSyncUiState.Syncing("Applying validated restore safely…")
            try {
                val res = repo.applyRestorePreview(preview = preview, mode = mode) { lang, theme, highContrast, lowBandwidth, twoStep, retention ->
                    prefs.setLanguage(lang)
                    prefs.setThemeMode(theme)
                    prefs.setHighContrast(highContrast)
                    prefs.setLowBandwidthMode(lowBandwidth)
                    prefs.setTwoStepSensitive(twoStep)
                    prefs.setRetentionDays(retention)
                }
                res.onSuccess { summary ->
                    _restorePreview.value = null
                    _backupStatus.value = BackupStatus.RESTORED
                    _lastSyncError.value = null
                    _syncStatus.value = CloudSyncUiState.Success(summary)
                    showMessage(summary.message)
                }.onFailure { err ->
                    val msg = friendlyCloudError(err)
                    _lastSyncError.value = msg
                    _syncStatus.value = CloudSyncUiState.Error(msg)
                    showMessage(msg)
                }
            } catch (_: CancellationException) {
                _syncStatus.value = CloudSyncUiState.Idle
            } finally {
                _isRestoringPreview.value = false
            }
        }
    }

    fun dismissRestorePreview() {
        _restorePreview.value = null
        val user = _cloudUser.value
        val repo = cloudRepo
        if (user != null && repo != null) {
            _backupStatus.value = repo.getLastBackupStatus(user.uid)
        }
    }

    // In-App GitHub Releases Update Actions
    fun refreshUpdateCache() {
        _lastUpdateCheckMillis.value = updateManager.lastCheckedAtMillis()
        _updateHistory.value = updateManager.loadHistory()
    }

    fun setAutoUpdateEnabled(enabled: Boolean) = viewModelScope.launch {
        prefs.setAutoUpdateEnabled(enabled)
    }

    fun setUpdateFrequencyHours(hours: Int) = viewModelScope.launch {
        prefs.setUpdateFrequencyHours(hours)
    }

    fun checkForUpdates(manual: Boolean = true) = viewModelScope.launch {
        if (!manual && sessions.value.any { it.isActive }) {
            // Never interrupt active remote control sessions with automatic update checks
            return@launch
        }
        _updateState.value = UpdateUiState.Checking
        val result = updateManager.checkLatestRelease()
        _updateState.value = result
        refreshUpdateCache()
        when (result) {
            is UpdateUiState.UpdateAvailable -> {
                val dismissed = settings.value.dismissedUpdateVersion
                if (manual || dismissed != result.release.versionName) {
                    if (!manual && sessions.value.none { it.isActive }) {
                        _showUpdatePopup.value = true
                    }
                }
            }
            is UpdateUiState.UpToDate -> if (manual) showMessage("You're on the latest version (v${result.installedVersion}).")
            is UpdateUiState.NotConfigured -> if (manual) showMessage("Configure github_update_repository to enable updates.")
            is UpdateUiState.Error -> if (manual) showMessage(result.message)
            else -> Unit
        }
    }

    fun dismissUpdateDialog(remindLaterVersion: String? = null) = viewModelScope.launch {
        _showUpdatePopup.value = false
        if (!remindLaterVersion.isNullOrBlank()) {
            prefs.setDismissedUpdateVersion(remindLaterVersion)
        }
    }

    fun downloadAndVerifyUpdate(release: UpdateReleaseInfo) = viewModelScope.launch {
        _showUpdatePopup.value = false
        _updateState.value = UpdateUiState.Downloading(release, 0, 0L, release.apkSizeBytes)
        val result = updateManager.downloadAndVerifyApk(release) { pct, read, total ->
            _updateState.value = UpdateUiState.Downloading(release, pct, read, total)
        }
        _updateState.value = result
        when (result) {
            is UpdateUiState.VerifiedReadyToInstall -> showMessage("Update v${release.versionName} verified. Ready to install.")
            is UpdateUiState.Error -> showMessage(result.message)
            else -> Unit
        }
    }

    fun installVerifiedUpdate(apkFilePath: String) {
        val context = getApplication<Application>()
        val file = File(apkFilePath)
        if (!file.exists()) {
            _updateState.value = UpdateUiState.Error("Verified APK file was cleared from cache. Please download again.")
            return
        }
        if (!updateManager.canRequestPackageInstalls()) {
            showMessage("Allow 'Install unknown apps' for All In One Remote, then tap Install Update again.")
            runCatching { context.startActivity(updateManager.buildInstallPermissionIntent()) }
            return
        }
        runCatching {
            context.startActivity(updateManager.buildInstallIntent(file))
        }.onFailure { err ->
            showMessage("Could not open Android package installer: ${err.localizedMessage ?: "unknown error"}")
        }
    }

    // Unified Ecosystem Hub: Android Companion Mode, Windows Receiver & Web Dashboard
    fun rotateCompanionPin() {
        val nextPin = companionSessionManager.generatePairingPin()
        _companionState.value = _companionState.value.copy(
            pairingPin = nextPin,
            statusMessage = "Rotated single-use Companion PIN (expires in 120s)."
        )
    }

    fun toggleCompanionScope(scope: CompanionScope) {
        val current = _companionState.value.selectedScopes.toMutableSet()
        if (scope in current) current.remove(scope) else current.add(scope)
        _companionState.value = _companionState.value.copy(selectedScopes = current)
    }

    fun approveCompanionSession() {
        val st = _companionState.value
        val session = companionSessionManager.approveSession(
            submittedPin = st.pairingPin,
            controllerName = "All In One Remote Controller",
            scopes = st.selectedScopes,
            durationMinutes = 30L
        )
        _companionState.value = st.copy(
            hasActiveSession = session != null,
            statusMessage = if (session != null) {
                "Companion session approved (30 min cap; visible consent active)."
            } else {
                "Companion PIN expired — rotate PIN first."
            }
        )
    }

    fun connectCompanionWss(hostPort: String) {
        val trimmed = hostPort.trim()
        companionProtocolClient.connect(
            hostPort = trimmed,
            onStatus = { status ->
                _companionState.value = _companionState.value.copy(statusMessage = status)
            },
            onEnvelopeResult = { ok, reason ->
                _companionState.value = _companionState.value.copy(
                    hasActiveSession = companionSessionManager.currentSession() != null,
                    statusMessage = if (ok) "Envelope OK: $reason" else "Blocked: $reason"
                )
            }
        )
    }

    fun onCompanionMediaProjectionGranted() {
        val app = getApplication<Application>()
        companionSessionManager.confirmMediaProjectionConsent()
        runCatching {
            ContextCompat.startForegroundService(app, Intent(app, CompanionScreenShareService::class.java))
        }
        _companionState.value = _companionState.value.copy(
            mediaProjectionActive = true,
            statusMessage = "MediaProjection consent granted. Foreground service notification active."
        )
    }

    fun onCompanionMediaProjectionDenied() {
        _companionState.value = _companionState.value.copy(
            mediaProjectionActive = false,
            statusMessage = "Screen share consent denied by user."
        )
    }

    fun onCompanionSafFilePicked(name: String?) {
        if (name.isNullOrBlank()) return
        _companionState.value = _companionState.value.copy(
            selectedFileName = name,
            statusMessage = "Authorized SAF file selected: $name"
        )
    }

    fun stopCompanionSession() {
        val app = getApplication<Application>()
        companionProtocolClient.disconnect()
        companionSessionManager.disconnect()
        screenShareCoordinator.stopSharing("Companion session disconnected.")
        runCatching {
            app.stopService(Intent(app, CompanionScreenShareService::class.java))
        }
        val nextPin = companionSessionManager.generatePairingPin()
        _companionState.value = _companionState.value.copy(
            pairingPin = nextPin,
            hasActiveSession = false,
            mediaProjectionActive = false,
            statusMessage = "Disconnected. Companion session and MediaProjection revoked."
        )
    }

    // Phase 04 — Screen Sharing & Companion Receivers actions
    fun refreshScreenShareReceivers() {
        screenShareCoordinator.refreshReceivers(
            devices = devices.value,
            discovered = discoveryState.value.devices,
            webDashboardUrl = settings.value.webDashboardUrl,
            hardware = hardware.value,
            isLowRamDevice = deviceCompatibility.value.isLowRamDevice,
            isLowBandwidthMode = settings.value.lowBandwidthMode
        )
    }

    fun selectScreenShareRole(role: ScreenShareRole) = screenShareCoordinator.selectRole(role)
    fun selectScreenShareReceiver(receiverId: String) = screenShareCoordinator.selectReceiver(receiverId)
    fun rotateScreenSharePin() { screenShareCoordinator.rotatePairingPin() }
    fun authorizeScreenSharePairing(submittedPin: String): Boolean =
        screenShareCoordinator.authorizeReceiverPairing(submittedPin)
    fun prepareScreenShareConsent(): Boolean = screenShareCoordinator.prepareForUserConsent()

    fun onScreenShareConsentGranted(resultCode: Int, data: Intent?) {
        val app = getApplication<Application>()
        ScreenShareTransportValidator.startForegroundIndicator(app)
        val projection = ScreenShareTransportValidator.obtainMediaProjectionSafely(app, resultCode, data)
        if (projection != null) {
            screenShareResourceManager.attachNativeProjection(projection) {
                liveVideoPipeline.stopSender()
                screenShareCoordinator.onPermissionRevoked()
                _companionState.value = _companionState.value.copy(mediaProjectionActive = false)
            }
        }
        screenShareCoordinator.onConsentGranted(
            hasWifi = hardware.value.hasWifi,
            isLowRamDevice = deviceCompatibility.value.isLowRamDevice
        )
        val snap = screenShareCoordinator.snapshot.value
        val receiver = snap.receivers.firstOrNull { it.id == snap.selectedReceiverId }
        val creds = screenShareCoordinator.activeSessionCredentials()
        if (receiver != null && creds != null) {
            liveVideoPipeline.startSenderPipeline(
                mediaProjection = projection,
                profile = snap.activeProfile,
                receiver = receiver,
                sessionId = creds.first,
                hmacSecretBase64 = creds.second
            )
        }
        _companionState.value = _companionState.value.copy(
            mediaProjectionActive = screenShareCoordinator.isCaptureActive(),
            statusMessage = "MediaProjection active — real H.264 encoder & encrypted transport started."
        )
    }

    fun onScreenShareConsentDenied() {
        liveVideoPipeline.stopSender()
        screenShareCoordinator.onConsentDenied()
        _companionState.value = _companionState.value.copy(mediaProjectionActive = false)
    }

    fun requestScreenShareKeyFrame() {
        liveVideoPipeline.requestKeyFrame()
    }

    fun attachScreenShareReceiverSurface(surface: android.view.Surface?) {
        liveVideoPipeline.attachReceiverSurface(surface)
    }

    fun startScreenShareReceiverListening(port: Int = VideoHandshakeAuth.DEFAULT_LAN_VIDEO_PORT) {
        val creds = screenShareCoordinator.activeSessionCredentials()
        if (creds == null) {
            showMessage("Authorize a pairing PIN session first before starting the video receiver.")
            return
        }
        liveVideoPipeline.startReceiverListening(
            sessionId = creds.first,
            hmacSecretBase64 = creds.second,
            port = port
        )
    }

    fun stopScreenShareReceiverListening() {
        liveVideoPipeline.stopReceiver()
    }

    fun stopScreenSharing() {
        liveVideoPipeline.stopSender()
        liveVideoPipeline.stopReceiver()
        screenShareCoordinator.stopSharing("Stopped by user.")
        _companionState.value = _companionState.value.copy(
            hasActiveSession = false,
            mediaProjectionActive = false,
            statusMessage = "Screen sharing stopped and resources released."
        )
    }

    fun saveWebDashboardUrl(rawUrl: String) = viewModelScope.launch {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            prefs.setWebDashboardUrl("")
            showMessage("Web Dashboard URL cleared.")
            return@launch
        }
        val valid = runCatching {
            val uri = URI(trimmed)
            "https".equals(uri.scheme, ignoreCase = true) && !uri.host.isNullOrBlank()
        }.getOrDefault(false)
        if (!valid) {
            showMessage("Enter a valid HTTPS Web Dashboard URL (e.g. https://192.168.1.50:8444).")
            return@launch
        }
        prefs.setWebDashboardUrl(trimmed)
        showMessage("Web Dashboard endpoint saved.")
    }

    fun testEcosystemEndpoint(endpoint: String, label: String) = viewModelScope.launch {
        val clean = endpoint.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
        val host = clean.substringBefore(":", "")
        val port = clean.substringAfterLast(":", "8443").toIntOrNull() ?: 8443
        if (host.isBlank() || port !in 1..65535) {
            _ecosystemPingStatus.value = "$label: Enter host:port (e.g. 192.168.1.50:8443) or HTTPS URL."
            return@launch
        }
        _ecosystemPingStatus.value = "Testing TCP reachability to $host:$port…"
        val (ok, latency) = adapters.pingHost(host, port)
        val msg = if (ok) {
            "$label reachable at $host:$port (${latency}ms)."
        } else {
            "$label unreachable at $host:$port (${latency}ms). Verify LAN host and TLS receiver service."
        }
        _ecosystemPingStatus.value = msg
        showMessage(msg)
    }

    // Live Wi-Fi Device Scanner actions
    private var isScannerUiActive: Boolean = false

    fun refreshWifiNetworkSnapshot() {
        val snapshot = runCatching { wifiScanner.inspectWifiNetwork() }.getOrNull() ?: return
        val prev = _wifiScanState.value
        val hadDevices = prev.devices.isNotEmpty()
        val sameNet = WifiScannerLogic.isSameWifiNetwork(
            prevBssid = prev.network.bssid,
            prevSsid = prev.network.ssid,
            prevGatewayIp = prev.network.gatewayIp,
            prevSubnetCidr = prev.network.subnetCidr,
            curr = snapshot
        )
        val updatedDevices = when {
            !hadDevices -> prev.devices
            !snapshot.isConnectedToWifi -> prev.devices.map {
                it.copy(status = com.example.data.model.WifiDeviceStatus.OFFLINE, latencyMs = null)
            }
            prev.network.subnetCidr != null && !sameNet -> emptyList()
            else -> prev.devices
        }
        val clearedDetail = if (updatedDevices.isEmpty() && prev.devices.isNotEmpty()) null else prev.selectedDetailDeviceId
        val nextStage = if (prev.network.subnetCidr != null && snapshot.isConnectedToWifi && !sameNet && hadDevices) {
            "Switched Wi-Fi network (${snapshot.ssid ?: snapshot.subnetCidr}). Tap Scan Now."
        } else prev.scanStageMessage
        _wifiScanState.value = prev.copy(
            network = snapshot,
            devices = updatedDevices,
            selectedDetailDeviceId = clearedDetail,
            scanStageMessage = nextStage
        )
    }

    fun scanWifiNetworkNow(): Job {
        wifiScanJob?.cancel()
        val job = viewModelScope.launch {
            val previousState = _wifiScanState.value
            _wifiScanState.value = previousState.copy(
                isScanning = true,
                scanProgress = 0.04f,
                scanStageMessage = "Starting Wi-Fi live scan…"
            )
            try {
                val (snapshot, updatedDevices) = wifiScanner.scanConnectedWifi(
                    previousDevices = previousState.devices,
                    previousNetwork = previousState.network,
                    onProgress = { progress, stage ->
                        _wifiScanState.value = _wifiScanState.value.copy(
                            isScanning = true,
                            scanProgress = progress,
                            scanStageMessage = stage
                        )
                    }
                )
                val completedAt = System.currentTimeMillis()
                val onlineCount = updatedDevices.count {
                    it.status == com.example.data.model.WifiDeviceStatus.ONLINE
                }
                val finalMessage = if (!snapshot.isConnectedToWifi) {
                    "Not connected to Wi-Fi."
                } else {
                    "Scan complete: $onlineCount online • ${updatedDevices.size} total device(s)."
                }
                _wifiScanState.value = _wifiScanState.value.copy(
                    network = snapshot,
                    devices = updatedDevices,
                    isScanning = false,
                    scanProgress = 1f,
                    scanStageMessage = finalMessage,
                    lastScanCompletedMs = completedAt
                )
            } catch (e: CancellationException) {
                _wifiScanState.value = _wifiScanState.value.copy(
                    isScanning = false,
                    scanStageMessage = "Wi-Fi scan stopped."
                )
                throw e
            } catch (e: Exception) {
                _wifiScanState.value = _wifiScanState.value.copy(
                    isScanning = false,
                    scanProgress = 0f,
                    scanStageMessage = "Scan failed: ${e.localizedMessage ?: "Network unavailable"}"
                )
            }
        }
        wifiScanJob = job
        return job
    }

    fun stopWifiScanNow() {
        wifiScanJob?.cancel()
        wifiScanJob = null
        _wifiScanState.value = _wifiScanState.value.copy(
            isScanning = false,
            scanProgress = 0f,
            scanStageMessage = "Wi-Fi scan cancelled by user."
        )
    }

    fun setWifiAutoRefreshInterval(seconds: Int) {
        val clamped = if (seconds in listOf(0, 30, 60)) seconds else 0
        _wifiScanState.value = _wifiScanState.value.copy(autoRefreshIntervalSeconds = clamped)
        restartWifiAutoRefreshIfEligible()
    }

    fun setWifiScannerLifecycleActive(active: Boolean) {
        isScannerUiActive = active
        if (!active) {
            wifiAutoRefreshJob?.cancel()
            wifiAutoRefreshJob = null
            wifiScanJob?.cancel()
            wifiScanJob = null
            if (_wifiScanState.value.isScanning) {
                _wifiScanState.value = _wifiScanState.value.copy(
                    isScanning = false,
                    scanStageMessage = "Paused while scanner is in background."
                )
            }
        } else {
            refreshWifiNetworkSnapshot()
            restartWifiAutoRefreshIfEligible()
        }
    }

    private fun restartWifiAutoRefreshIfEligible() {
        wifiAutoRefreshJob?.cancel()
        wifiAutoRefreshJob = null
        val interval = _wifiScanState.value.autoRefreshIntervalSeconds
        if (interval > 0 && isScannerUiActive) {
            wifiAutoRefreshJob = viewModelScope.launch {
                while (isActive) {
                    delay(interval * 1_000L)
                    if (isScannerUiActive && !_wifiScanState.value.isScanning) {
                        scanWifiNetworkNow().join()
                    }
                }
            }
        }
    }

    fun updateWifiSearchQuery(query: String) {
        _wifiScanState.value = _wifiScanState.value.copy(searchQuery = query)
    }

    fun updateWifiStatusFilter(filter: WifiScanFilter) {
        _wifiScanState.value = _wifiScanState.value.copy(statusFilter = filter)
    }

    fun updateWifiTypeFilter(type: WifiDeviceType?) {
        _wifiScanState.value = _wifiScanState.value.copy(typeFilter = type)
    }

    fun updateWifiSortBy(sort: WifiScanSort) {
        _wifiScanState.value = _wifiScanState.value.copy(sortBy = sort)
    }

    fun openWifiDeviceDetail(deviceId: String?) {
        _wifiScanState.value = _wifiScanState.value.copy(selectedDetailDeviceId = deviceId)
    }

    fun importScannedWifiDevice(host: WifiLiveDevice) {
        val peer = WifiScannerLogic.toDiscoveredDevice(host)
        addDiscoveredDevice(peer)
    }

    fun importAndRequestPairing(host: WifiLiveDevice) = viewModelScope.launch {
        val peer = WifiScannerLogic.toDiscoveredDevice(host)
        val created = repository.addDiscoveredDevice(
            peer = peer,
            homeId = settings.value.activeHomeId,
            roomId = rooms.value.firstOrNull()?.id
        )
        _selectedDeviceId.value = created.id
        enqueueIfSignedIn { uid -> cloudRepo?.enqueueDeviceOp(uid, created) }
        createPairingChallenge(created)
    }

    fun prefillWebDashboardFromWifi(host: WifiLiveDevice) {
        saveWebDashboardUrl(host.suggestedEndpoint)
    }

    // Phase 02 Universal Device Discovery actions (strictly local-only; zero cloud upload)
    private fun pairedAddressesSnapshot(): Set<String> =
        devices.value.filter { it.isPaired && it.address.isNotBlank() }.map { it.address }.toSet()

    private fun syncPairedDevicesIntoDiscoveryLocalOnly() {
        val unifiedPaired = devices.value.filter { it.isPaired }.map { d ->
            val isBt = d.protocol.contains("BLUETOOTH", ignoreCase = true) || d.protocol.equals("BLE", ignoreCase = true)
            val idRes = if (isBt) {
                DeviceIdentificationEngine.identifyBluetoothDevice(
                    rawName = d.name,
                    majorDeviceClass = null,
                    isBle = d.protocol.equals("BLE", ignoreCase = true),
                )
            } else {
                DeviceIdentificationEngine.identifyNetworkDevice(
                    rawName = d.name,
                    ipAddress = d.address.substringBefore(":"),
                    gatewayIp = null,
                    macAddress = null,
                    hostName = null,
                    serverBanner = "${d.brand} ${d.model}",
                    services = listOf(d.protocol),
                    openPorts = listOfNotNull(d.address.substringAfter(":", "").toIntOrNull()),
                )
            }
            UnifiedDiscoveredDevice(
                id = "saved_${d.id}",
                dedupeKey = DeviceRepository.buildDedupeKey(
                    ipAddress = if (!isBt) d.address.substringBefore(":").takeIf { it.contains(".") } else null,
                    bluetoothAddress = if (isBt) d.address.takeIf { it.contains(":") } else null,
                    fallbackId = d.id,
                ),
                name = d.name,
                manufacturer = d.brand.takeIf { it.isNotBlank() } ?: idRes.manufacturer,
                model = d.model.takeIf { it.isNotBlank() } ?: idRes.model,
                category = idRes.category,
                connectionType = if (isBt) DiscoveryConnectionType.BLUETOOTH else DiscoveryConnectionType.PAIRED_LOCAL,
                ipAddress = if (!isBt) d.address.substringBefore(":").takeIf { it.contains(".") } else null,
                macAddress = null,
                bluetoothAddress = if (isBt) d.address else null,
                discoverySources = listOf("Saved Paired Device"),
                pairingState = DiscoveryPairingState.PAIRED,
                connectionState = if (d.isOnline) DiscoveryConnectionState.AVAILABLE else DiscoveryConnectionState.DISCONNECTED,
                lastSeenMs = 0L,
                protocols = listOf(d.protocol),
                verifiedCapabilities = d.supportedCommandsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(6),
                isPaired = true,
                canForgetPaired = isBt,
                notes = listOf("Saved local profile."),
            )
        }
        discoveryCoordinator.syncLocalPairedSnapshots(unifiedPaired)
    }

    fun refreshUniversalDiscovery() {
        syncPairedDevicesIntoDiscoveryLocalOnly()
        discoveryCoordinator.refreshEnvironmentAndPaired(pairedAddressesSnapshot())
    }

    fun startUniversalDiscovery() {
        syncPairedDevicesIntoDiscoveryLocalOnly()
        discoveryCoordinator.startUniversalDiscovery(
            scope = viewModelScope,
            pairedAddresses = pairedAddressesSnapshot(),
        )
    }

    fun stopUniversalDiscovery() {
        discoveryCoordinator.stopDiscovery()
    }

    fun setDiscoverySectionFilter(filter: DiscoverySectionFilter) {
        discoveryCoordinator.setSectionFilter(filter)
    }

    fun openUniversalDiscoveryDetail(deviceId: String?) {
        discoveryCoordinator.selectDetailDevice(deviceId)
    }

    fun forgetPairedBluetoothDevice(device: UnifiedDiscoveredDevice) {
        val (_, msg) = discoveryCoordinator.forgetPairedBluetoothDevice(device)
        showMessage(msg)
    }

    override fun onCleared() {
        super.onCleared()
        wifiAutoRefreshJob?.cancel()
        wifiScanJob?.cancel()
        discoveryCoordinator.release()
        liveVideoPipeline.releaseAll()
        screenShareCoordinator.stopSharing("App session closed.")
        companionProtocolClient.disconnect(shutdownClient = true)
        syncAuditJob?.cancel()
        pendingQueueJob?.cancel()
        firebaseAuth?.removeAuthStateListener(authStateListener)
        voiceController.release()
    }
}
