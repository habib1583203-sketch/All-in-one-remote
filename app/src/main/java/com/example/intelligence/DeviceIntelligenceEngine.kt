package com.example.intelligence

import com.example.data.local.DeviceCatalogSeed
import com.example.data.local.DeviceEntity
import com.example.data.local.TrustedSessionEntity
import com.example.data.model.CompatibilityStatus
import com.example.data.model.HardwareCapabilities
import com.example.data.model.ProtocolType
import com.example.discovery.UnifiedDiscoveredDevice
import com.example.discovery.UniversalDeviceCategory
import com.example.remote.CommandMappings
import com.example.remote.IrProfileManager
import com.example.remote.ProtocolAdapterRegistry
import com.example.remote.RemoteProtocol

/**
 * Phase 07 Global Device Intelligence Engine.
 * Reuses Phase 02–03 registries (DeviceCatalogSeed, CommandMappings, ProtocolAdapterRegistry,
 * IrProfileManager) without duplicating functionality.
 *
 * Strict honesty rules:
 * - Never invents manufacturer, model, firmware, protocol, or compatibility percentages.
 * - Unknown devices remain marked UNKNOWN / partially identified.
 * - Insufficient evidence returns CompatibilityEvaluation.UNVERIFIED_LABEL ("Compatibility not yet verified.").
 */
object DeviceIntelligenceEngine {

    fun classifyCategory(device: DeviceEntity): IntelligenceCategory {
        val blob = "${device.name} ${device.brand} ${device.model} ${device.profileId} ${device.category}".lowercase()
        return when {
            device.protocol == ProtocolType.WINDOWS_RECEIVER.name ||
                "windows receiver" in blob || "windows pc" in blob ||
                "desktop" in blob || "laptop" in blob || "workstation" in blob -> IntelligenceCategory.WINDOWS_PC
            "google tv" in blob -> IntelligenceCategory.GOOGLE_TV
            "android tv" in blob -> IntelligenceCategory.ANDROID_TV
            "projector" in blob -> IntelligenceCategory.PROJECTOR
            "streaming" in blob || "chromecast" in blob || "roku" in blob ||
                "fire tv" in blob || "mi box" in blob || "tv box" in blob -> IntelligenceCategory.STREAMING_DEVICE
            "fan" in blob -> IntelligenceCategory.FAN
            "ac" in blob || "air conditioner" in blob || "thermostat" in blob ||
                "hvac" in blob || device.category.equals("CLIMATE", ignoreCase = true) -> IntelligenceCategory.AIR_CONDITIONER
            "tv" in blob || "television" in blob || "oled" in blob || "qled" in blob ||
                "bravia" in blob || "webos" in blob || "tizen" in blob -> IntelligenceCategory.SMART_TV
            "speaker" in blob || "soundbar" in blob || "media player" in blob ||
                "blu-ray" in blob -> IntelligenceCategory.MEDIA_PLAYER
            "router" in blob || "gateway" in blob || "printer" in blob -> IntelligenceCategory.NETWORK_DEVICE
            device.category.equals("LIGHTING", ignoreCase = true) ||
                device.category.equals("SECURITY", ignoreCase = true) ||
                device.category.equals("APPLIANCES", ignoreCase = true) ||
                "bulb" in blob || "light" in blob || "plug" in blob || "lock" in blob ||
                "camera" in blob || "sensor" in blob || "companion" in blob -> IntelligenceCategory.SMART_HOME
            else -> IntelligenceCategory.UNKNOWN
        }
    }

    fun classifyDiscoveredCategory(device: UnifiedDiscoveredDevice): IntelligenceCategory {
        val blob = "${device.name} ${device.manufacturer.orEmpty()} ${device.model.orEmpty()} ${device.protocols.joinToString(" ")}".lowercase()
        return when (device.category) {
            UniversalDeviceCategory.SMART_TV -> when {
                "google tv" in blob -> IntelligenceCategory.GOOGLE_TV
                "android tv" in blob -> IntelligenceCategory.ANDROID_TV
                else -> IntelligenceCategory.SMART_TV
            }
            UniversalDeviceCategory.COMPUTER -> IntelligenceCategory.WINDOWS_PC
            UniversalDeviceCategory.SMART_SPEAKER -> IntelligenceCategory.MEDIA_PLAYER
            UniversalDeviceCategory.ROUTER, UniversalDeviceCategory.PRINTER -> IntelligenceCategory.NETWORK_DEVICE
            UniversalDeviceCategory.IOT -> IntelligenceCategory.SMART_HOME
            UniversalDeviceCategory.MOBILE, UniversalDeviceCategory.UNKNOWN -> IntelligenceCategory.UNKNOWN
        }
    }

