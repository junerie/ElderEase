package com.veiren.elderease.ai.llm

import com.veiren.elderease.ai.rag.BilingualTextNormalizer
import com.veiren.elderease.ai.rag.DetectedLanguage
import com.veiren.elderease.ai.rag.RetrievedChunk
import com.veiren.elderease.ai.rag.SafetyAssessment

/**
 * Deterministic, zero-network trilingual grounded responder (English / Cebuano / Taglish)
 * used when no Gemma .task/.bin model is loaded yet or if local SLM generation errors.
 */
object GroundedOfflineResponder {

    fun buildResponse(
        userQuery: String,
        userAlias: String?,
        retrievedChunks: List<RetrievedChunk>,
        safety: SafetyAssessment
    ): String {
        val lang = BilingualTextNormalizer.detectLanguage(userQuery)
        val greeting = if (!userAlias.isNullOrBlank()) "$userAlias, " else ""

        if (safety.isEmergency) {
            val emergencyChunk = retrievedChunks.firstOrNull()?.document?.content
            val sosCta = when (lang) {
                DetectedLanguage.CEBUANO -> "Kung nag-inusara ka karon, pindota dayon ang pula nga SOS button aron matawgan ang imong emergency contact."
                DetectedLanguage.TAGALOG_TAGLISH -> "Kung mag-isa ka ngayon, pindutin agad ang pulang SOS button para matawagan ang iyong emergency contact."
                DetectedLanguage.ENGLISH -> "If you are alone, please tap the red SOS button right away so we can reach your emergency contact."
            }
            return buildString {
                appendLine(safety.urgentBanner)
                if (!emergencyChunk.isNullOrBlank()) {
                    appendLine()
                    appendLine(cleanMarkdown(emergencyChunk))
                }
                appendLine()
                append(sosCta)
            }.trim()
        }

        if (retrievedChunks.isEmpty()) {
            return when (lang) {
                DetectedLanguage.CEBUANO ->
                    "${greeting}wala pa koy nakitang detalye bahin ana. Pwede nimo idugang ang imong tambal sa Medication Reminders o mga pahimangno sa doktor sa Care Notes."
                DetectedLanguage.TAGALOG_TAGLISH ->
                    "${greeting}wala pa akong nakitang record tungkol diyan. Pwede mong idagdag ang gamot mo sa Medication Reminders o doctor notes sa Care Notes."
                DetectedLanguage.ENGLISH ->
                    "${greeting}I don't have specific notes on that yet. You can add your medicines in Medication Reminders, save doctor instructions in Care Notes, or ask about hydration, dizziness, falls, or sleep."
            }
        }

        val primary = retrievedChunks.first().document
        val secondary = retrievedChunks.getOrNull(1)?.document
        val intro = when (lang) {
            DetectedLanguage.CEBUANO -> "${greeting}ania ang akong nakita gikan sa imong ElderEase records ug care guides:\n\n"
            DetectedLanguage.TAGALOG_TAGLISH -> "${greeting}ito ang nakita ko mula sa iyong ElderEase records at care guides:\n\n"
            DetectedLanguage.ENGLISH -> "${greeting}here is what I found from your ElderEase records and care guides:\n\n"
        }

        return buildString {
            append(intro)
            append("• ${primary.title}: ${cleanMarkdown(primary.content)}")
            if (secondary != null && secondary.title != primary.title) {
                append("\n\n• ${secondary.title}: ${cleanMarkdown(secondary.content)}")
            }
            if (isMedicationOrMedicalQuestion(userQuery)) {
                val disclaimer = when (lang) {
                    DetectedLanguage.CEBUANO -> "\n\nPalihug pangutana usab sa imong doktor o pharmacist kung naay kausaban sa tambal o dosis."
                    DetectedLanguage.TAGALOG_TAGLISH -> "\n\nPakitanong din sa iyong doktor o pharmacist bago baguhin ang anumang gamot o dosage."
                    DetectedLanguage.ENGLISH -> "\n\nPlease confirm any dosage or medical changes with your doctor or pharmacist."
                }
                append(disclaimer)
            }
        }.trim()
    }

    internal fun isMedicationOrMedicalQuestion(query: String): Boolean {
        val lower = query.lowercase()
        return listOf(
            "med", "gamot", "tambal", "pill", "dose", "dosage",
            "dizzy", "hilo", "lipong", "presyon", "pain", "sakit"
        ).any { lower.contains(it) }
    }

    private fun cleanMarkdown(text: String): String {
        return text.lines()
            .filterNot { it.trimStart().startsWith("##") }
            .joinToString(" ") { it.trim() }
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
