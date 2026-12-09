package com.veiren.elderease.ai.rag

enum class DetectedLanguage {
    ENGLISH,
    CEBUANO,
    TAGALOG_TAGLISH
}

interface TextEmbedder {
    val dimensions: Int
    fun embed(text: String): FloatArray
}

/**
 * Shared trilingual (English + Tagalog/Taglish + Cebuano/Bisaya) text tokenizer,
 * language detector, and domain concept expander used by both dense embeddings and BM25.
 */
object BilingualTextNormalizer {

    private val STOP_WORDS = setOf(
        // English
        "the", "a", "an", "is", "are", "was", "were", "be", "to", "of", "and", "or",
        "in", "on", "at", "for", "with", "that", "this", "it", "i", "my", "me", "you",
        "your", "do", "does", "did", "can", "could", "should", "what", "how", "when",
        // Tagalog
        "ang", "ng", "sa", "na", "at", "ay", "ko", "mo", "ako", "ito", "iyan", "kung",
        "ba", "po", "opo", "naman", "lang", "din", "rin", "mga", "may", "siya",
        // Cebuano
        "nga", "og", "ug", "si", "ni", "kay", "man", "ra", "jud", "gyud", "karon",
        "nako", "imo", "akoa", "siya", "nila", "kini", "kana"
    )

    private val CEBUANO_MARKERS = setOf(
        "tambal", "nalipong", "lipong", "kalipong", "dughan", "ginhawa", "moginhawa",
        "kaginhawa", "nakuyapan", "nakalimot", "moinom", "inom", "katulog", "nadakin",
        "nabunal", "napakog", "nagdugo", "pagdugo", "tabang", "unsa", "unsaon", "kanus",
        "pila", "akong", "nako", "og", "ug", "diri", "kaon", "mokaon", "pagkaon",
        "kapoy", "gikapoy", "hilanat", "mingaw", "naguol", "dili", "huot", "naghuot",
        "ayaw", "dobleha", "basong", "gyud", "jud"
    )

    private val TAGALOG_MARKERS = setOf(
        "gamot", "nahihilo", "pagkahilo", "dibdib", "huminga", "makahinga", "nahimatay",
        "nakalimutan", "uminom", "tulog", "pagtulog", "natumba", "nadulas", "nabagok",
        "pagdurugo", "tulong", "anong", "ilang", "bakit", "paano", "ako", "po", "opo",
        "naman", "hindi", "masakit", "pananakit", "paninikip", "pagkain", "kumain",
        "pagod", "lagnat", "malungkot", "huwag", "doblehin", "pwede", "gagawin", "ko"
    )

