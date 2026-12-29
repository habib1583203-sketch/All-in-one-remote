package com.example.intelligence

import androidx.compose.runtime.Immutable

/**
 * Phase 07 — Global Device Intelligence & Future Driver immutable domain models.
 * Keeps compatibility status and verification evidence strictly honest:
 * never fabricates brands, models, capabilities, or compatibility percentages.
 */
enum class IntelligenceCategory(val displayName: String) {
    SMART_TV("Smart TV"),
    ANDROID_TV("Android TV"),
    GOOGLE_TV("Google TV"),
    STREAMING_DEVICE("Streaming Device"),
    AIR_CONDITIONER("Air Conditioner"),
    FAN("Fan"),
    PROJECTOR("Projector"),
    MEDIA_PLAYER("Media Player"),
    WINDOWS_PC("Windows PC"),
    SMART_HOME("Smart Home Device"),
    NETWORK_DEVICE("Network Device"),
    UNKNOWN("Unknown Device")
}

/**
 * Strict honesty tiers distinguishing real verified integrations from planned profiles.
 */
enum class IntegrationTier(val displayLabel: String) {
    VERIFIED_WORKING("Verified Working"),
    IMPLEMENTED_UNVERIFIED("Implemented (Unverified)"),
    PROFILE_ONLY("Profile Only"),
    PLANNED("Planned Integration"),
    UNSUPPORTED("Unsupported")
}

enum class IdentificationConfidence(val displayLabel: String) {
    HIGH("High Confidence"),
    MEDIUM("Medium Confidence"),
    LOW("Low Confidence"),
    UNKNOWN("Unknown / Unverified")
}

enum class DriverHealthStatus(val displayLabel: String) {
    HEALTHY("Healthy"),
    DEGRADED("Degraded"),
    UNAVAILABLE("Unavailable"),
    DISABLED("Disabled"),
    MOCK_ONLY("Mock Testing Only"),
    ERROR("Error")
}

enum class DriverLifecycleState(val displayLabel: String) {
    REGISTERED("Registered"),
    INITIALIZED("Initialized"),
    CONNECTED("Connected"),
    DISCONNECTED("Disconnected"),
    SHUTDOWN("Shut Down"),
    DISABLED("Disabled"),
    FAILED("Failed")
}

@Immutable
data class DeviceCapabilityProfile(
    val profileId: String,
    val manufacturer: String?,
    val deviceName: String,
    val modelNumber: String?,
    val category: IntelligenceCategory,
    val supportedProtocols: List<String>,
    val supportedCommands: List<String>,
    val requiredHardware: String,
    val requiredPermissions: List<String>,
    val pairingRequirements: String,
    val firmwareVersion: String?,
    val integrationTier: IntegrationTier,
    val identificationConfidence: IdentificationConfidence,
    val compatibilityEvidence: String,
    val lastVerifiedAtMs: Long? = null,
    val isUnknownOrPartial: Boolean = false
) {
    val manufacturerDisplay: String
        get() = manufacturer?.takeIf { it.isNotBlank() && !it.startsWith("Unknown", ignoreCase = true) }
            ?: "Not available"

    val modelDisplay: String
        get() = modelNumber?.takeIf { it.isNotBlank() && !it.equals("Unknown", ignoreCase = true) }
            ?: "Not available"

    val firmwareDisplay: String
        get() = firmwareVersion?.takeIf { it.isNotBlank() && !it.equals("Unknown", ignoreCase = true) }
            ?: "Not available"
}

@Immutable
data class ManufacturerProfile(
    val id: String,
    val displayName: String,
    val aliases: List<String>,
    val categories: List<IntelligenceCategory>,
    val supportedProtocols: List<String>,
    val integrationTier: IntegrationTier,
    val apiPolicyNote: String,
    val limitations: String,
    val profileIds: List<String> = emptyList()
)

@Immutable
data class ProtocolCapabilityReport(
    val protocolId: String,
    val displayName: String,
    val implementationStatus: IntegrationTier,
    val hardwareAvailable: Boolean,
    val hardwareRequirements: String,
    val permissions: List<String>,
    val pairingRequirements: String,
    val supportedOperations: List<String>,
    val knownLimitations: String
)

@Immutable
data class NegotiatedControlState(
    val commandKey: String,
    val label: String,
    val enabled: Boolean,
    val reason: String,
    val requiresConfirmation: Boolean = false
)

@Immutable
data class NegotiatedCapabilities(
    val deviceId: String,
    val deviceName: String,
    val category: IntelligenceCategory,
    val activeDriverId: String?,
    val activeDriverName: String,
    val driverVersion: String,
    val driverHealth: DriverHealthStatus,
    val enabledControls: List<NegotiatedControlState>,
    val disabledControls: List<NegotiatedControlState>,
    val overallStatusMessage: String,
    val lastVerifiedAtMs: Long? = null
)

@Immutable
data class CompatibilityFactor(
    val label: String,
    val satisfied: Boolean,
    val detail: String
)

/**
 * Transparent compatibility evaluation with zero invented percentages.
 * When evidence is incomplete, statusLabel explicitly reads "Compatibility not yet verified."
 */
@Immutable
data class CompatibilityEvaluation(
    val isVerified: Boolean,
    val integrationTier: IntegrationTier,
    val statusLabel: String,
    val summary: String,
    val factors: List<CompatibilityFactor>,
    val missingRequirements: List<String>
) {
    companion object {
        const val UNVERIFIED_LABEL = "Compatibility not yet verified."
    }
}

@Immutable
data class DriverDiagnosticReport(
    val deviceId: String,
    val deviceName: String,
    val detectedManufacturer: String,
    val verifiedModel: String,
    val category: IntelligenceCategory,
    val connectionMethod: String,
    val driverId: String,
    val driverName: String,
    val driverVersion: String,
    val supportedCapabilities: List<String>,
    val requiredHardware: String,
    val permissionStatus: String,
    val pairingStatus: String,
    val driverHealth: DriverHealthStatus,
    val lifecycleState: DriverLifecycleState,
    val lastSuccessfulCommand: String?,
    val lastCommandTimestampMs: Long?,
    val verificationStatus: IntegrationTier,
    val compatibility: CompatibilityEvaluation,
    val knownLimitations: String,
    val isDriverEnabled: Boolean
)
