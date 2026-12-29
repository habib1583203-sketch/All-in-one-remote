package com.example.ai

import com.example.data.local.DeviceEntity
import com.example.data.local.TrustedSessionEntity
import com.example.data.model.AiToolCall
import com.example.data.model.AiToolResult
import com.example.data.model.DeviceControlType
import com.example.data.model.HardwareCapabilities
import com.example.data.model.WifiScanState
import com.example.engine.DeviceControlClassifier
import com.example.engine.DeviceStatusResolver
import com.example.engine.SafeEndpointInspector
import com.example.engine.UniversalConnectionEngine

/**
 * Callback boundary connecting AI tool calls to real app engines and state.
 * Keeps AiToolOrchestrator 100% deterministic and JVM unit-testable without fake data.
 */
interface AiToolEnvironment {
    fun devices(): List<DeviceEntity>
    fun sessions(): List<TrustedSessionEntity>
    fun hardware(): HardwareCapabilities
    fun wifiScanState(): WifiScanState
    suspend fun triggerWifiScan(): WifiScanState
    suspend fun requestDevicePairing(device: DeviceEntity): String
    fun selectDevice(deviceId: String)
}

/**
 * Secure tool orchestration layer for conversational Gemini AI.
 *
 * Guarantees:
 * - Every tool call operates exclusively on real app state (never invents scans/devices).
 * - Sensitive actions and remote commands always return `requiresUserConfirmation = true`
 *   so the Central Remote Engine enforces explicit user approval.
 * - Passwords, tokens, and secrets are never included in tool outputs.
 */
class AiToolOrchestrator(private val env: AiToolEnvironment) {

    companion object {
        val SUPPORTED_TOOLS = setOf(
            "scan_wifi",
            "list_wifi_info",
            "discover_devices",
            "find_compatible_tv_fan",
            "get_connection_info",
            "get_device_details",
            "explain_supported_controls",
            "troubleshoot_connection",
            "request_device_connection",
            "request_remote_action",
            "web_search"
        )
    }

    /**
     * Heuristic multilingual intent router so offline/fallback chat and direct user requests
     * can invoke real read-only tools even before Gemini replies or when offline.
     */
    fun inferLocalToolCalls(userPrompt: String): List<AiToolCall> {
        val parsed = NaturalLanguageIntentEngine.parse(userPrompt, env.devices())
        val q = parsed.normalizedText
        val calls = mutableListOf<AiToolCall>()
        if (parsed.kind == NlIntentKind.SCAN_WIFI ||
            listOf("scan wifi", "scan wi-fi", "check wifi", "wifi scan", "wi-fi scan", "network scan", "وائی فائی اسکین").any { it in q }
        ) {
            calls.add(AiToolCall(id = "t_scan", toolName = "scan_wifi", reason = "User requested a live authorized Wi-Fi scan."))
        } else if (parsed.kind == NlIntentKind.WIFI_INFO ||
            listOf("wifi info", "wi-fi info", "ssid", "signal", "gateway", "what network", "connected network").any { it in q }
        ) {
            calls.add(AiToolCall(id = "t_wifi", toolName = "list_wifi_info", reason = "Inspect connected Wi-Fi status."))
        }
        if (parsed.kind == NlIntentKind.TROUBLESHOOT) {
            val matched = findDeviceByName(parsed.deviceQueryHint)
            calls.add(
                AiToolCall(
                    id = "t_diag",
                    toolName = "troubleshoot_connection",
                    target = matched?.name ?: parsed.deviceQueryHint,
                    reason = "Run grounded diagnostics using real device, hardware, and permission state."
                )
            )
        }
        if (parsed.kind == NlIntentKind.DISCOVER_DEVICES ||
            listOf("discover", "find device", "nearby device", "available device", "which device", "list device", "my device").any { it in q }
        ) {
            calls.add(AiToolCall(id = "t_disc", toolName = "discover_devices", reason = "List registered and scanned devices."))
        }
        if (listOf("tv", "fan", "air conditioner", "ac ", "compatible").any { it in q } &&
            listOf("find", "check", "compatible", "support", "show", "control").any { it in q }
        ) {
            calls.add(AiToolCall(id = "t_compat", toolName = "find_compatible_tv_fan", reason = "Check compatible TV, fan, and AC profiles."))
        }
        if (listOf("connection info", "connection status", "providers", "how can i connect", "ir blaster").any { it in q }) {
            calls.add(AiToolCall(id = "t_conn", toolName = "get_connection_info", reason = "Report real connection transports and hardware state."))
        }
        if (parsed.kind == NlIntentKind.LIST_CAPABILITIES ||
            listOf("explain", "feature", "controls", "what can", "capabilities", "buttons").any { it in q }
        ) {
            val matched = findDeviceByName(parsed.deviceQueryHint.ifBlank { userPrompt })
            calls.add(
                AiToolCall(
                    id = "t_expl",
                    toolName = "explain_supported_controls",
                    target = matched?.name.orEmpty(),
                    reason = "Explain verified supported controls."
                )
            )
        }
        return calls.distinctBy { it.toolName }
    }

