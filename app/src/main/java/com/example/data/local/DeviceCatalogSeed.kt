package com.example.data.local

import com.example.data.model.CompatibilityStatus
import com.example.data.model.DeviceCategory
import com.example.data.model.ProtocolType
import com.example.data.model.TestingStatus

/**
 * Honest reference device profile catalog & default structure.
 * Every profile clearly discloses unverified status until validated on physical hardware.
 */
object DeviceCatalogSeed {

    val defaultHomes = listOf(
        HomeEntity(id = "home_main", name = "Primary Home", timezone = "Local", isDefault = true),
        HomeEntity(id = "home_office", name = "Studio / Office", timezone = "Local", isDefault = false)
    )

    val defaultRooms = listOf(
        RoomEntity(id = "room_living", homeId = "home_main", name = "Living Room", iconKey = "living", sortOrder = 0),
        RoomEntity(id = "room_bedroom", homeId = "home_main", name = "Master Bedroom", iconKey = "bed", sortOrder = 1),
        RoomEntity(id = "room_kitchen", homeId = "home_main", name = "Kitchen", iconKey = "kitchen", sortOrder = 2),
        RoomEntity(id = "room_entry", homeId = "home_main", name = "Main Entrance", iconKey = "security", sortOrder = 3),
        RoomEntity(id = "room_desk", homeId = "home_office", name = "Workstation", iconKey = "office", sortOrder = 0)
    )

