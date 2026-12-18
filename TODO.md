# ElderEase — TODO

Tingnan ang `CHANGELOG.md` para sa mga natapos na.

## 1. Subukan sa totoong phone ang anti-hallucination update (unahin)
- [ ] I-build ang app (`./gradlew assembleDebug`) at patakbuhin ang lahat ng unit test
      (`./gradlew testDebugUnitTest`). Hindi pa ito napatakbo sa Gradle.
- [ ] **Chat template:** gamit ang Qwen 2.5 0.5B o 1.5B, magtanong ng ilang beses. Kung
      lumalabas sa sagot ang `<|im_start|>` o `assistant`, kakaiba ang sagot, o umuulit ito,
      posibleng nilalagyan na ng `.task` file ng sariling template. Kung ganoon, gawing
      `false` ang `PromptFormatter.APPLY_CHAT_TEMPLATE` at ikumpara.
- [ ] Bantayan sa logcat (tag na `RagChatOrchestrator`) ang mga mensaheng
      `Grounding check blocked` at `replaced by grounded fallback`. Kung madalas mapalitan
      ang tamang sagot (false positive), ayusin ang listahan sa `AnswerGroundingVerifier`.
- [ ] Tingnan kung sapat ang 1,600 characters ng context, o kung madalas maputol ang
      mahalagang impormasyon.

## 2. Fine-tuning ng model (opsyonal, kapag naayos na ang #1)
- [ ] Gumawa ng **eval set**: mga 100–200 tanong (Tagalog, Taglish, Bisaya, English) na may
      context at inaasahang sagot. Kasama ang mga tanong na **wala ang sagot** sa context.
- [ ] Sukatin ang hallucination rate ng kasalukuyang model gamit ang eval set (baseline).
- [ ] Gumawa ng **training dataset**: ilang daan hanggang ilang libong halimbawa sa format
      na *context + tanong → tamang sagot*. Malaking bahagi dapat ang "Hindi ko po alam,
      tanungin natin ang doktor."
- [ ] LoRA o QLoRA fine-tune ng Qwen2.5-1.5B-Instruct (o 0.5B) sa GPU, halimbawa sa
      Google Colab.
- [ ] I-merge ang LoRA, i-convert sa LiteRT (AI Edge Torch), i-quantize (q8 o int4), at
      i-bundle bilang `.task` kasama ang tokenizer.
- [ ] Sukatin ulit gamit ang eval set. Ituloy lang kung talagang bumaba ang hallucinations.
- [ ] I-host ang `.task` (halimbawa sa sariling Hugging Face repo) at palitan ang URL sa
      `DirectModelCatalog` sa `ModelFileManager.kt`.

## 3. Smartwatch data na hindi lumalabas
- [ ] Ayusin ang manifest: gawing `android.intent.category.HEALTH_PERMISSIONS` ang category
      ng `.ViewPermissionUsageActivity` (kailangan sa Android 14 pataas).
- [ ] Idagdag ang `READ_HEALTH_DATA_IN_BACKGROUND` at hingin ito sa user para gumana ang
      `VitalsSyncWorker`.
- [ ] Sundan ang `pageToken` sa `HealthConnectManager.syncRecentVitals()` para makuha ang
      pinakabagong heart rate.
- [ ] Diagnostic na mensahe sa Vitals screen kapag may permission pero walang data sa
      Health Connect ("Hindi nagpapadala ng data ang app ng watch").
- [ ] Listahan ng "Recommended devices" sa README o sa app (watch na sumusuporta sa
      Health Connect at Bluetooth BP monitor).

## 4. Model download
- [ ] Awtomatikong i-download ang tamang model sa unang setup (`AliasSetupActivity`) batay
      sa RAM: 1.5B para sa 8 GB pataas, 0.5B para sa 4 GB, SmolLM para sa mas mababa.
      Sa Wi-Fi lang, at may malaking progress bar.

## 5. Mga posibleng bagong feature gamit ang model
- [ ] Buod para sa caregiver sa `NightlyCaregiverDigestWorker`.
- [ ] Mas natural at iba-ibang pagkakasabi ng paalala sa gamot at check-in.
- [ ] Backup sa voice commands kapag hindi naintindihan ng rule-based parser. Kailangang
      kumpirmahin ng user bago gawin ang aksyon.

## 6. Mga limitasyon ng grounding check na puwedeng ayusin
- [ ] Suriin din ang mga numerong nakasulat sa salita ("dalawa", "two", "duha").
- [ ] Palawakin ang listahan ng gamot, o kunin ang pangalan ng gamot mula sa
      Medication Reminders ng user.
