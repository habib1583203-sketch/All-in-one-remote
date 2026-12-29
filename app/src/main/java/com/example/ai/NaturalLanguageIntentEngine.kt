package com.example.ai

import com.example.data.local.DeviceEntity
import com.example.data.model.AppLanguage
import com.example.remote.CommandMappings
import com.example.remote.RemoteArchetype
import com.example.remote.SmartHomeSubtype

/**
 * Detected language of a user's natural language utterance.
 */
enum class DetectedLanguage(
    val code: String,
    val displayLabel: String,
    val isRtl: Boolean,
    val appLanguage: AppLanguage
) {
    ENGLISH("en", "English", false, AppLanguage.ENGLISH),
    URDU("ur", "Urdu", true, AppLanguage.URDU),
    ROMAN_URDU("ur-Latn", "Roman Urdu", false, AppLanguage.URDU),
    PASHTO("ps", "Pashto", true, AppLanguage.PASHTO),
    ROMAN_PASHTO("ps-Latn", "Roman Pashto", false, AppLanguage.PASHTO),
    MIXED("mixed", "Mixed / Multilingual", false, AppLanguage.ENGLISH)
}

enum class NlIntentKind {
    DEVICE_COMMAND,
    SCENE_MULTI_DEVICE,
    DISCOVER_DEVICES,
    SCAN_WIFI,
    WIFI_INFO,
    TROUBLESHOOT,
    LIST_CAPABILITIES,
    ASSIGN_NAME_OR_ROOM,
    GENERAL_CHAT
}

sealed interface DeviceMatchOutcome {
    data class Unambiguous(val device: DeviceEntity) : DeviceMatchOutcome
    data class Ambiguous(val candidates: List<DeviceEntity>, val reason: String) : DeviceMatchOutcome
    data class NotFound(val queryHint: String) : DeviceMatchOutcome
}

data class ParsedNaturalIntent(
    val rawText: String,
    val normalizedText: String,
    val detectedLanguage: DetectedLanguage,
    val kind: NlIntentKind,
    val targetArchetype: RemoteArchetype? = null,
    val targetSmartSubtype: SmartHomeSubtype? = null,
    val commandKey: String? = null,
    val parameter: String = "",
    val deviceQueryHint: String = "",
    val sceneName: String? = null,
    val confidence: Float = 0f,
    val correctedTypos: List<String> = emptyList(),
    val clarificationPrompt: String? = null,
    val matchOutcome: DeviceMatchOutcome? = null,
    val requestedFriendlyName: String? = null,
    val requestedRoomName: String? = null
)

/**
 * Deterministic multilingual natural-language understanding engine supporting:
 * English, Urdu (Arabic script), Roman Urdu, Pashto (Arabic script), and Roman Pashto.
 *
 * Includes silent typo correction, parameter extraction, and honest ambiguity detection.
 * Never invents devices or capabilities.
 */
object NaturalLanguageIntentEngine {

    private val URDU_ONLY_CHARS = Regex("[ٹڈڑںےہھ]")
    private val PASHTO_ONLY_CHARS = Regex("[ټډړڼښځڅږېۍګ]")
    private val ARABIC_SCRIPT_CHARS = Regex("[\\u0600-\\u06FF]")
    private val TEMP_NUMBER_REGEX = Regex("(\\d{2})\\s*(?:°?c|deg|degree|degrees|درجہ|درجې)?")
    private val FAN_SPEED_NUM_REGEX = Regex("(?:speed|level|سپیڈ|رفتار)\\s*([1-5])")
    private val RENAME_REGEX = Regex("(?i)(?:rename|call)\\s+(.+?)\\s+(?:to|as)\\s+([A-Za-z0-9 _'-]{2,32})")
    private val ASSIGN_ROOM_REGEX = Regex("(?i)(?:move|assign|put)\\s+(.+?)\\s+(?:to|in)\\s+(?:room\\s+)?([A-Za-z0-9 _'-]{2,28})")

    private val TYPO_MAP = linkedMapOf(
        "volum" to "volume",
        "volmue" to "volume",
        "loude" to "louder",
        "quieter" to "quieter",
        "tempreture" to "temperature",
        "temprature" to "temperature",
        "temperture" to "temperature",
        "brigthness" to "brightness",
        "brighness" to "brightness",
        "channle" to "channel",
        "chanel" to "channel",
        "turn onn" to "turn on",
        "turn of " to "turn off ",
        "trun off" to "turn off",
        "trun on" to "turn on",
        "swich" to "switch",
        "scrren" to "screen",
        "screen shre" to "screen share",
        "shre" to "share",
        "conection" to "connection",
        "connet" to "connect",
        "disconnet" to "disconnect",
        "troubleshot" to "troubleshoot",
        "televison" to "television",
        "airconditioner" to "air conditioner",
        "komputer" to "computer",
        "laptob" to "laptop",
        "pankha" to "fan",
        "batti" to "light",
        "laight" to "light",
        "kholo" to "kholo",
        "band kr" to "band karo",
        "bnd karo" to "band karo"
    )

