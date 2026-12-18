package com.veiren.elderease.ai.llm

/**
 * Chat template families for the on-device models ElderEase downloads.
 *
 * Instruction-tuned models answer best (and invent less) when the prompt uses the exact
 * turn format they were trained on. Qwen 2.5 and SmolLM use ChatML; Gemma uses its own
 * `<start_of_turn>` format.
 */
enum class ChatTemplateFamily {
    CHATML,
    GEMMA,
    RAW
}

object PromptFormatter {

    /**
     * Master switch. If a future `.task` bundle already wraps prompts in the chat template
     * itself (the template would then be applied twice), set this to false to go back to the
     * plain-text prompt.
     */
    const val APPLY_CHAT_TEMPLATE = true

    private val STOP_MARKERS = listOf(
        "<|im_end|>",
        "<|im_start|>",
        "<|endoftext|>",
        "<end_of_turn>",
        "<start_of_turn>",
        "[USER QUESTION]",
        "[CONTEXT]"
    )

    fun detectFamily(modelFileName: String?): ChatTemplateFamily {
        if (!APPLY_CHAT_TEMPLATE) return ChatTemplateFamily.RAW
        val name = modelFileName?.lowercase() ?: return ChatTemplateFamily.RAW
        return when {
            "qwen" in name || "smollm" in name -> ChatTemplateFamily.CHATML
            "gemma" in name -> ChatTemplateFamily.GEMMA
            else -> ChatTemplateFamily.RAW
        }
    }

    fun format(family: ChatTemplateFamily, systemText: String, userText: String): String {
        val system = systemText.trim()
        val user = userText.trim()
        return when (family) {
            ChatTemplateFamily.CHATML ->
                "<|im_start|>system\n$system<|im_end|>\n" +
                    "<|im_start|>user\n$user<|im_end|>\n" +
                    "<|im_start|>assistant\n"

            // Gemma has no system role: the instructions go at the top of the user turn.
            ChatTemplateFamily.GEMMA ->
                "<start_of_turn>user\n$system\n\n$user<end_of_turn>\n" +
                    "<start_of_turn>model\n"

            ChatTemplateFamily.RAW ->
                "$system\n\n$user\n\n[ANSWER]\n"
        }
    }

    /**
     * Removes template tokens a model may echo, and anything after them (a model that
     * starts a new turn on its own is inventing the rest of the conversation).
     */
    fun cleanModelOutput(raw: String): String {
        var cut = raw.length
        for (marker in STOP_MARKERS) {
            val idx = raw.indexOf(marker)
            if (idx in 0 until cut) cut = idx
        }
        return raw.substring(0, cut).trim()
    }
}