    val profiles: List<DeviceProfileEntity> = listOf(
        // ENTERTAINMENT
        DeviceProfileEntity(
            profileId = "tv_samsung_tizen",
            brand = "Samsung",
            manufacturer = "Samsung Electronics",
            model = "QLED / Crystal UHD (Tizen)",
            category = DeviceCategory.ENTERTAINMENT.name,
            protocol = ProtocolType.WIFI_MDNS.name,
            commandsCsv = "POWER,VOL_UP,VOL_DOWN,MUTE,CH_UP,CH_DOWN,UP,DOWN,LEFT,RIGHT,OK,BACK,HOME,INPUT,PLAY_PAUSE",
            requiredHardware = "Same LAN Wi-Fi + TV WebSocket permission prompt",
            connectionRequirements = "TLS WebSocket token approval on TV screen",
            compatStatus = CompatibilityStatus.UNVERIFIED.name,
            testingStatus = TestingStatus.PENDING_HARDWARE.name,
            evidenceNote = "Awaiting real Samsung Tizen TV verification"
        ),
        DeviceProfileEntity(
            profileId = "tv_lg_webos",
            brand = "LG",
            manufacturer = "LG Electronics",
            model = "OLED / NanoCell (webOS)",
            category = DeviceCategory.ENTERTAINMENT.name,
            protocol = ProtocolType.SSDP_UPNP.name,
            commandsCsv = "POWER,VOL_UP,VOL_DOWN,MUTE,CH_UP,CH_DOWN,UP,DOWN,LEFT,RIGHT,OK,BACK,HOME,INPUT,PLAY_PAUSE",
            requiredHardware = "Same LAN Wi-Fi + LG Connect Apps enabled",
            connectionRequirements = "SSDP discovery + pairing key confirmation",
            compatStatus = CompatibilityStatus.UNVERIFIED.name,
            testingStatus = TestingStatus.PENDING_HARDWARE.name,
            evidenceNote = "Awaiting real LG webOS TV verification"
        ),
        DeviceProfileEntity(
            profileId = "tv_android_google",
            brand = "Google / Sony / TCL",
            manufacturer = "Android TV Ecosystem",
            model = "Android TV / Google TV",
            category = DeviceCategory.ENTERTAINMENT.name,
            protocol = ProtocolType.WIFI_MDNS.name,
            commandsCsv = "POWER,VOL_UP,VOL_DOWN,MUTE,UP,DOWN,LEFT,RIGHT,OK,BACK,HOME,PLAY_PAUSE,MIC_SEARCH",
            requiredHardware = "Wi-Fi LAN + Android TV Remote Service v2",
            connectionRequirements = "6-character PIN TLS certificate pairing",
            compatStatus = CompatibilityStatus.UNVERIFIED.name,
            testingStatus = TestingStatus.PENDING_HARDWARE.name,
            evidenceNote = "Awaiting real Android TV Remote v2 handshake test"
        ),
        DeviceProfileEntity(
            profileId = "ir_tv_generic",
            brand = "Universal IR",
            manufacturer = "NEC / Sony / RC5 IR Standard",
            model = "Generic IR Television",
            category = DeviceCategory.ENTERTAINMENT.name,
            protocol = ProtocolType.INFRARED.name,
            commandsCsv = "POWER,VOL_UP,VOL_DOWN,MUTE,CH_UP,CH_DOWN,UP,DOWN,LEFT,RIGHT,OK,BACK,INPUT",
            requiredHardware = "Built-in phone IR blaster (ConsumerIrManager) or USB-C IR adapter",
            connectionRequirements = "Direct line-of-sight (one-way; confirmation not possible)",
            compatStatus = CompatibilityStatus.LIMITED_SUPPORT.name,
            testingStatus = TestingStatus.PENDING_HARDWARE.name,
            evidenceNote = "One-way IR pulse transmitter implemented; no hardware ack"
        ),
        DeviceProfileEntity(
            profileId = "projector_epson",
            brand = "Epson",
            manufacturer = "Seiko Epson",
            model = "Home Cinema / PowerLite",
            category = DeviceCategory.ENTERTAINMENT.name,
            protocol = ProtocolType.INFRARED.name,
            commandsCsv = "POWER,VOL_UP,VOL_DOWN,MUTE,INPUT,MENU,UP,DOWN,LEFT,RIGHT,OK",
            requiredHardware = "IR blaster or Ethernet bridge",
            connectionRequirements = "IR line-of-sight",
            compatStatus = CompatibilityStatus.UNVERIFIED.name,
            testingStatus = TestingStatus.PENDING_HARDWARE.name,
            evidenceNote = "Unverified without physical projector"
        ),
        DeviceProfileEntity(
            profileId = "soundbar_bt_generic",
            brand = "Sony / JBL / Bose",
            manufacturer = "Bluetooth Audio",
            model = "Soundbar / Bluetooth Speaker",
            category = DeviceCategory.ENTERTAINMENT.name,
            protocol = ProtocolType.BLUETOOTH.name,
            commandsCsv = "VOL_UP,VOL_DOWN,MUTE,PLAY_PAUSE,NEXT,PREV,INPUT",
            requiredHardware = "Bluetooth A2DP/AVRCP radio",
            connectionRequirements = "OS Bluetooth pairing required",
            compatStatus = CompatibilityStatus.LIMITED_SUPPORT.name,
            testingStatus = TestingStatus.PENDING_HARDWARE.name,
            evidenceNote = "AVRCP commands limited by vendor firmware"
        ),
        DeviceProfileEntity(
            profileId = "stb_hdmi_cec",
            brand = "Universal",
            manufacturer = "HDMI Forum",
            model = "Set-Top Box / Blu-ray / Streaming Box",
            category = DeviceCategory.ENTERTAINMENT.name,
            protocol = ProtocolType.HDMI_CEC.name,
            commandsCsv = "POWER,UP,DOWN,LEFT,RIGHT,OK,BACK,HOME,PLAY_PAUSE",
            requiredHardware = "External HDMI-CEC IP bridge (phones lack HDMI-CEC pin)",
            connectionRequirements = "Bridge pairing on LAN",
            compatStatus = CompatibilityStatus.NOT_SUPPORTED.name,
            testingStatus = TestingStatus.LIMITED_API.name,
            evidenceNote = "Requires external CEC hardware bridge"
        ),

        // CLIMATE
        DeviceProfileEntity(
            profileId = "ac_gree_ir",
            brand = "Gree / Haier / Dawlance",
            manufacturer = "HVAC IR Group",
            model = "Split Inverter AC (IR)",
            category = DeviceCategory.CLIMATE.name,
            protocol = ProtocolType.INFRARED.name,
            commandsCsv = "POWER,TEMP_UP,TEMP_DOWN,MODE_COOL,MODE_HEAT,MODE_DRY,FAN_SPEED,SWING,TURBO",
            requiredHardware = "Built-in IR blaster or External Wi-Fi IR hub",
            connectionRequirements = "Line-of-sight IR; one-way command send",
            compatStatus = CompatibilityStatus.LIMITED_SUPPORT.name,
            testingStatus = TestingStatus.PENDING_HARDWARE.name,
            evidenceNote = "IR frame carrier 38kHz supported where phone has IR emitter"
        ),
        DeviceProfileEntity(
            profileId = "ac_daikin_wifi",
            brand = "Daikin",
            manufacturer = "Daikin Industries",
            model = "Smart Wi-Fi Air Conditioner",
            category = DeviceCategory.CLIMATE.name,
            protocol = ProtocolType.MANUFACTURER_API.name,
            commandsCsv = "POWER,TEMP_UP,TEMP_DOWN,MODE_COOL,MODE_HEAT,FAN_SPEED,TIMER",
            requiredHardware = "Daikin BRP local LAN module",
            connectionRequirements = "Local authenticated endpoint",
            compatStatus = CompatibilityStatus.UNVERIFIED.name,
            testingStatus = TestingStatus.PENDING_HARDWARE.name,
            evidenceNote = "Requires vendor API credentials / physical unit"
        ),
        DeviceProfileEntity(
            profileId = "fan_ceiling_ir",
            brand = "Orient / Pak Fan / Xiaomi",
            manufacturer = "Ceiling Fan Ecosystem",
            model = "Smart Inverter Ceiling Fan",
            category = DeviceCategory.CLIMATE.name,
            protocol = ProtocolType.INFRARED.name,
            commandsCsv = "POWER,FAN_SPEED,TIMER,SWING,LIGHT_TOGGLE",
            requiredHardware = "IR emitter or Wi-Fi fan controller",
            connectionRequirements = "IR line-of-sight",
            compatStatus = CompatibilityStatus.UNVERIFIED.name,
            testingStatus = TestingStatus.PENDING_HARDWARE.name,
            evidenceNote = "Awaiting brand-specific IR timing capture"
        ),
        DeviceProfileEntity(
            profileId = "thermostat_matter",
            brand = "Matter Standard",
            manufacturer = "CSA Matter",
            model = "Thermostat / Air Purifier / Heater",
            category = DeviceCategory.CLIMATE.name,
            protocol = ProtocolType.MATTER.name,
            commandsCsv = "POWER,TEMP_UP,TEMP_DOWN,MODE_COOL,MODE_HEAT,FAN_SPEED",
            requiredHardware = "Matter controller / Thread border router",
            connectionRequirements = "Matter commissioning QR code",
            compatStatus = CompatibilityStatus.UNVERIFIED.name,
            testingStatus = TestingStatus.LIMITED_API.name,
            evidenceNote = "Requires external Matter fabric & physical sensor"
        ),

        // LIGHTING
        DeviceProfileEntity(
            profileId = "light_philips_hue",
            brand = "Philips Hue",
            manufacturer = "Signify",
            model = "White & Color Ambiance / Dimmer",
            category = DeviceCategory.LIGHTING.name,
            protocol = ProtocolType.ZIGBEE.name,
            commandsCsv = "POWER,BRIGHTNESS_UP,BRIGHTNESS_DOWN,COLOR_TEMP,RGB_PRESET,SCENE",
            requiredHardware = "Philips Hue Bridge (Zigbee) on LAN",
            connectionRequirements = "Physical bridge button press for API key",
            compatStatus = CompatibilityStatus.UNVERIFIED.name,
            testingStatus = TestingStatus.PENDING_HARDWARE.name,
            evidenceNote = "Bridge adapter spec defined; untested without Hue Bridge"
        ),
        DeviceProfileEntity(
            profileId = "light_tplink_kasa",
            brand = "TP-Link Tapo / Kasa",
            manufacturer = "TP-Link",
            model = "Smart Bulb / LED Strip / Smart Switch",
            category = DeviceCategory.LIGHTING.name,
            protocol = ProtocolType.WIFI_MDNS.name,
            commandsCsv = "POWER,BRIGHTNESS_UP,BRIGHTNESS_DOWN,COLOR_TEMP,RGB_PRESET",
            requiredHardware = "2.4GHz Wi-Fi LAN",
            connectionRequirements = "Authenticated local protocol",
            compatStatus = CompatibilityStatus.UNVERIFIED.name,
            testingStatus = TestingStatus.PENDING_HARDWARE.name,
            evidenceNote = "Awaiting real hardware handshake test"
        ),

        // APPLIANCES
        DeviceProfileEntity(
            profileId = "appliance_vacuum_roborock",
            brand = "Roborock / Roomba",
            manufacturer = "Smart Vacuum Ecosystem",
            model = "Robot Vacuum Cleaner",
            category = DeviceCategory.APPLIANCES.name,
            protocol = ProtocolType.MANUFACTURER_API.name,
            commandsCsv = "START_CLEAN,PAUSE,RETURN_DOCK,FAN_SPEED",
            requiredHardware = "Vendor bridge or local token",
            connectionRequirements = "Authenticated LAN/token access",
            compatStatus = CompatibilityStatus.UNVERIFIED.name,
            testingStatus = TestingStatus.PENDING_HARDWARE.name,
            evidenceNote = "Requires vendor device token"
        ),
        DeviceProfileEntity(
            profileId = "appliance_lg_thinq",
            brand = "LG / Samsung / Bosch",
            manufacturer = "Major Appliances",
            model = "Washer / Fridge / Dishwasher",
            category = DeviceCategory.APPLIANCES.name,
            protocol = ProtocolType.MANUFACTURER_API.name,
            commandsCsv = "STATUS_READ,PAUSE,CYCLE_INFO",
            requiredHardware = "Vendor cloud/OAuth integration",
            connectionRequirements = "Owner account authorization; safety-limited control",
            compatStatus = CompatibilityStatus.LIMITED_SUPPORT.name,
            testingStatus = TestingStatus.LIMITED_API.name,
            evidenceNote = "Remote start restricted by appliance safety standards"
        ),

        // SECURITY (Sensitive)
        DeviceProfileEntity(
            profileId = "security_yale_lock",
            brand = "Yale / August / Schlage",
            manufacturer = "Smart Access",
            model = "Smart Door Lock (2-Step Confirm)",
            category = DeviceCategory.SECURITY.name,
            protocol = ProtocolType.ZWAVE.name,
            commandsCsv = "LOCK,UNLOCK,STATUS_READ",
            requiredHardware = "Z-Wave/Matter bridge + 2-step user confirmation",
            connectionRequirements = "Encrypted session + explicit owner approval",
            compatStatus = CompatibilityStatus.UNVERIFIED.name,
            testingStatus = TestingStatus.PENDING_HARDWARE.name,
            evidenceNote = "Always gated behind sensitive-action confirmation"
        ),
        DeviceProfileEntity(
            profileId = "security_camera_onvif",
            brand = "Universal ONVIF",
            manufacturer = "IP Camera / Doorbell / Alarm",
            model = "Camera / Motion Sensor / Alarm",
            category = DeviceCategory.SECURITY.name,
            protocol = ProtocolType.WIFI_MDNS.name,
            commandsCsv = "STATUS_READ,ARM_AWAY,DISARM,SNAPSHOT_REQUEST",
            requiredHardware = "LAN camera/alarm panel with credentials",
            connectionRequirements = "No covert viewing; owner-authenticated access only",
            compatStatus = CompatibilityStatus.UNVERIFIED.name,
            testingStatus = TestingStatus.PENDING_HARDWARE.name,
            evidenceNote = "Awaiting physical ONVIF device verification"
        ),

        // OTHER & ECOSYSTEM PEERS
        DeviceProfileEntity(
            profileId = "pc_windows_receiver",
            brand = "All In One Remote",
            manufacturer = "Windows Receiver (.NET)",
            model = "Windows 10/11 PC Receiver",
            category = DeviceCategory.OTHER.name,
            protocol = ProtocolType.WINDOWS_RECEIVER.name,
            commandsCsv = "MOUSE_PAD,KEYBOARD_TEXT,PLAY_PAUSE,NEXT,PREV,VOL_UP,VOL_DOWN,MUTE,SLIDE_NEXT,SLIDE_PREV,CLIPBOARD_SYNC,FILE_SEND,SCREEN_SHARE,LOCK_PC,DISCONNECT",
            requiredHardware = "Windows PC running companion .NET receiver app",
            connectionRequirements = "6-digit PIN + TLS fingerprint + per-scope approval",
            compatStatus = CompatibilityStatus.LIMITED_SUPPORT.name,
            testingStatus = TestingStatus.UNIT_TESTED.name,
            evidenceNote = "Protocol contract & Android client built; Windows binary needs .NET SDK"
        ),
        DeviceProfileEntity(
            profileId = "phone_android_companion",
            brand = "All In One Remote",
            manufacturer = "Built-in Companion Mode",
            model = "Android Phone Companion",
            category = DeviceCategory.OTHER.name,
            protocol = ProtocolType.ANDROID_COMPANION.name,
            commandsCsv = "SCREEN_SHARE_CONSENT,REMOTE_ASSIST,CLIPBOARD_SYNC,FILE_SEND,SESSION_EXTEND,DISCONNECT",
            requiredHardware = "Second Android phone running All In One Remote (Companion Mode)",
            connectionRequirements = "MediaProjection consent + expiring session + visible notification",
            compatStatus = CompatibilityStatus.LIMITED_SUPPORT.name,
            testingStatus = TestingStatus.UNIT_TESTED.name,
            evidenceNote = "Built into unified APK; respects Android OS security boundaries"
        ),
        DeviceProfileEntity(
            profileId = "other_smart_plug",
            brand = "TP-Link / Shelly / Sonoff",
            manufacturer = "Energy & Plugs",
            model = "Smart Plug / Energy Monitor",
            category = DeviceCategory.OTHER.name,
            protocol = ProtocolType.THREAD.name,
            commandsCsv = "POWER,STATUS_READ,ENERGY_REPORT",
            requiredHardware = "Thread border router or Wi-Fi LAN plug",
            connectionRequirements = "Authenticated local pairing",
            compatStatus = CompatibilityStatus.UNVERIFIED.name,
            testingStatus = TestingStatus.PENDING_HARDWARE.name,
            evidenceNote = "Energy dashboard displays live values once real plug paired"
        ),
        DeviceProfileEntity(
            profileId = "other_curtain_garage",
            brand = "Aqara / Somfy / Chamberlain",
            manufacturer = "Home Access & Shades",
            model = "Smart Curtains / Blinds / Garage Door",
            category = DeviceCategory.OTHER.name,
            protocol = ProtocolType.ZIGBEE.name,
            commandsCsv = "OPEN,CLOSE,STOP,STATUS_READ",
            requiredHardware = "Zigbee/Matter bridge (garage requires 2-step confirm)",
            connectionRequirements = "Encrypted bridge session",
            compatStatus = CompatibilityStatus.UNVERIFIED.name,
            testingStatus = TestingStatus.PENDING_HARDWARE.name,
            evidenceNote = "Garage operations classified sensitive"
        )
    )

