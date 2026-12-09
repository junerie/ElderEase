package com.veiren.elderease

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.veiren.elderease.ai.rag.DetectedLanguage
import com.veiren.elderease.data.UserSettingsSnapshot
import com.veiren.elderease.data.local.VitalReadingEntity
import com.veiren.elderease.health.BleConnectionState
import com.veiren.elderease.health.HealthConnectAvailability
import com.veiren.elderease.health.HealthConnectManager
import com.veiren.elderease.health.ParsedVital
import com.veiren.elderease.health.VitalEvaluation
import com.veiren.elderease.health.VitalsSafetyEvaluator
import com.veiren.elderease.health.VitalsThresholdConfig
import com.veiren.elderease.service.TextToSpeechService
import com.veiren.elderease.ui.components.ElderCard
import com.veiren.elderease.ui.components.ElderIconBadge
import com.veiren.elderease.ui.components.ElderPrimaryButton
import com.veiren.elderease.ui.components.ElderSecondaryButton
import com.veiren.elderease.ui.components.ElderSectionHeader
import com.veiren.elderease.ui.components.ElderStatusPill
import com.veiren.elderease.ui.components.ElderTopBar
import com.veiren.elderease.ui.components.StatusTone
import com.veiren.elderease.ui.components.VitalEmergencyCountdownOverlay
import com.veiren.elderease.ui.theme.ElderEaseTheme
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class VitalsMonitorActivity : ComponentActivity() {
    private val container: AppContainer
        get() = (application as ElderEaseApplication).container

    private lateinit var textToSpeechService: TextToSpeechService

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        textToSpeechService = TextToSpeechService(this)

        setContent {
            val settings by container.userPreferencesRepository.observeSettings()
                .collectAsStateWithLifecycle(initialValue = UserSettingsSnapshot())

            ElderEaseTheme(largeText = settings.isLargeTextEnabled) {
                VitalsMonitorScreen(
                    container = container,
                    settings = settings,
                    onSpeak = { text ->
                        if (settings.isVoiceFeedbackEnabled) {
                            textToSpeechService.setSpeechRate(settings.voiceSpeed)
                            textToSpeechService.setPitch(settings.voicePitch)
                            textToSpeechService.speak(text, DetectedLanguage.ENGLISH)
                        }
                    },
                    onBack = { finish() }
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        textToSpeechService.shutdown()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VitalsMonitorScreen(
    container: AppContainer,
    settings: UserSettingsSnapshot,
    onSpeak: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vitals by container.vitalsRepository.observeRecent(limit = 40)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val latestMood by container.wellBeingRepository.getLatestResponse()
        .collectAsStateWithLifecycle(initialValue = null)
    val reminders by container.reminderRepository.getActiveReminders()
        .collectAsStateWithLifecycle(initialValue = emptyList())

    var hasHcPermission by remember { mutableStateOf(false) }
    var isSyncing by remember { mutableStateOf(false) }
    var showLogDialog by remember { mutableStateOf(false) }
    var activeUrgentAlert by remember { mutableStateOf<VitalEvaluation?>(null) }

    val bleState by container.bleVitalsManager.connectionState.collectAsStateWithLifecycle()
    val bleDevices by container.bleVitalsManager.discoveredDevices.collectAsStateWithLifecycle()

    val hcAvailability = remember { container.healthConnectManager.getAvailability() }

    LaunchedEffect(Unit) {
        hasHcPermission = container.healthConnectManager.hasAllPermissions()
    }

    LaunchedEffect(settings.userAlias, settings.lowSystolicThreshold, settings.highSystolicThreshold) {
        container.bleVitalsManager.incomingReadings.collect { parsed ->
            val config = VitalsThresholdConfig.fromSettings(settings)
            val (entity, eval) = when (parsed) {
                is ParsedVital.BloodPressure -> {
                    val e = VitalsSafetyEvaluator.evaluateBloodPressure(parsed.systolic, parsed.diastolic, settings.userAlias, config)
                    VitalReadingEntity(
                        type = "BLOOD_PRESSURE",
                        systolicMmHg = parsed.systolic,
                        diastolicMmHg = parsed.diastolic,
                        source = "BLE_SENSOR",
                        severity = e.severity.name,
                        notes = e.headline
                    ) to e
                }
                is ParsedVital.HeartRate -> {
                    val e = VitalsSafetyEvaluator.evaluateHeartRate(parsed.bpm, settings.userAlias, config)
                    VitalReadingEntity(
                        type = "HEART_RATE",
                        heartRateBpm = parsed.bpm,
                        source = "BLE_SENSOR",
                        severity = e.severity.name,
                        notes = e.headline
                    ) to e
                }
                is ParsedVital.Spo2 -> {
                    val e = VitalsSafetyEvaluator.evaluateSpo2(parsed.percent, settings.userAlias, config)
                    VitalReadingEntity(
                        type = "SPO2",
                        spo2Percent = parsed.percent,
                        source = "BLE_SENSOR",
                        severity = e.severity.name,
                        notes = e.headline
                    ) to e
                }
            }
            container.vitalsRepository.saveReading(entity)
            if (eval.shouldTriggerCountdown) {
                activeUrgentAlert = eval
                onSpeak(eval.spokenCheckInTaglish)
            } else {
                onSpeak(eval.spokenCheckInEn)
            }
        }
    }

    val blePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted.values.all { it }) {
            container.bleVitalsManager.startScan()
        } else {
            Toast.makeText(context, "Bluetooth permissions are needed to scan medical sensors.", Toast.LENGTH_LONG).show()
        }
    }

    val hcPermissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        scope.launch {
            hasHcPermission = granted.containsAll(HealthConnectManager.REQUIRED_PERMISSIONS)
            if (hasHcPermission) {
                Toast.makeText(context, "Smartwatch Health Connect connected!", Toast.LENGTH_SHORT).show()
                isSyncing = true
                val summary = container.healthConnectManager.syncRecentVitals()
                isSyncing = false
                summary.urgentEvaluation?.let { eval ->
                    activeUrgentAlert = eval
                    onSpeak(eval.spokenCheckInTaglish)
                }
            } else {
                Toast.makeText(context, "Health Connect permissions are needed to sync watch data.", Toast.LENGTH_LONG).show()
            }
        }
    }

    val latestBp = vitals.firstOrNull { it.type == "BLOOD_PRESSURE" }
    val latestHr = vitals.firstOrNull { it.type == "HEART_RATE" }
    val latestSpo2 = vitals.firstOrNull { it.type == "SPO2" }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            ElderTopBar(
                title = "Health & Watch Vitals",
                subtitle = "Blood pressure, heart rate & sensors",
                onNavigationClick = onBack,
                actions = {
                    IconButton(
                        onClick = {
                            val summaryText = buildString {
                                append("Latest vitals. ")
                                latestBp?.let { append("Blood pressure ${it.systolicMmHg} over ${it.diastolicMmHg}. ") }
                                latestHr?.let { append("Heart rate ${it.heartRateBpm} beats per minute. ") }
                                latestSpo2?.let { append("Oxygen ${it.spo2Percent} percent.") }
                                if (latestBp == null && latestHr == null && latestSpo2 == null) {
                                    append("No vitals recorded yet. Tap Log Vital or Sync Watch.")
                                }
                            }
                            onSpeak(summaryText)
                        },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Read vitals aloud",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showLogDialog = true },
                shape = RoundedCornerShape(16.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(imageVector = Icons.Default.Add, contentDescription = null) },
                text = { Text("Log Vital", style = MaterialTheme.typography.labelLarge) }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(bottom = 88.dp)
        ) {
            item {
                ElderSectionHeader(title = "Latest Readings")
            }

            item {
                TrafficLightVitalCard(
                    title = "Blood Pressure",
                    valueText = latestBp?.let { "${it.systolicMmHg}/${it.diastolicMmHg} mmHg" } ?: "No reading",
                    severity = latestBp?.severity ?: "NONE",
                    subtitle = latestBp?.notes ?: "Normal target: ~120/80 mmHg",
                    icon = Icons.Default.MonitorHeart
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        TrafficLightVitalCard(
                            title = "Heart Rate",
                            valueText = latestHr?.let { "${it.heartRateBpm} bpm" } ?: "--",
                            severity = latestHr?.severity ?: "NONE",
                            subtitle = "Normal: 60–100",
                            icon = Icons.Default.Favorite
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        TrafficLightVitalCard(
                            title = "Oxygen (SpO2)",
                            valueText = latestSpo2?.let { "${it.spo2Percent}%" } ?: "--",
                            severity = latestSpo2?.severity ?: "NONE",
                            subtitle = "Normal: 95–100%",
                            icon = Icons.Default.Air
                        )
                    }
                }
            }

            item {
                ElderSecondaryButton(
                    text = "Send Health Update to Caregiver",
                    icon = Icons.Default.Share,
                    onClick = {
                        val digest = container.caregiverAlertManager.buildDailyDigestText(
                            alias = settings.userAlias,
                            latestVitals = vitals,
                            latestMood = latestMood,
                            activeReminders = reminders
                        )
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, digest)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Send Health Update to Caregiver"))
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                ElderSectionHeader(title = "Connected Watch & Sensors")
            }

            item {
                ElderCard(contentPadding = PaddingValues(18.dp)) {
                    // Smartwatch Health Connect section
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ElderIconBadge(
                            icon = Icons.Default.Watch,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Smartwatch (Health Connect)",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (hasHcPermission) "Connected" else "Setup available",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        ElderStatusPill(
                            text = when {
                                hcAvailability == HealthConnectAvailability.UNAVAILABLE -> "Unavailable"
                                hcAvailability == HealthConnectAvailability.NEEDS_UPDATE -> "Update"
                                hasHcPermission -> "Connected"
                                else -> "Not Linked"
                            },
                            tone = when {
                                hcAvailability == HealthConnectAvailability.UNAVAILABLE -> StatusTone.NEUTRAL
                                hcAvailability == HealthConnectAvailability.NEEDS_UPDATE -> StatusTone.CAUTION
                                hasHcPermission -> StatusTone.NORMAL
                                else -> StatusTone.INFO
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    val statusMessage = when {
                        hcAvailability == HealthConnectAvailability.UNAVAILABLE ->
                            "Health Connect is not installed on this phone yet. You can still log vitals manually or by voice."
                        hcAvailability == HealthConnectAvailability.NEEDS_UPDATE ->
                            "Health Connect needs an update from Google Play Store to sync smartwatch data."
                        hasHcPermission ->
                            "Syncs Blood Pressure, Heart Rate & SpO2 from Samsung Watch, Fitbit, Xiaomi, or Omron apps."
                        else ->
                            "Tap Connect Smartwatch to read BP, Heart Rate & Oxygen from your watch."
                    }
                    Text(
                        text = statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (hcAvailability != HealthConnectAvailability.UNAVAILABLE) {
                        Spacer(modifier = Modifier.height(12.dp))
                        when (hcAvailability) {
                            HealthConnectAvailability.NEEDS_UPDATE -> {
                                ElderPrimaryButton(
                                    text = "Update Health Connect",
                                    onClick = {
                                        val playIntent = Intent(Intent.ACTION_VIEW).apply {
                                            data = Uri.parse("market://details?id=com.google.android.apps.healthdata")
                                        }
                                        try {
                                            context.startActivity(playIntent)
                                        } catch (_: Exception) {
                                            Toast.makeText(context, "Open Play Store and update Health Connect.", Toast.LENGTH_LONG).show()
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            HealthConnectAvailability.AVAILABLE -> {
                                if (!hasHcPermission) {
                                    ElderPrimaryButton(
                                        text = "Connect Smartwatch",
                                        onClick = {
                                            hcPermissionLauncher.launch(HealthConnectManager.REQUIRED_PERMISSIONS)
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    ElderPrimaryButton(
                                        text = if (isSyncing) "Syncing..." else "Sync Watch Now",
                                        icon = Icons.Default.Sync,
                                        enabled = !isSyncing,
                                        onClick = {
                                            scope.launch {
                                                isSyncing = true
                                                val summary = container.healthConnectManager.syncRecentVitals()
                                                isSyncing = false
                                                if (summary.errorMessage != null) {
                                                    Toast.makeText(context, summary.errorMessage, Toast.LENGTH_LONG).show()
                                                } else {
                                                    Toast.makeText(
                                                        context,
                                                        "Synced ${summary.newCount} new smartwatch reading(s)",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                    summary.urgentEvaluation?.let { eval ->
                                                        activeUrgentAlert = eval
                                                        onSpeak(eval.spokenCheckInTaglish)
                                                    }
                                                }
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                            HealthConnectAvailability.UNAVAILABLE -> {}
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    Spacer(modifier = Modifier.height(14.dp))

                    // Bluetooth BLE Sensors section
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ElderIconBadge(
                            icon = Icons.Default.Bluetooth,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Bluetooth Medical Sensors",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "BP Cuffs, HR Straps & Oximeters",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = when (val s = bleState) {
                            BleConnectionState.Idle -> "Pair directly with Bluetooth BP cuffs, HR straps, or Pulse Oximeters."
                            BleConnectionState.Scanning -> "Scanning nearby BLE health sensors (12s)..."
                            is BleConnectionState.Connecting -> "Connecting to ${s.deviceName}..."
                            is BleConnectionState.Connected -> "Connected to ${s.deviceName} — waiting for live measurement"
                            is BleConnectionState.Error -> s.message
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ElderSecondaryButton(
                            text = if (bleState is BleConnectionState.Scanning) "Stop Scan" else "Scan BLE Sensors",
                            icon = Icons.Default.Bluetooth,
                            onClick = {
                                if (bleState is BleConnectionState.Scanning) {
                                    container.bleVitalsManager.stopScan()
                                } else if (container.bleVitalsManager.hasBlePermissions()) {
                                    container.bleVitalsManager.startScan()
                                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    blePermissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.BLUETOOTH_SCAN,
                                            Manifest.permission.BLUETOOTH_CONNECT
                                        )
                                    )
                                } else {
                                    container.bleVitalsManager.startScan()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )

                        if (bleState is BleConnectionState.Connected) {
                            ElderSecondaryButton(
                                text = "Disconnect",
                                onClick = { container.bleVitalsManager.disconnect() },
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    if (bleDevices.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        bleDevices.forEach { dev ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = dev.name,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${dev.deviceTypeLabel} (${dev.rssi} dBm)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(onClick = { container.bleVitalsManager.connectToDevice(dev.address) }) {
                                    Text("Connect")
                                }
                            }
                        }
                    }
                }
            }

            item {
                ElderSectionHeader(title = "History (${vitals.size})")
            }

            if (vitals.isEmpty()) {
                item {
                    ElderCard(contentPadding = PaddingValues(18.dp)) {
                        Text(
                            text = "No vital readings recorded yet. Tap + Log Vital or say \"My blood pressure is 120 over 80\" in Chat.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(vitals, key = { it.id }) { reading ->
                    VitalHistoryRow(
                        reading = reading,
                        onDelete = { scope.launch { container.vitalsRepository.deleteReading(reading.id) } }
                    )
                }
            }
        }
    }

    if (showLogDialog) {
        LogVitalDialog(
            onDismiss = { showLogDialog = false },
            onSaveBp = { sys, dia ->
                showLogDialog = false
                scope.launch {
                    val eval = VitalsSafetyEvaluator.evaluateBloodPressure(
                        sys, dia, settings.userAlias, VitalsThresholdConfig.fromSettings(settings)
                    )
                    container.vitalsRepository.saveReading(
                        VitalReadingEntity(
                            type = "BLOOD_PRESSURE",
                            systolicMmHg = sys,
                            diastolicMmHg = dia,
                            source = "MANUAL",
                            severity = eval.severity.name,
                            notes = eval.headline
                        )
                    )
                    if (eval.shouldTriggerCountdown) {
                        activeUrgentAlert = eval
                        onSpeak(eval.spokenCheckInTaglish)
                    } else {
                        onSpeak(eval.spokenCheckInEn)
                    }
                }
            },
            onSaveHr = { bpm ->
                showLogDialog = false
                scope.launch {
                    val eval = VitalsSafetyEvaluator.evaluateHeartRate(
                        bpm, settings.userAlias, VitalsThresholdConfig.fromSettings(settings)
                    )
                    container.vitalsRepository.saveReading(
                        VitalReadingEntity(
                            type = "HEART_RATE",
                            heartRateBpm = bpm,
                            source = "MANUAL",
                            severity = eval.severity.name,
                            notes = eval.headline
                        )
                    )
                    if (eval.shouldTriggerCountdown) {
                        activeUrgentAlert = eval
                        onSpeak(eval.spokenCheckInTaglish)
                    } else {
                        onSpeak(eval.spokenCheckInEn)
                    }
                }
            },
            onSaveSpo2 = { pct ->
                showLogDialog = false
                scope.launch {
                    val eval = VitalsSafetyEvaluator.evaluateSpo2(
                        pct, settings.userAlias, VitalsThresholdConfig.fromSettings(settings)
                    )
                    container.vitalsRepository.saveReading(
                        VitalReadingEntity(
                            type = "SPO2",
                            spo2Percent = pct,
                            source = "MANUAL",
                            severity = eval.severity.name,
                            notes = eval.headline
                        )
                    )
                    if (eval.shouldTriggerCountdown) {
                        activeUrgentAlert = eval
                        onSpeak(eval.spokenCheckInTaglish)
                    } else {
                        onSpeak(eval.spokenCheckInEn)
                    }
                }
            }
        )
    }

    activeUrgentAlert?.let { eval ->
        VitalEmergencyCountdownOverlay(
            headline = eval.headline,
            readingDisplay = eval.readingDisplay,
            advice = eval.advice,
            countdownSeconds = settings.sosCountdownSeconds,
            onCancelOkay = {
                activeUrgentAlert = null
                onSpeak("Glad you are okay. Please keep resting and drink water.")
            },
            onEscalateNow = {
                activeUrgentAlert = null
                val outcome = container.caregiverAlertManager.sendCaregiverEmergencyAlert(
                    alias = settings.userAlias,
                    primaryContact = settings.emergencyContact,
                    secondaryContact = settings.secondaryContact,
                    alertDetails = eval.headline,
                    autoSmsEnabled = settings.autoSmsCaregiverEnabled,
                    initiateCall = true
                )
                Toast.makeText(context, outcome.statusSummary, Toast.LENGTH_LONG).show()
            }
        )
    }
}

@Composable
private fun TrafficLightVitalCard(
    title: String,
    valueText: String,
    severity: String,
    subtitle: String,
    icon: ImageVector = Icons.Default.Favorite
) {
    val (statusLabel, tone) = when (severity) {
        "URGENT" -> "Urgent" to StatusTone.URGENT
        "WATCH" -> "Watch" to StatusTone.CAUTION
        "NORMAL" -> "Normal" to StatusTone.NORMAL
        else -> "No Data" to StatusTone.NEUTRAL
    }
    val (iconTint, iconBg, borderColor) = when (severity) {
        "URGENT" -> Triple(
            MaterialTheme.colorScheme.error,
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
        )
        "WATCH" -> Triple(
            MaterialTheme.colorScheme.tertiary,
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.outline
        )
        "NORMAL" -> Triple(
            MaterialTheme.colorScheme.secondary,
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.outline
        )
        else -> Triple(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.outline
        )
    }

    ElderCard(
        containerColor = MaterialTheme.colorScheme.surface,
        borderColor = borderColor,
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ElderIconBadge(
                icon = icon,
                contentDescription = null,
                tint = iconTint,
                containerColor = iconBg,
                size = 38.dp
            )
            ElderStatusPill(text = statusLabel, tone = tone)
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = valueText,
            style = MaterialTheme.typography.headlineSmall,
            color = if (severity == "URGENT") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun VitalHistoryRow(
    reading: VitalReadingEntity,
    onDelete: () -> Unit
) {
    val dateStr = SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault()).format(Date(reading.timestamp))
    val valueText = when (reading.type) {
        "BLOOD_PRESSURE" -> "${reading.systolicMmHg}/${reading.diastolicMmHg} mmHg"
        "HEART_RATE" -> "${reading.heartRateBpm} bpm"
        "SPO2" -> "${reading.spo2Percent}% SpO2"
        else -> reading.type
    }
    val (tint, bg, tone) = when (reading.severity) {
        "URGENT" -> Triple(MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.errorContainer, StatusTone.URGENT)
        "WATCH" -> Triple(MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.tertiaryContainer, StatusTone.CAUTION)
        else -> Triple(MaterialTheme.colorScheme.secondary, MaterialTheme.colorScheme.secondaryContainer, StatusTone.NORMAL)
    }

    ElderCard(contentPadding = PaddingValues(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ElderIconBadge(
                icon = Icons.Default.Favorite,
                contentDescription = null,
                tint = tint,
                containerColor = bg
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = valueText,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    ElderStatusPill(text = reading.severity, tone = tone)
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "$dateStr • ${reading.source}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Delete reading",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun LogVitalDialog(
    onDismiss: () -> Unit,
    onSaveBp: (Int, Int) -> Unit,
    onSaveHr: (Int) -> Unit,
    onSaveSpo2: (Int) -> Unit
) {
    val context = LocalContext.current
    var mode by remember { mutableIntStateOf(0) } // 0=BP, 1=HR, 2=SpO2
    var sysInput by remember { mutableStateOf("") }
    var diaInput by remember { mutableStateOf("") }
    var hrInput by remember { mutableStateOf("") }
    var spo2Input by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log Vital Reading", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = mode == 0, onClick = { mode = 0 }, label = { Text("BP") })
                    FilterChip(selected = mode == 1, onClick = { mode = 1 }, label = { Text("Heart Rate") })
                    FilterChip(selected = mode == 2, onClick = { mode = 2 }, label = { Text("SpO2") })
                }

                when (mode) {
                    0 -> {
                        OutlinedTextField(
                            value = sysInput,
                            onValueChange = { sysInput = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Systolic (Top number, e.g. 120)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = diaInput,
                            onValueChange = { diaInput = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Diastolic (Bottom number, e.g. 80)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true
                        )
                    }
                    1 -> {
                        OutlinedTextField(
                            value = hrInput,
                            onValueChange = { hrInput = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Heart Rate (bpm, e.g. 75)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true
                        )
                    }
                    2 -> {
                        OutlinedTextField(
                            value = spo2Input,
                            onValueChange = { spo2Input = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Blood Oxygen % (e.g. 98)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                when (mode) {
                    0 -> {
                        val s = sysInput.toIntOrNull()
                        val d = diaInput.toIntOrNull()
                        if (s != null && d != null && s in 50..260 && d in 30..160) {
                            onSaveBp(s, d)
                        } else {
                            Toast.makeText(context, "Enter valid BP numbers (e.g. 120 / 80)", Toast.LENGTH_SHORT).show()
                        }
                    }
                    1 -> {
                        val hr = hrInput.toIntOrNull()
                        if (hr != null && hr in 25..240) {
                            onSaveHr(hr)
                        } else {
                            Toast.makeText(context, "Enter valid Heart Rate (25–240 bpm)", Toast.LENGTH_SHORT).show()
                        }
                    }
                    2 -> {
                        val pct = spo2Input.toIntOrNull()
                        if (pct != null && pct in 50..100) {
                            onSaveSpo2(pct)
                        } else {
                            Toast.makeText(context, "Enter valid Oxygen % (50–100)", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }) {
                Text("Save", style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", style = MaterialTheme.typography.labelLarge) }
        }
    )
}
