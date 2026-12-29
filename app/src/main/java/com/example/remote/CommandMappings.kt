package com.example.remote

import com.example.data.local.DeviceEntity
import com.example.data.model.ProtocolType
import com.example.discovery.UnifiedDiscoveredDevice
import com.example.discovery.UniversalDeviceCategory

/**
 * Phase 03 device classification and canonical verified command mappings.
 * Only verified capabilities are exposed; unsupported or non-smart appliances
 * never show fake working controls.
 */
object CommandMappings {

    const val AC_MIN_TEMP_C = 16
    const val AC_MAX_TEMP_C = 30
    const val AC_DEFAULT_TEMP_C = 24

    const val NON_SMART_FAN_WARNING =
        "Standard non-smart fans without IR or smart-home hardware cannot be controlled wirelessly."

    val TV_COMMANDS: List<String> = listOf(
        "POWER", "VOL_UP", "VOL_DOWN", "MUTE", "CH_UP", "CH_DOWN",
        "UP", "DOWN", "LEFT", "RIGHT", "OK",
        "BACK", "HOME", "MENU", "PLAY_PAUSE", "INPUT"
    )

    val AC_COMMANDS: List<String> = listOf(
        "POWER", "TEMP_UP", "TEMP_DOWN",
        "MODE_COOL", "MODE_HEAT", "MODE_AUTO", "MODE_DRY",
        "FAN_SPEED", "SWING", "SLEEP", "TIMER", "TURBO"
    )

    val FAN_COMMANDS: List<String> = listOf(
        "POWER", "FAN_SPEED", "SWING", "TIMER", "MODE_CYCLE", "LIGHT_TOGGLE"
    )

    val PC_COMMANDS: List<String> = listOf(
        "PLAY_PAUSE", "NEXT", "PREV", "VOL_UP", "VOL_DOWN", "MUTE",
        "SLIDE_PREV", "SLIDE_NEXT", "SLIDE_START", "SLIDE_END",
        "KEYBOARD_TEXT", "MOUSE_PAD", "STATUS_READ", "FILE_SEND",
        "LOCK_PC", "DISCONNECT"
    )

    val SMART_BULB_COMMANDS: List<String> = listOf(
        "POWER", "BRIGHTNESS_UP", "BRIGHTNESS_DOWN", "COLOR_TEMP", "RGB_PRESET", "SCENE"
    )

    val SMART_PLUG_COMMANDS: List<String> = listOf("POWER", "TIMER", "STATUS_READ")
    val SMART_SWITCH_COMMANDS: List<String> = listOf("POWER", "STATUS_READ")
    val SMART_SPEAKER_COMMANDS: List<String> = listOf(
        "POWER", "PLAY_PAUSE", "NEXT", "PREV", "VOL_UP", "VOL_DOWN", "MUTE"
    )
    val SMART_SENSOR_COMMANDS: List<String> = listOf("STATUS_READ")

    val SENSITIVE_COMMANDS: Set<String> = setOf(
        "LOCK", "UNLOCK", "ARM_AWAY", "DISARM", "LOCK_PC", "FILE_SEND", "OPEN", "CLIPBOARD_SYNC"
    )

    fun classifyArchetype(device: DeviceEntity): RemoteArchetype {
        val blob = "${device.name} ${device.brand} ${device.model} ${device.profileId} ${device.category}".lowercase()
        return when {
            device.protocol == ProtocolType.WINDOWS_RECEIVER.name ||
                "desktop" in blob || "laptop" in blob || "windows pc" in blob ||
                "workstation" in blob || "notebook" in blob || "macbook" in blob -> RemoteArchetype.PC
            "fan" in blob -> RemoteArchetype.FAN
            "ac" in blob || "air conditioner" in blob || "thermostat" in blob ||
                "hvac" in blob || "split" in blob -> RemoteArchetype.AC
            "tv" in blob || "television" in blob || "oled" in blob || "qled" in blob ||
                "samsung tv" in blob || "lg tv" in blob || "android tv" in blob ||
                "tv box" in blob || "projector" in blob || "set-top" in blob ||
                device.category.equals("ENTERTAINMENT", ignoreCase = true) -> RemoteArchetype.TV
            device.category.equals("LIGHTING", ignoreCase = true) ||
                device.category.equals("SECURITY", ignoreCase = true) ||
                device.category.equals("APPLIANCES", ignoreCase = true) ||
                "bulb" in blob || "light" in blob || "lamp" in blob || "hue" in blob ||
                "plug" in blob || "switch" in blob || "speaker" in blob || "soundbar" in blob ||
                "sensor" in blob || "iot" in blob || "socket" in blob -> RemoteArchetype.SMART_HOME
            else -> RemoteArchetype.UNKNOWN
        }
    }

    fun classifyArchetype(discovered: UnifiedDiscoveredDevice): RemoteArchetype = when (discovered.category) {
        UniversalDeviceCategory.SMART_TV -> RemoteArchetype.TV
        UniversalDeviceCategory.COMPUTER -> RemoteArchetype.PC
        UniversalDeviceCategory.SMART_SPEAKER,
        UniversalDeviceCategory.IOT -> RemoteArchetype.SMART_HOME
        else -> RemoteArchetype.UNKNOWN
    }