    /**
     * Conservative identification confidence based solely on actual evidence present.
     */
    fun identificationConfidence(
        manufacturer: String?,
        model: String?,
        category: IntelligenceCategory,
        hasCatalogMatch: Boolean
    ): IdentificationConfidence {
        val hasBrand = !manufacturer.isNullOrBlank() &&
            !manufacturer.startsWith("Unknown", ignoreCase = true) &&
            !manufacturer.startsWith("Not available", ignoreCase = true)
        val hasModel = !model.isNullOrBlank() &&
            !model.equals("Unknown", ignoreCase = true) &&
            !model.equals("Not available", ignoreCase = true)
        return when {
            hasBrand && hasModel && hasCatalogMatch && category != IntelligenceCategory.UNKNOWN -> IdentificationConfidence.HIGH
            hasBrand && category != IntelligenceCategory.UNKNOWN -> IdentificationConfidence.MEDIUM
            category != IntelligenceCategory.UNKNOWN || hasBrand -> IdentificationConfidence.LOW
            else -> IdentificationConfidence.UNKNOWN
        }
    }

    fun buildProfileFor(
        device: DeviceEntity,
        hardware: HardwareCapabilities,
        driverRegistry: DriverRegistry
    ): DeviceCapabilityProfile {
        val catalogProfile = DeviceCatalogSeed.profiles.firstOrNull { it.profileId == device.profileId }
        val category = classifyCategory(device)
        val matchedManufacturer = ManufacturerRegistry.matchManufacturer(
            device.brand,
            device.model,
            device.name,
            catalogProfile?.manufacturer
        )
        val primaryProtocol = ProtocolAdapterRegistry.resolvePrimaryProtocol(device)
        val supportedProtocols = ProtocolAdapterRegistry.supportedProtocolsFor(device).map { it.displayName }
        val driverEntry = driverRegistry.findBestDriver(primaryProtocol, category)
        val commands = CommandMappings.verifiedCommandsFor(device)

        val cleanManufacturer = matchedManufacturer?.displayName
            ?: device.brand.takeIf { it.isNotBlank() && !it.startsWith("Unknown", ignoreCase = true) && !it.equals("Universal IR", ignoreCase = true) }
        val cleanModel = device.model.takeIf {
            it.isNotBlank() && !it.equals("Unknown", ignoreCase = true) && !it.contains("Generic", ignoreCase = true)
        }

        val integrationTier = resolveIntegrationTier(device, driverEntry)
        val confidence = identificationConfidence(
            manufacturer = cleanManufacturer,
            model = cleanModel,
            category = category,
            hasCatalogMatch = catalogProfile != null
        )

        val requiredHardware = catalogProfile?.requiredHardware ?: when (primaryProtocol) {
            RemoteProtocol.INFRARED -> IrProfileManager.inspect(hardware).statusLabel
            RemoteProtocol.BLUETOOTH_CLASSIC, RemoteProtocol.BLUETOOTH_LE -> "Bluetooth radio"
            RemoteProtocol.WEBSOCKET -> "Same Wi-Fi / LAN with paired receiver"
            else -> "Authorized local Wi-Fi / LAN"
        }

        val requiredPermissions = driverEntry?.driver?.requiredPermissions ?: listOf("INTERNET")
        val pairingReq = catalogProfile?.connectionRequirements
            ?: if (primaryProtocol.requiresExplicitPairing) "Explicit user pairing approval required"
            else "Direct line-of-sight IR (no pairing protocol)"

        val evidence = catalogProfile?.evidenceNote
            ?: driverEntry?.driver?.knownLimitations
            ?: "Insufficient device evidence — profile unverified."

        val isPartial = cleanManufacturer == null || cleanModel == null || category == IntelligenceCategory.UNKNOWN

        return DeviceCapabilityProfile(
            profileId = device.profileId.ifBlank { "unknown_${device.id}" },
            manufacturer = cleanManufacturer,
            deviceName = device.name.ifBlank { "Unknown Device" },
            modelNumber = cleanModel,
            category = category,
            supportedProtocols = supportedProtocols,
            supportedCommands = commands,
            requiredHardware = requiredHardware,
            requiredPermissions = requiredPermissions,
            pairingRequirements = pairingReq,
            firmwareVersion = device.firmwareVersion.takeIf { it.isNotBlank() && !it.equals("Unknown", ignoreCase = true) },
            integrationTier = integrationTier,
            identificationConfidence = confidence,
            compatibilityEvidence = evidence,
            lastVerifiedAtMs = device.lastSeenAt.takeIf { it > 0L && device.testingStatus.equals("PASS", ignoreCase = true) },
            isUnknownOrPartial = isPartial
        )
    }

