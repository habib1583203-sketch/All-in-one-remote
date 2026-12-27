package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.GeminiRemoteAi
import com.example.ai.VoiceController
import com.example.ai.VoiceUiState
import com.example.cloud.CloudSyncAudit
import com.example.cloud.CloudSyncRepository
import com.example.cloud.CloudSyncUiState
import com.example.cloud.CloudUserInfo
import com.example.cloud.GoogleAuthManager
import com.example.cloud.friendlyCloudError
import com.example.companion.CompanionProtocolClient
import com.example.companion.CompanionScope
import com.example.companion.CompanionScreenShareService
import com.example.companion.CompanionSessionManager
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
import com.example.data.model.AiPlanResult
import com.example.data.model.AppLanguage
import com.example.data.model.CommandExecutionResult
import com.example.data.model.CommandSource
import com.example.data.model.DiscoveredDevice
import com.example.data.model.HardwareCapabilities
import com.example.data.model.PairingChallenge
import com.example.data.model.PeerRole
import com.example.data.model.PermissionScope
import com.example.data.model.PlannedCommand
import com.example.data.model.UserRole
import com.example.data.repository.RemoteRepository
import com.example.engine.CentralRemoteEngine
import com.example.engine.LocalCommandInterpreter
import com.example.engine.ProtocolAdapters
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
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

    private val _diagnostics = MutableStateFlow(engine.diagnoseEnvironment())
    val diagnostics: StateFlow<List<String>> = _diagnostics.asStateFlow()

    private val _selectedDeviceId = MutableStateFlow<String?>("dev_living_tv")
    val selectedDeviceId: StateFlow<String?> = _selectedDeviceId.asStateFlow()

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

    val installedVersionName: String get() = updateManager.installedVersionName()
    val installedVersionCode: Int get() = updateManager.installedVersionCode()
    val configuredUpdateRepo: String get() = updateManager.configuredRepository()

    private var syncAuditJob: Job? = null
    private var pendingQueueJob: Job? = null

    private val authStateListener = FirebaseAuth.AuthStateListener { auth ->
        bindCloudSession(auth.currentUser)
    }

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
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
    }

    private fun bindCloudSession(user: FirebaseUser?) {
        syncAuditJob?.cancel()
        pendingQueueJob?.cancel()
        if (user == null) {
            _cloudUser.value = null
            _pendingSyncCount.value = 0
            _syncAudit.value = emptyList()
            _syncStatus.value = CloudSyncUiState.SignedOut
            return
        }
        _cloudUser.value = CloudUserInfo(
            uid = user.uid,
            displayName = user.displayName ?: user.email?.substringBefore("@") ?: "Remote User",
            email = user.email
        )
        if (_syncStatus.value is CloudSyncUiState.SignedOut) {
            _syncStatus.value = CloudSyncUiState.Idle
        }
        val repo = cloudRepo ?: return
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
        _hardware.value = adapters.inspectHardware()
        _diagnostics.value = engine.diagnoseEnvironment(
            activeSessionCount = sessions.value.size,
            pendingOfflineSyncCount = _pendingSyncCount.value,
            isCloudSignedIn = _cloudUser.value != null,
            offlineModeEnabled = settings.value.offlineMode
        )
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
    fun setActiveHome(homeId: String) = viewModelScope.launch { prefs.setActiveHomeId(homeId) }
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
        if (name.isNotBlank()) repository.addHome(name)
    }

    fun addRoom(homeId: String, name: String) = viewModelScope.launch {
        if (name.isNotBlank()) repository.addRoom(homeId, name)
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
        showMessage("Session disconnected for ${session.peerName}")
    }

    fun disconnectAll() = viewModelScope.launch {
        repository.disconnectAllSessions()
        showMessage("All sessions revoked.")
    }

    // Command Execution with 2-Step Gate
    fun sendCommand(
        device: DeviceEntity,
        action: String,
        parameter: String = "",
        source: CommandSource = CommandSource.USER,
        confirmed: Boolean = false
    ) = viewModelScope.launch {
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
            _lastCommandResult.value = result
            showMessage("${result.status.displayLabel}: ${result.detail}")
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

    // AI + Offline Fallback + Voice
    fun submitAiRequest(prompt: String, requestStructuredPlan: Boolean = true) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) return
        val s = settings.value
        val forceOffline = s.offlineMode || !s.aiEnabled || _aiModeUseOffline.value || !hardware.value.isOnline

        if (forceOffline) {
            val offlinePlan = LocalCommandInterpreter.interpret(trimmed, devices.value)
            _aiState.value = AiUiState.Success(
                text = offlinePlan.summary,
                model = offlinePlan.modelUsed,
                plan = offlinePlan
            )
            if (s.ttsEnabled) voiceController.speak(offlinePlan.summary, s.language)
            return
        }

        viewModelScope.launch {
            _aiState.value = AiUiState.Loading
            try {
                if (requestStructuredPlan) {
                    val plan = geminiAi.planCommands(trimmed, devices.value, s.language)
                    _aiState.value = AiUiState.Success(plan.summary, plan.modelUsed, plan)
                    if (s.ttsEnabled) voiceController.speak(plan.summary, s.language)
                } else {
                    val (answer, usedModel) = geminiAi.streamAnswer(
                        prompt = trimmed,
                        devices = devices.value,
                        language = s.language,
                        onChunk = { partial ->
                            _aiState.value = AiUiState.Streaming(partial, "Streaming…")
                        }
                    )
                    if (answer.isBlank()) {
                        _aiState.value = AiUiState.Error("Gemini returned an empty response.")
                    } else {
                        _aiState.value = AiUiState.Success(answer, usedModel)
                        if (s.ttsEnabled) voiceController.speak(answer.take(240), s.language)
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI timed out after fallback", e)
                _aiState.value = AiUiState.Error(
                    "AI request timed out. You can run the command with the Offline Engine instead."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini AI request failed", e)
                _aiState.value = AiUiState.Error(
                    e.localizedMessage ?: "Gemini AI request failed. Check network or switch to Offline Engine."
                )
            }
        }
    }

    fun runWithOfflineEngine(prompt: String) {
        val offlinePlan = LocalCommandInterpreter.interpret(prompt, devices.value)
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

    fun pushToCloud() = viewModelScope.launch {
        val repo = cloudRepo ?: return@launch
        if (_cloudUser.value == null) {
            showMessage("Sign in with Google first to sync to the cloud.")
            return@launch
        }
        _syncStatus.value = CloudSyncUiState.Syncing("Pushing local profiles & preferences…")
        val res = repo.pushAllLocalState(
            settings = settings.value,
            devices = devices.value,
            groups = groups.value,
            automations = automations.value
        )
        res.onSuccess { summary ->
            _syncStatus.value = CloudSyncUiState.Success(summary)
            showMessage(summary.message)
        }.onFailure { err ->
            val msg = friendlyCloudError(err)
            _syncStatus.value = CloudSyncUiState.Error(msg)
            showMessage(msg)
        }
    }

    fun pullFromCloud() = viewModelScope.launch {
        val repo = cloudRepo ?: return@launch
        if (_cloudUser.value == null) {
            showMessage("Sign in with Google first to pull cloud data.")
            return@launch
        }
        _syncStatus.value = CloudSyncUiState.Syncing("Pulling your private cloud data…")
        val res = repo.pullCloudState { lang, theme, highContrast, lowBandwidth, twoStep, retention ->
            prefs.setLanguage(lang)
            prefs.setThemeMode(theme)
            prefs.setHighContrast(highContrast)
            prefs.setLowBandwidthMode(lowBandwidth)
            prefs.setTwoStepSensitive(twoStep)
            prefs.setRetentionDays(retention)
        }
        res.onSuccess { summary ->
            _syncStatus.value = CloudSyncUiState.Success(summary)
            showMessage(summary.message)
        }.onFailure { err ->
            val msg = friendlyCloudError(err)
            _syncStatus.value = CloudSyncUiState.Error(msg)
            showMessage(msg)
        }
    }

    fun flushOfflineQueue() = viewModelScope.launch {
        val repo = cloudRepo ?: return@launch
        if (_cloudUser.value == null) {
            showMessage("Sign in with Google first to flush queued changes.")
            return@launch
        }
        _syncStatus.value = CloudSyncUiState.Syncing("Flushing offline sync queue…")
        val res = repo.flushOfflineQueue()
        res.onSuccess { summary ->
            _syncStatus.value = CloudSyncUiState.Success(summary)
            showMessage(summary.message)
        }.onFailure { err ->
            val msg = friendlyCloudError(err)
            _syncStatus.value = CloudSyncUiState.Error(msg)
            showMessage(msg)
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

    override fun onCleared() {
        super.onCleared()
        companionProtocolClient.disconnect()
        syncAuditJob?.cancel()
        pendingQueueJob?.cancel()
        firebaseAuth?.removeAuthStateListener(authStateListener)
        voiceController.release()
    }
}
