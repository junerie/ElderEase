package com.veiren.elderease.ai.rag

data class SafetyAssessment(
    val isEmergency: Boolean,
    val matchedSignals: List<String>,
    val urgentBanner: String?
)

/**
 * Deterministic safety guardrail checking English, Tagalog/Taglish, and Cebuano/Bisaya
 * red-flag emergency symptoms. Avoids false positives on routine wellness queries.
 */
object SafetyGuardrails {

    private val EMERGENCY_RULES: List<Pair<String, Regex>> = listOf(
        "chest_pain" to Regex(
            "\\b(chest pain|chest tightness|chest pressure|masakit ang dibdib|pananakit ng dibdib|paninikip ng dibdib|sakit ng dibdib|sakit sa dughan|sakit akong dughan|huot ang dughan|naghuot akong dughan)\\b",
            RegexOption.IGNORE_CASE
        ),
        "breathing_difficulty" to Regex(
            "\\b(can't breathe|cannot breathe|shortness of breath|trouble breathing|hard to breathe|hirap huminga|hindi makahinga|nahihirapan huminga|kinakapos ng hininga|lisod moginhawa|dili kaginhawa|dili ko kaginhawa|naglisod og ginhawa|kulang sa ginhawa)\\b",
            RegexOption.IGNORE_CASE
        ),
        "fainting" to Regex(
            "\\b(fainted|passed out|unconscious|nahimatay|nawalan ng malay|nakuyapan|nawad-an og panimuot)\\b",
            RegexOption.IGNORE_CASE
        ),
        "stroke_signs" to Regex(
            "\\b(face drooping|slurred speech|sudden numbness|sudden weakness|hindi maigalaw ang|tabingi ang mukha|dili malihok ang nawong|hiwi ang nawong|lisod mosulti|naminhod ang kamot)\\b",
            RegexOption.IGNORE_CASE
        ),
        "severe_fall_head" to Regex(
            "\\b(hit my head|head injury|nabagok ang ulo|malakas na pagkabagok|nabunal ang ulo|napakog ang ulo|nasamad ang ulo)\\b",
            RegexOption.IGNORE_CASE
        ),
        "severe_bleeding" to Regex(
            "\\b(severe bleeding|heavy bleeding|won't stop bleeding|malakas na pagdurugo|hindi tumitigil ang dugo|kusog nga pagdugo|dili mohunong ang dugo)\\b",
            RegexOption.IGNORE_CASE
        ),
        "explicit_sos" to Regex(
            "\\b(call 911|emergency sos|need ambulance|tawag ng ambulansya|emergency tulong|tabang emergency|tawag og ambulansya|kinahanglan og tabang dayon)\\b",
            RegexOption.IGNORE_CASE
        )
    )

    fun assessSafety(userQuery: String): SafetyAssessment {
        val normalized = userQuery.trim()
        if (normalized.isEmpty()) {
            return SafetyAssessment(isEmergency = false, matchedSignals = emptyList(), urgentBanner = null)
        }

        val matched = EMERGENCY_RULES.mapNotNull { (label, regex) ->
            if (regex.containsMatchIn(normalized)) label else null
        }

        if (matched.isEmpty()) {
            return SafetyAssessment(isEmergency = false, matchedSignals = emptyList(), urgentBanner = null)
        }

        val banner = when (BilingualTextNormalizer.detectLanguage(normalized)) {
            DetectedLanguage.CEBUANO ->
                "IMPORTANTE NGA PAHIMANGNO: Murag emergency kini. Palihug pindota dayon ang pula nga SOS button o tawaga ang imong emergency contact karon dayon."
            DetectedLanguage.TAGALOG_TAGLISH ->
                "MAHALAGANG PAALALA: Mukhang emergency ito. Pakipindot agad ang pulang SOS button o tumawag sa emergency contact ngayon."
            DetectedLanguage.ENGLISH ->
                "URGENT SAFETY NOTICE: This sounds like an emergency. Please tap the red SOS button or call local emergency services right away."
        }

        return SafetyAssessment(
            isEmergency = true,
            matchedSignals = matched,
            urgentBanner = banner
        )
    }
}