    fun smartHomeSubtype(device: DeviceEntity): SmartHomeSubtype {
        val blob = "${device.name} ${device.brand} ${device.model} ${device.profileId} ${device.category}".lowercase()
        return when {
            "speaker" in blob || "soundbar" in blob || "audio" in blob || "jbl" in blob || "bose" in blob ->
                SmartHomeSubtype.SPEAKER
            "plug" in blob || "outlet" in blob || "socket" in blob -> SmartHomeSubtype.PLUG
            "switch" in blob || "relay" in blob -> SmartHomeSubtype.SWITCH
            "sensor" in blob || "detector" in blob || "meter" in blob || "humidity" in blob ->
                SmartHomeSubtype.SENSOR
            device.category.equals("LIGHTING", ignoreCase = true) ||
                "bulb" in blob || "light" in blob || "lamp" in blob || "hue" in blob ->
                SmartHomeSubtype.BULB
            else -> SmartHomeSubtype.IOT
        }
    }

    fun canonicalCommandsFor(
        archetype: RemoteArchetype,
        subtype: SmartHomeSubtype? = null
    ): List<String> = when (archetype) {
        RemoteArchetype.TV -> TV_COMMANDS
        RemoteArchetype.AC -> AC_COMMANDS
        RemoteArchetype.FAN -> FAN_COMMANDS
        RemoteArchetype.PC -> PC_COMMANDS
        RemoteArchetype.SMART_HOME -> when (subtype) {
            SmartHomeSubtype.BULB -> SMART_BULB_COMMANDS
            SmartHomeSubtype.PLUG -> SMART_PLUG_COMMANDS
            SmartHomeSubtype.SWITCH -> SMART_SWITCH_COMMANDS
            SmartHomeSubtype.SPEAKER -> SMART_SPEAKER_COMMANDS
            SmartHomeSubtype.SENSOR -> SMART_SENSOR_COMMANDS
            SmartHomeSubtype.IOT, null -> SMART_PLUG_COMMANDS
        }
        RemoteArchetype.UNKNOWN -> listOf("STATUS_READ")
    }

    fun verifiedCommandsFor(device: DeviceEntity): List<String> =
        device.supportedCommandsCsv
            .split(",")
            .map { it.trim().uppercase() }
            .filter { it.isNotEmpty() }
            .distinct()

    fun isCommandVerified(device: DeviceEntity, commandKey: String): Boolean {
        val normalized = commandKey.trim().uppercase()
        if (normalized == "STATUS_READ" || normalized == "DISCONNECT") return true
        return normalized in verifiedCommandsFor(device)
    }

    fun isSensitiveCommand(commandKey: String, deviceIsSensitive: Boolean): Boolean {
        val normalized = commandKey.trim().uppercase()
        return deviceIsSensitive || normalized in SENSITIVE_COMMANDS
    }

    fun clampAcTemperature(tempC: Int): Int = tempC.coerceIn(AC_MIN_TEMP_C, AC_MAX_TEMP_C)

    fun tvBrandHint(device: DeviceEntity): String {
        val b = "${device.brand} ${device.model} ${device.name}".lowercase()
        return when {
            "samsung" in b -> "Samsung Smart TV (Local WebSocket / IR profile)"
            "lg" in b -> "LG webOS TV (Authorized pairing / IR profile)"
            "android tv" in b || "google tv" in b || "chromecast" in b -> "Android TV (mDNS / Authorized API)"
            "box" in b || "roku" in b || "fire" in b -> "TV Box / Streaming Device (Verified API / IR)"
            else -> "Smart TV / Media Display (Verified controls only)"
        }
    }

    fun displayLabel(commandKey: String): String = when (commandKey.trim().uppercase()) {
        "VOL_UP" -> "Vol +"
        "VOL_DOWN" -> "Vol -"
        "CH_UP" -> "Ch +"
        "CH_DOWN" -> "Ch -"
        "TEMP_UP" -> "Temp +"
        "TEMP_DOWN" -> "Temp -"
        "MODE_COOL" -> "Cool"
        "MODE_HEAT" -> "Heat"
        "MODE_AUTO" -> "Auto"
        "MODE_DRY" -> "Dry"
        "MODE_CYCLE" -> "Mode"
        "FAN_SPEED" -> "Fan Speed"
        "LIGHT_TOGGLE" -> "Light"
        "PLAY_PAUSE" -> "Play / Pause"
        "SLIDE_PREV" -> "Prev Slide"
        "SLIDE_NEXT" -> "Next Slide"
        "SLIDE_START" -> "Start Show"
        "SLIDE_END" -> "End Show"
        "KEYBOARD_TEXT" -> "Keyboard"
        "MOUSE_PAD" -> "Mouse"
        "FILE_SEND" -> "Send File"
        "LOCK_PC" -> "Lock PC"
        "STATUS_READ" -> "Status"
        "BRIGHTNESS_UP" -> "Bright +"
        "BRIGHTNESS_DOWN" -> "Bright -"
        "COLOR_TEMP" -> "Color Temp"
        "RGB_PRESET" -> "Color"
        else -> commandKey.replace("_", " ").lowercase()
            .replaceFirstChar { it.uppercase() }
    }

    fun redactParameterForLog(commandKey: String, parameter: String): String {
        val key = commandKey.uppercase()
        if (key == "KEYBOARD_TEXT" || key == "CLIPBOARD_SYNC") {
            return if (parameter.isBlank()) "" else "[redacted ${parameter.length} chars]"
        }
        val lower = parameter.lowercase()
        return if (
            "token" in lower || "secret" in lower || "password" in lower || "apikey" in lower
        ) {
            "[redacted]"
        } else {
            parameter
        }
    }
}
