package com.veiren.elderease

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.veiren.elderease.ai.AIResponseGenerator
import com.veiren.elderease.ai.AssistantClient
import com.veiren.elderease.ai.ChatTurn
import com.veiren.elderease.ai.VoiceCommand
import com.veiren.elderease.ai.VoiceCommandParser
import com.veiren.elderease.data.*
import com.veiren.elderease.emergency.EmergencyHelper
import com.veiren.elderease.service.TextToSpeechService
import com.veiren.elderease.ui.theme.ElderEaseAppTheme
import com.veiren.elderease.ui.theme.LocalAppLanguage
import com.veiren.elderease.ui.theme.SosRed
import com.veiren.elderease.ui.theme.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ElderEaseMainActivity : ComponentActivity() {

    private lateinit var tts: TextToSpeechService
    private lateinit var preferences: UserPreferencesRepository
    private lateinit var wellBeingRepository: WellBeingRepository
    private val assistant = AssistantClient()
    private var speechRecognizer: SpeechRecognizer? = null

    // Screen state shared between the activity callbacks and Compose.
    private var settings by mutableStateOf(AppSettings())
    private var isListening by mutableStateOf(false)
    private var isThinking by mutableStateOf(false)
    private var lastHeard by mutableStateOf<String?>(null)
    private var lastReply by mutableStateOf<String?>(null)
    private var showSosCountdown by mutableStateOf(false)
    private var showNoContactDialog by mutableStateOf(false)
    private var showWellBeingDialog by mutableStateOf(false)
    private val voiceHistory = mutableListOf<ChatTurn>()

    private val micPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startListening() else toast(text("Microphone permission is needed to talk to me.", "Kailangan ang mikropono para makausap mo ako."))
    }

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private var sosPermissionsMissing by mutableStateOf(false)

    private val sosPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            sosPermissionsMissing = missingSosPermissions().isNotEmpty()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        preferences = UserPreferencesRepository(applicationContext)
        wellBeingRepository = WellBeingRepository(applicationContext)
        tts = TextToSpeechService(this)

        lifecycleScope.launch {
            preferences.getSettings().collect { s ->
                settings = s
                tts.setLanguage(s.language)
                tts.enabled = s.voiceFeedback
            }
        }
        lifecycleScope.launch {
            val alias = preferences.getUserAlias().first()
            val s = preferences.currentSettings()
            val greeting = AIResponseGenerator(s.language).generateGreeting(alias) + " " +
                text("Tap the microphone and talk to me anytime.", "Pindutin ang mikropono at kausapin mo ako kahit kailan.", s.language)
            tts.speak(greeting)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            ElderEaseAppTheme {
                HomeScreen()
            }
        }
    }

    // ---------------------------------------------------------------- helpers

    private fun text(english: String, filipino: String, language: AppLanguage = settings.language) =
        if (language == AppLanguage.FILIPINO) filipino else english

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    private fun say(message: String) {
        lastReply = message
        tts.speak(message)
    }

    private fun hasPermission(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun missingSosPermissions(): List<String> = listOf(
        Manifest.permission.CALL_PHONE,
        Manifest.permission.SEND_SMS,
        Manifest.permission.ACCESS_FINE_LOCATION,
    ).filterNot { hasPermission(it) }

    // ---------------------------------------------------------------- voice

    private fun onMicPressed() {
        if (isListening) {
            speechRecognizer?.stopListening()
            isListening = false
            return
        }
        if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        startListening()
    }

    private fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            toast(text("Speech recognition is not available on this phone. Please use Chat instead.",
                "Walang speech recognition sa phone na ito. Gamitin na lang ang Chat."))
            return
        }
        tts.stop()
        val recognizer = speechRecognizer ?: SpeechRecognizer.createSpeechRecognizer(this).also { recognizer ->
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { isListening = true }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { isListening = false }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}

                override fun onError(error: Int) {
                    isListening = false
                    if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                        say(text("Sorry, I didn't catch that. Please tap the microphone and try again.",
                            "Pasensya, hindi ko narinig nang malinaw. Pindutin ulit ang mikropono at subukan muli."))
                    } else {
                        Log.w(TAG, "Speech recognition error $error")
                    }
                }

                override fun onResults(results: Bundle?) {
                    isListening = false
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!spoken.isNullOrBlank()) handleUtterance(spoken)
                }
            })
            speechRecognizer = recognizer
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, settings.language.speechTag)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
        }
        recognizer.startListening(intent)
        isListening = true
    }

    private fun handleUtterance(spoken: String) {
        lastHeard = spoken
        when (val command = VoiceCommandParser.parse(spoken)) {
            VoiceCommand.Emergency -> {
                say(text("Starting SOS. Press cancel if you are okay.", "Sinisimulan ang SOS. Pindutin ang Kanselahin kung ayos ka lang."))
                showSosCountdown = true
            }
            VoiceCommand.CallFamily -> callFamily()
            VoiceCommand.MedicineTaken -> markNextDoseTaken()
            VoiceCommand.OpenReminders -> startActivity(Intent(this, MedicationReminderActivity::class.java))
            VoiceCommand.CheckIn -> showWellBeingDialog = true
            is VoiceCommand.Chat -> askAssistant(command.text)
        }
    }

    private fun askAssistant(userText: String) {
        voiceHistory += ChatTurn(userText, fromUser = true)
        isThinking = true
        lifecycleScope.launch {
            val alias = preferences.getUserAlias().first()
            val reply = assistant.reply(voiceHistory.toList(), alias, settings.language)
            voiceHistory += ChatTurn(reply.text, fromUser = false)
            isThinking = false
            say(reply.text)
        }
    }

    // ---------------------------------------------------------------- actions

    private fun callFamily() {
        lifecycleScope.launch {
            val contact = preferences.getEmergencyContact().first()
            if (contact == null) {
                showNoContactDialog = true
                return@launch
            }
            say(text("Calling ${contact.name}.", "Tinatawagan si ${contact.name}."))
            EmergencyHelper.call(this@ElderEaseMainActivity, contact.phoneNumber)
        }
    }

    private fun markNextDoseTaken() {
        lifecycleScope.launch {
            val reminders = preferences.getMedicationReminders().first().filter { it.isActive }
            val taken = preferences.getDosesTakenToday().first()
            val now = java.util.Calendar.getInstance()
            val nowMinutes = now.get(java.util.Calendar.HOUR_OF_DAY) * 60 + now.get(java.util.Calendar.MINUTE)
            // The most recent dose that is due and not yet taken.
            val dose = reminders.filter { it.id !in taken && it.hour * 60 + it.minute <= nowMinutes + 60 }
                .maxByOrNull { it.hour * 60 + it.minute }
            if (dose == null) {
                say(text("Thank you! You have no other medicine due right now.", "Salamat! Wala ka nang ibang gamot na dapat inumin ngayon."))
                return@launch
            }
            preferences.markDoseTaken(dose.id)
            say(text("Great job! I've noted that you took your ${dose.name}.", "Magaling! Naitala ko na nainom mo ang iyong ${dose.name}."))
        }
    }

    private fun performSos() {
        lifecycleScope.launch {
            val contact = preferences.getEmergencyContact().first()
            if (contact == null) {
                showNoContactDialog = true
                return@launch
            }
            val alias = preferences.getUserAlias().first()
            val result = EmergencyHelper.triggerSos(this@ElderEaseMainActivity, contact.phoneNumber, alias, settings.shareLocationInSos)
            val smsNote = when {
                result.smsSent && result.includedLocation -> text(" A text with your location was sent.", " Napadalhan siya ng text kasama ang iyong lokasyon.")
                result.smsSent -> text(" A text was sent.", " Napadalhan siya ng text.")
                else -> ""
            }
            toast(text("Calling ${contact.name}.", "Tinatawagan si ${contact.name}.") + smsNote)
        }
    }

    // ---------------------------------------------------------------- UI

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun HomeScreen() {
        val alias by preferences.getUserAlias().collectAsState(initial = null)
        val contact by preferences.getEmergencyContact().collectAsState(initial = null)
        val reminders by preferences.getMedicationReminders().collectAsState(initial = emptyList())
        val takenToday by preferences.getDosesTakenToday().collectAsState(initial = emptySet())
        var showChat by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        val language = LocalAppLanguage.current

        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("ElderEase", fontWeight = FontWeight.Bold, fontSize = 26.sp) },
                    actions = {
                        IconButton(onClick = { startActivity(Intent(this@ElderEaseMainActivity, SettingsActivity::class.java)) }) {
                            Icon(Icons.Default.Settings, contentDescription = tr("Settings", "Settings"), modifier = Modifier.size(32.dp))
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        titleContentColor = MaterialTheme.colorScheme.onPrimary,
                        actionIconContentColor = MaterialTheme.colorScheme.onPrimary,
                    )
                )
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Text(
                        text = AIResponseGenerator(language).generateGreeting(alias),
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                }

                item { TalkCard() }

                if (contact == null) {
                    item {
                        WarningCard(
                            text = tr("No emergency contact yet. Add one so SOS can call your family.",
                                "Wala pang emergency contact. Magdagdag para matawagan ng SOS ang pamilya mo."),
                            button = tr("Add contact", "Magdagdag"),
                            onClick = { startActivity(Intent(this@ElderEaseMainActivity, SettingsActivity::class.java)) }
                        )
                    }
                } else if (sosPermissionsMissing) {
                    item {
                        WarningCard(
                            text = tr("Allow ElderEase to call, text and share your location so SOS works right away.",
                                "Payagan ang ElderEase na tumawag, mag-text at ibahagi ang lokasyon para gumana agad ang SOS."),
                            button = tr("Allow", "Payagan"),
                            onClick = { sosPermissionLauncher.launch(missingSosPermissions().toTypedArray()) }
                        )
                    }
                }

                item {
                    TodayMedicinesCard(
                        reminders = reminders.filter { it.isActive }.sortedBy { it.hour * 60 + it.minute },
                        takenToday = takenToday,
                        onTaken = { reminder ->
                            scope.launch { preferences.markDoseTaken(reminder.id) }
                            say(text("Great job! Noted that you took your ${reminder.name}.", "Magaling! Naitala na nainom mo ang ${reminder.name}."))
                        }
                    )
                }

                item { ActionButton(Icons.AutoMirrored.Filled.Chat, tr("Chat with Assistant", "Makipag-chat sa Assistant")) { showChat = true } }
                item { ActionButton(Icons.Default.Mood, tr("How are you feeling?", "Kumusta ang pakiramdam mo?")) { showWellBeingDialog = true } }
                item {
                    ActionButton(Icons.AutoMirrored.Filled.ShowChart, tr("My mood history", "Kasaysayan ng aking pakiramdam")) {
                        startActivity(Intent(this@ElderEaseMainActivity, MoodHistoryActivity::class.java))
                    }
                }
                item {
                    ActionButton(Icons.Default.Alarm, tr("Medication Reminders", "Paalala sa Gamot")) {
                        startActivity(Intent(this@ElderEaseMainActivity, MedicationReminderActivity::class.java))
                    }
                }
                item {
                    ActionButton(Icons.Default.Info, tr("About ElderEase", "Tungkol sa ElderEase")) {
                        startActivity(Intent(this@ElderEaseMainActivity, AboutActivity::class.java))
                    }
                }
                item { SosButton { showSosCountdown = true } }
            }
        }

        if (showChat) {
            ChatDialog(
                assistant = assistant,
                alias = alias,
                onSpeak = { say(it) },
                onCommand = { command ->
                    when (command) {
                        VoiceCommand.Emergency -> { showChat = false; showSosCountdown = true }
                        VoiceCommand.CallFamily -> callFamily()
                        VoiceCommand.MedicineTaken -> markNextDoseTaken()
                        VoiceCommand.OpenReminders -> startActivity(Intent(this@ElderEaseMainActivity, MedicationReminderActivity::class.java))
                        VoiceCommand.CheckIn -> { showChat = false; showWellBeingDialog = true }
                        is VoiceCommand.Chat -> Unit
                    }
                },
                onDismiss = { showChat = false }
            )
        }

        if (showWellBeingDialog) {
            WellBeingDialog(
                onDismiss = { showWellBeingDialog = false },
                onSubmit = { mood ->
                    showWellBeingDialog = false
                    scope.launch { wellBeingRepository.saveResponse(WellBeingResponse(date = java.util.Date(), mood = mood)) }
                    say(AIResponseGenerator(language).generateWellBeingResponse(mood))
                }
            )
        }

        if (showSosCountdown) {
            SosCountdownDialog(
                contactName = contact?.name,
                onCancel = {
                    showSosCountdown = false
                    say(text("SOS cancelled.", "Kinansela ang SOS."))
                },
                onConfirm = {
                    showSosCountdown = false
                    performSos()
                }
            )
        }

        if (showNoContactDialog) {
            AlertDialog(
                onDismissRequest = { showNoContactDialog = false },
                title = { Text(tr("No emergency contact", "Walang emergency contact"), fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        tr("Please add a family member in Settings. For immediate danger, call 911.",
                            "Magdagdag ng kapamilya sa Settings. Kung may agarang panganib, tumawag sa 911."),
                        fontSize = 18.sp
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        showNoContactDialog = false
                        startActivity(Intent(this@ElderEaseMainActivity, SettingsActivity::class.java))
                    }) { Text(tr("Open Settings", "Buksan ang Settings")) }
                },
                dismissButton = {
                    Button(
                        onClick = {
                            showNoContactDialog = false
                            EmergencyHelper.call(this@ElderEaseMainActivity, "911")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SosRed, contentColor = Color.White)
                    ) { Text(tr("Call 911", "Tumawag sa 911")) }
                }
            )
        }
    }

    @Composable
    private fun TalkCard() {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                LargeFloatingActionButton(
                    onClick = { onMicPressed() },
                    containerColor = if (isListening) SosRed else MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                ) {
                    Icon(
                        if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = if (isListening) tr("Stop listening", "Itigil ang pakikinig") else tr("Talk to me", "Kausapin ako"),
                        modifier = Modifier.size(48.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = when {
                        isListening -> tr("I'm listening…", "Nakikinig ako…")
                        isThinking -> tr("Thinking…", "Nag-iisip…")
                        else -> tr("Tap and talk to me", "Pindutin at kausapin ako")
                    },
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                lastHeard?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(tr("You said: ", "Sinabi mo: ") + "\"$it\"", fontSize = 18.sp)
                }
                lastReply?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, fontSize = 20.sp)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        sosPermissionsMissing = missingSosPermissions().isNotEmpty()
    }

    override fun onDestroy() {
        super.onDestroy()
        tts.shutdown()
        speechRecognizer?.destroy()
    }

    companion object {
        private const val TAG = "ElderEaseMainActivity"
    }
}