    private val ROMAN_URDU_MARKERS = setOf(
        "karo", "kardo", "kar", "band", "chalu", "chalao", "kholo", "banao",
        "awaz", "awaaz", "aawaz", "tez", "kam", "zyada", "ziyada", "thanda", "garam",
        "roshni", "pankha", "batti", "kamre", "kamra", "mera", "meri", "meray",
        "krdo", "krna", "chal", "barhao", "ghatao", "khamosh", "darwaza", "tala", "raat", "subah"
    )

    private val ROMAN_PASHTO_MARKERS = setOf(
        "ka", "kawa", "kra", "kray", "band ka", "band kawa", "laga", "walagawa", "chalan",
        "ghag", "loar", "lawar", "kam ka", "zyat", "yakh", "toda", "tawda", "ranra",
        "ranraa", "paka", "kamar", "kora", "zama", "warka", "okhaya", "shpa", "sahar", "khulasa",
        "ma", "sta", "shwa", "waya"
    )

    fun detectLanguage(text: String): DetectedLanguage {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return DetectedLanguage.ENGLISH

        val hasArabic = ARABIC_SCRIPT_CHARS.containsMatchIn(trimmed)
        if (hasArabic) {
            val hasPashtoChars = PASHTO_ONLY_CHARS.containsMatchIn(trimmed)
            val hasUrduChars = URDU_ONLY_CHARS.containsMatchIn(trimmed)
            val lower = trimmed.lowercase()
            return when {
                hasPashtoChars -> DetectedLanguage.PASHTO
                hasUrduChars -> DetectedLanguage.URDU
                listOf("کوه", "کړه", "مړ", "غږ", "رڼا", "پښتو", "سهار", "خوب").any { it in lower } ->
                    DetectedLanguage.PASHTO
                else -> DetectedLanguage.URDU
            }
        }

        val lower = trimmed.lowercase()
        val tokens = lower.split(Regex("[^a-z]+")).filter { it.isNotBlank() }.toSet()
        val pashtoHits = tokens.count { it in ROMAN_PASHTO_MARKERS } +
            listOf("band ka", "band kawa", "ghag loar", "ghag kam", "yakh ka", "chalan ka").count { it in lower }
        val urduHits = tokens.count { it in ROMAN_URDU_MARKERS } +
            listOf("band karo", "chalu karo", "awaz tez", "awaz kam", "thanda karo", "on karo", "off karo").count { it in lower }

        return when {
            pashtoHits > 0 && pashtoHits >= urduHits -> DetectedLanguage.ROMAN_PASHTO
            urduHits > 0 -> DetectedLanguage.ROMAN_URDU
            else -> DetectedLanguage.ENGLISH
        }
    }

    fun normalizeWithTypoCorrection(raw: String): Pair<String, List<String>> {
        var text = raw.trim().lowercase().replace(Regex("\\s+"), " ")
        val applied = mutableListOf<String>()
        TYPO_MAP.forEach { (typo, correction) ->
            if (text.contains(typo)) {
                text = text.replace(typo, correction)
                applied += "$typo→$correction"
            }
        }
        return text.trim() to applied
    }

