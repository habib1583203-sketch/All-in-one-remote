package com.example.remote

import com.example.data.local.DeviceEntity
import com.example.data.model.HardwareCapabilities
import com.example.data.model.ProtocolType

/**
 * Modular Phase 03 Protocol Adapter Registry covering all 11 supported transport families:
 * Infrared, Wi-Fi, LAN, HTTP/HTTPS APIs, WebSocket, UPnP, SSDP, mDNS,
 * Bluetooth Classic, Bluetooth LE, and Manufacturer SDKs.
 *
 * Adapters strictly enforce pairing, encryption, and permission boundaries.
 */
object ProtocolAdapterRegistry {

    val allProtocols: List<RemoteProtocol> = RemoteProtocol.entries

    fun resolvePrimaryProtocol(device: DeviceEntity): RemoteProtocol {
        return when (ProtocolType.entries.firstOrNull { it.name == device.protocol }) {
            ProtocolType.INFRARED, ProtocolType.EXTERNAL_IR -> RemoteProtocol.INFRARED
            ProtocolType.WINDOWS_RECEIVER, ProtocolType.ANDROID_COMPANION -> RemoteProtocol.WEBSOCKET
            ProtocolType.WIFI_MDNS -> RemoteProtocol.MDNS
            ProtocolType.SSDP_UPNP -> RemoteProtocol.SSDP
            ProtocolType.ETHERNET -> RemoteProtocol.LAN
            ProtocolType.BLUETOOTH -> RemoteProtocol.BLUETOOTH_CLASSIC
            ProtocolType.BLE -> RemoteProtocol.BLUETOOTH_LE
            ProtocolType.MANUFACTURER_API,
            ProtocolType.MATTER,
            ProtocolType.THREAD,
            ProtocolType.ZIGBEE,
            ProtocolType.ZWAVE,
            ProtocolType.HDMI_CEC -> RemoteProtocol.MANUFACTURER_SDK
            null -> RemoteProtocol.WIFI
        }
    }

    fun supportedProtocolsFor(device: DeviceEntity): List<RemoteProtocol> {
        val primary = resolvePrimaryProtocol(device)
        val extra = when (primary) {
            RemoteProtocol.WEBSOCKET -> listOf(RemoteProtocol.WIFI, RemoteProtocol.LAN, RemoteProtocol.MDNS)
            RemoteProtocol.MDNS -> listOf(RemoteProtocol.WIFI, RemoteProtocol.LAN, RemoteProtocol.WEBSOCKET)
            RemoteProtocol.SSDP -> listOf(RemoteProtocol.UPNP, RemoteProtocol.WIFI, RemoteProtocol.LAN)
            else -> emptyList()
        }
        return (listOf(primary) + extra).distinct()
    }

    fun inspectAll(
        hardware: HardwareCapabilities,
        permissionGranted: Boolean = true
    ): List<ProtocolAdapterDescriptor> = allProtocols.map { protocol ->
        describeAdapter(
            protocol = protocol,
            hardware = hardware,
            isPaired = true,
            hasActiveSession = true,
            permissionGranted = permissionGranted,
            requiresBridge = false
        )
    }

    fun selectBestAdapter(
        device: DeviceEntity,
        hardware: HardwareCapabilities,
        hasActiveSession: Boolean,
        permissionGranted: Boolean = true
    ): ProtocolAdapterDescriptor {
        val primary = resolvePrimaryProtocol(device)
        val protoEnum = ProtocolType.entries.firstOrNull { it.name == device.protocol }
        return describeAdapter(
            protocol = primary,
            hardware = hardware,
            isPaired = device.isPaired,
            hasActiveSession = hasActiveSession,
            permissionGranted = permissionGranted,
            requiresBridge = protoEnum?.requiresBridge == true && protoEnum != ProtocolType.EXTERNAL_IR
        )
    }

