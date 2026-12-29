package com.example.core.contracts

/**
 * Phase 01 Foundation — Modular Architecture Contracts.
 *
 * Defines clean, lightweight interfaces representing the eleven logical modules
 * of the ALL IN ONE REMOTE platform. Concrete implementations are supplied by
 * existing subsystems today and expanded incrementally in Phases 02–10 without
 * coupling UI screens to transport, cloud, or OS-specific details.
 */

/** 1. Android Main App bootstrap and lifecycle contract. */
interface AppBootstrapContract {
    val applicationId: String
    val versionName: String
    fun onProcessCreated(timestampElapsedMs: Long)
    fun onFirstFrameRendered(timestampElapsedMs: Long)
    fun onMemoryPressure(level: Int)
}

/** 2. Universal Device Discovery Engine contract. */
interface DiscoveryEngineContract {
    val engineId: String
    val supportsBackgroundRefresh: Boolean
    suspend fun startDiscovery()
    suspend fun stopDiscovery()
}

/** 3. Universal Remote Control Engine contract. */
interface RemoteControlEngineContract {
    val engineId: String
    suspend fun dispatchCommand(deviceId: String, commandKey: String): Result<Unit>
    fun supportsProtocol(protocolId: String): Boolean
}

/** 4. Android Screen Sharing contract. */
interface ScreenShareContract {
    val requiresUserConsent: Boolean
    fun isCaptureActive(): Boolean
    fun stopCapture()
}

/** 5. Windows Receiver integration contract. */
interface WindowsReceiverContract {
    val defaultPort: Int
    val protocolVersion: String
    fun buildPairingHint(hostIp: String, port: Int): String
}

/** 6. Gemini AI integration contract. */
interface AiAssistantContract {
    val providerId: String
    val requiresNetwork: Boolean
    fun supportsMultimodalInput(): Boolean
}

/** 7. Cloud & Local Database contract. */
interface DataStoreSyncContract {
    val localSchemaVersion: Int
    val cloudDatabaseId: String
    val supportsOfflineFirst: Boolean
}

/** 8. Global Device Compatibility Registry contract. */
interface CompatibilityRegistryContract {
    val supportedMinApi: Int
    fun detectCurrentManufacturerBucket(): String
    fun isGooglePlayServicesAvailable(): Boolean
}

/** 9. Driver & Protocol Module System contract. */
interface ProtocolDriverModuleContract {
    val moduleId: String
    val protocolFamily: String
    val isBuiltIn: Boolean
}

/** 10. Security, Permissions & Privacy contract. */
interface SecurityPolicyContract {
    val requiresExplicitConsentForSensitiveActions: Boolean
    val enforcesCleartextDisabled: Boolean
    val collectsExternalAnalytics: Boolean
}

/** 11. Testing & Diagnostics contract. */
interface DiagnosticsContract {
    fun recordPhaseTiming(label: String, durationMs: Long)
    fun recordError(label: String, message: String)
    fun exportSummaryText(): String
}

/** Canonical immutable registry summary for Phase 01 inspection & diagnostics. */
data class PlatformModuleDescriptor(
    val number: Int,
    val name: String,
    val contractName: String,
    val phase01Status: String,
)

object PlatformArchitectureCatalog {
    val modules: List<PlatformModuleDescriptor> = listOf(
        PlatformModuleDescriptor(1, "Android Main App", "AppBootstrapContract", "Foundation Active"),
        PlatformModuleDescriptor(2, "Universal Device Discovery Engine", "DiscoveryEngineContract", "Contract + Live Wi-Fi Scanner"),
        PlatformModuleDescriptor(3, "Universal Remote Control Engine", "RemoteControlEngineContract", "Contract + Existing Engine"),
        PlatformModuleDescriptor(4, "Android Screen Sharing", "ScreenShareContract", "Contract Reserved (Phase 02+)"),
        PlatformModuleDescriptor(5, "Windows Receiver Integration", "WindowsReceiverContract", "Contract + Existing Companion"),
        PlatformModuleDescriptor(6, "Gemini AI Integration", "AiAssistantContract", "Contract + Existing AI Layer"),
        PlatformModuleDescriptor(7, "Cloud & Local Database", "DataStoreSyncContract", "Room v3 + Firestore Preserved"),
        PlatformModuleDescriptor(8, "Global Device Compatibility Registry", "CompatibilityRegistryContract", "Active Runtime Detector"),
        PlatformModuleDescriptor(9, "Driver & Protocol Module System", "ProtocolDriverModuleContract", "Contract Reserved (Phase 02+)"),
        PlatformModuleDescriptor(10, "Security, Permissions & Privacy", "SecurityPolicyContract", "Active Consent & Policies"),
        PlatformModuleDescriptor(11, "Testing & Diagnostics", "DiagnosticsContract", "Active Startup Metrics"),
    )
}