    fun parse(
        rawInput: String,
        devices: List<DeviceEntity>,
        selectedDeviceId: String? = null
    ): ParsedNaturalIntent {
        val detectedLang = detectLanguage(rawInput)
        val (norm, corrections) = normalizeWithTypoCorrection(rawInput)

        if (norm.isBlank()) {
            return ParsedNaturalIntent(
                rawText = rawInput,
                normalizedText = norm,
                detectedLanguage = detectedLang,
                kind = NlIntentKind.GENERAL_CHAT,
                clarificationPrompt = "Please type or speak a command or question."
            )
        }

        // 1. Friendly rename / room assignment
        RENAME_REGEX.find(rawInput.trim())?.let { m ->
            val targetHint = m.groupValues[1].trim()
            val newName = m.groupValues[2].trim()
            return ParsedNaturalIntent(
                rawText = rawInput,
                normalizedText = norm,
                detectedLanguage = detectedLang,
                kind = NlIntentKind.ASSIGN_NAME_OR_ROOM,
                deviceQueryHint = targetHint,
                requestedFriendlyName = newName,
                confidence = 0.9f,
                correctedTypos = corrections,
                matchOutcome = resolveTargetDevice(targetHint, null, null, devices, selectedDeviceId)
            )
        }
        ASSIGN_ROOM_REGEX.find(rawInput.trim())?.let { m ->
            val targetHint = m.groupValues[1].trim()
            val roomName = m.groupValues[2].trim()
            return ParsedNaturalIntent(
                rawText = rawInput,
                normalizedText = norm,
                detectedLanguage = detectedLang,
                kind = NlIntentKind.ASSIGN_NAME_OR_ROOM,
                deviceQueryHint = targetHint,
                requestedRoomName = roomName,
                confidence = 0.88f,
                correctedTypos = corrections,
                matchOutcome = resolveTargetDevice(targetHint, null, null, devices, selectedDeviceId)
            )
        }

        // 2. Troubleshooting / diagnostics
        if (containsAny(
                norm,
                "troubleshoot", "not working", "won't connect", "cannot connect", "can't connect",
                "why offline", "pairing error", "permission", "diagnose", "fix connection",
                "masla", "nahi chal", "kharab", "ستونزه", "کار نه کوي", "خراب", "مسئلہ", "نہیں چل"
            )
        ) {
            val hint = extractDeviceHint(norm, devices)
            return ParsedNaturalIntent(
                rawText = rawInput,
                normalizedText = norm,
                detectedLanguage = detectedLang,
                kind = NlIntentKind.TROUBLESHOOT,
                deviceQueryHint = hint,
                confidence = 0.9f,
                correctedTypos = corrections,
                matchOutcome = if (hint.isNotBlank()) resolveTargetDevice(hint, null, null, devices, selectedDeviceId) else null
            )
        }

        // 3. Wi-Fi scan / info / discovery
        if (containsAny(
                norm,
                "scan wifi", "scan wi-fi", "wifi scan", "wi-fi scan", "network scan",
                "scan network", "check wifi", "وائی فائی اسکین", "وائی فائی سکین", "wifi check karo", "wifi scan ka"
            )
        ) {
            return ParsedNaturalIntent(
                rawText = rawInput,
                normalizedText = norm,
                detectedLanguage = detectedLang,
                kind = NlIntentKind.SCAN_WIFI,
                confidence = 0.95f,
                correctedTypos = corrections
            )
        }
        if (containsAny(norm, "wifi info", "wi-fi info", "ssid", "gateway", "signal strength", "what network", "connected wifi")) {
            return ParsedNaturalIntent(
                rawText = rawInput,
                normalizedText = norm,
                detectedLanguage = detectedLang,
                kind = NlIntentKind.WIFI_INFO,
                confidence = 0.92f,
                correctedTypos = corrections
            )
        }
        if (containsAny(
                norm,
                "discover", "find device", "nearby device", "available device",
                "list device", "my devices", "which devices", "compatible tv", "compatible fan"
            )
        ) {
            return ParsedNaturalIntent(
                rawText = rawInput,
                normalizedText = norm,
                detectedLanguage = detectedLang,
                kind = NlIntentKind.DISCOVER_DEVICES,
                confidence = 0.9f,
                correctedTypos = corrections
            )
        }

        // 4. Multi-device scenes
        val sceneName = when {
            containsAny(norm, "movie", "cinema", "film", "فلم", "مووی") -> "movie"
            containsAny(norm, "sleep", "bedtime", "good night", "night mode", "raat", "shpa", "رات", "سو جا", "خوب") -> "sleep"
            containsAny(norm, "morning", "wake up", "subah", "sahar", "صبح", "سهار") -> "morning"
            containsAny(norm, "away", "leaving", "turn off everything", "power off all", "sab band", "tol band", "سب بند", "ټول بند") -> "away"
            else -> null
        }
        if (sceneName != null) {
            return ParsedNaturalIntent(
                rawText = rawInput,
                normalizedText = norm,
                detectedLanguage = detectedLang,
                kind = NlIntentKind.SCENE_MULTI_DEVICE,
                sceneName = sceneName,
                confidence = 0.88f,
                correctedTypos = corrections
            )
        }

        // 5. Device capability explanation
        if (containsAny(norm, "capabilities", "what can", "supported controls", "which buttons", "features of")) {
            val hint = extractDeviceHint(norm, devices)
            return ParsedNaturalIntent(
                rawText = rawInput,
                normalizedText = norm,
                detectedLanguage = detectedLang,
                kind = NlIntentKind.LIST_CAPABILITIES,
                deviceQueryHint = hint,
                confidence = 0.86f,
                correctedTypos = corrections,
                matchOutcome = resolveTargetDevice(hint, null, null, devices, selectedDeviceId)
            )
        }

        // 6. Single-device remote control command
        val archetypeInfo = detectArchetype(norm)
        val commandInfo = extractCommand(norm, archetypeInfo.first)
        if (commandInfo != null && (archetypeInfo.first != null || extractDeviceHint(norm, devices).isNotBlank() || selectedDeviceId != null)) {
            val explicitHint = extractDeviceHint(norm, devices)
            val match = resolveTargetDevice(
                hint = explicitHint,
                archetype = archetypeInfo.first,
                smartSubtype = archetypeInfo.second,
                devices = devices,
                selectedDeviceId = selectedDeviceId
            )
            val clarification = when (match) {
                is DeviceMatchOutcome.Ambiguous -> buildClarificationPrompt(detectedLang, match.candidates)
                is DeviceMatchOutcome.NotFound -> "No matching device was found for '${explicitHint.ifBlank { archetypeInfo.first?.displayName ?: "that device" }}'. Try discovering or adding it first."
                is DeviceMatchOutcome.Unambiguous -> null
            }
            return ParsedNaturalIntent(
                rawText = rawInput,
                normalizedText = norm,
                detectedLanguage = detectedLang,
                kind = NlIntentKind.DEVICE_COMMAND,
                targetArchetype = archetypeInfo.first,
                targetSmartSubtype = archetypeInfo.second,
                commandKey = commandInfo.first,
                parameter = commandInfo.second,
                deviceQueryHint = explicitHint,
                confidence = if (match is DeviceMatchOutcome.Unambiguous) 0.92f else 0.72f,
                correctedTypos = corrections,
                clarificationPrompt = clarification,
                matchOutcome = match
            )
        }

        // Fallback: general conversational chat (no fabricated command!)
        return ParsedNaturalIntent(
            rawText = rawInput,
            normalizedText = norm,
            detectedLanguage = detectedLang,
            kind = NlIntentKind.GENERAL_CHAT,
            confidence = 0.4f,
            correctedTypos = corrections
        )
    }

