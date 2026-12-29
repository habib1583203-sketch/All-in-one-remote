package com.example.discovery

import android.bluetooth.BluetoothClass
import com.example.data.model.WifiDeviceType
import com.example.engine.WifiScannerLogic

/**
 * Pure, deterministic device identification engine.
 * Reuses WifiScannerLogic OUI/banner matching without inventing manufacturer,
 * model, or capabilities when reliable evidence is missing.
 */
object DeviceIdentificationEngine {

    const val UNKNOWN_DEVICE_NAME = "Unknown Device"

    fun identifyNetworkDevice(
        rawName: String?,
        ipAddress: String?,
        gatewayIp: String?,
        macAddress: String?,
        hostName: String?,
        serverBanner: String?,
        services: List<String>,
        openPorts: List<Int>,
        existingCategoryHint: WifiDeviceType? = null,
    ): IdentificationResult {
        val blob = listOfNotNull(rawName, hostName, serverBanner, services.joinToString(" "))
            .joinToString(" ")
            .lowercase()

        val inferredVendor = WifiScannerLogic.inferManufacturer(
            macAddress = macAddress,
            serverBanner = serverBanner,
            hostName = hostName,
            services = services,
        ).takeUnless { it.startsWith("Unknown", ignoreCase = true) }

        val category = when {
            ipAddress != null && ipAddress == gatewayIp -> UniversalDeviceCategory.ROUTER
            existingCategoryHint == WifiDeviceType.ROUTER_GATEWAY -> UniversalDeviceCategory.ROUTER
            existingCategoryHint == WifiDeviceType.PRINTER ||
                "_ipp" in blob || 9100 in openPorts || 631 in openPorts ||
                "printer" in blob || "laserjet" in blob || "deskjet" in blob -> UniversalDeviceCategory.PRINTER
            existingCategoryHint == WifiDeviceType.WINDOWS_RECEIVER ||
                existingCategoryHint == WifiDeviceType.WEB_DASHBOARD ||
                8443 in openPorts || 445 in openPorts ||
                "windows" in blob || "macbook" in blob || "laptop" in blob ||
                "desktop" in blob || "workstation" in blob || "pc-" in blob -> UniversalDeviceCategory.COMPUTER
            "homepod" in blob || "sonos" in blob || "echo" in blob || "speaker" in blob ||
                "soundbar" in blob || "google home" in blob || "nest audio" in blob -> UniversalDeviceCategory.SMART_SPEAKER
            existingCategoryHint == WifiDeviceType.SMART_TV_MEDIA ||
                "_googlecast" in blob || "_airplay" in blob || 8008 in openPorts ||
                8009 in openPorts || 8001 in openPorts || 8002 in openPorts ||
                "android tv" in blob || "smart tv" in blob || "bravia" in blob ||
                "webos" in blob || "roku" in blob || "chromecast" in blob || " tizen" in blob ||
                Regex("\\btv\\b").containsMatchIn(blob) -> UniversalDeviceCategory.SMART_TV
            existingCategoryHint == WifiDeviceType.ANDROID_COMPANION ||
                "iphone" in blob || "ipad" in blob || "galaxy" in blob || "pixel" in blob ||
                "android" in blob && "tv" !in blob || "smartphone" in blob || "tablet" in blob -> UniversalDeviceCategory.MOBILE
            existingCategoryHint == WifiDeviceType.SMART_APPLIANCE ||
                "hue" in blob || "espressif" in blob || "esp32" in blob || "esp8266" in blob ||
                "thermostat" in blob || "camera" in blob || "smart plug" in blob || "iot" in blob ||
                "matter" in blob || "zigbee" in blob || 554 in openPorts -> UniversalDeviceCategory.IOT
            "router" in blob || "gateway" in blob || "unifi" in blob || "ubiquiti" in blob ||
                "tp-link" in blob || "netgear" in blob -> UniversalDeviceCategory.ROUTER
            else -> UniversalDeviceCategory.UNKNOWN
        }

        val cleanName = listOfNotNull(rawName, hostName)
            .map { it.trim() }
            .firstOrNull { it.isNotBlank() && it != ipAddress }
            ?: when (category) {
                UniversalDeviceCategory.ROUTER -> "Network Router"
                UniversalDeviceCategory.UNKNOWN -> UNKNOWN_DEVICE_NAME
                else -> category.displayName
            }

        val verifiedCapabilities = buildList {
            if (services.any { it.contains("mDNS", ignoreCase = true) || it.contains("_tcp", ignoreCase = true) }) {
                add("mDNS Service Discovery")
            }
            if (services.any { it.contains("SSDP", ignoreCase = true) || it.contains("UPnP", ignoreCase = true) }) {
                add("UPnP / SSDP")
            }
            if (8443 in openPorts) add("All In One Receiver Port (8443)")
            if (8444 in openPorts) add("Web Dashboard Port (8444)")
            if (8008 in openPorts || 8009 in openPorts || "_googlecast" in blob) add("Cast Protocol")
            if ("_airplay" in blob) add("AirPlay Discovery")
            if (9100 in openPorts || 631 in openPorts || "_ipp" in blob) add("Network Printing")
            if (554 in openPorts) add("RTSP Stream Endpoint")
            if (80 in openPorts || 443 in openPorts) add("Local Web Interface")
        }.distinct()

        val extractedModel = extractModelHint(serverBanner ?: rawName)

        return IdentificationResult(
            name = cleanName,
            manufacturer = inferredVendor,
            model = extractedModel,
            category = category,
            verifiedCapabilities = verifiedCapabilities,
        )
    }

