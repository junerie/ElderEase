package com.veiren.elderease.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * Full-screen interactive voice mode featuring the large animated Isometric 3D Companion.
 * Appears when the user taps the compact Speak button next to the chatbox.
 */
@Composable
fun VoiceCompanionOverlay(
    avatarMode: AvatarMode,
    rmsLevel: Float,
    spokenTranscript: String?,
    replyText: String?,
    isEmergency: Boolean,
    isListening: Boolean,
    onToggleListen: () -> Unit,
    onReadAgain: () -> Unit,
    onTriggerSos: () -> Unit,
    onClose: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top status & Close button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val statusLabel = when (avatarMode) {
                    AvatarMode.LISTENING -> "Listening..."
                    AvatarMode.THINKING -> "Thinking..."
                    AvatarMode.SPEAKING -> "Speaking..."
                    AvatarMode.EMERGENCY -> "Emergency Alert"
                    AvatarMode.IDLE -> "Ready to Listen"
                }
                val badgeColor = when (avatarMode) {
                    AvatarMode.EMERGENCY -> MaterialTheme.colorScheme.errorContainer
                    AvatarMode.LISTENING -> MaterialTheme.colorScheme.secondaryContainer
                    else -> MaterialTheme.colorScheme.primaryContainer
                }
                Surface(
                    color = badgeColor,
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }

                OutlinedButton(
                    onClick = onClose,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Icon(imageVector = Icons.Default.Close, contentDescription = "Close Voice View")
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Back to Chat", style = MaterialTheme.typography.labelMedium)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Hero Animated Isometric Companion
            IsometricAvatarView(
                mode = avatarMode,
                audioRmsLevel = rmsLevel,
                modifier = Modifier
                    .size(250.dp)
                    .padding(4.dp)
            )

            Text(
                text = when (avatarMode) {
                    AvatarMode.LISTENING -> "Speak clearly in English, Cebuano, or Taglish..."
                    AvatarMode.THINKING -> "Checking your ElderEase notes & care guides..."
                    AvatarMode.SPEAKING -> "ElderEase is speaking..."
                    AvatarMode.EMERGENCY -> "Safety alert detected!"
                    AvatarMode.IDLE -> "Tap Speak below whenever you are ready."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            // Transcript & Reply Cards
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!spokenTranscript.isNullOrBlank()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "You said",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = spokenTranscript,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                if (!replyText.isNullOrBlank()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isEmergency) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                        ),
                        border = BorderStroke(
                            1.5.dp,
                            if (isEmergency) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = replyText,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isEmergency) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                    }
                }

                if (isEmergency) {
                    Button(
                        onClick = onTriggerSos,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 60.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Phone, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("CALL EMERGENCY SOS", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Bottom Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onToggleListen,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        contentColor = if (isListening) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 62.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isListening) "Stop" else "Speak",
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                if (!replyText.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = onReadAgain,
                        modifier = Modifier.defaultMinSize(minHeight = 62.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(imageVector = Icons.Default.VolumeUp, contentDescription = "Listen again")
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Listen", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
