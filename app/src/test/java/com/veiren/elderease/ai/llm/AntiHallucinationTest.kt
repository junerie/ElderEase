package com.veiren.elderease.ai.llm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AntiHallucinationTest {

    // ---- PromptFormatter ----

    @Test
    fun detectsChatTemplateFamilyFromModelFileName() {
        assertEquals(
            ChatTemplateFamily.CHATML,
            PromptFormatter.detectFamily(DirectModelCatalog.QWEN_15B.fileName)
        )
        assertEquals(
            ChatTemplateFamily.CHATML,
            PromptFormatter.detectFamily(DirectModelCatalog.SMOLLM_135M.fileName)
        )
        assertEquals(ChatTemplateFamily.GEMMA, PromptFormatter.detectFamily("gemma3-1b-it-int4.task"))
        assertEquals(ChatTemplateFamily.RAW, PromptFormatter.detectFamily("custom_model.task"))
        assertEquals(ChatTemplateFamily.RAW, PromptFormatter.detectFamily(null))
    }

    @Test
    fun chatMlPromptEndsWithOpenAssistantTurn() {
        val prompt = PromptFormatter.format(ChatTemplateFamily.CHATML, "RULES", "QUESTION")
        assertTrue(prompt.startsWith("<|im_start|>system\nRULES<|im_end|>"))
        assertTrue(prompt.contains("<|im_start|>user\nQUESTION<|im_end|>"))
        assertTrue(prompt.endsWith("<|im_start|>assistant\n"))
    }

    @Test
    fun gemmaPromptPutsRulesInUserTurn() {
        val prompt = PromptFormatter.format(ChatTemplateFamily.GEMMA, "RULES", "QUESTION")
        assertTrue(prompt.startsWith("<start_of_turn>user\nRULES\n\nQUESTION<end_of_turn>"))
        assertTrue(prompt.endsWith("<start_of_turn>model\n"))
    }

    @Test
    fun cleanModelOutputCutsEchoedTemplateTurns() {
        val raw = "Inumin po ang gamot pagkatapos kumain.<|im_end|>\n<|im_start|>user\nInvented turn"
        assertEquals("Inumin po ang gamot pagkatapos kumain.", PromptFormatter.cleanModelOutput(raw))
        assertEquals("Okay po.", PromptFormatter.cleanModelOutput("  Okay po.  "))
    }

    // ---- PromptBudget ----

    @Test
    fun contextBudgetLeavesRoomForAnswer() {
        val budgetTokens = PromptBudget.maxContextChars / PromptBudget.CHARS_PER_TOKEN_ESTIMATE
        assertTrue(
            budgetTokens + PromptBudget.RESERVED_ANSWER_TOKENS + PromptBudget.RESERVED_INSTRUCTION_TOKENS <=
                PromptBudget.MODEL_MAX_TOKENS
        )
    }

    @Test
    fun fitChunksKeepsAllWhenSmall() {
        val chunks = listOf("Una.", "Pangalawa.")
        assertEquals(chunks, PromptBudget.fitChunks(chunks, maxChars = 500))
    }

    @Test
    fun fitChunksCutsLastChunkAtSentenceAndNeverExceedsBudget() {
        val first = "A".repeat(200)
        val second = "Unang pangungusap ito. ".repeat(20)
        val fitted = PromptBudget.fitChunks(listOf(first, second, "Hindi na kasya."), maxChars = 400)
        assertEquals(2, fitted.size)
        assertEquals(first, fitted[0])
        assertTrue(fitted[1].endsWith("."))
        assertTrue(fitted.joinToString("\n\n").length <= 400)
    }

    @Test
    fun fitChunksDropsChunkThatWouldBeTooShort() {
        val fitted = PromptBudget.fitChunks(listOf("A".repeat(350), "B".repeat(300)), maxChars = 400)
        assertEquals(1, fitted.size)
    }

    @Test
    fun truncateAtSentenceRespectsLimit() {
        val text = "word ".repeat(100)
        val cut = PromptBudget.truncateAtSentence(text, 50)
        assertTrue(cut.length <= 50)
        assertTrue(cut.endsWith("…"))
    }

    // ---- AnswerGroundingVerifier ----

    private val context = """
        [Metformin | medication]
        Metformin 500 mg, take 1 tablet at 8:00 AM and 8:00 PM after meals.
        Blood pressure today: 130/85.
    """.trimIndent()

    @Test
    fun acceptsAnswerThatOnlyUsesContextFacts() {
        val answer = "Lola, inumin po ang Metformin 500 mg, 1 tablet, alas 8 AM at 8:00 PM pagkatapos kumain. " +
            "Ang BP ninyo ngayon ay 130/85."
        val check = AnswerGroundingVerifier.verify(answer, context)
        assertTrue(check.toString(), check.isGrounded)
    }

    @Test
    fun flagsInventedDose() {
        val check = AnswerGroundingVerifier.verify("Inumin po ang Metformin 1000 mg.", context)
        assertFalse(check.isGrounded)
        assertEquals(listOf("1000"), check.unsupportedNumbers)
    }

    @Test
    fun flagsInventedMedicineName() {
        val check = AnswerGroundingVerifier.verify("Pwede rin po kayong uminom ng Losartan.", context)
        assertFalse(check.isGrounded)
        assertEquals(listOf("losartan"), check.unsupportedMedications)

        val brand = AnswerGroundingVerifier.verify("Uminom po kayo ng Biogesic.", context)
        assertEquals(listOf("biogesic"), brand.unsupportedMedications)
    }

    @Test
    fun allowsEmergencyHotlineAndNumbersFromQuestion() {
        val check = AnswerGroundingVerifier.verify(
            "Tumawag po agad sa 911. Ang 2 tableta na binanggit ninyo ay itanong sa doktor.",
            context + "\nNakainom ako ng 2 tableta"
        )
        assertTrue(check.toString(), check.isGrounded)
    }

    @Test
    fun ignoresTrailingPartialTokenWhileStreaming() {
        // "50" may become "500" with the next token, so it is not judged yet.
        val partial = AnswerGroundingVerifier.verify("Inumin po ang 50", context, ignoreTrailingPartial = true)
        assertTrue(partial.isGrounded)
        val complete = AnswerGroundingVerifier.verify("Inumin po ang 50 ", context, ignoreTrailingPartial = true)
        assertFalse(complete.isGrounded)
    }

    @Test
    fun ordinaryTagalogWordsAreNotMistakenForMedicines() {
        val answer = "Magandang umaga po! Uminom po ng tubig at magpahinga parin kung pagod."
        assertTrue(AnswerGroundingVerifier.verify(answer, context).isGrounded)
    }

    @Test
    fun normalisesNumbers() {
        val numbers = AnswerGroundingVerifier.extractNumbers("8:00, 08:30, 1,000 mg, 2.50 ml, 120/80.")
        assertTrue(numbers.containsAll(listOf("8:00", "8", "8:30", "1000", "2.5", "120", "80")))
    }
}