    fun buildProfileForDiscovered(device: UnifiedDiscoveredDevice): DeviceCapabilityProfile {
        val category = classifyDiscoveredCategory(device)
        val matchedManufacturer = ManufacturerRegistry.matchManufacturer(device.manufacturer, device.name, device.model)
        val cleanManufacturer = matchedManufacturer?.displayName
            ?: device.manufacturer?.takeIf { it.isNotBlank() && !it.startsWith("Unknown", ignoreCase = true) }
        val cleanModel = device.model?.takeIf { it.isNotBlank() }
        val confidence = identificationConfidence(
            manufacturer = cleanManufacturer,
            model = cleanModel,
            category = category,
            hasCatalogMatch = false
        )
        return DeviceCapabilityProfile(
            profileId = "disc_${device.id}",
            manufacturer = cleanManufacturer,
            deviceName = device.displayNameOrUnknown,
            modelNumber = cleanModel,
            category = category,
            supportedProtocols = device.protocols.ifEmpty { listOf("Unverified") },
            supportedCommands = emptyList(), // Discovery alone never implies verified remote control commands
            requiredHardware = "Authorized local network or Bluetooth radio",
            requiredPermissions = emptyList(),
            pairingRequirements = "Explicit user pairing approval required before control",
            firmwareVersion = null,
            integrationTier = if (category == IntelligenceCategory.UNKNOWN) IntegrationTier.UNSUPPORTED else IntegrationTier.PROFILE_ONLY,
            identificationConfidence = confidence,
            compatibilityEvidence = "Discovered via ${device.discoverySourceDisplay}. Control compatibility not yet verified.",
            lastVerifiedAtMs = null,
            isUnknownOrPartial = cleanManufacturer == null || cleanModel == null || category == IntelligenceCategory.UNKNOWN
        )
    }

    private fun resolveIntegrationTier(
        device: DeviceEntity,
        driverEntry: RegisteredDriverEntry?
    ): IntegrationTier = when {
        device.compatStatus.equals(CompatibilityStatus.NOT_SUPPORTED.name, ignoreCase = true) -> IntegrationTier.UNSUPPORTED
        device.testingStatus.equals("PASS", ignoreCase = true) &&
            device.compatStatus.equals(CompatibilityStatus.TESTED_SUPPORTED.name, ignoreCase = true) -> IntegrationTier.VERIFIED_WORKING
        driverEntry == null -> IntegrationTier.PLANNED
        else -> driverEntry.driver.integrationTier
    }