    private val BILINGUAL_CONCEPT_MAP = mapOf(
        // Medication (English + Tagalog + Cebuano)
        "gamot" to listOf("medication", "medicine", "pill", "tambal"),
        "tambal" to listOf("medication", "medicine", "pill", "gamot"),
        "meds" to listOf("medication", "medicine", "pill"),
        "medicine" to listOf("medication", "gamot", "tambal", "pill"),
        "medication" to listOf("medicine", "gamot", "tambal", "pill"),
        "pill" to listOf("medication", "medicine", "tablet"),
        "pills" to listOf("medication", "medicine", "tablet"),
        "nakalimutan" to listOf("missed", "forgot", "forget", "nakalimot"),
        "nakalimot" to listOf("missed", "forgot", "forget", "nakalimutan"),
        "forgot" to listOf("missed", "nakalimutan", "nakalimot"),
        "missed" to listOf("forgot", "nakalimutan", "nakalimot"),
        "uminom" to listOf("take", "drink", "moinom"),
        "moinom" to listOf("take", "drink", "uminom"),
        "inom" to listOf("take", "drink", "uminom", "moinom"),
        "doblehin" to listOf("double", "dobleha"),
        "dobleha" to listOf("double", "doblehin"),
        // Dizziness / BP
        "hilo" to listOf("dizzy", "dizziness", "lightheaded", "nalipong"),
        "nahihilo" to listOf("dizzy", "dizziness", "lightheaded", "nalipong"),
        "pagkahilo" to listOf("dizzy", "dizziness", "lightheaded", "kalipong"),
        "lipong" to listOf("dizzy", "dizziness", "lightheaded", "nahihilo"),
        "nalipong" to listOf("dizzy", "dizziness", "lightheaded", "nahihilo"),
        "kalipong" to listOf("dizzy", "dizziness", "lightheaded", "pagkahilo"),
        "dizzy" to listOf("dizziness", "nahihilo", "nalipong", "lightheaded"),
        "dizziness" to listOf("dizzy", "nahihilo", "nalipong", "lightheaded"),
        "presyon" to listOf("blood", "pressure", "bp"),
        "bp" to listOf("blood", "pressure", "presyon"),
        "hypertension" to listOf("blood", "pressure"),
        // Emergency red flags
        "dibdib" to listOf("chest", "dughan"),
        "dughan" to listOf("chest", "dibdib"),
        "chest" to listOf("dibdib", "dughan"),
        "huot" to listOf("tightness", "pressure", "pain"),
        "naghuot" to listOf("tightness", "pressure", "pain"),
        "hinga" to listOf("breath", "breathing", "ginhawa"),
        "huminga" to listOf("breath", "breathing", "moginhawa"),
        "makahinga" to listOf("breath", "breathing", "kaginhawa"),
        "ginhawa" to listOf("breath", "breathing", "hinga"),
        "moginhawa" to listOf("breath", "breathing", "huminga"),
        "kaginhawa" to listOf("breath", "breathing", "makahinga"),
        "breath" to listOf("breathing", "huminga", "moginhawa"),
        "breathing" to listOf("breath", "huminga", "moginhawa"),
        "nahimatay" to listOf("fainted", "fainting", "passed", "nakuyapan"),
        "nakuyapan" to listOf("fainted", "fainting", "passed", "nahimatay"),
        "fainted" to listOf("nahimatay", "nakuyapan", "fainting"),
        "dugo" to listOf("bleeding", "blood", "pagdugo"),
        "pagdurugo" to listOf("bleeding", "pagdugo"),
        "pagdugo" to listOf("bleeding", "pagdurugo"),
        "nagdugo" to listOf("bleeding", "blood"),
        "tulong" to listOf("help", "emergency", "sos", "tabang"),
        "tabang" to listOf("help", "emergency", "sos", "tulong"),
        "emergency" to listOf("sos", "urgent", "tulong", "tabang"),
        // Hydration & food
        "tubig" to listOf("water", "hydration", "hydrated"),
        "water" to listOf("tubig", "hydration", "hydrated"),
        "hydrated" to listOf("hydration", "water", "tubig"),
        "hydration" to listOf("hydrated", "water", "tubig"),
        "uhaw" to listOf("thirst", "dehydration", "water"),
        "pagkain" to listOf("food", "meal", "meals", "nutrition", "pagkaon"),
        "pagkaon" to listOf("food", "meal", "meals", "nutrition", "pagkain"),
        "kumain" to listOf("eat", "meal", "food", "mokaon"),
        "mokaon" to listOf("eat", "meal", "food", "kumain"),
        // Falls
        "natumba" to listOf("fall", "fell", "nadakin"),
        "nadulas" to listOf("fall", "fell", "slip", "nadakin"),
        "nadakin" to listOf("fall", "fell", "slip", "nadulas"),
        "nabagok" to listOf("head", "fall", "injury", "nabunal"),
        "nabunal" to listOf("head", "fall", "injury", "nabagok"),
        "ulo" to listOf("head"),
        "fall" to listOf("fell", "natumba", "nadulas", "nadakin"),
        "falls" to listOf("fall", "natumba", "nadulas", "nadakin"),
        // Sleep & mood
        "tulog" to listOf("sleep", "sleeping", "bedtime", "katulog"),
        "pagtulog" to listOf("sleep", "sleeping", "katulog"),
        "katulog" to listOf("sleep", "sleeping", "bedtime", "tulog"),
        "sleep" to listOf("tulog", "katulog", "bedtime", "rest"),
        "malungkot" to listOf("lonely", "sad", "mood", "mingaw", "naguol"),
        "mingaw" to listOf("lonely", "sad", "mood", "malungkot"),
        "naguol" to listOf("lonely", "sad", "mood", "malungkot"),
        "pagod" to listOf("tired", "fatigue", "kapoy", "gikapoy"),
        "kapoy" to listOf("tired", "fatigue", "pagod"),
        "gikapoy" to listOf("tired", "fatigue", "pagod"),
        "mood" to listOf("feeling", "wellbeing", "malungkot", "mingaw"),
        "feeling" to listOf("mood", "wellbeing"),
        // Notes / allergies / doctor / pain
        "alergi" to listOf("allergy", "allergic"),
        "allergy" to listOf("alergi", "allergic"),
        "allergic" to listOf("allergy", "alergi"),
        "doktor" to listOf("doctor", "physician", "mananambal"),
        "mananambal" to listOf("doctor", "physician", "doktor"),
        "doctor" to listOf("doktor", "physician"),
        "sakit" to listOf("pain", "ache", "hurt"),
        "hilanat" to listOf("fever", "lagnat"),
        "lagnat" to listOf("fever", "hilanat")
    )

    fun detectLanguage(text: String): DetectedLanguage {
        val rawTokens = text.lowercase()
            .replace(Regex("[^a-z0-9\\s'-]"), " ")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }

        var cebuanoHits = 0
        var tagalogHits = 0

        for (token in rawTokens) {
            if (token in CEBUANO_MARKERS) cebuanoHits++
            if (token in TAGALOG_MARKERS) tagalogHits++
        }

        // Check multi-word phrase boosts
        val lower = text.lowercase()
        if (lower.contains("nadakin-as") || lower.contains("nawad-an")) cebuanoHits += 2
        if (lower.contains("pwede ba") && !lower.contains("nakalimot") && !lower.contains("tambal")) tagalogHits++

        return when {
            cebuanoHits > tagalogHits && cebuanoHits >= 1 -> DetectedLanguage.CEBUANO
            tagalogHits > 0 -> DetectedLanguage.TAGALOG_TAGLISH
            cebuanoHits > 0 -> DetectedLanguage.CEBUANO
            else -> DetectedLanguage.ENGLISH
        }
    }

    fun tokenize(text: String, expandSynonyms: Boolean = true): List<String> {
        val normalized = text.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .trim()
        if (normalized.isEmpty()) return emptyList()

        val rawTokens = normalized.split(Regex("\\s+")).filter { it.length >= 2 }
        val output = mutableListOf<String>()

        for (token in rawTokens) {
            if (token in STOP_WORDS) continue
            output += token
            if (expandSynonyms) {
                BILINGUAL_CONCEPT_MAP[token]?.let { output.addAll(it) }
            }
        }
        return output
    }
}
