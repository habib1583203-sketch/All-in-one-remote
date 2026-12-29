package com.example.intelligence

/**
 * Maintainable global manufacturer profile registry.
 * Listing a manufacturer NEVER implies every model from that brand is supported.
 * Only documented public APIs, official SDKs, and authorized interfaces are referenced.
 */
object ManufacturerRegistry {

    val allProfiles: List<ManufacturerProfile> = listOf(
        ManufacturerProfile(
            id = "samsung",
            displayName = "Samsung",
            aliases = listOf("samsung", "tizen", "qled", "crystal uhd", "smartthings"),
            categories = listOf(IntelligenceCategory.SMART_TV, IntelligenceCategory.AIR_CONDITIONER, IntelligenceCategory.SMART_HOME),
            supportedProtocols = listOf("Wi-Fi / LAN", "WebSocket (WSS)", "mDNS", "Infrared (IR)"),
            integrationTier = IntegrationTier.PROFILE_ONLY,
            apiPolicyNote = "Official Tizen TV pairing token prompt / SmartThings authorized API only.",
            limitations = "Model-specific; TV pairing requires on-screen user approval. Physical hardware test pending.",
            profileIds = listOf("tv_samsung_tizen", "appliance_lg_thinq")
        ),
        ManufacturerProfile(
            id = "lg",
            displayName = "LG",
            aliases = listOf("lg", "lg electronics", "webos", "nanocell", "thinq"),
            categories = listOf(IntelligenceCategory.SMART_TV, IntelligenceCategory.AIR_CONDITIONER, IntelligenceCategory.SMART_HOME),
            supportedProtocols = listOf("SSDP / UPnP", "WebSocket (WSS)", "Infrared (IR)"),
            integrationTier = IntegrationTier.PROFILE_ONLY,
            apiPolicyNote = "LG Connect Apps / authorized webOS pairing key or official ThinQ OAuth.",
            limitations = "Older non-smart units require IR blaster. Physical hardware verification pending.",
            profileIds = listOf("tv_lg_webos", "appliance_lg_thinq")
        ),
        ManufacturerProfile(
            id = "sony",
            displayName = "Sony",
            aliases = listOf("sony", "bravia", "playstation"),
            categories = listOf(IntelligenceCategory.SMART_TV, IntelligenceCategory.ANDROID_TV, IntelligenceCategory.MEDIA_PLAYER, IntelligenceCategory.PROJECTOR),
            supportedProtocols = listOf("mDNS", "Wi-Fi / LAN", "Bluetooth Classic", "Infrared (IR)"),
            integrationTier = IntegrationTier.PROFILE_ONLY,
            apiPolicyNote = "Android TV Remote Service v2 or documented Bravia IP control with PIN.",
            limitations = "Pre-shared key or TLS PIN required; unverified on physical Sony hardware.",
            profileIds = listOf("tv_android_google", "soundbar_bt_generic")
        ),
        ManufacturerProfile(
            id = "tcl",
            displayName = "TCL",
            aliases = listOf("tcl"),
            categories = listOf(IntelligenceCategory.SMART_TV, IntelligenceCategory.ANDROID_TV, IntelligenceCategory.GOOGLE_TV, IntelligenceCategory.AIR_CONDITIONER),
            supportedProtocols = listOf("mDNS", "Wi-Fi / LAN", "Infrared (IR)"),
            integrationTier = IntegrationTier.PROFILE_ONLY,
            apiPolicyNote = "Android TV / Google TV Remote v2 or Roku ECP where officially exposed.",
            limitations = "IR fallback requires built-in/external IR emitter. Unverified on physical TCL unit.",
            profileIds = listOf("tv_android_google")
        ),
        ManufacturerProfile(
            id = "hisense",
            displayName = "Hisense",
            aliases = listOf("hisense", "vidaa"),
            categories = listOf(IntelligenceCategory.SMART_TV, IntelligenceCategory.ANDROID_TV, IntelligenceCategory.AIR_CONDITIONER),
            supportedProtocols = listOf("Wi-Fi / LAN", "mDNS", "Infrared (IR)"),
            integrationTier = IntegrationTier.PROFILE_ONLY,
            apiPolicyNote = "Google TV Remote v2 or documented local interface where available.",
            limitations = "VIDAA local API differs by region/model; not yet verified on physical hardware.",
            profileIds = listOf("tv_android_google")
        ),
        ManufacturerProfile(
            id = "xiaomi",
            displayName = "Xiaomi",
            aliases = listOf("xiaomi", "redmi", "mi tv", "mi box", "poco"),
            categories = listOf(IntelligenceCategory.SMART_TV, IntelligenceCategory.ANDROID_TV, IntelligenceCategory.STREAMING_DEVICE, IntelligenceCategory.FAN, IntelligenceCategory.SMART_HOME),
            supportedProtocols = listOf("mDNS", "Wi-Fi / LAN", "Bluetooth LE", "Infrared (IR)"),
            integrationTier = IntegrationTier.PROFILE_ONLY,
            apiPolicyNote = "Android TV Remote v2 for Mi TV/Box; authorized vendor bridge for Mi Home devices.",
            limitations = "Proprietary miIO token extraction is strictly prohibited. Hardware test pending.",
            profileIds = listOf("tv_android_google", "fan_ceiling_ir")
        ),
        ManufacturerProfile(
            id = "panasonic",
            displayName = "Panasonic",
            aliases = listOf("panasonic", "viera"),
            categories = listOf(IntelligenceCategory.SMART_TV, IntelligenceCategory.AIR_CONDITIONER, IntelligenceCategory.PROJECTOR),
            supportedProtocols = listOf("SSDP / UPnP", "Wi-Fi / LAN", "Infrared (IR)"),
            integrationTier = IntegrationTier.PLANNED,
            apiPolicyNote = "Documented Viera UPnP/NRC interface or standard IR where supported.",
            limitations = "Driver not yet implemented; planned profile only."
        ),
        ManufacturerProfile(
            id = "philips",
            displayName = "Philips",
            aliases = listOf("philips", "signify", "hue", "ambilight"),
            categories = listOf(IntelligenceCategory.SMART_TV, IntelligenceCategory.ANDROID_TV, IntelligenceCategory.SMART_HOME),
            supportedProtocols = listOf("HTTP / HTTPS", "mDNS", "Zigbee (Bridge)", "Infrared (IR)"),
            integrationTier = IntegrationTier.PROFILE_ONLY,
            apiPolicyNote = "Official Philips Hue Bridge local HTTPS API (requires physical bridge link button).",
            limitations = "Hue lighting requires Hue Bridge on LAN. Unverified without bridge hardware.",
            profileIds = listOf("light_philips_hue")
        ),
        ManufacturerProfile(
            id = "haier",
            displayName = "Haier",
            aliases = listOf("haier", "dawlance", "candy"),
            categories = listOf(IntelligenceCategory.AIR_CONDITIONER, IntelligenceCategory.SMART_TV, IntelligenceCategory.SMART_HOME),
            supportedProtocols = listOf("Infrared (IR)", "Wi-Fi / LAN"),
            integrationTier = IntegrationTier.PROFILE_ONLY,
            apiPolicyNote = "Standard IR pulse profile or official Haier cloud API when authorized.",
            limitations = "One-way IR cannot confirm appliance state; Wi-Fi API requires official authorization.",
            profileIds = listOf("ac_gree_ir")
        ),
        ManufacturerProfile(
            id = "daikin",
            displayName = "Daikin",
            aliases = listOf("daikin", "brp"),
            categories = listOf(IntelligenceCategory.AIR_CONDITIONER),
            supportedProtocols = listOf("HTTP / HTTPS", "Wi-Fi / LAN", "Infrared (IR)"),
            integrationTier = IntegrationTier.PROFILE_ONLY,
            apiPolicyNote = "Official Daikin BRP local LAN module API or documented cloud OAuth.",
            limitations = "Requires compatible Daikin BRP module or IR blaster. Hardware verification pending.",
            profileIds = listOf("ac_daikin_wifi")
        ),
        ManufacturerProfile(
            id = "gree",
            displayName = "Gree",
            aliases = listOf("gree", "tosot"),
            categories = listOf(IntelligenceCategory.AIR_CONDITIONER),
            supportedProtocols = listOf("Infrared (IR)", "Wi-Fi / LAN"),
            integrationTier = IntegrationTier.PROFILE_ONLY,
            apiPolicyNote = "Standard IR profile or official authorized Gree smart-home interface.",
            limitations = "Proprietary packet reverse-engineering is prohibited. Hardware test pending.",
            profileIds = listOf("ac_gree_ir")
        ),
        ManufacturerProfile(
            id = "midea",
            displayName = "Midea",
            aliases = listOf("midea", "comfee"),
            categories = listOf(IntelligenceCategory.AIR_CONDITIONER, IntelligenceCategory.FAN, IntelligenceCategory.SMART_HOME),
            supportedProtocols = listOf("Infrared (IR)", "Matter (Planned)"),
            integrationTier = IntegrationTier.PLANNED,
            apiPolicyNote = "Standard IR or official Matter/cloud integration when certified hardware exists.",
            limitations = "No proprietary protocol bypass; planned integration only."
        ),
        ManufacturerProfile(
            id = "mitsubishi",
            displayName = "Mitsubishi Electric",
            aliases = listOf("mitsubishi", "mitsubishi electric", "melcloud"),
            categories = listOf(IntelligenceCategory.AIR_CONDITIONER),
            supportedProtocols = listOf("Infrared (IR)", "HTTP / HTTPS"),
            integrationTier = IntegrationTier.PLANNED,
            apiPolicyNote = "Official MELCloud API with user authorization or standard IR profile.",
            limitations = "Driver not yet implemented; physical verification pending."
        ),
        ManufacturerProfile(
            id = "google",
            displayName = "Google",
            aliases = listOf("google", "android tv", "google tv", "chromecast", "nest"),
            categories = listOf(IntelligenceCategory.ANDROID_TV, IntelligenceCategory.GOOGLE_TV, IntelligenceCategory.STREAMING_DEVICE, IntelligenceCategory.SMART_HOME),
            supportedProtocols = listOf("mDNS", "Wi-Fi / LAN", "Bluetooth LE"),
            integrationTier = IntegrationTier.PROFILE_ONLY,
            apiPolicyNote = "Official Android TV / Google TV Remote v2 TLS PIN pairing.",
            limitations = "Hardware handshake test pending.",
            profileIds = listOf("tv_android_google")
        ),
        ManufacturerProfile(
            id = "all_in_one_remote",
            displayName = "All In One Remote",
            aliases = listOf("all in one remote", "windows receiver", "android companion"),
            categories = listOf(IntelligenceCategory.WINDOWS_PC, IntelligenceCategory.SMART_HOME),
            supportedProtocols = listOf("WebSocket (WSS)", "mDNS", "Wi-Fi / LAN"),
            integrationTier = IntegrationTier.IMPLEMENTED_UNVERIFIED,
            apiPolicyNote = "First-party HMAC-SHA256 authenticated WebSocket protocol with 6-digit PIN.",
            limitations = "Windows Receiver binary requires .NET 8 SDK build & physical PC pairing test.",
            profileIds = listOf("pc_windows_receiver", "phone_android_companion")
        )
    )

    /**
     * Conservative lookup: returns null when input is blank, generic, or unknown.
     * Never invents a brand name for unknown devices.
     */
    fun matchManufacturer(vararg hints: String?): ManufacturerProfile? {
        val blob = hints
            .filterNotNull()
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() && !it.startsWith("unknown") && !it.startsWith("not available") }
            .joinToString(" ")
        if (blob.isBlank()) return null

        return allProfiles.firstOrNull { profile ->
            profile.aliases.any { alias ->
                if (alias.length <= 3) {
                    Regex("\\b${Regex.escape(alias)}\\b").containsMatchIn(blob)
                } else {
                    alias in blob
                }
            }
        }
    }

    fun findById(id: String): ManufacturerProfile? =
        allProfiles.firstOrNull { it.id.equals(id.trim(), ignoreCase = true) }
}