    /**
     * Transparent compatibility evaluation — NEVER invents percentage scores.
     */
    fun evaluateCompatibility(
        device: DeviceEntity,
        profile: DeviceCapabilityProfile,
        hardware: HardwareCapabilities,
        driverEntry: RegisteredDriverEntry?,
        hasActiveSession: Boolean,
        permissionGranted: Boolean
    ): CompatibilityEvaluation {
        val primaryProtocol = ProtocolAdapterRegistry.resolvePrimaryProtocol(device)
        val hwReady = when (primaryProtocol) {
            RemoteProtocol.INFRARED -> hardware.hasIrEmitter
            RemoteProtocol.BLUETOOTH_CLASSIC -> hardware.hasBluetooth && hardware.isBluetoothEnabled
            RemoteProtocol.BLUETOOTH_LE -> hardware.hasBle && hardware.isBluetoothEnabled
            else -> hardware.hasWifi || hardware.isOnline
        }
        val pairingSatisfied = !primaryProtocol.requiresExplicitPairing || (device.isPaired && hasActiveSession)
        val driverReady = driverEntry != null && driverEntry.enabled &&
            driverEntry.driver.integrationTier != IntegrationTier.PROFILE_ONLY &&
            driverEntry.driver.integrationTier != IntegrationTier.PLANNED &&
            driverEntry.driver.integrationTier != IntegrationTier.UNSUPPORTED
        val commandsPresent = profile.supportedCommands.isNotEmpty()
        val idSatisfied = profile.identificationConfidence == IdentificationConfidence.HIGH ||
            profile.identificationConfidence == IdentificationConfidence.MEDIUM

        val factors = listOf(
            CompatibilityFactor(
                label = "Device Identification",
                satisfied = idSatisfied,
                detail = profile.identificationConfidence.displayLabel
            ),
            CompatibilityFactor(
                label = "Protocol Hardware",
                satisfied = hwReady,
                detail = if (hwReady) "${primaryProtocol.displayName} available" else "Required hardware unavailable or disabled"
            ),
            CompatibilityFactor(
                label = "Driver Implementation",
                satisfied = driverReady,
                detail = driverEntry?.driver?.integrationTier?.displayLabel ?: "No driver registered"
            ),
            CompatibilityFactor(
                label = "Permissions",
                satisfied = permissionGranted,
                detail = if (permissionGranted) "Granted" else "Runtime permission missing"
            ),
            CompatibilityFactor(
                label = "Pairing / Authorization",
                satisfied = pairingSatisfied,
                detail = if (pairingSatisfied) "Authorized" else "Explicit pairing required"
            ),
            CompatibilityFactor(
                label = "Command Support",
                satisfied = commandsPresent,
                detail = if (commandsPresent) "${profile.supportedCommands.size} profile command(s)" else "No verified commands"
            )
        )

        val missing = buildList {
            if (!idSatisfied) add("Verified manufacturer/model identification missing")
            if (!hwReady) add("Required hardware (${primaryProtocol.displayName}) unavailable")
            if (!driverReady) add(
                driverEntry?.driver?.knownLimitations ?: "Production driver not yet implemented"
            )
            if (!permissionGranted) add("Required Android permission not granted")
            if (!pairingSatisfied) add("Explicit user pairing/authorization required")
            if (!commandsPresent) add("Verified command list unavailable")
            if (profile.integrationTier != IntegrationTier.VERIFIED_WORKING) {
                add("Physical hardware verification not yet completed")
            }
        }

        val isVerified = profile.integrationTier == IntegrationTier.VERIFIED_WORKING && missing.isEmpty()
        val label = when {
            profile.integrationTier == IntegrationTier.UNSUPPORTED -> "Unsupported Device"
            isVerified -> "Verified Compatible"
            else -> CompatibilityEvaluation.UNVERIFIED_LABEL
        }
        val summary = if (isVerified) {
            "Verified working on hardware with active authorization."
        } else {
            "Missing: ${missing.take(2).joinToString("; ")}."
        }

        return CompatibilityEvaluation(
            isVerified = isVerified,
            integrationTier = profile.integrationTier,
            statusLabel = label,
            summary = summary,
            factors = factors,
            missingRequirements = missing
        )
    }

