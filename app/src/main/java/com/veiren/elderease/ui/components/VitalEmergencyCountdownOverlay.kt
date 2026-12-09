package com.veiren.elderease.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * Full-screen 30-second Auto-Speak Countdown check-in shown when blood pressure,
 * heart rate, oxygen, or fall sensors detect an urgent safety threshold.
 */
@Composable
fun VitalEmergencyCountdownOverlay(
    headline: String,
    readingDisplay: String,
    advice: String,
    countdownSeconds: Int,
    onCancelOkay: () -> Unit,
    onEscalateNow: () -> Unit
) {
    var secondsLeft by remember(headline, readingDisplay) {
        mutableIntStateOf(countdownSeconds.coerceAtLeast(5))
    }
    var escalated by remember(headline, readingDisplay) { mutableStateOf(false) }

    LaunchedEffect(headline, readingDisplay) {
        while (secondsLeft > 0 && !escalated) {
            delay(1000L)
            secondsLeft -= 1
        }
        if (!escalated) {
            escalated = true
            onEscalateNow()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.errorContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                ElderStatusPill(
                    text = if (escalated) "ALERTING CAREGIVER..." else "URGENT HEALTH CHECK • ${secondsLeft}s",
                    tone = StatusTone.URGENT
                )

                Spacer(modifier = Modifier.height(16.dp))

                IsometricAvatarView(
                    mode = AvatarMode.EMERGENCY,
                    modifier = Modifier.size(180.dp)
                )

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = readingDisplay,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = headline,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(16.dp))

                ElderCard(
                    containerColor = MaterialTheme.colorScheme.surface,
                    borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.65f),
                    contentPadding = PaddingValues(18.dp)
                ) {
                    Text(
                        text = advice,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (escalated) {
                        "Sending SOS alert to your caregiver now..."
                    } else {
                        "Automatic caregiver SOS & call in $secondsLeft seconds if no response."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                ElderPrimaryButton(
                    text = "I'm Okay — Cancel Alert",
                    icon = Icons.Default.CheckCircle,
                    onClick = {
                        escalated = true
                        onCancelOkay()
                    },
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                )

                ElderPrimaryButton(
                    text = "Call Caregiver Now",
                    icon = Icons.Default.Phone,
                    onClick = {
                        if (!escalated) {
                            escalated = true
                        }
                        onEscalateNow()
                    },
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                )
            }
        }
    }
}
