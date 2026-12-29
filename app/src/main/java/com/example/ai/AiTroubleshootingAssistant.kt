package com.example.ai

import com.example.data.local.DeviceEntity
import com.example.data.local.TrustedSessionEntity
import com.example.data.model.CompatibilityStatus
import com.example.data.model.HardwareCapabilities
import com.example.data.model.WifiScanState
import com.example.screenshare.ScreenShareLifecycleState
import com.example.screenshare.ScreenShareUiSnapshot

data class TroubleshootingFinding(
    val title: String,
    val severity: String, // "OK", "WARNING", "BLOCKED"
    val explanation: String,
    val nextStep: String
)

data class TroubleshootingReport(
    val headline: String,
    val findings: List<TroubleshootingFinding>,
    val generatedAtMs: Long = System.currentTimeMillis()
)

/**
 * Generates grounded AI troubleshooting diagnostics strictly from real device,
 * hardware, permission, pairing, Wi-Fi, and screen-sharing state.
 * Never fabricates signal strength, MAC addresses, or fake health checks.
 */
object AiTroubleshootingAssistant {

    fun diagnose(
        hardware: HardwareCapabilities,
        wifiState: WifiScanState,
        devices: List<DeviceEntity>,
        sessions: List<TrustedSessionEntity>,
        screenShare: ScreenShareUiSnapshot? = null,
        targetDevice: DeviceEntity? = null,
        micPermissionGranted: Boolean = true,
        locationPermissionGranted: Boolean = true,
        nowMs: Long = System.currentTimeMillis()
    ): TroubleshootingReport {
        val findings = mutableListOf<TroubleshootingFinding>()

        // 1. Connectivity & Wi-Fi diagnostics
        if (!hardware.hasWifi || !wifiState.network.isConnectedToWifi) {
            findings += TroubleshootingFinding(
                title = "Wi-Fi Disconnected",
                severity = "BLOCKED",
                explanation = "This phone is not currently connected to an authorized Wi-Fi network.",
                nextStep = "Connect to the same Wi-Fi LAN as your smart devices, Windows Receiver, or Android Companion."
            )
        } else {
            val ssidLabel = wifiState.network.ssid ?: "Hidden / OS-restricted SSID"
            findings += TroubleshootingFinding(
                title = "Wi-Fi Connected",
                severity = if (wifiState.network.ssid == null) "WARNING" else "OK",
                explanation = "Connected to $ssidLabel • Gateway: ${wifiState.network.gatewayIp ?: "Unavailable"} • Signal: ${wifiState.network.signalLabel}.",
                nextStep = if (wifiState.network.ssid == null && !locationPermissionGranted) {
                    "Grant Location permission on Android if you want the SSID name displayed."
                } else {
                    "Run a live Wi-Fi scan to refresh reachable local hosts."
                }
            )
        }

        // 2. Internet & Gemini Cloud AI readiness
        if (!hardware.isOnline) {
            findings += TroubleshootingFinding(
                title = "Offline (No Internet)",
                severity = "WARNING",
                explanation = "Gemini Cloud AI requires internet access. Local offline command parsing remains available.",
                nextStep = "Reconnect to the internet for Gemini AI replies or continue using Offline Mode."
            )
        }

        // 3. Hardware capability checks (IR, Bluetooth)
        if (!hardware.hasIrEmitter) {
            findings += TroubleshootingFinding(
                title = "No Built-In IR Blaster",
                severity = "WARNING",
                explanation = "Android ConsumerIrManager reports no infrared emitter on this phone.",
                nextStep = "IR-only TVs, ACs, and fans require a compatible USB-C/Wi-Fi IR hub or IP/Wi-Fi smart control."
            )
        } else {
            findings += TroubleshootingFinding(
                title = "IR Blaster Available",
                severity = "OK",
                explanation = "Built-in infrared emitter detected.",
                nextStep = "Aim the phone IR emitter directly toward the appliance receiver."
            )
        }

        if (!hardware.hasBluetooth || !hardware.isBluetoothEnabled) {
            findings += TroubleshootingFinding(
                title = "Bluetooth Unavailable or Off",
                severity = "WARNING",
                explanation = if (!hardware.hasBluetooth) "Bluetooth hardware was not detected." else "Bluetooth adapter is currently disabled.",
                nextStep = "Enable Bluetooth in Android Settings to discover and pair nearby Bluetooth remotes."
            )
        }

        // 4. Voice microphone permission
        if (!micPermissionGranted) {
            findings += TroubleshootingFinding(
                title = "Microphone Permission Not Granted",
                severity = "WARNING",
                explanation = "Push-to-talk voice commands require RECORD_AUDIO permission.",
                nextStep = "Tap the mic button to grant permission on demand, or continue typing commands."
            )
        }

        // 5. Device-specific or fleet pairing checks
        val activeSessionsByDevice = sessions
            .filter { it.isActive && it.expiresAt > nowMs }
            .associateBy { it.deviceId }

        val checkTargets = if (targetDevice != null) listOf(targetDevice) else devices
        if (checkTargets.isEmpty()) {
            findings += TroubleshootingFinding(
                title = "No Devices Registered",
                severity = "WARNING",
                explanation = "No device profiles are saved in the registry yet.",
                nextStep = "Open Devices to run Wi-Fi/Bluetooth discovery or add a profile from the catalog."
            )
        } else {
            checkTargets.forEach { d ->
                val activeSession = activeSessionsByDevice[d.id]
                when {
                    d.compatStatus == CompatibilityStatus.NOT_SUPPORTED.name -> {
                        findings += TroubleshootingFinding(
                            title = "${d.name}: Unsupported",
                            severity = "BLOCKED",
                            explanation = "${d.model} is marked unsupported on current transports.",
                            nextStep = "Switch to an officially supported protocol or companion receiver."
                        )
                    }
                    !d.isPaired && d.protocol != "INFRARED" -> {
                        findings += TroubleshootingFinding(
                            title = "${d.name}: Pairing Required",
                            severity = "BLOCKED",
                            explanation = "This device has not completed explicit owner pairing.",
                            nextStep = "Open Devices → ${d.name} and start pairing with PIN/consent verification."
                        )
                    }
                    d.isPaired && activeSession == null && d.protocol in setOf("WINDOWS_RECEIVER", "ANDROID_COMPANION", "WEBSOCKET") -> {
                        findings += TroubleshootingFinding(
                            title = "${d.name}: Session Inactive/Expired",
                            severity = "WARNING",
                            explanation = "Paired, but no active non-expired trusted session exists.",
                            nextStep = "Reconnect or re-approve the session before sending commands."
                        )
                    }
                    !d.isOnline && d.protocol != "INFRARED" -> {
                        findings += TroubleshootingFinding(
                            title = "${d.name}: Offline",
                            severity = "WARNING",
                            explanation = "Device is currently unreachable on the local network.",
                            nextStep = "Ensure ${d.name} is powered on, on the same Wi-Fi LAN, and its receiver app/firewall allows local access."
                        )
                    }
                }
            }
        }

        // 6. Screen sharing state diagnostics if present
        if (screenShare != null && screenShare.state == ScreenShareLifecycleState.ERROR) {
            findings += TroubleshootingFinding(
                title = "Screen Sharing Error",
                severity = "BLOCKED",
                explanation = screenShare.errorMessage ?: "Screen sharing reported an error.",
                nextStep = "Stop sharing, verify receiver pairing & network reachability, and re-approve Android MediaProjection consent."
            )
        }

        val blockedCount = findings.count { it.severity == "BLOCKED" }
        val warningCount = findings.count { it.severity == "WARNING" }
        val headline = when {
            blockedCount > 0 -> "$blockedCount blocker(s) and $warningCount warning(s) found from real device checks."
            warningCount > 0 -> "No hard blockers; $warningCount advisory notice(s) found."
            else -> "All checked local transports and permissions look ready."
        }

        return TroubleshootingReport(
            headline = headline,
            findings = findings
        )
    }

    fun toSummaryLines(report: TroubleshootingReport): List<String> =
        report.findings.map { f -> "[${f.severity}] ${f.title}: ${f.explanation} Next: ${f.nextStep}" }
}
