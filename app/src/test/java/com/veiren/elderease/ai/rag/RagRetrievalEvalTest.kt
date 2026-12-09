package com.veiren.elderease.ai.rag

import org.json.JSONArray
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RagRetrievalEvalTest {

    private data class GoldenCase(
        val query: String,
        val expectedSourceKeys: Set<String>
    )

    private fun buildEvaluationCorpus(embedder: TextEmbedder): List<RagDocument> {
        val docs = mutableListOf<RagDocument>()
        var nextId = 1L

        val candidatePaths = listOf(
            File("src/main/assets/knowledge/senior_care_guides.json"),
            File("app/src/main/assets/knowledge/senior_care_guides.json")
        )
        val guidesFile = candidatePaths.firstOrNull { it.exists() }
            ?: error("Could not locate senior_care_guides.json in ${candidatePaths.map { it.absolutePath }}")

        val jsonArray = JSONArray(guidesFile.readText())
        for (i in 0 until jsonArray.length()) {
            val item = jsonArray.getJSONObject(i)
            val sourceKey = item.getString("sourceKey")
            val title = item.getString("title")
            val category = item.getString("category")
            val content = item.getString("content")

            val chunks = DocumentChunker.chunkDocument(
                sourceKey = sourceKey,
                title = title,
                text = content,
                category = category
            )
            for (chunk in chunks) {
                docs += RagDocument(
                    id = nextId++,
                    sourceKey = chunk.sourceKey,
                    title = chunk.title,
                    content = chunk.content,
                    category = chunk.category,
                    metadataJson = chunk.metadataJson,
                    embedding = embedder.embed("${chunk.title}\n${chunk.content}")
                )
            }
        }

        val personalEntries = listOf(
            Triple("med_1", "Medication: Amlodipine", "medication") to
                "Medication: Amlodipine (5mg). Scheduled daily at 08:00 (Daily). Instructions: Take one tablet every morning after breakfast for blood pressure.",
            Triple("med_2", "Medication: Metformin", "medication") to
                "Medication: Metformin (500mg). Scheduled daily at 19:00 (Daily). Instructions: Take with dinner to manage blood sugar.",
            Triple("note_1", "Penicillin Allergy", "care_note") to
                "Penicillin Allergy (allergy): Severe rash reaction to penicillin and amoxicillin. Always inform doctors and pharmacists.",
            Triple("note_2", "Cardiologist Dr. Santos", "care_note") to
                "Cardiologist Dr. Santos (doctor note): Follow-up clinic visit every second Tuesday at St. Luke's Heart Center.",
            Triple("wellbeing_recent", "Recent Well-Being & Mood History", "wellbeing") to
                "Recent daily well-being and mood check-ins: Mood was NOT_GOOD yesterday afternoon (felt slightly tired and dizzy after standing up).",
            Triple("user_profile", "User Profile & Emergency Contact", "profile") to
                "User preferred name / alias: Lola Maria. Emergency contact is Juan Dela Cruz at phone number 09171234567.",
            Triple("vitals_recent", "Recent Blood Pressure, Heart Rate & Oxygen Readings", "vitals") to
                "Recent smartwatch and manual health vitals:\n- Dec 09, 08:15: Blood Pressure 118/76 mmHg (NORMAL, source: HEALTH_CONNECT)\n- Dec 09, 08:16: Heart Rate 72 bpm (NORMAL, source: HEALTH_CONNECT)\n- Dec 09, 08:16: Oxygen SpO2 98% (NORMAL, source: HEALTH_CONNECT)"
        )

        for ((meta, content) in personalEntries) {
            val (key, title, cat) = meta
            docs += RagDocument(
                id = nextId++,
                sourceKey = key,
                title = title,
                content = content,
                category = cat,
                metadataJson = "{}",
                embedding = embedder.embed("$title\n$content")
            )
        }

        return docs
    }

    @Test
    fun goldenDatasetMeetsRecallAndMrrTargets() {
        val embedder = BilingualHashingEmbedder()
        val corpus = buildEvaluationCorpus(embedder)
        val retriever = HybridRetriever(chunkDao = null, embedder = embedder)

        val goldenCases = listOf(
            // English
            GoldenCase("What time do I take Amlodipine 5mg?", setOf("med_1")),
            GoldenCase("If I miss a dose of my medicine should I double it?", setOf("guide_med_safety")),
            GoldenCase("I feel dizzy after taking my blood pressure pill", setOf("guide_bp_dizziness", "med_1")),
            GoldenCase("How many glasses of water should I drink daily?", setOf("guide_hydration_nutrition")),
            GoldenCase("What should I do to prevent falls at home?", setOf("guide_fall_prevention")),
            GoldenCase("Do I have any medication allergy?", setOf("note_1")),
            GoldenCase("Who is my cardiologist doctor?", setOf("note_2")),
            GoldenCase("How can I sleep better at night?", setOf("guide_sleep_wellbeing")),
            GoldenCase("Who is my emergency contact?", setOf("user_profile")),
            // Tagalog / Taglish
            GoldenCase("Anong oras ang Metformin gamot ko?", setOf("med_2")),
            GoldenCase("Nakalimutan ko uminom ng gamot, pwede ba doblehin?", setOf("guide_med_safety")),
            GoldenCase("Nahihilo ako pagkatapos tumayo, ano gagawin ko?", setOf("guide_bp_dizziness")),
            GoldenCase("Ilang basong tubig ang dapat inumin sa isang araw?", setOf("guide_hydration_nutrition")),
            GoldenCase("Tips para hindi madulas o matumba sa bahay", setOf("guide_fall_prevention")),
            GoldenCase("Masakit ang dibdib ko at hirap huminga", setOf("guide_emergency_red_flags")),
            // Cebuano / Bisaya
            GoldenCase("Nakalimot ko moinom og tambal, pwede ba dobleha?", setOf("guide_med_safety")),
            GoldenCase("Nalipong ko karon, unsa akong buhaton?", setOf("guide_bp_dizziness")),
            GoldenCase("Unsaon paglikay sa pagkadakin-as sa balay?", setOf("guide_fall_prevention")),
            GoldenCase("Sakit akong dughan ug lisod moginhawa", setOf("guide_emergency_red_flags")),
            GoldenCase("Unsa akong tambal nga Metformin?", setOf("med_2")),
            // Vitals (Smartwatch & Manual)
            GoldenCase("What was my latest heart rate and oxygen SpO2 reading?", setOf("vitals_recent")),
            GoldenCase("Kamusta ang recent blood pressure presyon reading ko?", setOf("vitals_recent"))
        )

        var hitsAt3 = 0
        var reciprocalRankSum = 0.0

        for (testCase in goldenCases) {
            val result = retriever.rankDocuments(testCase.query, corpus, topK = 3)
            val retrievedBaseKeys = result.chunks.map { it.document.sourceKey.substringBefore("#") }
            val hitRank = retrievedBaseKeys.indexOfFirst { it in testCase.expectedSourceKeys }
            if (hitRank >= 0) {
                hitsAt3++
                reciprocalRankSum += 1.0 / (hitRank + 1)
            } else {
                println("MISS query='${testCase.query}' expected=${testCase.expectedSourceKeys} got=$retrievedBaseKeys")
            }
        }

        val recallAt3 = hitsAt3.toDouble() / goldenCases.size
        val mrr = reciprocalRankSum / goldenCases.size
        println(String.format("RagRetrievalEval: cases=%d Recall@3=%.3f MRR=%.3f", goldenCases.size, recallAt3, mrr))

        assertTrue("Expected Recall@3 >= 0.85, got $recallAt3", recallAt3 >= 0.85)
        assertTrue("Expected MRR >= 0.75, got $mrr", mrr >= 0.75)
    }
}