    /**
     * Full honest audit of every protocol adapter including Matter & Thread.
     */
    fun auditAllProtocols(hardware: HardwareCapabilities): List<ProtocolCapabilityReport> = listOf(
        ProtocolCapabilityReport(
            protocolId = "infrared",
            displayName = "Infrared (IR)",
            implementationStatus = IntegrationTier.IMPLEMENTED_UNVERIFIED,
            hardwareAvailable = hardware.hasIrEmitter,
            hardwareRequirements = "Built-in ConsumerIrManager blaster or external USB-C/Wi-Fi IR hub",
            permissions = listOf("TRANSMIT_IR"),
            pairingRequirements = "None (line-of-sight)",
            supportedOperations = listOf("NEC 38kHz transmit (TV, AC, Fan reference frames)"),
            knownLimitations = if (hardware.hasIrEmitter) "One-way pulses cannot confirm receipt." else "No IR blaster detected on this phone."
        ),
        ProtocolCapabilityReport(
            protocolId = "wifi_lan",
            displayName = "Wi-Fi / LAN",
            implementationStatus = IntegrationTier.IMPLEMENTED_UNVERIFIED,
            hardwareAvailable = hardware.hasWifi,
            hardwareRequirements = "Same authorized Wi-Fi or Ethernet LAN",
            permissions = listOf("INTERNET", "ACCESS_WIFI_STATE", "ACCESS_NETWORK_STATE"),
            pairingRequirements = "Explicit device pairing/PIN approval",
            supportedOperations = listOf("Private-LAN discovery", "Reachability probe"),
            knownLimitations = "Never scans public networks; brand control APIs pending hardware test."
        ),
        ProtocolCapabilityReport(
            protocolId = "http_https",
            displayName = "HTTP / HTTPS API",
            implementationStatus = IntegrationTier.PROFILE_ONLY,
            hardwareAvailable = hardware.hasWifi || hardware.isOnline,
            hardwareRequirements = "Target device exposing documented local REST/HTTPS API",
            permissions = listOf("INTERNET"),
            pairingRequirements = "Vendor API token or TLS approval",
            supportedOperations = listOf("Profile descriptor & connectivity validation"),
            knownLimitations = "Cleartext credentials blocked; requires device-specific official API verification."
        ),
        ProtocolCapabilityReport(
            protocolId = "websocket",
            displayName = "WebSocket (WSS) / Windows Receiver",
            implementationStatus = IntegrationTier.IMPLEMENTED_UNVERIFIED,
            hardwareAvailable = hardware.hasWifi,
            hardwareRequirements = "Windows PC running .NET Receiver or Android Companion peer",
            permissions = listOf("INTERNET", "ACCESS_NETWORK_STATE"),
            pairingRequirements = "6-digit PIN + HMAC-SHA256 session signature",
            supportedOperations = listOf("Signed command envelopes", "Session expiry & replay guard"),
            knownLimitations = "Windows .NET 8 receiver binary build & physical PC pairing test pending."
        ),
        ProtocolCapabilityReport(
            protocolId = "bluetooth_classic",
            displayName = "Bluetooth Classic",
            implementationStatus = IntegrationTier.IMPLEMENTED_UNVERIFIED,
            hardwareAvailable = hardware.hasBluetooth && hardware.isBluetoothEnabled,
            hardwareRequirements = "Bluetooth Classic radio enabled",
            permissions = listOf("BLUETOOTH_SCAN", "BLUETOOTH_CONNECT"),
            pairingRequirements = "OS-level bonding required",
            supportedOperations = listOf("Adapter status", "Bonded devices list", "Classic discovery"),
            knownLimitations = "Media/HID control profiles unverified on physical hardware."
        ),
        ProtocolCapabilityReport(
            protocolId = "bluetooth_le",
            displayName = "Bluetooth Low Energy (BLE)",
            implementationStatus = IntegrationTier.IMPLEMENTED_UNVERIFIED,
            hardwareAvailable = hardware.hasBle && hardware.isBluetoothEnabled,
            hardwareRequirements = "BLE-capable radio enabled",
            permissions = listOf("BLUETOOTH_SCAN", "BLUETOOTH_CONNECT"),
            pairingRequirements = "Encrypted GATT bonding required",
            supportedOperations = listOf("Bounded BLE advertisement scan"),
            knownLimitations = "Vendor-specific GATT control characteristics unverified."
        ),
        ProtocolCapabilityReport(
            protocolId = "mdns",
            displayName = "mDNS / NSD",
            implementationStatus = IntegrationTier.IMPLEMENTED_UNVERIFIED,
            hardwareAvailable = hardware.hasWifi,
            hardwareRequirements = "Wi-Fi multicast enabled on local subnet",
            permissions = listOf("INTERNET", "CHANGE_WIFI_MULTICAST_STATE"),
            pairingRequirements = "None for discovery; pairing required for control",
            supportedOperations = listOf("DNS-SD service discovery & endpoint resolution"),
            knownLimitations = "Some routers isolate multicast traffic across client VLANs."
        ),
        ProtocolCapabilityReport(
            protocolId = "ssdp_upnp",
            displayName = "SSDP / UPnP",
            implementationStatus = IntegrationTier.IMPLEMENTED_UNVERIFIED,
            hardwareAvailable = hardware.hasWifi,
            hardwareRequirements = "Wi-Fi multicast UDP 239.255.255.250:1900",
            permissions = listOf("INTERNET", "CHANGE_WIFI_MULTICAST_STATE"),
            pairingRequirements = "None for discovery; pairing required for control",
            supportedOperations = listOf("M-SEARCH probe", "Header/location parsing"),
            knownLimitations = "UPnP control actions not yet verified on physical TVs."
        ),
        ProtocolCapabilityReport(
            protocolId = "matter_thread",
            displayName = "Matter & Thread",
            implementationStatus = IntegrationTier.PLANNED,
            hardwareAvailable = false,
            hardwareRequirements = "Matter controller SDK & Thread border router hardware",
            permissions = listOf("Not yet configured"),
            pairingRequirements = "Matter commissioning QR code",
            supportedOperations = listOf("Profile placeholder only"),
            knownLimitations = "Planned only: official Matter SDK and Thread border router hardware are unavailable."
        )
    )