// ------------------------------------------------------------------ shared components

@Composable
fun ActionButton(icon: ImageVector, text: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
            Spacer(Modifier.width(16.dp))
            Text(text, fontSize = 20.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun WarningCard(text: String, button: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3CD), contentColor = Color.Black)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(text, fontSize = 18.sp)
            Spacer(Modifier.height(8.dp))
            Button(onClick = onClick, modifier = Modifier.heightIn(min = 52.dp)) { Text(button, fontSize = 18.sp) }
        }
    }
}

@Composable
private fun TodayMedicinesCard(
    reminders: List<MedicationReminder>,
    takenToday: Set<Int>,
    onTaken: (MedicationReminder) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("Today's medicines", "Mga gamot ngayong araw"), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            if (reminders.isEmpty()) {
                Text(tr("No medicines scheduled.", "Walang naka-iskedyul na gamot."), fontSize = 18.sp)
            }
            reminders.forEach { reminder ->
                val taken = reminder.id in takenToday
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(reminder.name, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(reminder.time, fontSize = 18.sp)
                    }
                    if (taken) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF2E7D32), modifier = Modifier.size(32.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr("Taken", "Nainom na"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    } else {
                        Button(onClick = { onTaken(reminder) }, modifier = Modifier.heightIn(min = 52.dp)) {
                            Text(tr("I took it", "Nainom ko na"), fontSize = 18.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SosButton(onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(96.dp),
        colors = ButtonDefaults.buttonColors(containerColor = SosRed, contentColor = Color.White)
    ) {
        Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(40.dp))
        Spacer(Modifier.width(16.dp))
        Text(tr("EMERGENCY SOS", "EMERGENCY SOS"), fontSize = 28.sp, fontWeight = FontWeight.Bold)
    }
}

private const val SOS_COUNTDOWN_SECONDS = 10

/** Counts down before calling, so an accidental tap can be cancelled. */
@Composable
private fun SosCountdownDialog(contactName: String?, onCancel: () -> Unit, onConfirm: () -> Unit) {
    var secondsLeft by remember { mutableIntStateOf(SOS_COUNTDOWN_SECONDS) }
    LaunchedEffect(Unit) {
        while (secondsLeft > 0) {
            delay(1000)
            secondsLeft--
        }
        onConfirm()
    }
    AlertDialog(
        onDismissRequest = { /* must choose explicitly */ },
        containerColor = SosRed,
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = { Text("SOS", fontSize = 36.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    if (contactName != null) tr("Calling $contactName in", "Tatawagan si $contactName sa loob ng")
                    else tr("Calling for help in", "Hihingi ng tulong sa loob ng"),
                    fontSize = 22.sp
                )
                Text("$secondsLeft", fontSize = 72.sp, fontWeight = FontWeight.Bold)
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = SosRed),
                modifier = Modifier.heightIn(min = 56.dp)
            ) { Text(tr("Call now", "Tumawag na"), fontSize = 20.sp, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            OutlinedButton(onClick = onCancel, modifier = Modifier.heightIn(min = 56.dp)) {
                Text(tr("Cancel – I'm okay", "Kanselahin – ayos ako"), fontSize = 20.sp, color = Color.White)
            }
        }
    )
}
