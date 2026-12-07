package com.veiren.elderease

import android.app.TimePickerDialog
import android.os.Bundle
import android.text.format.DateFormat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veiren.elderease.data.MedicationReminder
import com.veiren.elderease.data.UserPreferencesRepository
import com.veiren.elderease.service.AlarmScheduler
import com.veiren.elderease.ui.theme.ElderEaseAppTheme
import com.veiren.elderease.ui.theme.tr
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

class MedicationReminderActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = UserPreferencesRepository(applicationContext)
        setContent {
            ElderEaseAppTheme {
                MedicationReminderScreen(repository, onBack = { finish() })
            }
        }
    }
}

/** "8:30 AM" style label, easier to read than 24-hour time. */
fun formatTime(hour: Int, minute: Int): String {
    val h12 = (hour + 11) % 12 + 1
    return String.format(Locale.US, "%d:%02d %s", h12, minute, if (hour < 12) "AM" else "PM")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedicationReminderScreen(repository: UserPreferencesRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reminders by repository.getMedicationReminders().collectAsState(initial = emptyList())
    var medicationName by remember { mutableStateOf("") }
    var selectedHour by remember { mutableStateOf<Int?>(null) }
    var selectedMinute by remember { mutableIntStateOf(0) }
    var pendingDelete by remember { mutableStateOf<MedicationReminder?>(null) }

    fun pickTime() {
        val now = Calendar.getInstance()
        TimePickerDialog(
            context,
            { _, hour, minute -> selectedHour = hour; selectedMinute = minute },
            selectedHour ?: now.get(Calendar.HOUR_OF_DAY),
            if (selectedHour == null) now.get(Calendar.MINUTE) else selectedMinute,
            DateFormat.is24HourFormat(context)
        ).show()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Medication Reminders", "Paalala sa Gamot"), fontWeight = FontWeight.Bold, fontSize = 24.sp) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Back", "Bumalik")) }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(tr("Add a medicine", "Magdagdag ng gamot"), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            item {
                OutlinedTextField(
                    value = medicationName,
                    onValueChange = { medicationName = it },
                    label = { Text(tr("Medicine name (e.g. Losartan 50mg)", "Pangalan ng gamot (hal. Losartan 50mg)")) },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontSize = 20.sp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                OutlinedButton(onClick = { pickTime() }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Icon(Icons.Default.Schedule, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        selectedHour?.let { tr("Time: ", "Oras: ") + formatTime(it, selectedMinute) } ?: tr("Choose time", "Pumili ng oras"),
                        fontSize = 20.sp
                    )
                }
            }
            item {
                Button(
                    onClick = {
                        val hour = selectedHour ?: return@Button
                        val reminder = MedicationReminder(
                            id = (System.currentTimeMillis() and 0x3FFFFFFF).toInt(),
                            name = medicationName.trim(),
                            time = formatTime(hour, selectedMinute),
                            hour = hour,
                            minute = selectedMinute
                        )
                        scope.launch {
                            repository.saveMedicationReminders(reminders + reminder)
                            AlarmScheduler.scheduleMedication(context, reminder)
                        }
                        medicationName = ""
                        selectedHour = null
                    },
                    enabled = medicationName.isNotBlank() && selectedHour != null,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)
                ) { Text(tr("Add reminder", "Idagdag ang paalala"), fontSize = 20.sp) }
            }
            item {
                Text(tr("Your reminders", "Ang iyong mga paalala"), fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
            }
            if (reminders.isEmpty()) {
                item { Text(tr("No medicine reminders yet.", "Wala pang paalala sa gamot."), fontSize = 18.sp) }
            }
            items(reminders.sortedBy { it.hour * 60 + it.minute }, key = { it.id }) { reminder ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(reminder.name, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Text(tr("Every day at ", "Araw-araw, ") + formatTime(reminder.hour, reminder.minute), fontSize = 18.sp)
                        }
                        TextButton(onClick = { pendingDelete = reminder }) { Text(tr("Delete", "Burahin"), fontSize = 18.sp) }
                    }
                }
            }
        }
    }

    pendingDelete?.let { reminder ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(tr("Delete reminder?", "Burahin ang paalala?"), fontWeight = FontWeight.Bold) },
            text = { Text(reminder.name, fontSize = 20.sp) },
            confirmButton = {
                Button(onClick = {
                    AlarmScheduler.cancelMedication(context, reminder)
                    scope.launch { repository.saveMedicationReminders(reminders.filter { it.id != reminder.id }) }
                    pendingDelete = null
                }) { Text(tr("Delete", "Burahin")) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text(tr("Keep", "Huwag")) } }
        )
    }
}
