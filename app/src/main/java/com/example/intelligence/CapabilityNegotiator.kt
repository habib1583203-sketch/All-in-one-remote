package com.example.intelligence

import com.example.data.local.DeviceEntity
import com.example.data.model.CompatibilityStatus
import com.example.data.model.HardwareCapabilities
import com.example.remote.CommandMappings
import com.example.remote.ProtocolAdapterRegistry
import com.example.remote.RemoteProtocol

/**
 * Phase 07 Intelligent Capability Negotiation Engine.
 * Executes the strict 7-step check before displaying or enabling any device control:
 * 1. Identify device
 * 2. Check verified device profile
 * 3. Check active connection
 * 4. Check supported commands
 * 5. Check required permissions
 * 6. Check pairing and authorization
 * 7. Enable only verified and available controls
 */
object CapabilityNegotiator {

    fun negotiate(
        device: DeviceEntity,
        hardware: HardwareCapabilities,
        driverRegistry: DriverRegistry,
        hasActiveSession: Boolean,
        permissionGranted: Boolean
    ): NegotiatedCapabilities {
        // 1. Identify device & 2. Check verified profile
        val profile = DeviceIntelligenceEngine.buildProfileFor(device, hardware, driverRegistry)
        val protocol = ProtocolAdapterRegistry.resolvePrimaryProtocol(device)
        val driverEntry = driverRegistry.findBestDriver(protocol, profile.category)
        val driver = driverEntry?.driver

        // 3. Active connection / hardware readiness
        val hwAvailable = when (protocol) {
            RemoteProtocol.INFRARED -> hardware.hasIrEmitter
            RemoteProtocol.BLUETOOTH_CLASSIC -> hardware.hasBluetooth && hardware.isBluetoothEnabled
            RemoteProtocol.BLUETOOTH_LE -> hardware.hasBle && hardware.isBluetoothEnabled
            else -> hardware.hasWifi || hardware.isOnline
        }
        val isOnlineOrIr = hwAvailable && (protocol == RemoteProtocol.INFRARED || device.isOnline)

        // 4. Candidate commands strictly from the device's verified profile CSV (never invented!)
        val candidateCommands = profile.supportedCommands

        val enabled = mutableListOf<NegotiatedControlState>()
        val disabled = mutableListOf<NegotiatedControlState>()

        val globalBlockReason: String? = when {
            device.compatStatus.equals(CompatibilityStatus.NOT_SUPPORTED.name, ignoreCase = true) ->
                "Device is not supported without compatible external hardware."
            driverEntry == null ->
                "No driver registered for ${protocol.displayName}."
            !driverEntry.enabled ->
                "Driver '${driverEntry.driver.driverName}' is disabled."
            driver?.integrationTier == IntegrationTier.PROFILE_ONLY ||
                driver?.integrationTier == IntegrationTier.PLANNED ->
                "Integration is profile-only; official SDK or bridge hardware required."
            // 5. Permissions
            !permissionGranted && protocol != RemoteProtocol.INFRARED ->
                "Required Android runtime permission not granted."
            // 6. Pairing & authorization
            protocol.requiresExplicitPairing && (!device.isPaired || !hasActiveSession) ->
                "Explicit user pairing and active authorization required."
            // 3. Hardware & connectivity
            !hwAvailable ->
                if (protocol == RemoteProtocol.INFRARED) "No built-in IR blaster detected."
                else "Required hardware (${protocol.displayName}) is unavailable or offline."
            !isOnlineOrIr ->
                "Device is currently offline or unreachable."
            else -> null
        }

        // 7. Enable only verified and available controls
        candidateCommands.forEach { cmd ->
            val driverSupports = driver?.validateCapability(cmd) ?: false
            val sensitive = CommandMappings.isSensitiveCommand(cmd, device.isSensitive)
            val block = globalBlockReason ?: if (!driverSupports) {
                "Unsupported by driver '${driver?.driverName}'."
            } else null

            val control = NegotiatedControlState(
                commandKey = cmd,
                label = CommandMappings.displayLabel(cmd),
                enabled = block == null,
                reason = block ?: "Available via ${driver?.driverName}",
                requiresConfirmation = sensitive
            )
            if (control.enabled) enabled += control else disabled += control
        }

        val overallMessage = when {
            candidateCommands.isEmpty() ->
                "Compatibility not yet verified — no verified commands available."
            enabled.isNotEmpty() ->
                "${enabled.size} control(s) ready via ${driver?.driverName ?: "driver"}."
            else ->
                globalBlockReason ?: "No controls currently available."
        }

        return NegotiatedCapabilities(
            deviceId = device.id,
            deviceName = profile.deviceName,
            category = profile.category,
            activeDriverId = driver?.driverId,
            activeDriverName = driver?.driverName ?: "No Driver",
            driverVersion = driver?.version ?: "—",
            driverHealth = when {
                driverEntry == null -> DriverHealthStatus.UNAVAILABLE
                !driverEntry.enabled -> DriverHealthStatus.DISABLED
                else -> driverEntry.driver.healthStatus
            },
            enabledControls = enabled,
            disabledControls = disabled,
            overallStatusMessage = overallMessage,
            lastVerifiedAtMs = profile.lastVerifiedAtMs
        )
    }
}
