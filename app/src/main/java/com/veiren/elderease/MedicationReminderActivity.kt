package com.veiren.elderease

import android.app.TimePickerDialog
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.veiren.elderease.data.Reminder
import com.veiren.elderease.data.ReminderRepository
import com.veiren.elderease.data.UserSettingsSnapshot
import com.veiren.elderease.service.ReminderNotificationService
import com.veiren.elderease.ui.components.ElderCard
import com.veiren.elderease.ui.components.ElderIconBadge
import com.veiren.elderease.ui.components.ElderSectionHeader
import com.veiren.elderease.ui.components.ElderTopBar
import com.veiren.elderease.ui.theme.ElderEaseTheme
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

class MedicationReminderActivity : ComponentActivity() {
    private val container: AppContainer
        get() = (application as ElderEaseApplication).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by container.userPreferencesRepository.observeSettings()
                .collectAsStateWithLifecycle(initialValue = UserSettingsSnapshot())

            ElderEaseTheme(largeText = settings.isLargeTextEnabled) {
                MedicationReminderScreen(
                    reminderRepository = container.reminderRepository,
                    onBack = { finish() }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedicationReminderScreen(
    reminderRepository: ReminderRepository,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reminders by reminderRepository.observeAllReminders()
        .collectAsStateWithLifecycle(initialValue = emptyList())

    var showAddDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            ElderTopBar(
                title = "Medication Reminders",
                subtitle = "Daily pill & alarm schedule",
                onNavigationClick = onBack,
                actions = {
                    IconButton(
                        onClick = {
                            context.startActivity(Intent(context, VitalsMonitorActivity::class.java))
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MonitorHeart,
                            contentDescription = "Check BP / Vitals",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddDialog = true },
                shape = RoundedCornerShape(16.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(imageVector = Icons.Default.Add, contentDescription = null) },
                text = { Text("Add Medicine", style = MaterialTheme.typography.labelLarge) }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            ElderSectionHeader(
                title = "Daily Schedule (${reminders.size})",
                modifier = Modifier.padding(bottom = 12.dp)
            )

            if (reminders.isEmpty()) {
                ElderCard(contentPadding = PaddingValues(24.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        ElderIconBadge(
                            icon = Icons.Default.Alarm,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            size = 52.dp
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "No medication reminders yet.",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Tap + Add Medicine below to set daily alarms. ElderEase will also remember them when you ask about your medicines.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 84.dp)
                ) {
                    items(reminders, key = { it.id }) { reminder ->
                        MedicationReminderCard(
                            reminder = reminder,
                            onDelete = {
                                scope.launch {
                                    ReminderNotificationService(context).cancelMedicationReminder(reminder.id.toInt())
                                    reminderRepository.deleteReminder(reminder.id)
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddMedicationDialog(
            onDismiss = { showAddDialog = false },
            onSave = { newReminder ->
                showAddDialog = false
                scope.launch {
                    val savedId = reminderRepository.saveReminder(newReminder)
                    ReminderNotificationService(context).scheduleMedicationReminder(
                        newReminder.medicationName,
                        newReminder.hour,
                        newReminder.minute,
                        savedId.toInt()
                    )
                    Toast.makeText(context, "Saved ${newReminder.medicationName}", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
}

@Composable
private fun AddMedicationDialog(
    onDismiss: () -> Unit,
    onSave: (Reminder) -> Unit
) {
    val context = LocalContext.current
    var medicationName by remember { mutableStateOf("") }
    var dosage by remember { mutableStateOf("") }
    var instructions by remember { mutableStateOf("") }
    var showTimePicker by remember { mutableStateOf(false) }
    var selectedHour by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) }
    var selectedMinute by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.MINUTE)) }
    var reminderTime by remember { mutableStateOf("") }

    if (showTimePicker) {
        LaunchedEffect(showTimePicker) {
            val timePickerDialog = TimePickerDialog(
                context,
                { _, hourOfDay, minute ->
                    selectedHour = hourOfDay
                    selectedMinute = minute
                    reminderTime = String.format(Locale.getDefault(), "%02d:%02d", hourOfDay, minute)
                    showTimePicker = false
                },
                selectedHour,
                selectedMinute,
                true
            )
            timePickerDialog.setOnDismissListener { showTimePicker = false }
            timePickerDialog.show()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Medicine", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = medicationName,
                    onValueChange = { medicationName = it },
                    label = { Text("Medicine Name (e.g. Amlodipine)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = dosage,
                    onValueChange = { dosage = it },
                    label = { Text("Dosage (e.g. 5mg)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = reminderTime,
                    onValueChange = {},
                    label = { Text("Reminder Time") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { showTimePicker = true }
                        ),
                    readOnly = true,
                    trailingIcon = {
                        IconButton(onClick = { showTimePicker = true }) {
                            Icon(imageVector = Icons.Default.Schedule, contentDescription = "Select Time")
                        }
                    }
                )
                OutlinedTextField(
                    value = instructions,
                    onValueChange = { instructions = it },
                    label = { Text("Instructions (e.g. After breakfast)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (medicationName.isNotBlank() && reminderTime.isNotBlank()) {
                        onSave(
                            Reminder(
                                medicationName = medicationName.trim(),
                                dosage = dosage.trim(),
                                instructions = instructions.trim(),
                                hour = selectedHour,
                                minute = selectedMinute
                            )
                        )
                    } else {
                        Toast.makeText(context, "Please enter medicine name and time", Toast.LENGTH_SHORT).show()
                    }
                }
            ) {
                Text("Save", style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", style = MaterialTheme.typography.labelLarge)
            }
        }
    )
}

@Composable
fun MedicationReminderCard(
    reminder: Reminder,
    onDelete: () -> Unit
) {
    ElderCard(contentPadding = PaddingValues(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ElderIconBadge(
                icon = Icons.Default.Alarm,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                containerColor = MaterialTheme.colorScheme.tertiaryContainer
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                val title = buildString {
                    append(reminder.medicationName)
                    if (reminder.dosage.isNotBlank()) append(" (${reminder.dosage})")
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Daily at ${reminder.timeFormatted}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                if (reminder.instructions.isNotBlank()) {
                    Text(
                        text = reminder.instructions,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete reminder",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
