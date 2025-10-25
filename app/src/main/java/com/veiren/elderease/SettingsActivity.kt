package com.veiren.elderease

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veiren.elderease.data.EmergencyContact
import com.veiren.elderease.data.UserPreferencesRepository
import com.veiren.elderease.service.AutomatedVoiceAssistantScheduler
import com.veiren.elderease.ui.theme.ElderEaseTheme
import kotlinx.coroutines.launch

class SettingsActivity : ComponentActivity() {
    // This repository can be initialized lazily or in onCreate
    private val userPreferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            ElderEaseTheme {
                SettingsScreen(
                    onAboutClick = { openAbout() },
                    onMedicationRemindersClick = { openMedicationReminders() },
                    userPreferencesRepository = userPreferencesRepository
                )
            }
        }
    }

    private fun openAbout() {
        val intent = Intent(this, AboutActivity::class.java)
        startActivity(intent)
    }

    private fun openMedicationReminders() {
        val intent = Intent(this, MedicationReminderActivity::class.java)
        startActivity(intent)
    }
}

@Composable
fun SettingsScreen(
    onAboutClick: () -> Unit,
    onMedicationRemindersClick: () -> Unit,
    userPreferencesRepository: UserPreferencesRepository
) {
    var isVoiceFeedbackEnabled by remember { mutableStateOf(true) }
    var isNotificationsEnabled by remember { mutableStateOf(true) }
    var isLargeTextEnabled by remember { mutableStateOf(false) }
    var isAutomatedVoiceAssistantEnabled by remember { mutableStateOf(true) }
    var showEmergencyContactDialog by remember { mutableStateOf(false) }
    var showAliasDialog by remember { mutableStateOf(false) }
    var emergencyContactName by remember { mutableStateOf("") }
    var emergencyContactNumber by remember { mutableStateOf("") }
    var emergencyContact by remember { mutableStateOf<Pair<String, String>?>(null) }
    var userAlias by remember { mutableStateOf("") }
    var aliasInput by remember { mutableStateOf("") }

    // Get the coroutine scope and context, which are safe to use here
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // Use LaunchedEffect to load data when the composable enters the composition
    LaunchedEffect(key1 = Unit) {
        userPreferencesRepository.getEmergencyContact().collect { contact ->
            contact?.let {
                emergencyContact = it.name to it.phoneNumber
            }
        }
        
        userPreferencesRepository.getUserAlias().collect { alias ->
            alias?.let {
                userAlias = it
                aliasInput = it
            }
        }
    }

    // Emergency Contact Dialog
    if (showEmergencyContactDialog) {
        AlertDialog(
            onDismissRequest = { showEmergencyContactDialog = false },
            title = { Text("Set Emergency Contact") },
            text = {
                Column {
                    OutlinedTextField(
                        value = emergencyContactName,
                        onValueChange = { emergencyContactName = it },
                        label = { Text("Contact Name") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = emergencyContactNumber,
                        onValueChange = { emergencyContactNumber = it },
                        label = { Text("Phone Number") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (emergencyContactName.isNotBlank() && emergencyContactNumber.isNotBlank()) {
                            // Save to repository using the coroutine scope
                            scope.launch {
                                userPreferencesRepository.saveEmergencyContact(
                                    EmergencyContact(emergencyContactName, emergencyContactNumber)
                                )
                            }
                            emergencyContactName = ""
                            emergencyContactNumber = ""
                            showEmergencyContactDialog = false
                        }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmergencyContactDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
    
    // Alias Dialog
    if (showAliasDialog) {
        AlertDialog(
            onDismissRequest = { showAliasDialog = false },
            title = { Text("Set Your Alias") },
            text = {
                Column {
                    OutlinedTextField(
                        value = aliasInput,
                        onValueChange = { aliasInput = it },
                        label = { Text("Your Name/Alias") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (aliasInput.isNotBlank()) {
                            // Save to repository using the coroutine scope
                            scope.launch {
                                userPreferencesRepository.saveUserAlias(aliasInput)
                            }
                            userAlias = aliasInput
                            showAliasDialog = false
                        }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAliasDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Settings",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
        ) {
            // Display current alias
            if (userAlias.isNotBlank()) {
                Text(
                    text = "Hello, $userAlias!",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            }
            
            TextButton(
                onClick = { showAliasDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
            ) {
                Text(
                    text = if (userAlias.isNotBlank()) "Change Your Alias" else "Set Your Alias",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            SettingItem(
                title = "Voice Feedback",
                description = "Enable voice responses to your commands",
                isChecked = isVoiceFeedbackEnabled,
                onCheckedChange = { isVoiceFeedbackEnabled = it }
            )

            SettingItem(
                title = "Notifications",
                description = "Enable reminder notifications",
                isChecked = isNotificationsEnabled,
                onCheckedChange = { isNotificationsEnabled = it }
            )

            SettingItem(
                title = "Large Text",
                description = "Increase text size for better visibility",
                isChecked = isLargeTextEnabled,
                onCheckedChange = { isLargeTextEnabled = it }
            )

            SettingItem(
                title = "Automated Voice Assistant",
                description = "Enable daily voice check-ins (5AM, 12PM, 5PM)",
                isChecked = isAutomatedVoiceAssistantEnabled,
                onCheckedChange = { 
                    isAutomatedVoiceAssistantEnabled = it
                    // Enable or disable the automated voice assistant
                    val scheduler = AutomatedVoiceAssistantScheduler(context)
                    if (it) {
                        scheduler.scheduleDailyChecks()
                    } else {
                        scheduler.cancelScheduledChecks()
                    }
                }
            )

            TextButton(
                onClick = { showEmergencyContactDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 32.dp)
            ) {
                Text(
                    text = "Set Emergency Contact",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Display current emergency contact
            emergencyContact?.let { contact ->
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    Text(
                        text = "Emergency Contact: ${contact.first}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Number: ${contact.second}",
                        fontSize = 14.sp
                    )
                }
            }

            TextButton(
                onClick = { onMedicationRemindersClick() },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
            ) {
                Text(
                    text = "Manage Medication Reminders",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            TextButton(
                onClick = { onAboutClick() },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
            ) {
                Text(
                    text = "About ElderEase",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun SettingItem(
    title: String,
    description: String,
    isChecked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = description,
                    fontSize = 14.sp,
                    color = androidx.compose.ui.graphics.Color.Gray
                )
            }
            Switch(
                checked = isChecked,
                onCheckedChange = onCheckedChange
            )
        }
    }
}