    fun describeAdapter(
        protocol: RemoteProtocol,
        hardware: HardwareCapabilities,
        isPaired: Boolean,
        hasActiveSession: Boolean,
        permissionGranted: Boolean,
        requiresBridge: Boolean
    ): ProtocolAdapterDescriptor {
        if (!permissionGranted && protocol != RemoteProtocol.INFRARED) {
            return ProtocolAdapterDescriptor(
                protocol = protocol,
                status = ProtocolAdapterStatus.PERMISSION_REQUIRED,
                isAvailable = false,
                requiresAuthOrPairing = true,
                detail = "Required Android runtime permission is denied for ${protocol.displayName}.",
                securityNote = "Permissions are never bypassed."
            )
        }

        return when (protocol) {
            RemoteProtocol.INFRARED -> {
                val ir = IrProfileManager.inspect(hardware)
                ProtocolAdapterDescriptor(
                    protocol = protocol,
                    status = if (ir.hasIrEmitter) ProtocolAdapterStatus.READY else ProtocolAdapterStatus.EXTERNAL_HUB_REQUIRED,
                    isAvailable = ir.hasIrEmitter,
                    requiresAuthOrPairing = false,
                    detail = ir.guidance,
                    securityNote = "Local line-of-sight emitter; no cloud or downloaded drivers."
                )
            }
            RemoteProtocol.BLUETOOTH_CLASSIC -> when {
                !hardware.hasBluetooth -> unavailable(protocol, "No Bluetooth Classic hardware reported.")
                !hardware.isBluetoothEnabled -> permReq(protocol, "Enable Bluetooth in system settings.")
                !isPaired -> pairReq(protocol, "Pair this device in Android Bluetooth settings first.")
                else -> ready(protocol, "Bluetooth Classic adapter ready for paired device.", "OS-level bonding required.")
            }
            RemoteProtocol.BLUETOOTH_LE -> when {
                !hardware.hasBle -> unavailable(protocol, "Bluetooth LE is not supported on this device.")
                !hardware.isBluetoothEnabled -> permReq(protocol, "Enable Bluetooth in system settings.")
                !isPaired -> pairReq(protocol, "Bond/authorize the BLE peripheral before control.")
                else -> ready(protocol, "Bluetooth LE adapter ready for paired peripheral.", "Encrypted GATT link required.")
            }
            RemoteProtocol.WIFI, RemoteProtocol.LAN, RemoteProtocol.MDNS, RemoteProtocol.SSDP, RemoteProtocol.UPNP -> when {
                !hardware.hasWifi -> offline(protocol, "Connect to an authorized Wi-Fi or Ethernet LAN first.")
                !isPaired -> pairReq(protocol, "Explicit device pairing/PIN approval required before sending commands.")
                else -> ready(
                    protocol,
                    "${protocol.displayName} transport ready on local authorized LAN.",
                    "Same-subnet authorized control only."
                )
            }
            RemoteProtocol.HTTP_HTTPS -> when {
                !hardware.hasWifi && !hardware.isOnline -> offline(protocol, "No active network connection.")
                !isPaired -> pairReq(protocol, "Official HTTPS token or pairing approval required.")
                else -> ready(
                    protocol,
                    "Documented HTTPS/local API adapter ready.",
                    "Cleartext credentials blocked; TLS preferred."
                )
            }
            RemoteProtocol.WEBSOCKET -> when {
                !hardware.hasWifi -> offline(protocol, "Connect phone and receiver to the same authorized Wi-Fi/LAN.")
                !isPaired || !hasActiveSession -> pairReq(
                    protocol,
                    "Explicit 6-digit PIN pairing and active HMAC-SHA256 session required."
                )
                else -> ready(
                    protocol,
                    "Encrypted wss:// WebSocket session ready (HMAC-SHA256).",
                    "Mutual session signature + replay guard enforced."
                )
            }
            RemoteProtocol.MANUFACTURER_SDK -> when {
                requiresBridge -> ProtocolAdapterDescriptor(
                    protocol = protocol,
                    status = ProtocolAdapterStatus.BRIDGE_REQUIRED,
                    isAvailable = false,
                    requiresAuthOrPairing = true,
                    detail = "A paired external smart-home bridge/hub is required for this device.",
                    securityNote = "No unauthorized bypass or unverified executable drivers."
                )
                !isPaired -> pairReq(
                    protocol,
                    "Official manufacturer SDK authorization or owner-configured token required."
                )
                else -> ready(
                    protocol,
                    "Authorized manufacturer integration ready.",
                    "Uses official documented APIs only."
                )
            }
        }
    }

    private fun ready(p: RemoteProtocol, detail: String, security: String) =
        ProtocolAdapterDescriptor(p, ProtocolAdapterStatus.READY, true, p.requiresExplicitPairing, detail, security)

    private fun pairReq(p: RemoteProtocol, detail: String) =
        ProtocolAdapterDescriptor(p, ProtocolAdapterStatus.PAIRING_REQUIRED, false, true, detail, "Explicit pairing required.")

    private fun permReq(p: RemoteProtocol, detail: String) =
        ProtocolAdapterDescriptor(p, ProtocolAdapterStatus.PERMISSION_REQUIRED, false, true, detail, "Permission required.")

    private fun unavailable(p: RemoteProtocol, detail: String) =
        ProtocolAdapterDescriptor(p, ProtocolAdapterStatus.HARDWARE_UNAVAILABLE, false, p.requiresExplicitPairing, detail, "Hardware limitation.")

    private fun offline(p: RemoteProtocol, detail: String) =
        ProtocolAdapterDescriptor(p, ProtocolAdapterStatus.OFFLINE, false, p.requiresExplicitPairing, detail, "Authorized LAN required.")
}
