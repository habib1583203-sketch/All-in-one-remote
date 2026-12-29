package com.example.core.i18n

import androidx.compose.ui.unit.LayoutDirection

/**
 * Phase 01 Multilingual Foundation.
 *
 * The application UI stays in English as specified in Phase 01, while AI responses
 * and user-authored text may appear in English, Urdu, Pashto, Arabic, Persian,
 * Chinese, Hindi, and other global languages. This policy detects script direction
 * cleanly and verifies that Unicode text is not corrupted by mathematical
 * alphanumeric substitute characters.
 */
enum class SupportedScript(
    val displayName: String,
    val isRtl: Boolean,
) {
    LATIN("English / Latin", isRtl = false),
    ARABIC_SCRIPT("Arabic / Urdu / Pashto / Persian", isRtl = true),
    DEVANAGARI("Hindi / Devanagari", isRtl = false),
    CJK("Chinese / CJK", isRtl = false),
    OTHER("International Unicode", isRtl = false),
}

object MultilingualTextPolicy {
    const val DEFAULT_UI_LANGUAGE_CODE = "en"
    const val DEFAULT_UI_LANGUAGE_NAME = "English"

    val supportedAiLanguages: List<String> = listOf(
        "English",
        "Urdu (اردو)",
        "Roman Urdu",
        "Pashto (پښتو)",
        "Roman Pashto",
        "Arabic (العربية)",
        "Persian (فارسی)",
        "Chinese (中文)",
        "Hindi (हिन्दी)",
    )

    fun detectPrimaryScript(text: String): SupportedScript {
        var arabicCount = 0
        var devanagariCount = 0
        var cjkCount = 0
        var latinCount = 0

        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            i += Character.charCount(cp)
            when (cp) {
                in 0x0600..0x06FF,
                in 0x0750..0x077F,
                in 0x08A0..0x08FF,
                in 0xFB50..0xFDFF,
                in 0xFE70..0xFEFF -> arabicCount++
                in 0x0900..0x097F -> devanagariCount++
                in 0x4E00..0x9FFF,
                in 0x3400..0x4DBF,
                in 0x3040..0x30FF,
                in 0xAC00..0xD7AF -> cjkCount++
                in 0x0041..0x005A,
                in 0x0061..0x007A,
                in 0x00C0..0x024F -> latinCount++
            }
        }

        val maxCount = maxOf(arabicCount, devanagariCount, cjkCount, latinCount)
        if (maxCount == 0) return SupportedScript.OTHER
        return when (maxCount) {
            arabicCount -> SupportedScript.ARABIC_SCRIPT
            devanagariCount -> SupportedScript.DEVANAGARI
            cjkCount -> SupportedScript.CJK
            latinCount -> SupportedScript.LATIN
            else -> SupportedScript.OTHER
        }
    }

    fun layoutDirectionForText(text: String): LayoutDirection {
        return if (detectPrimaryScript(text).isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    }

    /**
     * Checks whether text contains Mathematical Alphanumeric Symbols (U+1D400..U+1D7FF),
     * which must never be used to style Urdu, Pashto, Arabic, Persian, or English UI
     * text because they break accessibility, searchability, and RTL shaping.
     */
    fun hasDisallowedMathUnicodeSubstitutes(text: String): Boolean {
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            i += Character.charCount(cp)
            if (cp in 0x1D400..0x1D7FF) return true
        }
        return false
    }
}