    fun resolveTargetDevice(
        hint: String,
        archetype: RemoteArchetype?,
        smartSubtype: SmartHomeSubtype?,
        devices: List<DeviceEntity>,
        selectedDeviceId: String?
    ): DeviceMatchOutcome {
        if (devices.isEmpty()) {
            return DeviceMatchOutcome.NotFound(hint.ifBlank { archetype?.displayName ?: "device" })
        }

        val cleanHint = hint.trim().lowercase()

        // Exact name match always wins unless duplicated
        if (cleanHint.isNotEmpty()) {
            val exact = devices.filter { it.name.equals(cleanHint, ignoreCase = true) }
            if (exact.size == 1) return DeviceMatchOutcome.Unambiguous(exact.first())
            if (exact.size > 1) return DeviceMatchOutcome.Ambiguous(exact, "Multiple devices share the name '$cleanHint'.")

            // Fuzzy substring / token match across name, brand, model
            val hintTokens = cleanHint.split(Regex("\\s+")).filter { it.length >= 2 }
            val fuzzy = devices.filter { d ->
                val haystack = "${d.name} ${d.brand} ${d.model}".lowercase()
                cleanHint in haystack || d.name.lowercase() in cleanHint ||
                    (hintTokens.isNotEmpty() && hintTokens.all { it in haystack })
            }
            if (fuzzy.size == 1) return DeviceMatchOutcome.Unambiguous(fuzzy.first())
            if (fuzzy.size > 1) return DeviceMatchOutcome.Ambiguous(fuzzy, "Multiple devices match '$cleanHint'.")
        }

        // Archetype match
        if (archetype != null) {
            val byType = devices.filter { d ->
                CommandMappings.classifyArchetype(d) == archetype &&
                    (smartSubtype == null || CommandMappings.smartHomeSubtype(d) == smartSubtype)
            }
            if (byType.size == 1) return DeviceMatchOutcome.Unambiguous(byType.first())
            if (byType.size > 1) {
                // If user actively selected one of the ambiguous candidates, mention it only if no room hint contradicts
                return DeviceMatchOutcome.Ambiguous(
                    byType,
                    "Multiple ${archetype.displayName} devices are registered. Please choose which one."
                )
            }
        }

        // Only use selected device if no contradictory explicit hint was given
        if (cleanHint.isEmpty() && archetype == null && !selectedDeviceId.isNullOrBlank()) {
            devices.firstOrNull { it.id == selectedDeviceId }?.let {
                return DeviceMatchOutcome.Unambiguous(it)
            }
        }

        return DeviceMatchOutcome.NotFound(cleanHint.ifBlank { archetype?.displayName ?: "device" })
    }

