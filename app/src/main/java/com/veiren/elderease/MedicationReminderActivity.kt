package com.veiren.elderease

import android.app.TimePickerDialog
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.veiren.elderease.data.UserPreferencesRepository
import com.veiren.elderease.service.ReminderNotificationService
import com.veiren.elderease.ui.theme.ElderEaseTheme
import kotlinx.coroutines.launch
import java.util.Calendar

class MedicationReminderActivity : ComponentActivity() {
    private lateinit var userPreferencesRepository: UserPreferencesRepository
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        
        // Initialize the repository
        userPreferencesRepository = UserPreferencesRepository(this)
        
        setContent {
            ElderEaseTheme {
                MedicationReminderScreen(userPreferencesRepository)
            }
        }
    }
}

@Composable
fun MedicationReminderScreen(userPreferencesRepository: UserPreferencesRepository) {
    val context = LocalContext.current
    val reminders = remember { mutableStateListOf<com.veiren.elderease.data.MedicationReminder>() }
    var medicationName by remember { mutableStateOf("") }
    var showTimePicker by remember { mutableStateOf(false) }
    var selectedHour by remember { mutableStateOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) }
    var selectedMinute by remember { mutableStateOf(Calendar.getInstance().get(Calendar.MINUTE)) }
    var reminderTime by remember { mutableStateOf("") }

    // Load medication reminders when the screen is created
    (context as? ComponentActivity)?.lifecycleScope?.launch {
        (context as? ComponentActivity)?.repeatOnLifecycle(Lifecycle.State.STARTED) {
            userPreferencesRepository.getMedicationReminders().collect { savedReminders ->
                reminders.clear()
                reminders.addAll(savedReminders)
            }
        }
    }

    // Time picker dialog logic
    if (showTimePicker) {
        // We use a traditional TimePickerDialog here as it's straightforward for this use case.
        val timePickerDialog = TimePickerDialog(
            context,
            { _, hourOfDay, minute ->
                selectedHour = hourOfDay
                selectedMinute = minute
                reminderTime = String.format("%02d:%02d", hourOfDay, minute) // Format time as HH:MM
                showTimePicker = false
            },
            selectedHour,
            selectedMinute,
            true // Use 24-hour format
        )
        timePickerDialog.setOnDismissListener { showTimePicker = false }
        timePickerDialog.show()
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
                    text = "Medication Reminders",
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
            // Add new reminder form
            Text(
                text = "Add New Medication Reminder",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 16.dp)
            )

            OutlinedTextField(
                value = medicationName,
                onValueChange = { medicationName = it },
                label = { Text("Medication Name") },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            )

            // --- CORRECTED CODE FOR TIME PICKER FIELD ---
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
            ) {
                OutlinedTextField(
                    value = reminderTime,
                    onValueChange = { /* Do nothing as it's read-only */ },
                    label = { Text("Reminder Time") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null, // No ripple effect
                            onClick = { showTimePicker = true }
                        ),
                    readOnly = true,
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = "Select Time",
                            modifier = Modifier.clickable { showTimePicker = true }
                        )
                    }
                )
            }
            // --- END OF CORRECTION ---

            Button(
                onClick = {
                    if (medicationName.isNotBlank() && reminderTime.isNotBlank()) {
                        val reminderId = System.currentTimeMillis().toInt()
                        val reminder = com.veiren.elderease.data.MedicationReminder(
                            id = reminderId,
                            name = medicationName,
                            time = reminderTime,
                            hour = selectedHour,
                            minute = selectedMinute
                        )
                        reminders.add(reminder)

                        // Schedule the reminder
                        val notificationService = ReminderNotificationService(context)
                        notificationService.scheduleMedicationReminder(
                            medicationName,
                            selectedHour,
                            selectedMinute,
                            reminderId
                        )

                        // Save reminders to repository
                        (context as? ComponentActivity)?.lifecycleScope?.launch {
                            userPreferencesRepository.saveMedicationReminders(reminders.toList())
                        }

                        // Reset fields
                        medicationName = ""
                        reminderTime = ""
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp)
            ) {
                Text("Add Reminder")
            }

            // List of reminders
            Text(
                text = "Your Medication Reminders",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 16.dp)
            )

            if (reminders.isEmpty()) {
                Text(
                    text = "No medication reminders set.",
                    fontSize = 16.sp,
                    color = Color.Gray,
                    modifier = Modifier.padding(16.dp)
                )
            } else {
                LazyColumn {
                    items(reminders, key = { it.id }) { reminder ->
                        MedicationReminderItem(
                            reminder = reminder,
                            onDelete = {
                                // Cancel the scheduled reminder
                                val notificationService = ReminderNotificationService(context)
                                notificationService.cancelMedicationReminder(reminder.id)

                                reminders.remove(reminder)
                                
                                // Save updated reminders to repository
                                (context as? ComponentActivity)?.lifecycleScope?.launch {
                                    userPreferencesRepository.saveMedicationReminders(reminders.toList())
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MedicationReminderItem(
    reminder: com.veiren.elderease.data.MedicationReminder,
    onDelete: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        Text(
            text = reminder.name,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Time: ${reminder.time}",
            fontSize = 16.sp,
            color = Color.Gray
        )
        TextButton(
            onClick = onDelete,
            modifier = Modifier
                .align(Alignment.End) // Align button to the right for better UI
                .padding(top = 4.dp)
        ) {
            Text("Delete")
        }
    }
}