    fun identifyBluetoothDevice(
        rawName: String?,
        majorDeviceClass: Int?,
        isBle: Boolean,
    ): IdentificationResult {
        val cleanName = rawName?.trim()?.takeIf { it.isNotBlank() }
        val blob = cleanName.orEmpty().lowercase()

        val manufacturer = when {
            "samsung" in blob || "galaxy" in blob -> "Samsung"
            "apple" in blob || "airpods" in blob || "iphone" in blob || "ipad" in blob || "macbook" in blob -> "Apple"
            "sony" in blob || "wh-" in blob || "wf-" in blob || "bravia" in blob -> "Sony"
            "google" in blob || "pixel" in blob || "nest" in blob -> "Google"
            "xiaomi" in blob || "redmi" in blob || "poco" in blob || "mi " in blob -> "Xiaomi"
            "huawei" in blob || "honor" in blob -> "Huawei"
            "oneplus" in blob -> "OnePlus"
            "oppo" in blob -> "OPPO"
            "vivo" in blob -> "Vivo"
            "realme" in blob -> "Realme"
            "motorola" in blob || "moto" in blob -> "Motorola"
            "nokia" in blob -> "Nokia"
            "asus" in blob || "rog" in blob -> "ASUS"
            "tecno" in blob -> "TECNO"
            "infinix" in blob -> "Infinix"
            "itel" in blob -> "itel"
            "jbl" in blob -> "JBL"
            "bose" in blob -> "Bose"
            "lg" in blob -> "LG Electronics"
            "dell" in blob -> "Dell"
            "hp " in blob -> "HP"
            "lenovo" in blob -> "Lenovo"
            else -> null
        }

        val category = when (majorDeviceClass) {
            BluetoothClass.Device.Major.COMPUTER -> UniversalDeviceCategory.COMPUTER
            BluetoothClass.Device.Major.PHONE -> UniversalDeviceCategory.MOBILE
            BluetoothClass.Device.Major.AUDIO_VIDEO -> {
                if ("tv" in blob || "bravia" in blob || "projector" in blob) UniversalDeviceCategory.SMART_TV
                else UniversalDeviceCategory.SMART_SPEAKER
            }
            BluetoothClass.Device.Major.IMAGING -> UniversalDeviceCategory.PRINTER
            BluetoothClass.Device.Major.NETWORKING -> UniversalDeviceCategory.ROUTER
            BluetoothClass.Device.Major.WEARABLE,
            BluetoothClass.Device.Major.HEALTH,
            BluetoothClass.Device.Major.TOY,
            BluetoothClass.Device.Major.PERIPHERAL -> UniversalDeviceCategory.IOT
            else -> when {
                "tv" in blob || "android tv" in blob || "bravia" in blob -> UniversalDeviceCategory.SMART_TV
                "laptop" in blob || "desktop" in blob || "pc" in blob || "macbook" in blob -> UniversalDeviceCategory.COMPUTER
                "phone" in blob || "galaxy" in blob || "iphone" in blob || "pixel" in blob || "ipad" in blob -> UniversalDeviceCategory.MOBILE
                "speaker" in blob || "soundbar" in blob || "buds" in blob || "airpods" in blob || "jbl" in blob || "bose" in blob -> UniversalDeviceCategory.SMART_SPEAKER
                "printer" in blob -> UniversalDeviceCategory.PRINTER
                "watch" in blob || "band" in blob || "sensor" in blob || "lamp" in blob || "plug" in blob -> UniversalDeviceCategory.IOT
                else -> UniversalDeviceCategory.UNKNOWN
            }
        }

        val capabilities = buildList {
            add(if (isBle) "BLE Advertising" else "Bluetooth Classic")
        }

        return IdentificationResult(
            name = cleanName ?: UNKNOWN_DEVICE_NAME,
            manufacturer = manufacturer,
            model = null, // Never fabricate Bluetooth model strings
            category = category,
            verifiedCapabilities = capabilities,
        )
    }

    private fun extractModelHint(rawBanner: String?): String? {
        if (rawBanner.isNullOrBlank()) return null
        val trimmed = rawBanner.trim()
        // Only treat conservative product/model-like tokens separated cleanly; never invent one
        if (trimmed.length > 48 || trimmed.equals("UPnP Device", ignoreCase = true) || trimmed.equals("HTTP", ignoreCase = true)) {
            return null
        }
        val token = trimmed.substringAfter('/', missingDelimiterValue = "").trim()
        return token.takeIf { it.length in 2..28 && it.any { c -> c.isDigit() } && !it.contains(" ") }
    }

    data class IdentificationResult(
        val name: String,
        val manufacturer: String?,
        val model: String?,
        val category: UniversalDeviceCategory,
        val verifiedCapabilities: List<String>,
    )
}
