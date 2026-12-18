# ElderEase — Mga Binago at Idinagdag

## 2026-12-18 — Pagbawas ng hallucinations ng AI companion

Layunin: bawasan ang pag-imbento ng model (Qwen 2.5 / SmolLM / Gemma) ng gamot, dosage,
oras at health readings. **Hindi nito ginagawang zero ang hallucinations.** Pinipigilan
lang nitong maipakita sa matanda ang sagot na may numero o pangalan ng gamot na wala sa
records niya.

Ang chat lang ng AI companion ang apektado. Hindi gumagamit ng model ang voice commands,
emergency detection, vitals alerts at fall detection, kaya hindi sila nagbago.

### Idinagdag (bagong files)

| File | Ano ang ginagawa |
|---|---|
| `app/src/main/java/com/veiren/elderease/ai/llm/PromptFormatter.kt` | Inilalagay ang prompt sa tamang **chat template** ng model: ChatML (`<\|im_start\|>…`) para sa Qwen at SmolLM, `<start_of_turn>` para sa Gemma, at plain text para sa ibang model. Tinatanggal din ang template tokens na naiulit ng model, pati ang lahat ng kasunod nito. May switch na `APPLY_CHAT_TEMPLATE` para maibalik sa dati. |
| `app/src/main/java/com/veiren/elderease/ai/llm/PromptBudget.kt` | Pinagkakasya ang RAG context sa token limit (1024 tokens para sa prompt at sagot). Naglalaan ng 256 tokens para sa sagot at 300 para sa instructions. Pinuputol ang sobrang haba ng chunk sa dulo ng pangungusap, at nililimitahan sa 400 characters ang tanong. |
| `app/src/main/java/com/veiren/elderease/ai/llm/AnswerGroundingVerifier.kt` | Sinusuri ang sagot ng model, nang hindi gumagamit ng model, kung may **numero** (dosage, oras, BP) o **pangalan ng gamot** na wala sa context o sa tanong ng user. Laging pinapayagan ang mga hotline na 911, 112 at 143. Kinikilala ang gamot sa karaniwang hulapi ng generic name (‑sartan, ‑pril, ‑olol, ‑statin, atbp.) at sa listahan ng karaniwang gamot at PH brands (Biogesic, Neozep, atbp.). |
| `app/src/test/java/com/veiren/elderease/ai/llm/AntiHallucinationTest.kt` | 16 na unit test para sa tatlong file sa itaas. |

### Binago

| File | Pagbabago |
|---|---|
| `ai/llm/RagChatOrchestrator.kt` | • Ginagamit na ang chat template, ang prompt budget at ang grounding check.<br>• **Live check habang nag-i-stream:** kapag may lumabas na hindi suportadong numero o gamot, hihinto ang pagpapakita ng sagot. Hinahayaang matapos nang tahimik ang model, dahil hindi ligtas isara ang MediaPipe session sa gitna ng pag-generate, at papalitan ito ng sagot ng `GroundedOfflineResponder`.<br>• **Final check** sa buong sagot bago i-save sa chat history.<br>• Mas mahigpit na rules sa prompt: kopyahin nang eksakto ang numero, bawal ang numbered list, bawal mag-diagnose o magsabing simulan, ihinto o palitan ang gamot.<br>• Inayos ang bug kung saan nananatili ang indentation ng source code sa prompt (`trimIndent()` sa template na may multi-line na context).<br>• Bagong `buildGroundedPromptWithSource()`. Gumagana pa rin ang dating `buildGroundedPrompt()`. |
| `ai/llm/LocalLlmEngine.kt` | May `temperature` parameter na ang `generateStream()`. Bagong constants: `DEFAULT_TEMPERATURE = 0.3` (dating 0.4) at `GROUNDED_HEALTH_TEMPERATURE = 0.15`. |
| `ai/llm/MediaPipeLlmEngine.kt` | Ginagamit ang temperature mula sa orchestrator, at topK 20 para sa health questions (40 sa iba). Kinukuha na ang `maxTokens` sa `PromptBudget.MODEL_MAX_TOKENS` para iisa lang ang pinanggagalingan. |
| `ai/llm/GroundedOfflineResponder.kt` | Ginawang `internal` ang `isMedicationOrMedicalQuestion()` para magamit ng orchestrator sa pagpili ng temperature. |

### Kailan ginagamit ang mas mababang temperature (0.15)
Kapag emergency, kapag may salitang tungkol sa gamot o sakit sa tanong (gamot, tambal,
dose, hilo, presyon, atbp.), o kapag galing sa kategoryang `medication`, `emergency`,
`vitals` o `care_note` ang na-retrieve na record.

### Paano na-test
- Pasado ang 16 na bagong unit test. Pinatakbo ito gamit ang Kotlin 2.0.21 at JUnit
  4.13.2 sa labas ng Gradle, dahil walang Android SDK sa environment na ito.
- Sinuri ang lahat ng salita sa `senior_care_guides.json` at sa Kotlin source ng app.
  Walang ordinaryong salitang Tagalog, Bisaya o English na napagkamalang gamot.
- **Hindi pa na-test:** ang buong Gradle build at ang aktwal na sagot ng model sa phone.
  Tingnan ang `TODO.md`.

### Mga limitasyon
- Hindi nasusuri ang mga numerong nakasulat sa salita ("dalawa", "two", "duha").
- Heuristic lang ang listahan ng gamot. Puwedeng makalusot ang pangalang wala sa listahan
  at walang karaniwang hulapi.
- Kapag pinalitan ang sagot, saglit na makikita ng user na huminto ang text bago lumabas
  ang fallback na sagot.
