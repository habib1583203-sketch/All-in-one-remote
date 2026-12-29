package com.example.engine

import com.example.data.local.DeviceEntity
import com.example.data.model.AiPlanResult
import com.example.data.model.PlannedCommand

/**
 * Deterministic multilingual (English / Urdu / Pashto) offline command interpreter.
 * Guarantees core remote control planning works with zero internet or AI quota.
 */
object LocalCommandInterpreter {

    fun interpret(input: String, devices: List<DeviceEntity>): AiPlanResult {
        val text = input.trim()
        val lower = text.lowercase()
        val commands = mutableListOf<PlannedCommand>()

        val tv = devices.firstOrNull { it.category == "ENTERTAINMENT" }
        val ac = devices.firstOrNull { it.category == "CLIMATE" }
        val light = devices.firstOrNull { it.category == "LIGHTING" }
        val pc = devices.firstOrNull { it.protocol == "WINDOWS_RECEIVER" }
        val lock = devices.firstOrNull { it.category == "SECURITY" }

        // Scene detection (English, Urdu, Pashto keywords)
        when {
            containsAny(lower, "movie", "cinema", "film", "فلم", "مووی") -> {
                tv?.let { commands += PlannedCommand(it.name, "POWER", "ON", "Start display for movie scene") }
                light?.let { commands += PlannedCommand(it.name, "BRIGHTNESS_DOWN", "20", "Dim ambient lighting") }
                pc?.let { commands += PlannedCommand(it.name, "PLAY_PAUSE", "PLAY", "Resume media playback") }
            }
            containsAny(lower, "sleep", "night", "bedtime", "سو", "رات", "خوب") -> {
                tv?.let { commands += PlannedCommand(it.name, "POWER", "OFF", "Power down entertainment") }
                light?.let { commands += PlannedCommand(it.name, "POWER", "OFF", "Turn off room lights") }
                ac?.let { commands += PlannedCommand(it.name, "MODE_COOL", "24C", "Set comfortable sleep temp") }
                lock?.let {
                    commands += PlannedCommand(
                        it.name, "STATUS_READ", "", "Verify door lock status (sensitive)", isSensitive = true
                    )
                }
            }
            containsAny(lower, "morning", "wake", "صبح", "سهار") -> {
                light?.let { commands += PlannedCommand(it.name, "POWER", "ON", "Illuminate main area") }
                ac?.let { commands += PlannedCommand(it.name, "FAN_SPEED", "LOW", "Gentle airflow") }
            }
            containsAny(lower, "away", "leave", "بند کرو", "بهر") -> {
                tv?.let { commands += PlannedCommand(it.name, "POWER", "OFF", "Turn off TV") }
                light?.let { commands += PlannedCommand(it.name, "POWER", "OFF", "Turn off lighting") }
                ac?.let { commands += PlannedCommand(it.name, "POWER", "OFF", "Turn off AC") }
                pc?.let { commands += PlannedCommand(it.name, "LOCK_PC", "", "Lock workstation", isSensitive = true) }
            }
            else -> {
                // Direct intent matching
                if (containsAny(lower, "tv", "television", "ٹی وی")) {
                    val action = when {
                        containsAny(lower, "mute", "خاموش") -> "MUTE"
                        containsAny(lower, "volume up", "louder", "آواز زیادہ", "غږ لوړ") -> "VOL_UP"
                        containsAny(lower, "volume down", "quieter", "آواز کم", "غږ کم") -> "VOL_DOWN"
                        containsAny(lower, "off", "بند") -> "POWER"
                        else -> "POWER"
                    }
                    val param = if (containsAny(lower, "off", "بند")) "OFF" else if (action == "POWER") "ON" else ""
                    tv?.let { commands += PlannedCommand(it.name, action, param, "Matched TV intent offline") }
                }
                if (containsAny(lower, "ac", "air", "cool", "heat", "temp", "fan", "اے سی", "پنکھا", "یخ")) {
                    val action = when {
                        containsAny(lower, "fan", "پنکھا") -> "FAN_SPEED"
                        containsAny(lower, "heat", "warm", "گرم") -> "MODE_HEAT"
                        containsAny(lower, "temp down", "colder", "ٹھنڈا") -> "TEMP_DOWN"
                        containsAny(lower, "temp up", "warmer") -> "TEMP_UP"
                        containsAny(lower, "off", "بند") -> "POWER"
                        else -> "MODE_COOL"
                    }
                    val param = if (containsAny(lower, "off", "بند")) "OFF" else ""
                    ac?.let { commands += PlannedCommand(it.name, action, param, "Matched Climate intent offline") }
                }
                if (containsAny(lower, "light", "lamp", "bulb", "dim", "روشنی", "لائٹ", "رڼا")) {
                    val action = when {
                        containsAny(lower, "dim", "down", "کم") -> "BRIGHTNESS_DOWN"
                        containsAny(lower, "bright", "up", "تیز") -> "BRIGHTNESS_UP"
                        else -> "POWER"
                    }
                    val param = when {
                        containsAny(lower, "off", "بند") -> "OFF"
                        containsAny(lower, "on", "آن", "روشن") -> "ON"
                        else -> ""
                    }
                    light?.let { commands += PlannedCommand(it.name, action, param, "Matched Lighting intent offline") }
                }
                if (containsAny(lower, "pc", "computer", "windows", "laptop", "slide", "کمپیوٹر")) {
                    val action = when {
                        containsAny(lower, "lock", "لاک") -> "LOCK_PC"
                        containsAny(lower, "mute", "خاموش") -> "MUTE"
                        containsAny(lower, "next slide", "slide") -> "SLIDE_NEXT"
                        containsAny(lower, "play", "pause") -> "PLAY_PAUSE"
                        else -> "PLAY_PAUSE"
                    }
                    pc?.let {
                        commands += PlannedCommand(
                            it.name, action, "", "Matched Windows Receiver intent offline",
                            isSensitive = action == "LOCK_PC"
                        )
                    }
                }
                if (containsAny(lower, "lock", "door", "unlock", "دروازہ", "تالہ", "قلف")) {
                    val action = if (containsAny(lower, "unlock", "open", "کھولو")) "UNLOCK" else "LOCK"
                    lock?.let {
                        commands += PlannedCommand(
                            it.name, action, "", "Sensitive security action — 2-step confirmation required",
                            isSensitive = true
                        )
                    }
                }
            }
        }

        // First delegate to NaturalLanguageIntentEngine for typo tolerance & 5-language recognition
        val parsed = com.example.ai.NaturalLanguageIntentEngine.parse(text, devices)
        if (parsed.kind == com.example.ai.NlIntentKind.DEVICE_COMMAND &&
            parsed.commandKey != null &&
            parsed.matchOutcome is com.example.ai.DeviceMatchOutcome.Unambiguous
        ) {
            val target = parsed.matchOutcome.device
            val cmdKey = parsed.commandKey
            val sensitive = cmdKey in setOf("LOCK", "UNLOCK", "LOCK_PC") || target.isSensitive
            val typoNote = if (parsed.correctedTypos.isNotEmpty()) {
                " (typo corrected: ${parsed.correctedTypos.joinToString(", ")})"
            } else ""
            val cmd = PlannedCommand(
                targetDeviceName = target.name,
                action = cmdKey,
                parameter = parsed.parameter,
                rationale = "Matched ${parsed.detectedLanguage.displayLabel} intent offline$typoNote",
                isSensitive = sensitive
            )
            return AiPlanResult(
                summary = "Offline engine (${parsed.detectedLanguage.displayLabel}) drafted 1 validated command for ${target.name}. Review and approve before execution.",
                commands = listOf(cmd),
                usedFallbackEngine = true,
                modelUsed = "Local Offline Engine",
                troubleshootingTip = if (sensitive) "Sensitive action requires explicit confirmation before execution." else null
            )
        }
        if (parsed.kind == com.example.ai.NlIntentKind.DEVICE_COMMAND &&
            parsed.matchOutcome is com.example.ai.DeviceMatchOutcome.Ambiguous
        ) {
            return AiPlanResult(
                summary = parsed.clarificationPrompt ?: "Multiple matching devices found. Please pick the exact device.",
                commands = emptyList(),
                usedFallbackEngine = true,
                modelUsed = "Local Offline Engine",
                troubleshootingTip = "Ambiguous commands are never executed automatically."
            )
        }

        val summary = if (commands.isEmpty()) {
            "Offline parser could not match a supported device command for \"$text\". " +
                "Try English, Urdu, Roman Urdu, Pashto, or Roman Pashto (e.g., TV, AC, fan, light, PC, movie time, sleep mode, troubleshoot), or enable Gemini AI when online."
        } else {
            "Offline engine drafted ${commands.size} validated command(s). Review and approve before execution."
        }

        return AiPlanResult(
            summary = summary,
            commands = commands,
            usedFallbackEngine = true,
            modelUsed = "Local Offline Engine",
            troubleshootingTip = if (commands.isEmpty()) {
                "Tip: Commands are checked against your paired devices and permission scopes."
            } else null
        )
    }

    private fun containsAny(text: String, vararg keywords: String): Boolean =
        keywords.any { text.contains(it) }
}