    private fun extractDeviceHint(norm: String, devices: List<DeviceEntity>): String {
        // Prefer the longest actual registered device name present in the text
        val exactName = devices
            .sortedByDescending { it.name.length }
            .firstOrNull { it.name.length >= 3 && it.name.lowercase() in norm }
        if (exactName != null) return exactName.name

        // Room/qualifier + archetype keywords (e.g., "living room tv", "bedroom ac")
        val qualifierMatch = Regex(
            "(living room|bedroom|kitchen|office|hall|lounge|guest room|kamra|kamre)\\s+(tv|television|ac|fan|light|lamp|bulb|pc|computer|laptop|door|lock)"
        ).find(norm)
        if (qualifierMatch != null) return qualifierMatch.value

        return ""
    }

    private fun detectArchetype(norm: String): Pair<RemoteArchetype?, SmartHomeSubtype?> = when {
        containsAny(norm, "tv", "television", "samsung tv", "lg tv", "ٹی وی", "ٹيلي وژن", "ټلویزیون") ->
            RemoteArchetype.TV to null
        containsAny(norm, "ac", "air conditioner", "aircon", "cool", "cooler", "heat", "thermostat", "temp", "temperature", "اے سی", "ٹھنڈا", "یخ", "ایسي") ->
            RemoteArchetype.AC to null
        containsAny(norm, "fan", "pankha", "پنکھا", "پکه", "پکھا") ->
            RemoteArchetype.FAN to null
        containsAny(norm, "pc", "computer", "laptop", "windows", "workstation", "slide", "کمپیوٹر", "لیپ ٹاپ", "کمپیوټر") ->
            RemoteArchetype.PC to null
        containsAny(norm, "light", "lamp", "bulb", "batti", "roshni", "ranra", "روشنی", "لائٹ", "بتی", "رڼا", "څراغ") ->
            RemoteArchetype.SMART_HOME to SmartHomeSubtype.BULB
        containsAny(norm, "plug", "socket", "switchboard", "پلگ") ->
            RemoteArchetype.SMART_HOME to SmartHomeSubtype.PLUG
        containsAny(norm, "speaker", "soundbar", "اسپیکر") ->
            RemoteArchetype.SMART_HOME to SmartHomeSubtype.SPEAKER
        containsAny(norm, "lock", "door", "darwaza", "tala", "دروازہ", "تالہ", "قلف", "دروازه") ->
            RemoteArchetype.SMART_HOME to SmartHomeSubtype.IOT
        else -> null to null
    }