    fun buildDiagnostics(
        devices: List<DeviceEntity>,
        sessions: List<TrustedSessionEntity>,
        hardware: HardwareCapabilities,
        driverRegistry: DriverRegistry,
        lastCommandByDevice: Map<String, Pair<String, Long>> = emptyMap(),
        permissionGranted: Boolean = true,
        nowMs: Long = System.currentTimeMillis()
    ): List<DriverDiagnosticReport> {
        val activeSessions = sessions.filter { it.isActive && it.expiresAt > nowMs }.associateBy { it.deviceId }
        return devices.map { device ->
            val profile = buildProfileFor(device, hardware, driverRegistry)
            val protocol = ProtocolAdapterRegistry.resolvePrimaryProtocol(device)
            val entry = driverRegistry.findBestDriver(protocol, profile.category)
            val hasSession = activeSessions.containsKey(device.id)
            val compat = evaluateCompatibility(
                device = device,
                profile = profile,
                hardware = hardware,
                driverEntry = entry,
                hasActiveSession = hasSession,
                permissionGranted = permissionGranted
            )
            val lastCmd = lastCommandByDevice[device.id]
            DriverDiagnosticReport(
                deviceId = device.id,
                deviceName = profile.deviceName,
                detectedManufacturer = profile.manufacturerDisplay,
                verifiedModel = profile.modelDisplay,
                category = profile.category,
                connectionMethod = protocol.displayName,
                driverId = entry?.driver?.driverId ?: "none",
                driverName = entry?.driver?.driverName ?: "No Driver Assigned",
                driverVersion = entry?.driver?.version ?: "—",
                supportedCapabilities = profile.supportedCommands,
                requiredHardware = profile.requiredHardware,
                permissionStatus = if (permissionGranted) "Granted" else "Permission Required",
                pairingStatus = when {
                    !protocol.requiresExplicitPairing -> "Not Required (IR)"
                    device.isPaired && hasSession -> "Paired & Active Session"
                    device.isPaired -> "Paired (Session Inactive)"
                    else -> "Unpaired"
                },
                driverHealth = when {
                    entry == null -> DriverHealthStatus.UNAVAILABLE
                    !entry.enabled -> DriverHealthStatus.DISABLED
                    else -> entry.driver.healthStatus
                },
                lifecycleState = entry?.driver?.lifecycleState ?: DriverLifecycleState.REGISTERED,
                lastSuccessfulCommand = lastCmd?.first,
                lastCommandTimestampMs = lastCmd?.second,
                verificationStatus = profile.integrationTier,
                compatibility = compat,
                knownLimitations = entry?.driver?.knownLimitations ?: profile.compatibilityEvidence,
                isDriverEnabled = entry?.enabled == true
            )
        }
    }
}
