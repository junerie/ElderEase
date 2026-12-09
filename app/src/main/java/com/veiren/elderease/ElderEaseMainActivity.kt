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
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VolumeUp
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
import com.veiren.elderease.service.TextToSpeechService
import com.veiren.elderease.ui.components.AvatarMode
import com.veiren.elderease.ui.components.IsometricAvatarView
import com.veiren.elderease.ui.components.VoiceCompanionOverlay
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

        textToSpeechService = TextToSpeechService(this)
        initializeSpeechRecognizer()
        requestEssentialPermissions()

        lifecycleScope.launch {
            val settings = appContainer.userPreferencesRepository.getSettingsSnapshot()
            textToSpeechService.setSpeechRate(settings.voiceSpeed)
            textToSpeechService.setPitch(settings.voicePitch)
            if (settings.isVoiceFeedbackEnabled) {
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

    private fun handleSpokenQuery(spokenText: String) {
        spokenTranscriptState.value = spokenText
        voiceReplyState.value = null
        isThinkingState.value = true
        voiceEmergencyFlagState.value = false

        lifecycleScope.launch {
            val settings = appContainer.userPreferencesRepository.getSettingsSnapshot()
            textToSpeechService.setSpeechRate(settings.voiceSpeed)
            textToSpeechService.setPitch(settings.voicePitch)

            appContainer.ragChatOrchestrator.askStream(spokenText, persistToChat = true)
                .collect { update ->
                    voiceReplyState.value = update.partialText
                    voiceReplyLangState.value = update.detectedLanguage
                    voiceEmergencyFlagState.value = update.isEmergency
                    if (update.isDone) {
                        isThinkingState.value = false
                        if (settings.isVoiceFeedbackEnabled) {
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
                    appContainer.ragChatOrchestrator.askStream(cleaned, persistToChat = true)
                        .collect { update ->
                            streamingText = update.partialText
                            streamingEmergency = update.isEmergency
                            if (update.isDone) {
                                streamingText = null
                                streamingEmergency = false
                                isChatProcessing = false
                                if (settings.isVoiceFeedbackEnabled) {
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
                    TopAppBar(
                        navigationIcon = {
                            IconButton(
                                onClick = { coroutineScope.launch { drawerState.open() } },
                                modifier = Modifier.size(52.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Menu,
                                    contentDescription = "Open Menu",
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        },
                        title = {
                            Column {
                                Text(
                                    text = "ElderEase",
                                    style = MaterialTheme.typography.titleLarge
                                )
                                val statusText = when (llmState) {
                                    is LlmModelState.Ready -> "Offline AI Ready"
                                    is LlmModelState.Loading -> "Loading Offline AI..."
                                    else -> "Ready to help • Private & Offline"
                                }
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            titleContentColor = MaterialTheme.colorScheme.onPrimary,
                            navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                        )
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
                    executePhoneCall(settings.emergencyContact)
                },
                onOpenSettings = {
                    showSosConfirmDialogState.value = false
                    startActivity(Intent(this@ElderEaseMainActivity, SettingsActivity::class.java))
                },
                onDismiss = { showSosConfirmDialogState.value = false }
            )
        }
    }

    @Composable
    private fun ElderEaseDrawerSheet(
        settings: UserSettingsSnapshot,
        nextReminder: Reminder?,
        onMedicationClick: () -> Unit,
        onWellBeingClick: () -> Unit,
        onCareNotesClick: () -> Unit,
        onSettingsClick: () -> Unit,
        onClearChatClick: () -> Unit,
        onAboutClick: () -> Unit
    ) {
        ModalDrawerSheet(
            drawerContainerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Text(
                    text = "ElderEase",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Hello${settings.userAlias?.takeIf { it.isNotBlank() }?.let { ", $it" } ?: ""}!",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(12.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Next Medication",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        if (nextReminder != null) {
                            Text(
                                text = "${nextReminder.medicationName} • ${nextReminder.timeFormatted}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        } else {
                            Text(
                                text = "No medicines scheduled yet",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }
            }

            HorizontalDivider()
            Spacer(modifier = Modifier.height(8.dp))

            DrawerActionItem("Medication Reminders", Icons.Default.Alarm, onMedicationClick)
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
            icon = { Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(26.dp)) },
            selected = false,
            onClick = onClick,
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .defaultMinSize(minHeight = 56.dp)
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
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            IsometricAvatarView(
                mode = if (isSpeaking) AvatarMode.SPEAKING else AvatarMode.IDLE,
                modifier = Modifier.size(150.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Hello${alias?.takeIf { it.isNotBlank() }?.let { ", $it" } ?: ""}!",
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Ask me anything in English, Cebuano, or Taglish. Type below or tap Speak.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                starterPrompts.forEach { prompt ->
                    OutlinedButton(
                        onClick = { onSelectPrompt(prompt) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 50.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(prompt, style = MaterialTheme.typography.bodyMedium)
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

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = alignment
        ) {
            Card(
                modifier = Modifier.widthIn(max = 320.dp),
                colors = CardDefaults.cardColors(containerColor = containerColor),
                border = border,
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = contentColor
                    )

                    if (!isUser && sources.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "From: ${sources.joinToString(", ")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    if (!isUser) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onListenClick,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VolumeUp,
                                    contentDescription = "Listen",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Listen", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    if (!isUser && isEmergency) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = onTriggerSos,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Phone, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("CALL EMERGENCY SOS", style = MaterialTheme.typography.labelMedium)
                        }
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
            tonalElevation = 3.dp,
            shadowElevation = 6.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = textFieldValue,
                    onValueChange = onValueChange,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp),
                    placeholder = { Text("Type a message...", style = MaterialTheme.typography.bodyMedium) },
                    enabled = !isProcessing,
                    shape = RoundedCornerShape(24.dp),
                    maxLines = 3,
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

                // Compact Speak button beside the chatbox
                FilledTonalButton(
                    onClick = onSpeakClick,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.defaultMinSize(minHeight = 52.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "Speak",
                            modifier = Modifier.size(20.dp)
                        )
                        Text("Speak", style = MaterialTheme.typography.labelSmall)
                    }
                }

                // Compact SOS button beside Speak
                Button(
                    onClick = onSosClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.defaultMinSize(minHeight = 52.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Phone,
                            contentDescription = "Emergency SOS",
                            modifier = Modifier.size(20.dp)
                        )
                        Text("SOS", style = MaterialTheme.typography.labelSmall)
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
