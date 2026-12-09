package com.veiren.elderease

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.veiren.elderease.data.UserSettingsSnapshot
import com.veiren.elderease.ui.components.AvatarMode
import com.veiren.elderease.ui.components.ElderCard
import com.veiren.elderease.ui.components.ElderStatusPill
import com.veiren.elderease.ui.components.ElderTopBar
import com.veiren.elderease.ui.components.IsometricAvatarView
import com.veiren.elderease.ui.components.StatusTone
import com.veiren.elderease.ui.theme.ElderEaseTheme

class AboutActivity : ComponentActivity() {
    private val container: AppContainer
        get() = (application as ElderEaseApplication).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by container.userPreferencesRepository.observeSettings()
                .collectAsStateWithLifecycle(initialValue = UserSettingsSnapshot())

            ElderEaseTheme(largeText = settings.isLargeTextEnabled) {
                AboutScreen(onBack = { finish() })
            }
        }
    }
}

@Composable
fun AboutScreen(onBack: () -> Unit) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            ElderTopBar(
                title = "About ElderEase",
                onNavigationClick = onBack
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 18.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            IsometricAvatarView(
                mode = AvatarMode.IDLE,
                modifier = Modifier.size(128.dp)
            )

            Text(
                text = "ElderEase",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center
            )

            ElderStatusPill(
                text = "Version 2.5 • Hands-Free Voice & 1-Tap Offline AI",
                tone = StatusTone.INFO
            )

            ElderCard(contentPadding = PaddingValues(18.dp)) {
                Text(
                    text = "ElderEase is a privacy-first digital companion designed for seniors living independently. " +
                        "It combines an on-device Hybrid RAG knowledge engine (Room + FTS4 + semantic embeddings), optional " +
                        "local MediaPipe Gemma AI inference, smartwatch & BLE vital monitoring, fall detection, and an animated 3D voice companion — supporting English, Cebuano, and Taglish.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            ElderCard(contentPadding = PaddingValues(18.dp)) {
                Text(
                    text = "Key Capabilities",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "• Hands-free \"Hey Ease\" / \"Hello Ease\" wake word (even when sleeping)\n" +
                        "• Voice commands for YouTube Music, apps, flashlight, alarms & SOS\n" +
                        "• 1-tap direct in-app offline AI model download (no browser or login)\n" +
                        "• Smartwatch (Health Connect) & Bluetooth BLE vital monitoring\n" +
                        "• 30-second Auto-Speak emergency check-in with Caregiver GPS SMS\n" +
                        "• Phone Fall Detection & Nightly 8 PM Caregiver SMS digest\n" +
                        "• 100% on-device Hybrid RAG in English, Cebuano & Taglish",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 6.dp, bottom = 16.dp)
            ) {
                Text(
                    text = "Author",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Junerie N. Vicoy",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }
    }
}