    /**
     * Initial example profile bindings so users can immediately explore the ecosystem architecture.
     * Clearly flagged as NOT verified/online until paired with real hardware.
     */
    val starterDevices: List<DeviceEntity> = listOf(
        DeviceEntity(
            id = "dev_win_pc",
            homeId = "home_office",
            roomId = "room_desk",
            profileId = "pc_windows_receiver",
            name = "Windows PC Receiver",
            brand = "All In One Remote",
            model = "Windows 10/11 Receiver",
            category = DeviceCategory.OTHER.name,
            protocol = ProtocolType.WINDOWS_RECEIVER.name,
            address = "Unpaired — Use Discovery / PIN",
            compatStatus = CompatibilityStatus.LIMITED_SUPPORT.name,
            testingStatus = TestingStatus.UNIT_TESTED.name,
            supportedCommandsCsv = "MOUSE_PAD,KEYBOARD_TEXT,PLAY_PAUSE,NEXT,PREV,VOL_UP,VOL_DOWN,MUTE,SLIDE_NEXT,SLIDE_PREV,CLIPBOARD_SYNC,FILE_SEND,SCREEN_SHARE,LOCK_PC,DISCONNECT",
            isFavorite = true,
            isOnline = false,
            isPaired = false,
            isSensitive = false,
            connectionState = "DISCONNECTED",
            firmwareVersion = "Protocol v1.0.0",
            healthScore = 0
        ),
        DeviceEntity(
            id = "dev_living_tv",
            homeId = "home_main",
            roomId = "room_living",
            profileId = "ir_tv_generic",
            name = "Living Room TV (IR)",
            brand = "Universal IR",
            model = "NEC / RC5 IR Profile",
            category = DeviceCategory.ENTERTAINMENT.name,
            protocol = ProtocolType.INFRARED.name,
            address = "Local IR Blaster",
            compatStatus = CompatibilityStatus.LIMITED_SUPPORT.name,
            testingStatus = TestingStatus.PENDING_HARDWARE.name,
            supportedCommandsCsv = "POWER,VOL_UP,VOL_DOWN,MUTE,CH_UP,CH_DOWN,UP,DOWN,LEFT,RIGHT,OK,BACK,INPUT",
            isFavorite = true,
            isOnline = false,
            isPaired = false,
            connectionState = "HW_CHECK_REQUIRED",
            firmwareVersion = "IR 38kHz",
            healthScore = 0
        ),
        DeviceEntity(
            id = "dev_bedroom_ac",
            homeId = "home_main",
            roomId = "room_bedroom",
            profileId = "ac_gree_ir",
            name = "Bedroom AC (IR)",
            brand = "Gree / Haier",
            model = "Split Inverter IR",
            category = DeviceCategory.CLIMATE.name,
            protocol = ProtocolType.INFRARED.name,
            address = "Local IR Blaster",
            compatStatus = CompatibilityStatus.LIMITED_SUPPORT.name,
            testingStatus = TestingStatus.PENDING_HARDWARE.name,
            supportedCommandsCsv = "POWER,TEMP_UP,TEMP_DOWN,MODE_COOL,MODE_HEAT,MODE_DRY,FAN_SPEED,SWING,TURBO",
            isFavorite = true,
            isOnline = false,
            isPaired = false,
            connectionState = "HW_CHECK_REQUIRED",
            firmwareVersion = "IR Frame",
            healthScore = 0
        ),
        DeviceEntity(
            id = "dev_companion_phone",
            homeId = "home_main",
            roomId = "room_living",
            profileId = "phone_android_companion",
            name = "Android Companion",
            brand = "All In One Remote",
            model = "Phone Companion",
            category = DeviceCategory.OTHER.name,
            protocol = ProtocolType.ANDROID_COMPANION.name,
            address = "Unpaired — Consent Required",
            compatStatus = CompatibilityStatus.LIMITED_SUPPORT.name,
            testingStatus = TestingStatus.UNIT_TESTED.name,
            supportedCommandsCsv = "SCREEN_SHARE_CONSENT,REMOTE_ASSIST,CLIPBOARD_SYNC,FILE_SEND,SESSION_EXTEND,DISCONNECT",
            isFavorite = false,
            isOnline = false,
            isPaired = false,
            isSensitive = true,
            connectionState = "DISCONNECTED",
            firmwareVersion = "Protocol v1.0.0",
            healthScore = 0
        ),
        DeviceEntity(
            id = "dev_living_light",
            homeId = "home_main",
            roomId = "room_living",
            profileId = "light_tplink_kasa",
            name = "Living Room Light",
            brand = "TP-Link / Hue",
            model = "Smart Bulb Profile",
            category = DeviceCategory.LIGHTING.name,
            protocol = ProtocolType.WIFI_MDNS.name,
            address = "Unpaired — LAN Discovery",
            compatStatus = CompatibilityStatus.UNVERIFIED.name,
            testingStatus = TestingStatus.PENDING_HARDWARE.name,
            supportedCommandsCsv = "POWER,BRIGHTNESS_UP,BRIGHTNESS_DOWN,COLOR_TEMP,RGB_PRESET",
            isFavorite = false,
            isOnline = false,
            isPaired = false,
            connectionState = "DISCONNECTED",
            firmwareVersion = "Unknown",
            healthScore = 0
        ),
        DeviceEntity(
            id = "dev_entry_lock",
            homeId = "home_main",
            roomId = "room_entry",
            profileId = "security_yale_lock",
            name = "Front Door Lock",
            brand = "Yale / Matter",
            model = "Smart Lock (Sensitive)",
            category = DeviceCategory.SECURITY.name,
            protocol = ProtocolType.ZWAVE.name,
            address = "Requires Bridge & 2-Step Auth",
            compatStatus = CompatibilityStatus.UNVERIFIED.name,
            testingStatus = TestingStatus.PENDING_HARDWARE.name,
            supportedCommandsCsv = "LOCK,UNLOCK,STATUS_READ",
            isFavorite = false,
            isOnline = false,
            isPaired = false,
            isSensitive = true,
            connectionState = "BRIDGE_REQUIRED",
            firmwareVersion = "Unknown",
            healthScore = 0
        )
    )

