package com.veiren.elderease.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * Full-screen interactive voice mode featuring the large animated Isometric 3D Companion.
 * Designed with calm Serene Care surfaces and generous touch targets.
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
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val (statusLabel, tone) = when (avatarMode) {
                    AvatarMode.LISTENING -> "Listening..." to StatusTone.INFO
                    AvatarMode.THINKING -> "Thinking..." to StatusTone.CAUTION
                    AvatarMode.SPEAKING -> "Speaking..." to StatusTone.NORMAL
                    AvatarMode.EMERGENCY -> "Emergency Alert" to StatusTone.URGENT
                    AvatarMode.IDLE -> "Ready to Listen" to StatusTone.NEUTRAL
                }
                ElderStatusPill(text = statusLabel, tone = tone)

                ElderSecondaryButton(
                    text = "Back to Chat",
                    icon = Icons.Default.Close,
                    onClick = onClose,
                    contentColor = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            IsometricAvatarView(
                mode = avatarMode,
                audioRmsLevel = rmsLevel,
                modifier = Modifier
                    .size(230.dp)
                    .padding(4.dp)
            )

            Text(
                text = when (avatarMode) {
                    AvatarMode.LISTENING -> "Speak clearly in English, Cebuano, or Taglish."
                    AvatarMode.THINKING -> "Checking your ElderEase notes and care guides..."
                    AvatarMode.SPEAKING -> "ElderEase is speaking..."
                    AvatarMode.EMERGENCY -> "Safety alert detected."
                    AvatarMode.IDLE -> "Tap Speak below whenever you are ready."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!spokenTranscript.isNullOrBlank()) {
                    ElderCard(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        borderColor = MaterialTheme.colorScheme.outline,
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        Text(
                            text = "You said",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = spokenTranscript,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (!replyText.isNullOrBlank()) {
                    ElderCard(
                        containerColor = if (isEmergency) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        borderColor = if (isEmergency) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.outline
                        },
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        Text(
                            text = if (isEmergency) "Safety Guidance" else "ElderEase",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isEmergency) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                        Spacer(modifier = Modifier.height(4.dp))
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

                if (isEmergency) {
                    ElderPrimaryButton(
                        text = "Call Emergency SOS",
                        icon = Icons.Default.Phone,
                        onClick = onTriggerSos,
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ElderPrimaryButton(
                    text = if (isListening) "Stop" else "Speak",
                    icon = if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                    onClick = onToggleListen,
                    containerColor = if (isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    contentColor = if (isListening) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .weight(1f)
                        .height(58.dp)
                )

                if (!replyText.isNullOrBlank()) {
                    ElderSecondaryButton(
                        text = "Listen",
                        icon = Icons.AutoMirrored.Filled.VolumeUp,
                        onClick = onReadAgain,
                        modifier = Modifier.height(58.dp)
                    )
                }
            }
        }
    }
}
