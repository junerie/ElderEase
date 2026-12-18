package com.veiren.elderease.ai.llm

/**
 * Result of checking a model answer against the facts it was given.
 */
data class GroundingCheck(
    val unsupportedNumbers: List<String> = emptyList(),
    val unsupportedMedications: List<String> = emptyList()
) {
    val isGrounded: Boolean
        get() = unsupportedNumbers.isEmpty() && unsupportedMedications.isEmpty()
}

/**
 * Deterministic, model-free check that catches the most dangerous kind of hallucination for
 * seniors: numbers (doses, times, readings) and medicine names that are NOT in the retrieved
 * context or the user's own question.
 *
 * It is a heuristic, not a proof: it does not understand meaning, and number words
 * ("dalawa", "two") are not checked. When it flags an answer, the orchestrator replaces it
 * with the deterministic GroundedOfflineResponder text.
 */
object AnswerGroundingVerifier {

    /** Emergency hotlines the model may always mention (PH national 911, GSM 112, Red Cross 143). */
    private val ALWAYS_ALLOWED_NUMBERS = setOf("911", "112", "143")

    private val NUMBER_REGEX = Regex("\\d+(?:[.:,]\\d+)*")
    private val WORD_REGEX = Regex("[A-Za-z][A-Za-z-]{3,}")

    /** Generic drug-name endings. Only matched on words at least 2 letters longer than the ending. */
    private val DRUG_SUFFIXES = listOf(
        "pril", "sartan", "olol", "statin", "formin", "dipine", "prazole", "cillin",
        "mycin", "floxacin", "profen", "gliptin", "gliflozin", "thiazide", "semide",
        "oxetine", "azepam", "zolam", "triptan", "cycline", "tidine", "lukast", "oxacin"
    )

    /** Common generic and Philippine brand names that the suffixes above do not cover. */
    private val KNOWN_MEDICATIONS = setOf(
        "paracetamol", "acetaminophen", "ibuprofen", "aspirin", "insulin", "warfarin",
        "clopidogrel", "salbutamol", "cetirizine", "loratadine", "mefenamic", "biogesic",
        "neozep", "diatabs", "kremil", "alaxan", "medicol", "solmux", "bioflu", "decolgen",
        "digoxin", "prednisone", "levothyroxine", "allopurinol", "glimepiride", "gliclazide",
        "nitroglycerin", "isosorbide", "tramadol", "diclofenac", "naproxen", "amoxicillin",
        "azithromycin", "ciprofloxacin", "loperamide", "carbocisteine", "ambroxol",
        "furosemide", "spironolactone", "hydrochlorothiazide", "metoprolol", "carvedilol",
        "losartan", "telmisartan", "rosuvastatin", "sitagliptin", "lantus", "codeine", "morphine"
    )

    /**
     * @param answer the model's answer so far.
     * @param groundingSource everything the model was allowed to use: the context given to it
     *   and the user's question.
     * @param ignoreTrailingPartial true while streaming: the last number or word may still be
     *   incomplete ("50" before "0 mg" arrives), so it is not judged yet.
     */
    fun verify(
        answer: String,
        groundingSource: String,
        ignoreTrailingPartial: Boolean = false
    ): GroundingCheck {
        val text = if (ignoreTrailingPartial) dropTrailingPartialToken(answer) else answer
        if (text.isBlank()) return GroundingCheck()

        val sourceNumbers = extractNumbers(groundingSource)
        val sourceLower = groundingSource.lowercase()

        val badNumbers = extractNumbers(text)
            .filter { it !in sourceNumbers && it !in ALWAYS_ALLOWED_NUMBERS }
            .distinct()

        val badMeds = WORD_REGEX.findAll(text)
            .map { it.value.lowercase().trim('-') }
            .filter { looksLikeMedication(it) && !sourceLower.contains(it) }
            .distinct()
            .toList()

        return GroundingCheck(unsupportedNumbers = badNumbers, unsupportedMedications = badMeds)
    }

    internal fun looksLikeMedication(word: String): Boolean {
        if (word in KNOWN_MEDICATIONS) return true
        return DRUG_SUFFIXES.any { suffix -> word.length >= suffix.length + 2 && word.endsWith(suffix) }
    }

    /**
     * Normalised numbers in [text]. "8:00" also yields "8", "500.0" becomes "500",
     * "1,000" becomes "1000", leading zeros are dropped.
     */
    internal fun extractNumbers(text: String): Set<String> {
        val out = mutableSetOf<String>()
        for (match in NUMBER_REGEX.findAll(text)) {
            val raw = match.value.trimEnd('.', ',', ':')
            if (raw.isEmpty()) continue
            if (Regex("\\d{1,3}(,\\d{3})+").matches(raw)) {
                out += normalizeNumber(raw.replace(",", ""))
                continue
            }
            val timeMatch = Regex("(\\d{1,2}):(\\d{2})").matchEntire(raw)
            if (timeMatch != null) {
                val hour = normalizeNumber(timeMatch.groupValues[1])
                val minutes = timeMatch.groupValues[2]
                out += "$hour:$minutes"
                if (minutes == "00") out += hour
                continue
            }
            // Split "120/80" style or "1.5,2" lists are already separate matches; a remaining
            // comma is a decimal comma.
            out += normalizeNumber(raw.replace(',', '.'))
        }
        return out
    }

    private fun normalizeNumber(raw: String): String {
        var s = raw
        if (s.contains('.')) {
            s = s.trimEnd('0').trimEnd('.')
        }
        val intPart = s.substringBefore('.').trimStart('0').ifEmpty { "0" }
        return if (s.contains('.')) "$intPart.${s.substringAfter('.')}" else intPart
    }

    private fun dropTrailingPartialToken(text: String): String {
        if (text.isEmpty()) return text
        val last = text.last()
        if (!last.isLetterOrDigit() && last != '.' && last != ':' && last != ',') return text
        // Remove the run of letters/digits (and number punctuation) at the very end.
        var i = text.length
        while (i > 0) {
            val c = text[i - 1]
            if (c.isLetterOrDigit() || c == '.' || c == ':' || c == ',' || c == '-') i-- else break
        }
        return text.substring(0, i)
    }
}