    suspend fun execute(calls: List<AiToolCall>): List<AiToolResult> = calls.map { call ->
        executeSingle(call)
    }

    suspend fun executeSingle(call: AiToolCall): AiToolResult {
        val tool = call.toolName.trim().lowercase()
        val hw = env.hardware()
        val devices = env.devices()
        val sessions = env.sessions()

        return when (tool) {
            "scan_wifi" -> {
                if (!hw.hasWifi) {
                    AiToolResult(
                        toolName = tool,
                        succeeded = false,
                        summary = "Wi-Fi is not active on this device. Connect to an authorized Wi-Fi network to run a live scan."
                    )
                } else {
                    val state = env.triggerWifiScan()
                    val online = state.devices.count { it.status.name == "ONLINE" }
                    val details = state.devices.take(10).map { d ->
                        val mac = d.macAddress ?: "MAC hidden (OS restricted)"
                        "${d.displayName} • ${d.ipAddress} • ${d.status.label} • ${d.deviceType.label} • $mac"
                    }
                    AiToolResult(
                        toolName = tool,
                        succeeded = state.network.isConnectedToWifi,
                        summary = if (state.network.isConnectedToWifi) {
                            "Live Wi-Fi scan finished on ${state.network.ssid ?: state.network.subnetCidr ?: "connected LAN"}: " +
                                "$online online, ${state.devices.size} total detected."
                        } else {
                            "Not connected to Wi-Fi — scan skipped honestly."
                        },
                        details = details.ifEmpty { listOf(state.scanStageMessage) }
                    )
                }
            }

            "list_wifi_info" -> {
                val net = env.wifiScanState().network
                if (!net.isConnectedToWifi) {
                    AiToolResult(
                        toolName = tool,
                        succeeded = true,
                        summary = "Currently disconnected from Wi-Fi.",
                        details = net.limitations.take(3)
                    )
                } else {
                    AiToolResult(
                        toolName = tool,
                        succeeded = true,
                        summary = "Connected to ${net.ssid ?: "Hidden SSID (Location permission required)"} • Signal: ${net.signalLabel}.",
                        details = buildList {
                            add("Gateway: ${net.gatewayIp ?: "Unavailable"}")
                            add("Local IP / Subnet: ${net.subnetCidr ?: net.localIp ?: "Unavailable"}")
                            add("Security: ${net.securityTypeLabel}")
                            net.frequencyMhz?.let { add("Frequency: $it MHz") }
                            net.linkSpeedMbps?.let { add("Link Speed: $it Mbps") }
                            addAll(net.limitations.take(2))
                        }
                    )
                }
            }

            "discover_devices" -> {
                val scanned = env.wifiScanState().devices
                val details = buildList {
                    devices.forEach { d ->
                        val sess = sessions.firstOrNull { it.isActive && it.deviceId == d.id }
                        val live = DeviceStatusResolver.resolve(d, hw, sess)
                        add("Registered: ${d.name} (${DeviceControlClassifier.classify(d).label}) — ${live.label}")
                    }
                    scanned.take(10).forEach { w ->
                        add("Wi-Fi LAN: ${w.displayName} (${w.ipAddress}) — ${w.status.label}, ${w.deviceType.label}")
                    }
                }
                AiToolResult(
                    toolName = tool,
                    succeeded = true,
                    summary = "${devices.size} registered profile(s) and ${scanned.size} Wi-Fi discovered host(s).",
                    details = details.ifEmpty { listOf("No devices found yet. Run a Wi-Fi scan or add a profile in Devices.") }
                )
            }

            "find_compatible_tv_fan" -> {
                val matches = devices.filter {
                    val t = DeviceControlClassifier.classify(it)
                    t == DeviceControlType.SMART_TV ||
                        t == DeviceControlType.FAN ||
                        t == DeviceControlType.AIR_CONDITIONER
                }
                val details = matches.map { d ->
                    val sess = sessions.firstOrNull { it.isActive && it.deviceId == d.id }
                    val status = DeviceStatusResolver.resolve(d, hw, sess)
                    val cmds = DeviceControlClassifier.supportedActionsFor(d).joinToString(", ")
                    "${d.name} [${DeviceControlClassifier.classify(d).label}] • ${d.protocol} • ${status.label} • Controls: $cmds"
                }
                AiToolResult(
                    toolName = tool,
                    succeeded = true,
                    summary = if (matches.isEmpty()) {
                        "No TV, Fan, or AC profiles are registered yet. Add one in Devices > Catalog."
                    } else {
                        "Found ${matches.size} TV/Fan/AC device profile(s). IR devices require a built-in IR emitter or external hub."
                    },
                    details = details + listOf(
                        if (hw.hasIrEmitter) "Phone IR Blaster: Detected (38kHz supported)."
                        else "Phone IR Blaster: Not present — external USB-C/Wi-Fi IR hub required for IR TVs/Fans/ACs."
                    )
                )
            }

            "get_connection_info" -> {
                val engine = UniversalConnectionEngine(hw)
                val details = engine.providers.map { p ->
                    "${p.info.name}: ${p.info.statusLabel} — ${p.info.requirementNote}"
                }
                AiToolResult(
                    toolName = tool,
                    succeeded = true,
                    summary = "Active transports checked honestly: Wi-Fi=${hw.hasWifi}, BT=${hw.isBluetoothEnabled}, IR=${hw.hasIrEmitter}.",
                    details = details
                )
            }

            "get_device_details" -> {
                val targetDevice = findDeviceByName(call.target)
                val scannedMatch = env.wifiScanState().devices.firstOrNull {
                    call.target.isNotBlank() && (
                        it.displayName.contains(call.target, ignoreCase = true) ||
                            it.ipAddress == call.target.trim()
                        )
                }
                when {
                    targetDevice != null -> {
                        val sess = sessions.firstOrNull { it.isActive && it.deviceId == targetDevice.id }
                        val live = DeviceStatusResolver.resolve(targetDevice, hw, sess)
                        AiToolResult(
                            toolName = tool,
                            succeeded = true,
                            summary = "${targetDevice.name} — ${live.label} (${targetDevice.protocol})",
                            details = listOf(
                                "Type: ${DeviceControlClassifier.classify(targetDevice).label}",
                                "Address: ${SafeEndpointInspector.sanitizeText(targetDevice.address)}",
                                "Compatibility: ${targetDevice.compatStatus}",
                                "Paired: ${targetDevice.isPaired} | Online: ${targetDevice.isOnline}",
                                "Supported Controls: ${DeviceControlClassifier.supportedActionsFor(targetDevice).joinToString(", ")}"
                            )
                        )
                    }
                    scannedMatch != null -> {
                        val eps = SafeEndpointInspector.endpointsFor(scannedMatch)
                        AiToolResult(
                            toolName = tool,
                            succeeded = true,
                            summary = "${scannedMatch.displayName} (${scannedMatch.ipAddress}) — ${scannedMatch.status.label}",
                            details = buildList {
                                add("Type: ${scannedMatch.deviceType.label}")
                                add("Manufacturer: ${scannedMatch.manufacturer}")
                                add("MAC: ${scannedMatch.macAddress ?: scannedMatch.macStatusNote}")
                                eps.forEach { add("Endpoint: ${it.scheme}${it.endpoint} (${it.authMethod})") }
                            }
                        )
                    }
                    else -> AiToolResult(
                        toolName = tool,
                        succeeded = false,
                        summary = "No matching device found for '${call.target.ifBlank { "unspecified" }}'."
                    )
                }
            }

            "explain_supported_controls" -> {
                val target = findDeviceByName(call.target) ?: devices.firstOrNull()
                if (target == null) {
                    AiToolResult(
                        toolName = tool,
                        succeeded = false,
                        summary = "No devices registered yet to explain controls for."
                    )
                } else {
                    val actions = DeviceControlClassifier.supportedActionsFor(target)
                    AiToolResult(
                        toolName = tool,
                        succeeded = true,
                        summary = "${target.name} (${DeviceControlClassifier.classify(target).label}) supports ${actions.size} control(s).",
                        details = listOf(
                            "Controls: ${actions.joinToString(", ")}",
                            "Note: Unsupported buttons are automatically hidden on the Universal Remote."
                        )
                    )
                }
            }

            "troubleshoot_connection" -> {
                val target = findDeviceByName(call.target)
                val report = AiTroubleshootingAssistant.diagnose(
                    hardware = hw,
                    wifiState = env.wifiScanState(),
                    devices = devices,
                    sessions = sessions,
                    targetDevice = target
                )
                AiToolResult(
                    toolName = tool,
                    succeeded = true,
                    summary = report.headline,
                    details = AiTroubleshootingAssistant.toSummaryLines(report)
                )
            }

            "request_device_connection" -> {
                val target = findDeviceByName(call.target)
                if (target == null) {
                    AiToolResult(
                        toolName = tool,
                        succeeded = false,
                        summary = "Could not find '${call.target}' to initiate pairing."
                    )
                } else {
                    env.selectDevice(target.id)
                    val note = env.requestDevicePairing(target)
                    AiToolResult(
                        toolName = tool,
                        succeeded = true,
                        requiresUserConfirmation = true,
                        summary = "Pairing requested for ${target.name}. Explicit PIN/owner approval is required.",
                        details = listOf(note)
                    )
                }
            }

            "request_remote_action" -> {
                val target = findDeviceByName(call.target)
                if (target == null) {
                    AiToolResult(
                        toolName = tool,
                        succeeded = false,
                        summary = "Cannot propose '${call.action}': target '${call.target}' not found."
                    )
                } else {
                    val supported = DeviceControlClassifier.supportedActionsFor(target)
                    val action = call.action.trim().uppercase()
                    if (action !in supported) {
                        AiToolResult(
                            toolName = tool,
                            succeeded = false,
                            summary = "Action '$action' is not supported by ${target.name}. Supported: ${supported.joinToString(", ")}."
                        )
                    } else {
                        AiToolResult(
                            toolName = tool,
                            succeeded = true,
                            requiresUserConfirmation = true,
                            summary = "Ready for your review: ${target.name} → $action ${call.parameter}".trim(),
                            details = listOf("AI never executes commands automatically. Tap Run on the approval card to execute via Central Remote Engine.")
                        )
                    }
                }
            }

            "web_search" -> {
                AiToolResult(
                    toolName = tool,
                    succeeded = false,
                    summary = "Live Google Search grounding is not enabled in the current Firebase AI Logic SDK configuration.",
                    details = listOf(
                        "I can still answer general questions from Gemini knowledge, analyze your attached photos, and inspect your real Wi-Fi & device status locally."
                    )
                )
            }

            else -> AiToolResult(
                toolName = tool,
                succeeded = false,
                summary = "Unsupported tool '$tool' blocked safely."
            )
        }
    }

    private fun findDeviceByName(query: String): DeviceEntity? {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return null
        val devices = env.devices()
        return devices.firstOrNull { it.name.lowercase() == q }
            ?: devices.firstOrNull { q in it.name.lowercase() || it.name.lowercase() in q }
            ?: devices.firstOrNull { q in it.model.lowercase() || q in it.brand.lowercase() }
    }
}