    private fun extractCommand(norm: String, archetype: RemoteArchetype?): Pair<String, String>? {
        val isOff = containsAny(norm, "turn off", "switch off", "power off", "band", "off", "بند", "مړ", "خاموش کر")
        val isOn = containsAny(norm, "turn on", "switch on", "power on", "chalu", "chalao", "on ", "on$", "laga", "walagawa", "چالو", "آن", "روشن", "روانه") ||
            norm.endsWith(" on") || norm == "on"

        // Security lock commands
        if (archetype == RemoteArchetype.SMART_HOME && containsAny(norm, "unlock", "open door", "kholo", "کھولو", "خلاص")) {
            return "UNLOCK" to ""
        }
        if (containsAny(norm, "lock pc", "lock computer", "pc lock", "کمپیوٹر لاک")) {
            return "LOCK_PC" to ""
        }
        if (containsAny(norm, "unlock", "open lock")) return "UNLOCK" to ""
        if (containsAny(norm, "lock door", "lock the door", "tala laga", "قلف", "تالہ")) return "LOCK" to ""

        // Volume & Mute
        if (containsAny(norm, "unmute", "mute", "khamosh", "خاموش", "چوپ")) return "MUTE" to ""
        if (containsAny(norm, "volume up", "louder", "increase volume", "awaz tez", "awaz zyada", "awaz barhao", "ghag loar", "ghag zyat", "آواز زیادہ", "آواز تیز", "غږ لوړ")) {
            return "VOL_UP" to ""
        }
        if (containsAny(norm, "volume down", "quieter", "lower volume", "decrease volume", "awaz kam", "awaz ghatao", "ghag kam", "ghag lawar", "آواز کم", "غږ کم")) {
            return "VOL_DOWN" to ""
        }

        // Channel
        if (containsAny(norm, "channel up", "next channel", "agla channel", "چینل آگے")) return "CH_UP" to ""
        if (containsAny(norm, "channel down", "previous channel", "pichla channel", "چینل پیچھے")) return "CH_DOWN" to ""

        // AC Temperature / Mode
        val tempMatch = TEMP_NUMBER_REGEX.find(norm)
        if (tempMatch != null && (archetype == RemoteArchetype.AC || containsAny(norm, "temp", "temperature", "cool", "heat", "ac", "درجہ", "درجې"))) {
            val rawTemp = tempMatch.groupValues[1].toIntOrNull()
            if (rawTemp != null) {
                return "TEMP_SET" to "${rawTemp}C"
            }
        }
        if (containsAny(norm, "temp up", "warmer", "increase temp", "garam", "گرم", "تود")) return "TEMP_UP" to ""
        if (containsAny(norm, "temp down", "colder", "cooler", "decrease temp", "thanda", "yakh", "ٹھنڈا", "یخ")) return "TEMP_DOWN" to ""
        if (containsAny(norm, "heat mode", "heating", "mode heat")) return "MODE_HEAT" to ""
        if (containsAny(norm, "cool mode", "cooling", "mode cool")) return "MODE_COOL" to ""

        // Fan speed
        val fanSpeedMatch = FAN_SPEED_NUM_REGEX.find(norm)
        if (fanSpeedMatch != null) {
            return "FAN_SPEED" to fanSpeedMatch.groupValues[1]
        }
        if (archetype == RemoteArchetype.FAN && containsAny(norm, "speed up", "faster", "high", "tez", "تیز", "لوړ")) {
            return "FAN_SPEED" to "HIGH"
        }
        if (archetype == RemoteArchetype.FAN && containsAny(norm, "slow", "low", "kam", "آہستہ", "کم")) {
            return "FAN_SPEED" to "LOW"
        }

        // Lighting brightness
        if (containsAny(norm, "dim", "brightness down", "kam roshni", "روشنی کم", "رڼا کم")) return "BRIGHTNESS_DOWN" to ""
        if (containsAny(norm, "bright", "brightness up", "tez roshni", "روشنی تیز", "رڼا زیات")) return "BRIGHTNESS_UP" to ""

        // Media & slides
        if (containsAny(norm, "next slide", "slide next")) return "SLIDE_NEXT" to ""
        if (containsAny(norm, "previous slide", "prev slide")) return "SLIDE_PREV" to ""
        if (containsAny(norm, "pause", "play", "resume", "روکو", "چلاؤ")) {
            return "PLAY_PAUSE" to if ("pause" in norm || "روکو" in norm) "PAUSE" else "PLAY"
        }
        if (containsAny(norm, "next track", "skip")) return "NEXT" to ""
        if (containsAny(norm, "previous track", "prev track")) return "PREV" to ""

        // Power
        if (containsAny(norm, "disconnect", "unlink")) return "DISCONNECT" to ""
        if (isOff) return "POWER" to "OFF"
        if (isOn) return "POWER" to "ON"

        return null
    }

    private fun buildClarificationPrompt(lang: DetectedLanguage, candidates: List<DeviceEntity>): String {
        val names = candidates.joinToString(", ") { it.name }
        return when (lang) {
            DetectedLanguage.URDU -> "ایک سے زیادہ ڈیوائسز ملے: $names۔ براہ کرم منتخب کریں آپ کسے کنٹرول کرنا چاہتے ہیں۔"
            DetectedLanguage.PASHTO -> "ډیرې آلې وموندل شوې: $names. مهرباني وکړئ وټاکئ کومه آله کنټرولول غواړئ."
            DetectedLanguage.ROMAN_URDU -> "Ek se zyada devices mile: $names. Meherbani farma kar select karein konsa device control karna hai."
            DetectedLanguage.ROMAN_PASHTO -> "Dere alay wumondal shway: $names. Meherbani okray yawa wutakay."
            else -> "Multiple devices matched: $names. Please select which device you want to control."
        }
    }

    private fun containsAny(text: String, vararg keywords: String): Boolean =
        keywords.any { text.contains(it) }
}
