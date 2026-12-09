package com.veiren.elderease

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.veiren.elderease.health.NightlyCaregiverDigestWorker
import com.veiren.elderease.health.VitalsSyncWorker
import com.veiren.elderease.service.FallDetectionService
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.veiren.elderease.ai.llm.InstalledModel
import com.veiren.elderease.ai.llm.LlmModelState
import com.veiren.elderease.ai.llm.ModelDownloadState
import com.veiren.elderease.data.EmergencyContact
import com.veiren.elderease.data.UserSettingsSnapshot
import com.veiren.elderease.service.AutomatedVoiceAssistantScheduler
import com.veiren.elderease.service.VoiceActivationService
import com.veiren.elderease.service.WakeWordWatchdogWorker
import com.veiren.elderease.ui.components.ElderCard
import com.veiren.elderease.ui.components.ElderIconBadge
import com.veiren.elderease.ui.components.ElderPrimaryButton
import com.veiren.elderease.ui.components.ElderSecondaryButton
import com.veiren.elderease.ui.components.ElderSectionHeader
import com.veiren.elderease.ui.components.ElderStatusPill
import com.veiren.elderease.ui.components.ElderTopBar
import com.veiren.elderease.ui.components.StatusTone
import com.veiren.elderease.ui.theme.ElderEaseTheme
import kotlinx.coroutines.launch
import java.util.Locale

class SettingsActivity : ComponentActivity() {
    private val container: AppContainer
        get() = (application as ElderEaseApplication).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val settings by container.userPreferencesRepository.observeSettings()
                .collectAsStateWithLifecycle(initialValue = UserSettingsSnapshot())

            ElderEaseTheme(largeText = settings.isLargeTextEnabled) {
                SettingsScreen(
                    container = container,
                    settings = settings,
                    onBack = { finish() },
                    onAboutClick = { startActivity(Intent(this, AboutActivity::class.java)) },
                    onMedicationRemindersClick = { startActivity(Intent(this, MedicationReminderActivity::class.java)) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    container: AppContainer,
    settings: UserSettingsSnapshot,
    onBack: () -> Unit,
    onAboutClick: () -> Unit,
    onMedicationRemindersClick: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = container.userPreferencesRepository
    val llmState by container.llmEngine.state.collectAsStateWithLifecycle()
    val downloadState by container.modelDownloadManager.state.collectAsStateWithLifecycle()

    var showEmergencyContactDialog by remember { mutableStateOf(false) }
    var showSecondaryContactDialog by remember { mutableStateOf(false) }
    var showAliasDialog by remember { mutableStateOf(false) }
    var showThresholdsDialog by remember { mutableStateOf(false) }
    var emergencyContactName by remember { mutableStateOf("") }
    var emergencyContactNumber by remember { mutableStateOf("") }
    var secondaryContactName by remember { mutableStateOf("") }
    var secondaryContactNumber by remember { mutableStateOf("") }
    var aliasInput by remember { mutableStateOf("") }

    val smsLocationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val smsGranted = results[Manifest.permission.SEND_SMS] == true
        if (!smsGranted) {
            Toast.makeText(context, "SMS permission allows automatic SOS texting to caregivers.", Toast.LENGTH_LONG).show()
        }
    }

    val wakeWordMicLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            scope.launch { prefs.setWakeWordEnabled(true) }
            WakeWordWatchdogWorker.schedule(context)
            VoiceActivationService.start(context)
            Toast.makeText(context, "Hey Ease hands-free wake word activated!", Toast.LENGTH_SHORT).show()
        } else {
            scope.launch { prefs.setWakeWordEnabled(false) }
            Toast.makeText(context, "Microphone permission is needed for Hey Ease.", Toast.LENGTH_LONG).show()
        }
    }

    var importProgress by remember { mutableStateOf<Int?>(null) }
    var installedModels by remember { mutableStateOf(container.modelFileManager.listInstalledModels()) }
    val ramInfo = remember { container.modelFileManager.getDeviceRamInfo() }

    LaunchedEffect(downloadState) {
        if (downloadState is ModelDownloadState.Completed) {
            installedModels = container.modelFileManager.listInstalledModels()
        }
    }

    val voiceLanguages = listOf(
        "auto" to "Auto",
        "en-US" to "English",
        "fil-PH" to "Filipino",
        "ceb-PH" to "Cebuano"
    )

