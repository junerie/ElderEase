package com.veiren.elderease

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsDialog(
    onDismiss: () -> Unit
) {
    var isVoiceActivationEnabled by remember { mutableStateOf(true) }
    var isVibrationEnabled by remember { mutableStateOf(true) }
    var isNotificationsEnabled by remember { mutableStateOf(true) }
    var voiceSpeed by remember { mutableIntStateOf(5) } // 1-10 scale
    var voicePitch by remember { mutableIntStateOf(5) } // 1-10 scale

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Settings",
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                modifier = Modifier.fillMaxWidth(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Voice Activation
                SettingItem(
                    icon = Icons.Default.Mic,
                    title = "Voice Activation",
                    description = "Enable voice commands with 'Hey ElderEase'"
                ) {
                    Switch(
                        checked = isVoiceActivationEnabled,
                        onCheckedChange = { isVoiceActivationEnabled = it }
                    )
                }
                
                // Vibration Feedback
                SettingItem(
                    icon = Icons.Default.Vibration,
                    title = "Vibration Feedback",
                    description = "Haptic feedback for interactions"
                ) {
                    Switch(
                        checked = isVibrationEnabled,
                        onCheckedChange = { isVibrationEnabled = it }
                    )
                }
                
                // Notifications
                SettingItem(
                    icon = Icons.Default.Notifications,
                    title = "Notifications",
                    description = "Enable app notifications"
                ) {
                    Switch(
                        checked = isNotificationsEnabled,
                        onCheckedChange = { isNotificationsEnabled = it }
                    )
                }
                
                // Voice Speed
                SettingItem(
                    icon = Icons.Default.Speed,
                    title = "Voice Speed",
                    description = "Adjust how fast the assistant speaks"
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Slider(
                            value = voiceSpeed.toFloat(),
                            onValueChange = { voiceSpeed = it.toInt() },
                            valueRange = 1f..10f,
                            steps = 8,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "$voiceSpeed",
                            modifier = Modifier.width(30.dp),
                            fontSize = 14.sp
                        )
                    }
                }
                
                // Voice Pitch
                SettingItem(
                    icon = Icons.Default.RecordVoiceOver,
                    title = "Voice Pitch",
                    description = "Adjust the pitch of the assistant's voice"
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Slider(
                            value = voicePitch.toFloat(),
                            onValueChange = { voicePitch = it.toInt() },
                            valueRange = 1f..10f,
                            steps = 8,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "$voicePitch",
                            modifier = Modifier.width(30.dp),
                            fontSize = 14.sp
                        )
                    }
                }
                
                // Emergency Contact
                SettingItem(
                    icon = Icons.Default.ContactPhone,
                    title = "Emergency Contact",
                    description = "Set your primary emergency contact"
                ) {
                    Button(
                        onClick = { /* TODO: Implement emergency contact setting */ },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Text("Set Contact")
                    }
                }
                
                // About
                SettingItem(
                    icon = Icons.Default.Info,
                    title = "About ElderEase",
                    description = "Learn more about the app"
                ) {
                    Button(
                        onClick = { /* TODO: Implement about screen */ },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Text("View")
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
fun SettingItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
            
            Spacer(modifier = Modifier.width(16.dp))
            
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = description,
                    fontSize = 14.sp,
                    color = androidx.compose.ui.graphics.Color.Gray
                )
            }
            
            Spacer(modifier = Modifier.width(16.dp))
            
            content()
        }
    }
}