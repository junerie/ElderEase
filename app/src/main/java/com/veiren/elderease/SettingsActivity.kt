package com.veiren.elderease

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.veiren.elderease.ai.llm.InstalledModel
import com.veiren.elderease.ai.llm.LlmModelState
import com.veiren.elderease.data.EmergencyContact
import com.veiren.elderease.data.UserSettingsSnapshot
import com.veiren.elderease.service.AutomatedVoiceAssistantScheduler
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

    var showEmergencyContactDialog by remember { mutableStateOf(false) }
    var showAliasDialog by remember { mutableStateOf(false) }
    var emergencyContactName by remember { mutableStateOf("") }
    var emergencyContactNumber by remember { mutableStateOf("") }
    var aliasInput by remember { mutableStateOf("") }

    var importProgress by remember { mutableStateOf<Int?>(null) }
    var installedModels by remember { mutableStateOf(container.modelFileManager.listInstalledModels()) }
    val ramInfo = remember { container.modelFileManager.getDeviceRamInfo() }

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
                prefs.setLocalModelPath(file.absolutePath)
                installedModels = container.modelFileManager.listInstalledModels()
                Toast.makeText(context, "Imported ${file.name}. Loading model...", Toast.LENGTH_SHORT).show()
                container.llmEngine.loadModel(file.absolutePath, settings.useGpuBackend)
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
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.size(52.dp)) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                title = {
                    Text(
                        text = "Settings & Offline AI",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Everyday Settings",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary
            )

            OutlinedButton(
                onClick = {
                    aliasInput = settings.userAlias.orEmpty()
                    showAliasDialog = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
            ) {
                Text(
                    text = if (!settings.userAlias.isNullOrBlank()) {
                        "Your Name: ${settings.userAlias} (Tap to change)"
                    } else {
                        "Set Your Name / Alias"
                    },
                    style = MaterialTheme.typography.labelLarge
                )
            }

            Button(
                onClick = {
                    emergencyContactName = settings.emergencyContact?.name.orEmpty()
                    emergencyContactNumber = settings.emergencyContact?.phoneNumber.orEmpty()
                    showEmergencyContactDialog = true
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 54.dp)
            ) {
                Text(
                    text = settings.emergencyContact?.let { "SOS Contact: ${it.name} (${it.phoneNumber})" }
                        ?: "Set Emergency Contact",
                    style = MaterialTheme.typography.labelLarge
                )
            }

            // Voice Input Language Selector
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Speech Recognition Language",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "AI replies automatically in English, Cebuano, or Taglish",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(voiceLanguages) { (tag, label) ->
                        FilterChip(
                            selected = settings.voiceLanguageTag == tag,
                            onClick = { scope.launch { prefs.setVoiceLanguageTag(tag) } },
                            label = { Text(label, style = MaterialTheme.typography.bodyMedium) }
                        )
                    }
                }
            }

            SettingToggleRow(
                title = "Large Text",
                description = "Increase text size across all ElderEase screens",
                isChecked = settings.isLargeTextEnabled,
                onCheckedChange = { enabled -> scope.launch { prefs.setLargeTextEnabled(enabled) } }
            )

            SettingToggleRow(
                title = "Voice Feedback",
                description = "Read assistant replies aloud",
                isChecked = settings.isVoiceFeedbackEnabled,
                onCheckedChange = { enabled -> scope.launch { prefs.setVoiceFeedbackEnabled(enabled) } }
            )

            SettingToggleRow(
                title = "Notifications",
                description = "Enable medication reminder alerts",
                isChecked = settings.isNotificationsEnabled,
                onCheckedChange = { enabled -> scope.launch { prefs.setNotificationsEnabled(enabled) } }
            )

            SettingToggleRow(
                title = "Automated Voice Check-Ins",
                description = "Daily voice greetings (5AM, 12PM, 5PM)",
                isChecked = settings.isAutomatedVoiceAssistantEnabled,
                onCheckedChange = { enabled ->
                    scope.launch { prefs.setAutomatedVoiceAssistantEnabled(enabled) }
                    val scheduler = AutomatedVoiceAssistantScheduler(context)
                    if (enabled) scheduler.scheduleDailyChecks() else scheduler.cancelScheduledChecks()
                }
            )

            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = String.format(Locale.getDefault(), "Voice Speed: %.1fx", settings.voiceSpeed),
                    style = MaterialTheme.typography.titleMedium
                )
                Slider(
                    value = settings.voiceSpeed,
                    onValueChange = { rate -> scope.launch { prefs.setVoiceSpeed(rate) } },
                    valueRange = 0.6f..1.4f
                )
            }

            Column(modifier = Modifier.fillMaxWidth()) {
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

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            Text(
                text = "Caregiver & Offline AI Setup",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "On-Device Gemma Model (100% Offline)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = String.format(
                            Locale.getDefault(),
                            "Device RAM: %.1f GB (%.1f GB free) • Recommended: %s",
                            ramInfo.totalRamGb,
                            ramInfo.availableRamGb,
                            ramInfo.recommendedModelHint
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = when (val s = llmState) {
                            is LlmModelState.Ready -> "Status: Ready — ${s.modelName} (${s.backendLabel})"
                            is LlmModelState.Loading -> "Status: ${s.statusText}"
                            is LlmModelState.Error -> "Status: Error — ${s.message}"
                            LlmModelState.NotLoaded -> "Status: Not loaded (Offline Hybrid RAG replies active)"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )

                    importProgress?.let { pct ->
                        LinearProgressIndicator(
                            progress = { pct / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("Importing model: $pct%", style = MaterialTheme.typography.bodySmall)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { modelPickerLauncher.launch(arrayOf("*/*")) },
                            enabled = importProgress == null,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 50.dp)
                        ) {
                            Text("Import .task/.bin", style = MaterialTheme.typography.labelMedium)
                        }
                        if (llmState is LlmModelState.Ready) {
                            OutlinedButton(
                                onClick = { container.llmEngine.unload() },
                                modifier = Modifier.defaultMinSize(minHeight = 50.dp)
                            ) {
                                Text("Unload", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    SettingToggleRow(
                        title = "GPU Acceleration",
                        description = "Faster inference on supported GPUs (falls back to CPU if unsupported)",
                        isChecked = settings.useGpuBackend,
                        onCheckedChange = { enabled ->
                            scope.launch { prefs.setUseGpuBackend(enabled) }
                        }
                    )

                    if (installedModels.isNotEmpty()) {
                        Text(
                            text = "Installed Models:",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        installedModels.forEach { model: InstalledModel ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${model.name} (${model.sizeMb} MB)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = {
                                    scope.launch {
                                        prefs.setLocalModelPath(model.path)
                                        container.llmEngine.loadModel(model.path, settings.useGpuBackend)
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
                    } else {
                        Text(
                            text = "Tip: Download an open-weights MediaPipe Gemma .task file (e.g. Gemma 3 1B INT4) from Hugging Face or Kaggle LiteRT to your Downloads folder, then tap Import.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onMedicationRemindersClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
            ) {
                Text("Manage Medication Reminders", style = MaterialTheme.typography.labelLarge)
            }

            OutlinedButton(
                onClick = onAboutClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 52.dp)
            ) {
                Text("About ElderEase", style = MaterialTheme.typography.labelLarge)
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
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
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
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
