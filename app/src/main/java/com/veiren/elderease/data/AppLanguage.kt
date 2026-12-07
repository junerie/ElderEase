package com.veiren.elderease.data

import java.util.Locale

/** Languages the assistant can speak, listen and reply in. */
enum class AppLanguage(val code: String, val displayName: String, val locale: Locale) {
    ENGLISH("en", "English", Locale.US),
    FILIPINO("fil", "Filipino / Tagalog", Locale.forLanguageTag("fil-PH"));

    /** BCP-47 tag for SpeechRecognizer, e.g. "fil-PH". */
    val speechTag: String get() = locale.toLanguageTag()

    companion object {
        fun fromCode(code: String?): AppLanguage = entries.firstOrNull { it.code == code } ?: ENGLISH
    }
}
