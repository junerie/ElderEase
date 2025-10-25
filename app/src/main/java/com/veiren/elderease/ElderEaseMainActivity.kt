package com.veiren.elderease

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.veiren.elderease.data.*
import com.veiren.elderease.service.AutomatedVoiceAssistantScheduler
import com.veiren.elderease.service.ReminderNotificationService
import com.veiren.elderease.service.TextToSpeechService
import com.veiren.elderease.ui.theme.ElderEaseTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.*

class ElderEaseMainActivity : ComponentActivity() {
    private lateinit var textToSpeechService: TextToSpeechService
    private lateinit var reminderRepository: ReminderRepository
    private lateinit var wellBeingRepository: WellBeingRepository
    private lateinit var userPreferencesRepository: UserPreferencesRepository
    private lateinit var notificationService: ReminderNotificationService
    private lateinit var voiceAssistantScheduler: AutomatedVoiceAssistantScheduler
    private var userAlias: String? = null
    private var speechRecognizer: SpeechRecognizer? = null

    companion object {
        private const val TAG = "ElderEaseMainActivity"
        private const val PERMISSION_REQUEST_RECORD_AUDIO = 1
        private const val PERMISSION_REQUEST_CALL_PHONE = 2
        private const val SPEECH_REQUEST_CODE = 100
    }

    // Permission request launcher
    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            Toast.makeText(this, "Permission granted", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Permission denied", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Initialize services
        initializeServices()
        
        // Request necessary permissions
        requestPermissions()
        
        setContent {
            ElderEaseTheme {
                ElderEaseApp()
            }
        }
    }

    private fun initializeServices() {
        try {
            textToSpeechService = TextToSpeechService(this)
            reminderRepository = ReminderRepository(this)
            wellBeingRepository = WellBeingRepository(this)
            userPreferencesRepository = UserPreferencesRepository(this)
            notificationService = ReminderNotificationService(this)
            voiceAssistantScheduler = AutomatedVoiceAssistantScheduler(this)
            
            // Initialize speech recognizer
            if (SpeechRecognizer.isRecognitionAvailable(this)) {
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
            }
            
            // Load user alias
            loadUserAlias()
            
            // Provide initial greeting
            provideInitialGreeting()
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing services", e)
            Toast.makeText(this, "Error initializing services: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun requestPermissions() {
        // Request audio recording permission
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) 
            != PackageManager.PERMISSION_GRANTED) {
            requestPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
        
        // Request call phone permission
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) 
            != PackageManager.PERMISSION_GRANTED) {
            requestPermissionLauncher.launch(Manifest.permission.CALL_PHONE)
        }
    }

    private fun loadUserAlias() {
        CoroutineScope(Dispatchers.Main).launch {
            userPreferencesRepository.getUserAlias().collect { alias ->
                userAlias = alias
            }
        }
    }

    private fun provideInitialGreeting() {
        val greeting = "Welcome to ElderEase, your personal AI companion for independent senior living. How can I help you today?"
        textToSpeechService.speak(greeting)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    fun ElderEaseApp() {
        var showChatDialog by remember { mutableStateOf(false) }
        var showRemindersDialog by remember { mutableStateOf(false) }
        var showSettingsDialog by remember { mutableStateOf(false) }
        var isListening by remember { mutableStateOf(false) }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = "ElderEase",
                            fontWeight = FontWeight.Bold,
                            fontSize = 24.sp
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        titleContentColor = Color.White
                    )
                )
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { 
                        isListening = !isListening
                        if (isListening) {
                            startVoiceAssistant()
                        } else {
                            stopVoiceAssistant()
                        }
                    },
                    containerColor = if (isListening) Color.Red else MaterialTheme.colorScheme.primary
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = if (isListening) "Stop listening" else "Start voice assistant",
                        tint = Color.White
                    )
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp)
            ) {
                // Welcome message
                Text(
                    text = "Hello${userAlias?.let { ", $it" } ?: ""}!",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                
                Text(
                    text = "Your Personal AI Companion for Independent Senior Living",
                    fontSize = 16.sp,
                    color = Color.Gray,
                    modifier = Modifier.padding(bottom = 24.dp)
                )
                
                // Quick action buttons
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        QuickActionButton(
                            icon = Icons.Default.Chat,
                            text = "Chat with Assistant",
                            onClick = { showChatDialog = true }
                        )
                    }
                    
                    item {
                        QuickActionButton(
                            icon = Icons.Default.Alarm,
                            text = "Medication Reminders",
                            onClick = { showRemindersDialog = true }
                        )
                    }
                    
                    item {
                        QuickActionButton(
                            icon = Icons.Default.Settings,
                            text = "Settings",
                            onClick = { showSettingsDialog = true }
                        )
                    }
                    
                    item {
                        QuickActionButton(
                            icon = Icons.Default.Info,
                            text = "About ElderEase",
                            onClick = { openAboutActivity() }
                        )
                    }
                    
                    item {
                        EmergencyButton(
                            onClick = { makeEmergencyCall() }
                        )
                    }
                }
            }
        }
        
        // Chat Dialog
        if (showChatDialog) {
            ChatDialog(
                onDismiss = { showChatDialog = false },
                onVoiceAssistantActivate = { 
                    showChatDialog = false
                    startVoiceAssistant()
                }
            )
        }
        
        // Reminders Dialog
        if (showRemindersDialog) {
            RemindersDialog(
                onDismiss = { showRemindersDialog = false }
            )
        }
        
        // Settings Dialog
        if (showSettingsDialog) {
            SettingsDialog(
                onDismiss = { showSettingsDialog = false }
            )
        }
    }

    @Composable
    fun QuickActionButton(
        icon: androidx.compose.ui.graphics.vector.ImageVector,
        text: String,
        onClick: () -> Unit
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onClick() },
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }

    @Composable
    fun EmergencyButton(onClick: () -> Unit) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onClick() },
            colors = CardDefaults.cardColors(
                containerColor = Color.Red
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Phone,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    text = "EMERGENCY SOS",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }

    private fun startVoiceAssistant() {
        try {
            // Use Android's built-in speech recognizer instead of Aimybox
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_PROMPT, "How can I help you?")
            }
            
            // Start speech recognition
            speechRecognizer?.startListening(intent)
            textToSpeechService.speak("Voice assistant activated. How can I help you?")
        } catch (e: Exception) {
            Log.e(TAG, "Error starting voice assistant", e)
            Toast.makeText(this, "Error starting voice assistant: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun stopVoiceAssistant() {
        try {
            speechRecognizer?.stopListening()
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping voice assistant", e)
        }
    }

    private fun makeEmergencyCall() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) 
            == PackageManager.PERMISSION_GRANTED) {
            // In a real app, this would call the user's emergency contact
            // For now, we'll just show a message
            Toast.makeText(this, "Emergency call would be placed in a real implementation", Toast.LENGTH_LONG).show()
            textToSpeechService.speak("Emergency services would be contacted in a real implementation")
        } else {
            requestPermissionLauncher.launch(Manifest.permission.CALL_PHONE)
            textToSpeechService.speak("I need permission to make emergency calls")
        }
    }

    private fun openAboutActivity() {
        val intent = Intent(this, AboutActivity::class.java)
        startActivity(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        textToSpeechService.shutdown()
        speechRecognizer?.destroy()
    }
}