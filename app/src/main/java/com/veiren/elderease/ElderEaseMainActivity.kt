package com.veiren.elderease

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.veiren.elderease.ai.AIResponseGenerator
import com.veiren.elderease.ai.llm.LlmModelState
import com.veiren.elderease.ai.rag.BilingualTextNormalizer
import com.veiren.elderease.ai.rag.DetectedLanguage
import com.veiren.elderease.data.EmergencyContact
import com.veiren.elderease.data.Reminder
import com.veiren.elderease.data.UserSettingsSnapshot
import com.veiren.elderease.data.WellBeingResponse
import com.veiren.elderease.data.local.ChatMessageEntity
import com.veiren.elderease.data.local.VitalReadingEntity
import com.veiren.elderease.service.VoiceActivationService
import com.veiren.elderease.service.WakeWordWatchdogWorker
import com.veiren.elderease.voice.VoiceCommand
import com.veiren.elderease.voice.VoiceCommandExecutor
import com.veiren.elderease.voice.VoiceCommandRouter
import com.veiren.elderease.voice.WakeWordDetector
import com.veiren.elderease.health.ParsedVital
import com.veiren.elderease.health.VitalEvaluation
import com.veiren.elderease.health.VitalsSafetyEvaluator
import com.veiren.elderease.health.VitalsSyncWorker
import com.veiren.elderease.health.VitalsThresholdConfig
import com.veiren.elderease.health.VoiceVitalParser
import com.veiren.elderease.service.TextToSpeechService
import com.veiren.elderease.ui.components.AvatarMode
import com.veiren.elderease.ui.components.ElderCard
import com.veiren.elderease.ui.components.ElderPrimaryButton
import com.veiren.elderease.ui.components.ElderTopBar
import com.veiren.elderease.ui.components.IsometricAvatarView
import com.veiren.elderease.ui.components.VitalEmergencyCountdownOverlay
import com.veiren.elderease.ui.components.VoiceCompanionOverlay
import androidx.compose.ui.text.style.TextOverflow
import com.veiren.elderease.ui.theme.ElderEaseTheme
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class ElderEaseMainActivity : ComponentActivity() {
    private lateinit var textToSpeechService: TextToSpeechService
    private val aiResponseGenerator = AIResponseGenerator()
    private var speechRecognizer: SpeechRecognizer? = null

    private val appContainer: AppContainer
        get() = (application as ElderEaseApplication).container

    private val showVoiceOverlayState = mutableStateOf(false)
    private val isListeningState = mutableStateOf(false)
    private val isThinkingState = mutableStateOf(false)
    private val isSpeakingState = mutableStateOf(false)
    private val rmsLevelState = mutableFloatStateOf(0f)
    private val spokenTranscriptState = mutableStateOf<String?>(null)
    private val voiceReplyState = mutableStateOf<String?>(null)
    private val voiceReplyLangState = mutableStateOf<DetectedLanguage?>(null)
    private val voiceEmergencyFlagState = mutableStateOf(false)
    private val showSosConfirmDialogState = mutableStateOf(false)
    private val activeVitalCountdownState = mutableStateOf<VitalEvaluation?>(null)

    companion object {
        private const val TAG = "ElderEaseMainActivity"
    }

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        val msg = if (isGranted) "Permission granted" else "Permission denied"
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }

        textToSpeechService = TextToSpeechService(this)
        initializeSpeechRecognizer()
        requestEssentialPermissions()
        handleIncomingVitalAlertIntent(intent)
        val launchedFromWakeWord = handleIncomingWakeWordIntent(intent)

        lifecycleScope.launch {
            val settings = appContainer.userPreferencesRepository.getSettingsSnapshot()
            textToSpeechService.setSpeechRate(settings.voiceSpeed)
            textToSpeechService.setPitch(settings.voicePitch)
            if (settings.wakeWordEnabled &&
                ContextCompat.checkSelfPermission(this@ElderEaseMainActivity, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                WakeWordWatchdogWorker.schedule(this@ElderEaseMainActivity)
                if (!VoiceActivationService.isServiceRunning && !launchedFromWakeWord) {
                    VoiceActivationService.start(this@ElderEaseMainActivity)
                }
            }
            if (settings.isVoiceFeedbackEnabled && !launchedFromWakeWord) {
                val greeting = aiResponseGenerator.generateGreeting(settings.userAlias)
                speakWithAvatarTracking("$greeting How can I help you today?", DetectedLanguage.ENGLISH)
            }
        }

        setContent {
            val settings by appContainer.userPreferencesRepository.observeSettings()
                .collectAsStateWithLifecycle(initialValue = UserSettingsSnapshot())

            ElderEaseTheme(largeText = settings.isLargeTextEnabled) {
                ElderEaseChatFirstScreen(settings = settings)
            }
        }
    }

    private fun initializeSpeechRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Log.w(TAG, "SpeechRecognizer is not available on this device")
            return
        }
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    isListeningState.value = true
                }

                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(rmsdB: Float) {
                    rmsLevelState.floatValue = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    isListeningState.value = false
                    rmsLevelState.floatValue = 0f
                }

                override fun onError(error: Int) {
                    isListeningState.value = false
                    rmsLevelState.floatValue = 0f
                    Log.w(TAG, "Speech recognition error code: $error")
                    if (error != SpeechRecognizer.ERROR_CLIENT && error != SpeechRecognizer.ERROR_NO_MATCH) {
                        Toast.makeText(
                            this@ElderEaseMainActivity,
                            "Could not hear clearly. Please try again or type below.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }

                override fun onResults(results: Bundle?) {
                    isListeningState.value = false
                    rmsLevelState.floatValue = 0f
                    val spoken = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                    if (!spoken.isNullOrBlank()) {
                        handleSpokenQuery(spoken)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                    if (!partial.isNullOrBlank()) {
                        spokenTranscriptState.value = partial
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingVitalAlertIntent(intent)
        handleIncomingWakeWordIntent(intent)
    }

    private fun handleIncomingWakeWordIntent(incoming: Intent?): Boolean {
        if (incoming == null) return false
        val triggerSos = incoming.getBooleanExtra(VoiceActivationService.EXTRA_WAKE_WORD_TRIGGER_SOS, false)
        val listenNow = incoming.getBooleanExtra(VoiceActivationService.EXTRA_WAKE_WORD_LISTEN, false)
        val wakeCommand = incoming.getStringExtra(VoiceActivationService.EXTRA_WAKE_WORD_COMMAND)

        if (!triggerSos && !listenNow && wakeCommand.isNullOrBlank()) {
            return false
        }

        incoming.removeExtra(VoiceActivationService.EXTRA_WAKE_WORD_TRIGGER_SOS)
        incoming.removeExtra(VoiceActivationService.EXTRA_WAKE_WORD_LISTEN)
        incoming.removeExtra(VoiceActivationService.EXTRA_WAKE_WORD_COMMAND)

        lifecycleScope.launch {
            val settings = appContainer.userPreferencesRepository.getSettingsSnapshot()
            textToSpeechService.setSpeechRate(settings.voiceSpeed)
            textToSpeechService.setPitch(settings.voicePitch)
            when {
                triggerSos -> triggerEmergencyFlow(settings.emergencyContact)
                !wakeCommand.isNullOrBlank() -> {
                    showVoiceOverlayState.value = true
                    handleSpokenQuery(wakeCommand)
                }
                listenNow -> {
                    showVoiceOverlayState.value = true
                    spokenTranscriptState.value = null
                    voiceReplyState.value = null
                    startVoiceAssistant(settings.voiceLanguageTag)
                }
            }
        }
        return true
    }

    private fun handleIncomingVitalAlertIntent(incoming: Intent?) {
        val headline = incoming?.getStringExtra(VitalsSyncWorker.EXTRA_VITAL_ALERT_HEADLINE) ?: return
        val reading = incoming.getStringExtra(VitalsSyncWorker.EXTRA_VITAL_ALERT_READING) ?: return
        val spoken = incoming.getStringExtra(VitalsSyncWorker.EXTRA_VITAL_ALERT_SPOKEN) ?: headline
        activeVitalCountdownState.value = VitalEvaluation(
            severity = com.veiren.elderease.health.VitalSeverity.URGENT,
            readingDisplay = reading,
            headline = headline,
            advice = "Please sit or lie down safely right now. Tap I'm Okay if you feel fine, or we will alert your caregiver.",
            shouldTriggerCountdown = true,
            spokenCheckInEn = spoken,
            spokenCheckInTaglish = spoken,
            spokenCheckInCebuano = spoken
        )
        speakWithAvatarTracking(spoken, BilingualTextNormalizer.detectLanguage(spoken))
    }

    private suspend fun checkAndLogSpokenVital(rawText: String) {
        val parsed = VoiceVitalParser.parse(rawText) ?: return
        val settings = appContainer.userPreferencesRepository.getSettingsSnapshot()
        val config = VitalsThresholdConfig.fromSettings(settings)
        val lang = BilingualTextNormalizer.detectLanguage(rawText)

        val (entity, eval) = when (parsed) {
            is ParsedVital.BloodPressure -> {
                val e = VitalsSafetyEvaluator.evaluateBloodPressure(parsed.systolic, parsed.diastolic, settings.userAlias, config)
                VitalReadingEntity(
                    type = "BLOOD_PRESSURE",
                    systolicMmHg = parsed.systolic,
                    diastolicMmHg = parsed.diastolic,
                    source = "VOICE",
                    severity = e.severity.name,
                    notes = e.headline
                ) to e
            }
            is ParsedVital.HeartRate -> {
                val e = VitalsSafetyEvaluator.evaluateHeartRate(parsed.bpm, settings.userAlias, config)
                VitalReadingEntity(
                    type = "HEART_RATE",
                    heartRateBpm = parsed.bpm,
                    source = "VOICE",
                    severity = e.severity.name,
                    notes = e.headline
                ) to e
            }
            is ParsedVital.Spo2 -> {
                val e = VitalsSafetyEvaluator.evaluateSpo2(parsed.percent, settings.userAlias, config)
                VitalReadingEntity(
                    type = "SPO2",
                    spo2Percent = parsed.percent,
                    source = "VOICE",
                    severity = e.severity.name,
                    notes = e.headline
                ) to e
            }
        }

        appContainer.vitalsRepository.saveReading(entity)
        if (eval.shouldTriggerCountdown) {
            activeVitalCountdownState.value = eval
            if (settings.isVoiceFeedbackEnabled) {
                speakWithAvatarTracking(eval.spokenForLanguage(lang), lang)
            }
        }
    }

    private fun handleSpokenQuery(spokenText: String) {
        spokenTranscriptState.value = spokenText
        voiceReplyState.value = null
        isThinkingState.value = true
        voiceEmergencyFlagState.value = false

        lifecycleScope.launch {
            val settings = appContainer.userPreferencesRepository.getSettingsSnapshot()
            textToSpeechService.setSpeechRate(settings.voiceSpeed)
            textToSpeechService.setPitch(settings.voicePitch)

            val stripped = WakeWordDetector.detect(spokenText)?.commandAfterWakeWord
                ?.takeIf { it.isNotBlank() } ?: spokenText.trim()
            val routed = VoiceCommandRouter.parse(stripped)
            if (routed !is VoiceCommand.AskAssistant) {
                isThinkingState.value = false
                if (routed is VoiceCommand.TriggerEmergencySos) {
                    voiceReplyState.value = "Opening Emergency SOS options."
                    voiceEmergencyFlagState.value = true
                    triggerEmergencyFlow(settings.emergencyContact)
                    return@launch
                }
                val execResult = VoiceCommandExecutor(this@ElderEaseMainActivity).execute(routed)
                val now = System.currentTimeMillis()
                appContainer.database.chatMessageDao().insert(
                    ChatMessageEntity(text = spokenText, isUser = true, timestamp = now)
                )
                appContainer.database.chatMessageDao().insert(
                    ChatMessageEntity(
                        text = execResult.spokenFeedback,
                        isUser = false,
                        sourcesCsv = "Voice Command",
                        timestamp = now + 1L
                    )
                )
                voiceReplyState.value = execResult.spokenFeedback
                if (settings.isVoiceFeedbackEnabled && execResult.spokenFeedback.isNotBlank()) {
                    speakWithAvatarTracking(execResult.spokenFeedback, BilingualTextNormalizer.detectLanguage(execResult.spokenFeedback))
                }
                return@launch
            }

            checkAndLogSpokenVital(stripped)
            appContainer.ragChatOrchestrator.askStream(stripped, persistToChat = true)
                .collect { update ->
                    voiceReplyState.value = update.partialText
                    voiceReplyLangState.value = update.detectedLanguage
                    voiceEmergencyFlagState.value = update.isEmergency
                    if (update.isDone) {
                        isThinkingState.value = false
                        if (settings.isVoiceFeedbackEnabled && activeVitalCountdownState.value == null) {
                            speakWithAvatarTracking(update.partialText, update.detectedLanguage)
                        }
                    }
                }
        }
    }

    private fun speakWithAvatarTracking(text: String, language: DetectedLanguage? = null) {
        textToSpeechService.speak(
            text = text,
            preferredLanguage = language,
            onStart = { runOnUiThread { isSpeakingState.value = true } },
            onDone = { runOnUiThread { isSpeakingState.value = false } }
        )
    }

    private fun requestEssentialPermissions() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun ElderEaseChatFirstScreen(settings: UserSettingsSnapshot) {
        val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
        val coroutineScope = rememberCoroutineScope()

        val persistedMessages by appContainer.ragChatOrchestrator.observeChatHistory()
            .collectAsStateWithLifecycle(initialValue = emptyList())
        val reminders by appContainer.reminderRepository.observeAllReminders()
            .collectAsStateWithLifecycle(initialValue = emptyList())
        val llmState by appContainer.llmEngine.state.collectAsStateWithLifecycle()

        var textFieldValue by remember { mutableStateOf(TextFieldValue("")) }
        var isChatProcessing by remember { mutableStateOf(false) }
        var streamingText by remember { mutableStateOf<String?>(null) }
        var streamingEmergency by remember { mutableStateOf(false) }
        var showWellBeingDialog by remember { mutableStateOf(false) }

        val listState = rememberLazyListState()

        val showVoiceOverlay by showVoiceOverlayState
        val isListening by isListeningState
        val isThinking by isThinkingState
        val isSpeaking by isSpeakingState
        val rmsLevel by rmsLevelState
        val spokenTranscript by spokenTranscriptState
        val voiceReply by voiceReplyState
        val voiceReplyLang by voiceReplyLangState
        val isVoiceEmergency by voiceEmergencyFlagState
        val showSosDialog by showSosConfirmDialogState
        val activeVitalCountdown by activeVitalCountdownState

        val starterPrompts = listOf(
            "My medicines today?",
            "Nahihilo ako, ano gagawin ko?",
            "Nakalimot ko moinom og tambal"
        )

        fun submitChatQuery(query: String) {
            val cleaned = query.trim()
            if (cleaned.isEmpty() || isChatProcessing) return
            isChatProcessing = true
            streamingText = "Checking your records..."
            streamingEmergency = false
            textFieldValue = TextFieldValue("")

            coroutineScope.launch {
                try {
                    val stripped = WakeWordDetector.detect(cleaned)?.commandAfterWakeWord
                        ?.takeIf { it.isNotBlank() } ?: cleaned
                    val routed = VoiceCommandRouter.parse(stripped)
                    if (routed !is VoiceCommand.AskAssistant) {
                        streamingText = null
                        isChatProcessing = false
                        if (routed is VoiceCommand.TriggerEmergencySos) {
                            triggerEmergencyFlow(settings.emergencyContact)
                            return@launch
                        }
                        val execResult = VoiceCommandExecutor(this@ElderEaseMainActivity).execute(routed)
                        val now = System.currentTimeMillis()
                        appContainer.database.chatMessageDao().insert(
                            ChatMessageEntity(text = cleaned, isUser = true, timestamp = now)
                        )
                        appContainer.database.chatMessageDao().insert(
                            ChatMessageEntity(
                                text = execResult.spokenFeedback,
                                isUser = false,
                                sourcesCsv = "Voice Command",
                                timestamp = now + 1L
                            )
                        )
                        if (settings.isVoiceFeedbackEnabled && execResult.spokenFeedback.isNotBlank()) {
                            speakWithAvatarTracking(execResult.spokenFeedback, BilingualTextNormalizer.detectLanguage(execResult.spokenFeedback))
                        }
                        return@launch
                    }

                    checkAndLogSpokenVital(stripped)
                    appContainer.ragChatOrchestrator.askStream(stripped, persistToChat = true)
                        .collect { update ->
                            streamingText = update.partialText
                            streamingEmergency = update.isEmergency
                            if (update.isDone) {
                                streamingText = null
                                streamingEmergency = false
                                isChatProcessing = false
                                if (settings.isVoiceFeedbackEnabled && activeVitalCountdownState.value == null) {
                                    textToSpeechService.setSpeechRate(settings.voiceSpeed)
                                    textToSpeechService.setPitch(settings.voicePitch)
                                    speakWithAvatarTracking(update.partialText, update.detectedLanguage)
                                }
                            }
                        }
                } catch (e: Exception) {
                    Log.e(TAG, "Chat error", e)
                    streamingText = null
                    isChatProcessing = false
                }
            }
        }

        LaunchedEffect(persistedMessages.size, streamingText) {
            val total = persistedMessages.size + (if (streamingText != null) 1 else 0)
            if (total > 0) {
                listState.animateScrollToItem(total - 1)
            }
        }

        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ElderEaseDrawerSheet(
                    settings = settings,
                    nextReminder = findNextReminder(reminders),
                    onMedicationClick = {
                        coroutineScope.launch { drawerState.close() }
                        startActivity(Intent(this@ElderEaseMainActivity, MedicationReminderActivity::class.java))
                    },
                    onVitalsClick = {
                        coroutineScope.launch { drawerState.close() }
                        startActivity(Intent(this@ElderEaseMainActivity, VitalsMonitorActivity::class.java))
                    },
                    onWellBeingClick = {
                        coroutineScope.launch { drawerState.close() }
                        showWellBeingDialog = true
                    },
                    onCareNotesClick = {
                        coroutineScope.launch { drawerState.close() }
                        startActivity(Intent(this@ElderEaseMainActivity, CareNotesActivity::class.java))
                    },
                    onSettingsClick = {
                        coroutineScope.launch { drawerState.close() }
                        startActivity(Intent(this@ElderEaseMainActivity, SettingsActivity::class.java))
                    },
                    onClearChatClick = {
                        coroutineScope.launch {
                            appContainer.ragChatOrchestrator.clearChatHistory()
                            drawerState.close()
                        }
                    },
                    onAboutClick = {
                        coroutineScope.launch { drawerState.close() }
                        startActivity(Intent(this@ElderEaseMainActivity, AboutActivity::class.java))
                    }
                )
            }
        ) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                topBar = {
                    val statusText = when {
                        llmState is LlmModelState.Ready && settings.wakeWordEnabled -> "Offline AI + Hey Ease Active"
                        llmState is LlmModelState.Ready -> "Offline AI Ready"
                        llmState is LlmModelState.Loading -> "Loading Offline AI..."
                        settings.wakeWordEnabled -> "Hey Ease Active • Private & Offline"
                        else -> "Private & Offline Companion"
                    }
                    ElderTopBar(
                        title = "ElderEase",
                        subtitle = statusText,
                        navigationIcon = Icons.Default.Menu,
                        navigationDescription = "Open Menu",
                        onNavigationClick = { coroutineScope.launch { drawerState.open() } }
                    )
                },
                bottomBar = {
                    ChatBottomDock(
                        textFieldValue = textFieldValue,
                        onValueChange = { textFieldValue = it },
                        isProcessing = isChatProcessing,
                        onSend = { submitChatQuery(textFieldValue.text) },
                        onSpeakClick = {
                            showVoiceOverlayState.value = true
                            startVoiceAssistant(settings.voiceLanguageTag)
                        },
                        onSosClick = { triggerEmergencyFlow(settings.emergencyContact) }
                    )
                }
            ) { innerPadding ->
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    if (persistedMessages.isEmpty() && streamingText == null) {
                        item {
                            WelcomeEmptyState(
                                alias = settings.userAlias,
                                isSpeaking = isSpeaking,
                                starterPrompts = starterPrompts,
                                onSelectPrompt = { submitChatQuery(it) }
                            )
                        }
                    } else {
                        item {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(bottom = 4.dp)
                            ) {
                                items(starterPrompts) { prompt ->
                                    SuggestionChip(
                                        onClick = { submitChatQuery(prompt) },
                                        enabled = !isChatProcessing,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = SuggestionChipDefaults.suggestionChipColors(
                                            containerColor = MaterialTheme.colorScheme.surface,
                                            labelColor = MaterialTheme.colorScheme.onSurface
                                        ),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        label = { Text(prompt, style = MaterialTheme.typography.bodySmall) }
                                    )
                                }
                            }
                        }
                    }

                    items(persistedMessages, key = { it.id }) { msg ->
                        val sources = msg.sourcesCsv
                            .split("|")
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                        MainChatBubble(
                            text = msg.text,
                            isUser = msg.isUser,
                            sources = sources,
                            isEmergency = msg.isEmergencyWarning,
                            timestamp = msg.timestamp,
                            onListenClick = {
                                val lang = BilingualTextNormalizer.detectLanguage(msg.text)
                                speakWithAvatarTracking(msg.text, lang)
                            },
                            onTriggerSos = { triggerEmergencyFlow(settings.emergencyContact) }
                        )
                    }

                    streamingText?.let { liveText ->
                        item(key = "streaming_message") {
                            MainChatBubble(
                                text = liveText,
                                isUser = false,
                                sources = emptyList(),
                                isEmergency = streamingEmergency,
                                timestamp = System.currentTimeMillis(),
                                onListenClick = {},
                                onTriggerSos = { triggerEmergencyFlow(settings.emergencyContact) }
                            )
                        }
                    }
                }
            }
        }

        if (showVoiceOverlay) {
            val currentAvatarMode = when {
                isVoiceEmergency && !isListening && !isThinking -> AvatarMode.EMERGENCY
                isListening -> AvatarMode.LISTENING
                isThinking -> AvatarMode.THINKING
                isSpeaking -> AvatarMode.SPEAKING
                else -> AvatarMode.IDLE
            }
            VoiceCompanionOverlay(
                avatarMode = currentAvatarMode,
                rmsLevel = rmsLevel,
                spokenTranscript = spokenTranscript,
                replyText = voiceReply,
                isEmergency = isVoiceEmergency,
                isListening = isListening,
                onToggleListen = {
                    if (isListening) {
                        stopVoiceAssistant()
                    } else {
                        startVoiceAssistant(settings.voiceLanguageTag)
                    }
                },
                onReadAgain = {
                    voiceReply?.let { reply ->
                        speakWithAvatarTracking(reply, voiceReplyLang)
                    }
                },
                onTriggerSos = {
                    showVoiceOverlayState.value = false
                    stopVoiceAssistant()
                    triggerEmergencyFlow(settings.emergencyContact)
                },
                onClose = {
                    stopVoiceAssistant()
                    showVoiceOverlayState.value = false
                    VoiceActivationService.resumeAfterForegroundMic(this@ElderEaseMainActivity)
                }
            )
        }

        if (showWellBeingDialog) {
            WellBeingDialog(
                onDismiss = { showWellBeingDialog = false },
                onSubmit = { mood, notes ->
                    showWellBeingDialog = false
                    lifecycleScope.launch {
                        appContainer.wellBeingRepository.saveResponse(
                            WellBeingResponse(date = Date(), mood = mood, notes = notes)
                        )
                        val feedback = aiResponseGenerator.generateWellBeingResponse(mood)
                        Toast.makeText(
                            this@ElderEaseMainActivity,
                            "Mood saved: ${mood.displayName}",
                            Toast.LENGTH_SHORT
                        ).show()
                        if (settings.isVoiceFeedbackEnabled) {
                            speakWithAvatarTracking(feedback, DetectedLanguage.ENGLISH)
                        }
                    }
                }
            )
        }

        if (showSosDialog) {
            EmergencyConfirmDialog(
                contact = settings.emergencyContact,
                onConfirmCall = {
                    showSosConfirmDialogState.value = false
                    val outcome = appContainer.caregiverAlertManager.sendCaregiverEmergencyAlert(
                        alias = settings.userAlias,
                        primaryContact = settings.emergencyContact,
                        secondaryContact = settings.secondaryContact,
                        alertDetails = "Emergency SOS button pressed",
                        autoSmsEnabled = settings.autoSmsCaregiverEnabled,
                        initiateCall = true
                    )
                    if (outcome.smsSentCount > 0) {
                        Toast.makeText(this@ElderEaseMainActivity, outcome.statusSummary, Toast.LENGTH_LONG).show()
                    }
                },
                onOpenSettings = {
                    showSosConfirmDialogState.value = false
                    startActivity(Intent(this@ElderEaseMainActivity, SettingsActivity::class.java))
                },
                onDismiss = { showSosConfirmDialogState.value = false }
            )
        }

        activeVitalCountdown?.let { eval ->
            VitalEmergencyCountdownOverlay(
                headline = eval.headline,
                readingDisplay = eval.readingDisplay,
                advice = eval.advice,
                countdownSeconds = settings.sosCountdownSeconds,
                onCancelOkay = {
                    activeVitalCountdownState.value = null
                    speakWithAvatarTracking("Glad you are okay. Please keep resting and drink water.", DetectedLanguage.ENGLISH)
                },
                onEscalateNow = {
                    activeVitalCountdownState.value = null
                    val outcome = appContainer.caregiverAlertManager.sendCaregiverEmergencyAlert(
                        alias = settings.userAlias,
                        primaryContact = settings.emergencyContact,
                        secondaryContact = settings.secondaryContact,
                        alertDetails = eval.headline,
                        autoSmsEnabled = settings.autoSmsCaregiverEnabled,
                        initiateCall = true
                    )
                    Toast.makeText(this@ElderEaseMainActivity, outcome.statusSummary, Toast.LENGTH_LONG).show()
                }
            )
        }
    }

    @Composable
    private fun ElderEaseDrawerSheet(
        settings: UserSettingsSnapshot,
        nextReminder: Reminder?,
        onMedicationClick: () -> Unit,
        onVitalsClick: () -> Unit,
        onWellBeingClick: () -> Unit,
        onCareNotesClick: () -> Unit,
        onSettingsClick: () -> Unit,
        onClearChatClick: () -> Unit,
        onAboutClick: () -> Unit
    ) {
        ModalDrawerSheet(
            drawerContainerColor = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 20.dp)
            ) {
                Text(
                    text = "ElderEase",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Hello${settings.userAlias?.takeIf { it.isNotBlank() }?.let { ", $it" } ?: ""}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(14.dp))

                ElderCard(
                    containerColor = MaterialTheme.colorScheme.surface,
                    borderColor = MaterialTheme.colorScheme.outline,
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Text(
                        text = "Next Medication",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    if (nextReminder != null) {
                        Text(
                            text = "${nextReminder.medicationName} • ${nextReminder.timeFormatted}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    } else {
                        Text(
                            text = "No medicines scheduled yet",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
            Spacer(modifier = Modifier.height(8.dp))

            DrawerActionItem("Medication Reminders", Icons.Default.Alarm, onMedicationClick)
            DrawerActionItem("Health & Watch Vitals", Icons.Default.MonitorHeart, onVitalsClick)
            DrawerActionItem("Daily Well-Being", Icons.Default.Favorite, onWellBeingClick)
            DrawerActionItem("Care Notes", Icons.Default.Description, onCareNotesClick)
            DrawerActionItem("Settings & Offline AI", Icons.Default.Settings, onSettingsClick)
            DrawerActionItem("Clear Chat", Icons.Default.DeleteOutline, onClearChatClick)
            DrawerActionItem("About ElderEase", Icons.Default.Info, onAboutClick)
        }
    }

    @Composable
    private fun DrawerActionItem(
        label: String,
        icon: androidx.compose.ui.graphics.vector.ImageVector,
        onClick: () -> Unit
    ) {
        NavigationDrawerItem(
            label = { Text(label, style = MaterialTheme.typography.titleMedium) },
            icon = { Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(24.dp)) },
            selected = false,
            onClick = onClick,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 3.dp)
                .defaultMinSize(minHeight = 52.dp)
        )
    }

    @Composable
    private fun WelcomeEmptyState(
        alias: String?,
        isSpeaking: Boolean,
        starterPrompts: List<String>,
        onSelectPrompt: (String) -> Unit
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            IsometricAvatarView(
                mode = if (isSpeaking) AvatarMode.SPEAKING else AvatarMode.IDLE,
                modifier = Modifier.size(148.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Hello${alias?.takeIf { it.isNotBlank() }?.let { ", $it" } ?: ""}!",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Ask me anything in English, Cebuano, or Taglish. Type below or tap Speak.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(modifier = Modifier.height(18.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                starterPrompts.forEach { prompt ->
                    ElderCard(
                        onClick = { onSelectPrompt(prompt) },
                        containerColor = MaterialTheme.colorScheme.surface,
                        borderColor = MaterialTheme.colorScheme.outline,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Text(
                            text = prompt,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun MainChatBubble(
        text: String,
        isUser: Boolean,
        sources: List<String>,
        isEmergency: Boolean,
        timestamp: Long,
        onListenClick: () -> Unit,
        onTriggerSos: () -> Unit
    ) {
        val alignment = if (isUser) Alignment.End else Alignment.Start
        val containerColor = when {
            isUser -> MaterialTheme.colorScheme.primary
            isEmergency -> MaterialTheme.colorScheme.errorContainer
            else -> MaterialTheme.colorScheme.surface
        }
        val contentColor = when {
            isUser -> MaterialTheme.colorScheme.onPrimary
            isEmergency -> MaterialTheme.colorScheme.onErrorContainer
            else -> MaterialTheme.colorScheme.onSurface
        }
        val border = if (!isUser) {
            BorderStroke(
                1.dp,
                if (isEmergency) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
            )
        } else null

        val bubbleShape = if (isUser) {
            RoundedCornerShape(topStart = 20.dp, topEnd = 4.dp, bottomStart = 20.dp, bottomEnd = 20.dp)
        } else {
            RoundedCornerShape(topStart = 4.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 20.dp)
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = alignment
        ) {
            Card(
                modifier = Modifier.widthIn(max = 320.dp),
                colors = CardDefaults.cardColors(containerColor = containerColor),
                border = border,
                shape = bubbleShape
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = contentColor
                    )

                    if (!isUser && sources.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "From: ${sources.joinToString(", ")}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (!isUser) {
                        Spacer(modifier = Modifier.height(4.dp))
                        TextButton(
                            onClick = onListenClick,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "Listen",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Listen",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (!isUser && isEmergency) {
                        Spacer(modifier = Modifier.height(8.dp))
                        ElderPrimaryButton(
                            text = "Call Emergency SOS",
                            icon = Icons.Default.Phone,
                            onClick = onTriggerSos,
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            Text(
                text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp)),
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    @Composable
    private fun ChatBottomDock(
        textFieldValue: TextFieldValue,
        onValueChange: (TextFieldValue) -> Unit,
        isProcessing: Boolean,
        onSend: () -> Unit,
        onSpeakClick: () -> Unit,
        onSosClick: () -> Unit
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = textFieldValue,
                        onValueChange = onValueChange,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp),
                        placeholder = {
                            Text(
                                text = "Ask ElderEase...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        enabled = !isProcessing,
                        shape = RoundedCornerShape(24.dp),
                        maxLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        ),
                        trailingIcon = {
                            if (textFieldValue.text.isNotBlank() && !isProcessing) {
                                IconButton(onClick = onSend) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Send",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    )

                    FilledIconButton(
                        onClick = onSpeakClick,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.size(50.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "Speak",
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Button(
                        onClick = onSosClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier.height(50.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Phone,
                            contentDescription = "Emergency SOS",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "SOS",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }

    @Composable
    fun EmergencyConfirmDialog(
        contact: EmergencyContact?,
        onConfirmCall: () -> Unit,
        onOpenSettings: () -> Unit,
        onDismiss: () -> Unit
    ) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = {
                Text(
                    text = "Emergency SOS",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.error
                )
            },
            text = {
                if (contact != null) {
                    Text(
                        text = "Call ${contact.name} at ${contact.phoneNumber} now?",
                        style = MaterialTheme.typography.bodyLarge
                    )
                } else {
                    Text(
                        text = "No emergency contact is saved yet. Open Settings to add one.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            },
            confirmButton = {
                if (contact != null) {
                    Button(
                        onClick = onConfirmCall,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        )
                    ) {
                        Text("CALL NOW", style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    Button(onClick = onOpenSettings) {
                        Text("Open Settings", style = MaterialTheme.typography.labelLarge)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge)
                }
            }
        )
    }

    private fun findNextReminder(reminders: List<Reminder>): Reminder? {
        val active = reminders.filter { it.isActive }
        if (active.isEmpty()) return null
        val cal = Calendar.getInstance()
        val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        return active.firstOrNull { (it.hour * 60 + it.minute) >= nowMinutes } ?: active.first()
    }

    private fun startVoiceAssistant(languageTag: String) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            speakWithAvatarTracking("Please allow microphone permission so I can hear you.")
            return
        }
        val recognizer = speechRecognizer
        if (recognizer == null) {
            Toast.makeText(this, "Speech recognition is unavailable on this device.", Toast.LENGTH_LONG).show()
            return
        }
        try {
            VoiceActivationService.pauseForForegroundMic(this)
            val localeTag = when (languageTag) {
                "en-US", "fil-PH", "ceb-PH" -> languageTag
                else -> Locale.getDefault().toLanguageTag()
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "How can I help you?")
            }
            textToSpeechService.stop()
            isSpeakingState.value = false
            recognizer.startListening(intent)
        } catch (e: Exception) {
            isListeningState.value = false
            Log.e(TAG, "Error starting voice assistant", e)
            Toast.makeText(this, "Error starting voice assistant: ${e.message}", Toast.LENGTH_LONG).show()
            if (!showVoiceOverlayState.value) {
                VoiceActivationService.resumeAfterForegroundMic(this)
            }
        }
    }

    private fun stopVoiceAssistant() {
        try {
            speechRecognizer?.stopListening()
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping voice assistant", e)
        } finally {
            isListeningState.value = false
            rmsLevelState.floatValue = 0f
            if (!showVoiceOverlayState.value) {
                VoiceActivationService.resumeAfterForegroundMic(this)
            }
        }
    }

    private fun triggerEmergencyFlow(contact: EmergencyContact?) {
        if (contact == null) {
            speakWithAvatarTracking("No emergency contact is saved yet. Opening emergency options.")
        } else {
            speakWithAvatarTracking("Emergency S O S. Ready to call ${contact.name}.")
        }
        showSosConfirmDialogState.value = true
    }

    private fun executePhoneCall(contact: EmergencyContact?) {
        val number = contact?.phoneNumber?.trim().orEmpty()
        if (number.isEmpty()) return

        val telUri = Uri.parse("tel:$number")
        val hasCallPermission = ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) ==
            PackageManager.PERMISSION_GRANTED

        if (hasCallPermission) {
            startActivity(Intent(Intent.ACTION_CALL, telUri))
        } else {
            startActivity(Intent(Intent.ACTION_DIAL, telUri))
            requestPermissionLauncher.launch(Manifest.permission.CALL_PHONE)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        textToSpeechService.shutdown()
        speechRecognizer?.destroy()
    }
}
