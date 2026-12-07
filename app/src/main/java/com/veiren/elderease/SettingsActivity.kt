package com.veiren.elderease

import android.Manifest
import android.content.Intent
import androidx.core.net.toUri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veiren.elderease.data.AppLanguage
import com.veiren.elderease.data.AppSettings
import com.veiren.elderease.data.EmergencyContact
import com.veiren.elderease.data.UserPreferencesRepository
import com.veiren.elderease.emergency.EmergencyHelper
import com.veiren.elderease.service.AlarmScheduler
import com.veiren.elderease.ui.theme.ElderEaseAppTheme
import com.veiren.elderease.ui.theme.tr
import kotlinx.coroutines.launch

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = UserPreferencesRepository(applicationContext)
        setContent {
            ElderEaseAppTheme {
                SettingsScreen(
                    repository = repository,
                    onBack = { finish() },
                    onOpenReminders = { startActivity(Intent(this, MedicationReminderActivity::class.java)) },
                    onOpenAbout = { startActivity(Intent(this, AboutActivity::class.java)) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    repository: UserPreferencesRepository,
    onBack: () -> Unit,
    onOpenReminders: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by repository.getSettings().collectAsState(initial = AppSettings())
    val alias by repository.getUserAlias().collectAsState(initial = null)
    val contact by repository.getEmergencyContact().collectAsState(initial = null)

    var showContactDialog by remember { mutableStateOf(false) }
    var showAliasDialog by remember { mutableStateOf(false) }

    // Asked for when the emergency contact is saved, so SOS can act immediately later.
    val sosPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Settings", "Settings"), fontWeight = FontWeight.Bold, fontSize = 24.sp) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Back", "Bumalik"))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionTitle(tr("About you", "Tungkol sa iyo"))
            ValueRow(
                title = tr("Your name", "Ang pangalan mo"),
                value = alias ?: "—",
                button = tr("Change", "Palitan"),
                onClick = { showAliasDialog = true }
            )

            SectionTitle(tr("Emergency contact", "Emergency contact"))
            ValueRow(
                title = contact?.name ?: tr("Not set", "Wala pa"),
                value = contact?.phoneNumber ?: tr("SOS will call this person.", "Ito ang tatawagan ng SOS."),
                button = if (contact == null) tr("Add", "Magdagdag") else tr("Change", "Palitan"),
                onClick = { showContactDialog = true }
            )
            contact?.let { saved ->
                OutlinedButton(onClick = { EmergencyHelper.call(context, saved.phoneNumber) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text(tr("Test call", "Subukang tumawag"), fontSize = 18.sp)
                }
            }
            ToggleRow(
                tr("Send my location with SOS", "Ipadala ang lokasyon ko kasama ng SOS"),
                tr("Your family gets a map link by text.", "Makakatanggap ang pamilya ng map link sa text."),
                settings.shareLocationInSos
            ) { scope.launch { repository.setShareLocationInSos(it) } }
            ToggleRow(
                tr("Tell family about missed medicine", "Abisuhan ang pamilya kapag hindi nainom ang gamot"),
                tr("Texts your contact if a dose isn't confirmed after 30 minutes.", "Ite-text ang contact kapag hindi nakumpirma ang gamot pagkalipas ng 30 minuto."),
                settings.notifyFamilyOnMissedDose
            ) { scope.launch { repository.setNotifyFamilyOnMissedDose(it) } }

            SectionTitle(tr("Language", "Wika"))
            AppLanguage.entries.forEach { language ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = settings.language == language,
                        onClick = { scope.launch { repository.setLanguage(language) } }
                    )
                    Text(language.displayName, fontSize = 20.sp)
                }
            }

            SectionTitle(tr("Display", "Display"))
            ToggleRow(tr("Large text", "Malaking text"), tr("Makes all text bigger.", "Pinalalaki ang lahat ng text."), settings.largeText) {
                scope.launch { repository.setLargeText(it) }
            }
            ToggleRow(tr("High contrast", "High contrast"), tr("Black background with bright text.", "Itim na background at maliwanag na text."), settings.highContrast) {
                scope.launch { repository.setHighContrast(it) }
            }

            SectionTitle(tr("Voice and reminders", "Boses at paalala"))
            ToggleRow(tr("Speak replies out loud", "Basahin nang malakas ang mga sagot"), null, settings.voiceFeedback) {
                scope.launch { repository.setVoiceFeedback(it) }
            }
            ToggleRow(
                tr("Daily check-ins", "Araw-araw na kumustahan"),
                tr("7 AM, 12 PM and 5 PM", "7 AM, 12 PM at 5 PM"),
                settings.dailyCheckIns
            ) { enabled ->
                scope.launch { repository.setDailyCheckIns(enabled) }
                if (enabled) AlarmScheduler.scheduleAllCheckIns(context) else AlarmScheduler.cancelAllCheckIns(context)
            }
            if (!AlarmScheduler.canScheduleExact(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ValueRow(
                    title = tr("Reminders may be late", "Maaaring ma-late ang mga paalala"),
                    value = tr("Allow \"Alarms & reminders\" so medicine reminders ring on time.",
                        "Payagan ang \"Alarms & reminders\" para tumunog sa tamang oras ang paalala sa gamot."),
                    button = tr("Allow", "Payagan"),
                    onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri())
                        )
                    }
                )
            }
            OutlinedButton(onClick = onOpenReminders, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(tr("Manage medication reminders", "Ayusin ang paalala sa gamot"), fontSize = 18.sp)
            }
            OutlinedButton(onClick = onOpenAbout, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(tr("About ElderEase", "Tungkol sa ElderEase"), fontSize = 18.sp)
            }
        }
    }

    if (showAliasDialog) {
        TextInputDialog(
            title = tr("What should I call you?", "Ano ang itatawag ko sa iyo?"),
            initial = alias.orEmpty(),
            label = tr("Your name", "Ang pangalan mo"),
            onDismiss = { showAliasDialog = false },
            onSave = { value ->
                scope.launch { repository.saveUserAlias(value) }
                showAliasDialog = false
            }
        )
    }

    if (showContactDialog) {
        ContactDialog(
            initial = contact,
            onDismiss = { showContactDialog = false },
            onSave = { saved ->
                scope.launch { repository.saveEmergencyContact(saved) }
                showContactDialog = false
                sosPermissions.launch(
                    arrayOf(Manifest.permission.CALL_PHONE, Manifest.permission.SEND_SMS, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                )
            }
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun ToggleRow(title: String, description: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 19.sp, fontWeight = FontWeight.Medium)
            description?.let { Text(it, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ValueRow(title: String, value: String, button: String, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(value, fontSize = 17.sp)
            }
            Button(onClick = onClick, modifier = Modifier.heightIn(min = 52.dp)) { Text(button, fontSize = 18.sp) }
        }
    }
}

@Composable
private fun TextInputDialog(title: String, initial: String, label: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text(label) }, singleLine = true,
                textStyle = LocalTextStyle.current.copy(fontSize = 20.sp), modifier = Modifier.fillMaxWidth())
        },
        confirmButton = { Button(onClick = { onSave(value) }, enabled = value.isNotBlank()) { Text(tr("Save", "I-save")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel", "Kanselahin")) } }
    )
}

@Composable
private fun ContactDialog(initial: EmergencyContact?, onDismiss: () -> Unit, onSave: (EmergencyContact) -> Unit) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var phone by remember { mutableStateOf(initial?.phoneNumber.orEmpty()) }
    val validPhone = EmergencyHelper.cleanNumber(phone).count { it.isDigit() } >= 7
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Emergency contact", "Emergency contact"), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(tr("Name (e.g. Anak – Maria)", "Pangalan (hal. Anak – Maria)")) },
                    singleLine = true, textStyle = LocalTextStyle.current.copy(fontSize = 20.sp), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text(tr("Phone number", "Numero ng telepono")) },
                    singleLine = true, isError = phone.isNotBlank() && !validPhone,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    textStyle = LocalTextStyle.current.copy(fontSize = 20.sp), modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = { onSave(EmergencyContact(name.trim(), phone.trim())) }, enabled = name.isNotBlank() && validPhone) {
                Text(tr("Save", "I-save"))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel", "Kanselahin")) } }
    )
}