    val modelPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val fileName = resolveDisplayName(context, uri) ?: "gemma_local.task"
        scope.launch {
            importProgress = 0
            val result = container.modelFileManager.importModelFromUri(uri, fileName) { pct ->
                importProgress = pct
            }
            importProgress = null
            result.onSuccess { file ->
                installedModels = container.modelFileManager.listInstalledModels()
                Toast.makeText(context, "Imported ${file.name}. Verifying & loading...", Toast.LENGTH_SHORT).show()
                val loadResult = container.llmEngine.loadModel(file.absolutePath, settings.useGpuBackend)
                loadResult.onSuccess {
                    prefs.setLocalModelPath(file.absolutePath)
                    Toast.makeText(context, "Model ready: ${file.name}", Toast.LENGTH_SHORT).show()
                }.onFailure { loadErr ->
                    Toast.makeText(context, loadErr.message ?: "Model failed to load", Toast.LENGTH_LONG).show()
                }
            }.onFailure { err ->
                Toast.makeText(context, "Import failed: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    if (showEmergencyContactDialog) {
        AlertDialog(
            onDismissRequest = { showEmergencyContactDialog = false },
            title = { Text("Set Emergency Contact", style = MaterialTheme.typography.headlineSmall) },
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
                            val name = emergencyContactName.trim()
                            val phone = emergencyContactNumber.trim()
                            scope.launch {
                                prefs.saveEmergencyContact(EmergencyContact(name, phone))
                                container.ragIngestionManager.syncUserProfile()
                            }
                            emergencyContactName = ""
                            emergencyContactNumber = ""
                            showEmergencyContactDialog = false
                        }
                    }
                ) { Text("Save", style = MaterialTheme.typography.labelLarge) }
            },
            dismissButton = {
                TextButton(onClick = { showEmergencyContactDialog = false }) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge)
                }
            }
        )
    }

    if (showSecondaryContactDialog) {
        AlertDialog(
            onDismissRequest = { showSecondaryContactDialog = false },
            title = { Text("Secondary Caregiver / Bantay", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Column {
                    OutlinedTextField(
                        value = secondaryContactName,
                        onValueChange = { secondaryContactName = it },
                        label = { Text("Caregiver Name") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = secondaryContactNumber,
                        onValueChange = { secondaryContactNumber = it },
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
                        if (secondaryContactName.isNotBlank() && secondaryContactNumber.isNotBlank()) {
                            val name = secondaryContactName.trim()
                            val phone = secondaryContactNumber.trim()
                            scope.launch {
                                prefs.saveSecondaryContact(EmergencyContact(name, phone))
                            }
                            secondaryContactName = ""
                            secondaryContactNumber = ""
                            showSecondaryContactDialog = false
                        }
                    }
                ) { Text("Save", style = MaterialTheme.typography.labelLarge) }
            },
            dismissButton = {
                TextButton(onClick = { showSecondaryContactDialog = false }) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge)
                }
            }
        )
    }

    if (showThresholdsDialog) {
        EditThresholdsDialog(
            settings = settings,
            onDismiss = { showThresholdsDialog = false },
            onSave = { lowSys, lowDia, highSys, highDia, lowHr, highHr, lowSpo2, countdown ->
                showThresholdsDialog = false
                scope.launch {
                    prefs.saveSafetyThresholds(
                        lowSystolic = lowSys,
                        lowDiastolic = lowDia,
                        highSystolic = highSys,
                        highDiastolic = highDia,
                        lowHeartRate = lowHr,
                        highHeartRate = highHr,
                        lowSpo2 = lowSpo2,
                        countdownSeconds = countdown
                    )
                    Toast.makeText(context, "Safety thresholds updated", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    if (showAliasDialog) {
        AlertDialog(
            onDismissRequest = { showAliasDialog = false },
            title = { Text("Set Your Alias", style = MaterialTheme.typography.headlineSmall) },
            text = {
                OutlinedTextField(
                    value = aliasInput,
                    onValueChange = { aliasInput = it },
                    label = { Text("Your Name / Alias") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (aliasInput.isNotBlank()) {
                            val newAlias = aliasInput.trim()
                            scope.launch {
                                prefs.saveUserAlias(newAlias)
                                container.ragIngestionManager.syncUserProfile()
                            }
                            showAliasDialog = false
                        }
                    }
                ) { Text("Save", style = MaterialTheme.typography.labelLarge) }
            },
            dismissButton = {
                TextButton(onClick = { showAliasDialog = false }) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge)
                }
            }
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            ElderTopBar(
                title = "Settings & Offline AI",
                subtitle = "Safety, voice & device preferences",
                onNavigationClick = onBack
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ElderSectionHeader(title = "Profile & Caregivers")

            ElderCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                SettingActionRow(
                    icon = Icons.Default.Person,
                    title = "Your Name / Alias",
                    subtitle = settings.userAlias?.takeIf { it.isNotBlank() } ?: "Tap to personalize greetings",
                    onClick = {
                        aliasInput = settings.userAlias.orEmpty()
                        showAliasDialog = true
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                SettingActionRow(
                    icon = Icons.Default.Phone,
                    title = "Primary SOS Contact",
                    subtitle = settings.emergencyContact?.let { "${it.name} • ${it.phoneNumber}" }
                        ?: "Not set — add someone to call in emergencies",
                    iconTint = if (settings.emergencyContact == null) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    iconContainerColor = if (settings.emergencyContact == null) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    onClick = {
                        emergencyContactName = settings.emergencyContact?.name.orEmpty()
                        emergencyContactNumber = settings.emergencyContact?.phoneNumber.orEmpty()
                        showEmergencyContactDialog = true
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                SettingActionRow(
                    icon = Icons.Default.Shield,
                    title = "Secondary Caregiver (Bantay)",
                    subtitle = settings.secondaryContact?.let { "${it.name} • ${it.phoneNumber}" }
                        ?: "Optional backup SMS & alert recipient",
                    onClick = {
                        secondaryContactName = settings.secondaryContact?.name.orEmpty()
                        secondaryContactNumber = settings.secondaryContact?.phoneNumber.orEmpty()
                        showSecondaryContactDialog = true
                    }
                )
            }

            ElderSectionHeader(title = "Health & Safety Monitoring")

            ElderCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                SettingToggleRow(
                    title = "Smartwatch Monitoring",
                    description = "Check Health Connect vitals every 15 min and alert if unsafe",
                    isChecked = settings.watchMonitoringEnabled,
                    onCheckedChange = { enabled ->
                        scope.launch { prefs.setWatchMonitoringEnabled(enabled) }
                        if (enabled) {
                            VitalsSyncWorker.schedule(context)
                        } else {
                            VitalsSyncWorker.cancel(context)
                        }
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                SettingToggleRow(
                    title = "Phone Fall Detection",
                    description = "Detect sudden falls and start a 30s safety check-in",
                    isChecked = settings.fallDetectionEnabled,
                    onCheckedChange = { enabled ->
                        scope.launch { prefs.setFallDetectionEnabled(enabled) }
                        if (enabled) {
                            FallDetectionService.start(context)
                        } else {
                            FallDetectionService.stop(context)
                        }
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                SettingToggleRow(
                    title = "Auto-SMS on Emergency",
                    description = "Send SMS with GPS location if SOS countdown is unanswered",
                    isChecked = settings.autoSmsCaregiverEnabled,
                    onCheckedChange = { enabled ->
                        scope.launch { prefs.setAutoSmsCaregiverEnabled(enabled) }
                        if (enabled) {
                            smsLocationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.SEND_SMS,
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                SettingToggleRow(
                    title = "Nightly SMS Summary (8 PM)",
                    description = "Send daily vitals, mood & medication summary to caregivers",
                    isChecked = settings.nightlyCaregiverDigestEnabled,
                    onCheckedChange = { enabled ->
                        scope.launch { prefs.setNightlyCaregiverDigestEnabled(enabled) }
                        if (enabled) {
                            smsLocationPermissionLauncher.launch(arrayOf(Manifest.permission.SEND_SMS))
                            NightlyCaregiverDigestWorker.schedule(context)
                        } else {
                            NightlyCaregiverDigestWorker.cancel(context)
                        }
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Doctor Safety Thresholds (${settings.sosCountdownSeconds}s)",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { showThresholdsDialog = true }) {
                            Text("Edit", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    Text(
                        text = "Low BP < ${settings.lowSystolicThreshold}/${settings.lowDiastolicThreshold} • High BP >= ${settings.highSystolicThreshold}/${settings.highDiastolicThreshold} • HR ${settings.lowHeartRateThreshold}–${settings.highHeartRateThreshold} bpm • SpO2 < ${settings.lowSpo2Threshold}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            ElderSectionHeader(title = "Voice & Accessibility")

            ElderCard(contentPadding = PaddingValues(16.dp)) {
                Text(
                    text = "Speech Recognition Language",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Replies adapt to English, Cebuano, or Taglish automatically",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(voiceLanguages) { (tag, label) ->
                        FilterChip(
                            selected = settings.voiceLanguageTag == tag,
                            onClick = { scope.launch { prefs.setVoiceLanguageTag(tag) } },
                            shape = RoundedCornerShape(12.dp),
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))

                SettingToggleRow(
                    title = "Large Text",
                    description = "Increase text size across all ElderEase screens",
                    isChecked = settings.isLargeTextEnabled,
                    onCheckedChange = { enabled -> scope.launch { prefs.setLargeTextEnabled(enabled) } }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                SettingToggleRow(
                    title = "Voice Feedback",
                    description = "Read assistant replies aloud",
                    isChecked = settings.isVoiceFeedbackEnabled,
                    onCheckedChange = { enabled -> scope.launch { prefs.setVoiceFeedbackEnabled(enabled) } }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                SettingToggleRow(
                    title = "Medication Notifications",
                    description = "Alert when scheduled medicine is due",
                    isChecked = settings.isNotificationsEnabled,
                    onCheckedChange = { enabled -> scope.launch { prefs.setNotificationsEnabled(enabled) } }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                SettingToggleRow(
                    title = "Automated Voice Check-Ins",
                    description = "Friendly daily greetings at 5 AM, 12 PM, and 5 PM",
                    isChecked = settings.isAutomatedVoiceAssistantEnabled,
                    onCheckedChange = { enabled ->
                        scope.launch { prefs.setAutomatedVoiceAssistantEnabled(enabled) }
                        val scheduler = AutomatedVoiceAssistantScheduler(context)
                        if (enabled) scheduler.scheduleDailyChecks() else scheduler.cancelScheduledChecks()
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))

                SettingToggleRow(
                    title = "Hey Ease Hands-Free Wake Word",
                    description = "Say \"Hey Ease\" or \"Hello Ease\" anytime — even while sleeping — to open YouTube Music, play songs, or ask anything",
                    isChecked = settings.wakeWordEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled) {
                            val hasMic = androidx.core.content.ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                            if (hasMic) {
                                scope.launch { prefs.setWakeWordEnabled(true) }
                                WakeWordWatchdogWorker.schedule(context)
                                VoiceActivationService.start(context)
                            } else {
                                wakeWordMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        } else {
                            scope.launch { prefs.setWakeWordEnabled(false) }
                            VoiceActivationService.stop(context)
                            WakeWordWatchdogWorker.cancel(context)
                        }
                    }
                )

                if (settings.wakeWordEnabled) {
                    Text(
                        text = "Try saying: \"Hey Ease, open mo nga ang YouTube Music at mag play\"",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    ElderSecondaryButton(
                        text = "Keep Listening While Sleeping (Battery)",
                        icon = Icons.Default.BatteryChargingFull,
                        onClick = {
                            val pkgIntent = Intent(
                                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:${context.packageName}")
                            )
                            try {
                                context.startActivity(pkgIntent)
                            } catch (_: Exception) {
                                try {
                                    context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                                } catch (_: Exception) {
                                    Toast.makeText(context, "Disable battery restriction in Android App Settings.", Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = String.format(Locale.getDefault(), "Voice Speed: %.1fx", settings.voiceSpeed),
                    style = MaterialTheme.typography.titleMedium
                )
                Slider(
                    value = settings.voiceSpeed,
                    onValueChange = { rate -> scope.launch { prefs.setVoiceSpeed(rate) } },
                    valueRange = 0.6f..1.4f
                )

                Text(
                    text = String.format(Locale.getDefault(), "Voice Pitch: %.1f", settings.voicePitch),
                    style = MaterialTheme.typography.titleMedium
                )
                Slider(
                    value = settings.voicePitch,
                    onValueChange = { pitch -> scope.launch { prefs.setVoicePitch(pitch) } },
                    valueRange = 0.7f..1.3f
                )
            }

            ElderSectionHeader(title = "Offline AI Model")

            ElderCard(contentPadding = PaddingValues(18.dp)) {
                val (statusLabel, statusTone) = when (val s = llmState) {
                    is LlmModelState.Ready -> "Ready (${s.backendLabel})" to StatusTone.NORMAL
                    is LlmModelState.Loading -> s.statusText to StatusTone.INFO
                    is LlmModelState.Error -> "Error" to StatusTone.URGENT
                    LlmModelState.NotLoaded -> "Offline RAG Active" to StatusTone.NEUTRAL
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "On-Device AI (No Account Needed)",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    ElderStatusPill(text = statusLabel, tone = statusTone)
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = String.format(
                        Locale.getDefault(),
                        "Device RAM: %.1f GB (%.1f GB free) • Recommended: %s (%s)",
                        ramInfo.totalRamGb,
                        ramInfo.availableRamGb,
                        ramInfo.recommendedModel.displayName,
                        ramInfo.recommendedModel.sizeHint
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = ramInfo.recommendedModel.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (llmState is LlmModelState.Ready) {
                    val ready = llmState as LlmModelState.Ready
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Loaded model: ${ready.modelName}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.primary
                    )
                } else if (llmState is LlmModelState.Error) {
                    val err = llmState as LlmModelState.Error
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = err.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                when (val ds = downloadState) {
                    is ModelDownloadState.Downloading -> {
                        val downloadedMb = ds.downloadedBytes / (1024L * 1024L)
                        val totalMb = if (ds.totalBytes > 0L) ds.totalBytes / (1024L * 1024L) else 0L
                        Text(
                            text = "Downloading ${ds.modelName}...",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        if (ds.totalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = { ds.progressPercent / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${ds.progressPercent}% • $downloadedMb MB of $totalMb MB",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Downloaded $downloadedMb MB...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        ElderSecondaryButton(
                            text = "Cancel Download",
                            icon = Icons.Default.Close,
                            onClick = { container.modelDownloadManager.cancelDownload() },
                            contentColor = MaterialTheme.colorScheme.error,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    is ModelDownloadState.Installing -> {
                        Text(
                            text = "Activating ${ds.modelName} inside ElderEase...",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    else -> {
                        if (ds is ModelDownloadState.Completed) {
                            ElderStatusPill(
                                text = "Downloaded & Ready: ${ds.modelName}",
                                tone = StatusTone.NORMAL
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                        } else if (ds is ModelDownloadState.Failed) {
                            Text(
                                text = "Download error: ${ds.errorMessage}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        ElderPrimaryButton(
                            text = "Download & Install ${ramInfo.recommendedModel.displayName}",
                            icon = Icons.Default.Download,
                            onClick = { container.modelDownloadManager.startDownload(ramInfo.recommendedModel) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        ElderSecondaryButton(
                            text = "Lighter: ${ramInfo.openAlternativeModel.displayName}",
                            icon = Icons.Default.Download,
                            onClick = { container.modelDownloadManager.startDownload(ramInfo.openAlternativeModel) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Downloads run directly inside ElderEase — no browser or login required. Or import your own .task/.bin file:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                importProgress?.let { pct ->
                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { pct / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Importing model: $pct%", style = MaterialTheme.typography.bodySmall)
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ElderSecondaryButton(
                        text = "Import Custom .task / .bin",
                        enabled = importProgress == null && downloadState !is ModelDownloadState.Downloading,
                        onClick = { modelPickerLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier.weight(1f)
                    )
                    if (llmState is LlmModelState.Ready) {
                        ElderSecondaryButton(
                            text = "Unload",
                            onClick = { container.llmEngine.unload() }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))

                SettingToggleRow(
                    title = "GPU Acceleration",
                    description = "Faster inference when GPU delegates are supported",
                    isChecked = settings.useGpuBackend,
                    onCheckedChange = { enabled ->
                        scope.launch { prefs.setUseGpuBackend(enabled) }
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                SettingToggleRow(
                    title = "Auto-Load on Startup",
                    description = "Keep OFF if a large model causes slow startup",
                    isChecked = settings.autoLoadModelOnStartup,
                    onCheckedChange = { enabled ->
                        scope.launch { prefs.setAutoLoadModelOnStartup(enabled) }
                    }
                )

                if (installedModels.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Installed Models",
                        style = MaterialTheme.typography.titleMedium
                    )
                    installedModels.forEach { model: InstalledModel ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${model.name} (${model.sizeMb} MB)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                scope.launch {
                                    val loadResult = container.llmEngine.loadModel(model.path, settings.useGpuBackend)
                                    loadResult.onSuccess {
                                        prefs.setLocalModelPath(model.path)
                                        Toast.makeText(context, "Model ready: ${model.name}", Toast.LENGTH_SHORT).show()
                                    }.onFailure { err ->
                                        Toast.makeText(context, err.message ?: "Load failed", Toast.LENGTH_LONG).show()
                                    }
                                }
                            }) { Text("Load") }
                            TextButton(onClick = {
                                if (settings.localModelPath == model.path) {
                                    container.llmEngine.unload()
                                    scope.launch { prefs.setLocalModelPath(null) }
                                }
                                container.modelFileManager.deleteModel(model.path)
                                installedModels = container.modelFileManager.listInstalledModels()
                            }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }

            ElderSectionHeader(title = "Shortcuts")

            ElderCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                SettingActionRow(
                    icon = Icons.Default.Alarm,
                    title = "Medication Reminders",
                    subtitle = "Add or manage daily medicine schedules",
                    onClick = onMedicationRemindersClick
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                SettingActionRow(
                    icon = Icons.Default.Info,
                    title = "About ElderEase",
                    subtitle = "App guide, smartwatch & privacy overview",
                    onClick = onAboutClick
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun EditThresholdsDialog(
    settings: UserSettingsSnapshot,
    onDismiss: () -> Unit,
    onSave: (Int, Int, Int, Int, Int, Int, Int, Int) -> Unit
) {
    var lowSys by remember { mutableStateOf(settings.lowSystolicThreshold.toString()) }
    var lowDia by remember { mutableStateOf(settings.lowDiastolicThreshold.toString()) }
    var highSys by remember { mutableStateOf(settings.highSystolicThreshold.toString()) }
    var highDia by remember { mutableStateOf(settings.highDiastolicThreshold.toString()) }
    var lowHr by remember { mutableStateOf(settings.lowHeartRateThreshold.toString()) }
    var highHr by remember { mutableStateOf(settings.highHeartRateThreshold.toString()) }
    var lowSpo2 by remember { mutableStateOf(settings.lowSpo2Threshold.toString()) }
    var countdown by remember { mutableStateOf(settings.sosCountdownSeconds.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Doctor Safety Thresholds", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = lowSys,
                        onValueChange = { lowSys = it.filter { c -> c.isDigit() } },
                        label = { Text("Low Sys (<)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = lowDia,
                        onValueChange = { lowDia = it.filter { c -> c.isDigit() } },
                        label = { Text("Low Dia (<)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = highSys,
                        onValueChange = { highSys = it.filter { c -> c.isDigit() } },
                        label = { Text("High Sys (>=)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = highDia,
                        onValueChange = { highDia = it.filter { c -> c.isDigit() } },
                        label = { Text("High Dia (>=)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = lowHr,
                        onValueChange = { lowHr = it.filter { c -> c.isDigit() } },
                        label = { Text("Low HR (<)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = highHr,
                        onValueChange = { highHr = it.filter { c -> c.isDigit() } },
                        label = { Text("High HR (>)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = lowSpo2,
                        onValueChange = { lowSpo2 = it.filter { c -> c.isDigit() } },
                        label = { Text("Low SpO2 (<%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = countdown,
                        onValueChange = { countdown = it.filter { c -> c.isDigit() } },
                        label = { Text("Countdown (s)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    lowSys.toIntOrNull() ?: settings.lowSystolicThreshold,
                    lowDia.toIntOrNull() ?: settings.lowDiastolicThreshold,
                    highSys.toIntOrNull() ?: settings.highSystolicThreshold,
                    highDia.toIntOrNull() ?: settings.highDiastolicThreshold,
                    lowHr.toIntOrNull() ?: settings.lowHeartRateThreshold,
                    highHr.toIntOrNull() ?: settings.highHeartRateThreshold,
                    lowSpo2.toIntOrNull() ?: settings.lowSpo2Threshold,
                    countdown.toIntOrNull() ?: settings.sosCountdownSeconds
                )
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun SettingActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    iconTint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primary,
    iconContainerColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.primaryContainer
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ElderIconBadge(
            icon = icon,
            contentDescription = null,
            tint = iconTint,
            containerColor = iconContainerColor
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    description: String,
    isChecked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(checked = isChecked, onCheckedChange = onCheckedChange)
    }
}

private fun resolveDisplayName(context: android.content.Context, uri: Uri): String? {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) return cursor.getString(idx)
        }
    }
    return uri.lastPathSegment
}