    val presetAutomations: List<AutomationEntity> = listOf(
        AutomationEntity(
            id = "auto_good_morning",
            homeId = "home_main",
            name = "Good Morning",
            description = "Turns on supported lights, switches climate to gentle fan, and checks device status.",
            triggerType = "TIME",
            triggerDetail = "Daily at 07:00",
            conditionDetail = "Owner home & device authorized",
            actionsSpec = "dev_living_light:POWER:ON|dev_bedroom_ac:FAN_SPEED:LOW",
            executionMode = "PARALLEL",
            delaySeconds = 0,
            isEnabled = true,
            isPreset = true
        ),
        AutomationEntity(
            id = "auto_movie_time",
            homeId = "home_main",
            name = "Movie Time",
            description = "Dims lights, powers TV, and sets audio/media controls sequentially.",
            triggerType = "MANUAL",
            triggerDetail = "One-tap Scene / Voice",
            conditionDetail = "Devices paired & IR/LAN available",
            actionsSpec = "dev_living_tv:POWER:ON|dev_living_light:BRIGHTNESS_DOWN:20|dev_win_pc:PLAY_PAUSE:PLAY",
            executionMode = "SEQUENTIAL",
            delaySeconds = 1,
            isEnabled = true,
            isPreset = true
        ),
        AutomationEntity(
            id = "auto_study_mode",
            homeId = "home_office",
            name = "Study Mode",
            description = "Brightens desk lighting, mutes media, and readies PC presentation mode.",
            triggerType = "TIME",
            triggerDetail = "Weekdays at 16:00",
            conditionDetail = "Focus window active",
            actionsSpec = "dev_living_light:BRIGHTNESS_UP:100|dev_win_pc:MUTE:ON",
            executionMode = "PARALLEL",
            delaySeconds = 0,
            isEnabled = false,
            isPreset = true
        ),
        AutomationEntity(
            id = "auto_sleep_mode",
            homeId = "home_main",
            name = "Sleep Mode",
            description = "Turns off entertainment and lighting, sets AC to night mode, confirms lock status.",
            triggerType = "TIME",
            triggerDetail = "Daily at 23:00",
            conditionDetail = "Sensitive lock check requires approval",
            actionsSpec = "dev_living_tv:POWER:OFF|dev_living_light:POWER:OFF|dev_bedroom_ac:MODE_COOL:24C|dev_entry_lock:STATUS_READ",
            executionMode = "SEQUENTIAL",
            delaySeconds = 1,
            isEnabled = true,
            isPreset = true
        ),
        AutomationEntity(
            id = "auto_away_mode",
            homeId = "home_main",
            name = "Away Mode",
            description = "Powers down non-essential devices and verifies entry security lock state.",
            triggerType = "DEVICE_STATE",
            triggerDetail = "Manual Away Activation",
            conditionDetail = "2-step confirmation for locks",
            actionsSpec = "dev_living_tv:POWER:OFF|dev_living_light:POWER:OFF|dev_bedroom_ac:POWER:OFF|dev_win_pc:LOCK_PC",
            executionMode = "PARALLEL",
            delaySeconds = 0,
            isEnabled = false,
            isPreset = true
        )
    )

    val declarativePlugins: List<PluginEntity> = listOf(
        PluginEntity(
            pluginId = "plugin_ir_nec_pack",
            name = "NEC / RC5 / Sony IR Pack",
            version = "1.0.0",
            protocol = ProtocolType.INFRARED.name,
            description = "Declarative IR pulse timing tables (no executable code).",
            capabilitiesCsv = "TV,AC,FAN,PROJECTOR",
            isEnabled = true,
            signatureVerified = true,
            compatStatus = CompatibilityStatus.LIMITED_SUPPORT.name
        ),
        PluginEntity(
            pluginId = "plugin_ssdp_upnp",
            name = "SSDP / UPnP LAN Descriptor",
            version = "1.0.0",
            protocol = ProtocolType.SSDP_UPNP.name,
            description = "Read-only M-SEARCH service discovery descriptors.",
            capabilitiesCsv = "DISCOVERY,TV,MEDIA",
            isEnabled = true,
            signatureVerified = true,
            compatStatus = CompatibilityStatus.LIMITED_SUPPORT.name
        ),
        PluginEntity(
            pluginId = "plugin_matter_bridge",
            name = "Matter Bridge Profile Pack",
            version = "0.9.0",
            protocol = ProtocolType.MATTER.name,
            description = "External Matter/Thread controller mapping profiles.",
            capabilitiesCsv = "LIGHTING,CLIMATE,PLUGS",
            isEnabled = false,
            signatureVerified = false,
            compatStatus = CompatibilityStatus.UNVERIFIED.name
        ),
        PluginEntity(
            pluginId = "plugin_zigbee_bridge",
            name = "Zigbee Bridge Profile Pack",
            version = "0.9.0",
            protocol = ProtocolType.ZIGBEE.name,
            description = "Hue/Aqara bridge descriptor definitions.",
            capabilitiesCsv = "LIGHTING,CURTAINS,SENSORS",
            isEnabled = false,
            signatureVerified = false,
            compatStatus = CompatibilityStatus.UNVERIFIED.name
        ),
        PluginEntity(
            pluginId = "plugin_zwave_bridge",
            name = "Z-Wave Bridge Profile Pack",
            version = "0.9.0",
            protocol = ProtocolType.ZWAVE.name,
            description = "Lock and alarm bridge profiles with 2-step gating.",
            capabilitiesCsv = "SECURITY,LOCKS",
            isEnabled = false,
            signatureVerified = false,
            compatStatus = CompatibilityStatus.UNVERIFIED.name
        )
    )
}
