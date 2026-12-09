package com.veiren.elderease

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.veiren.elderease.data.Mood

@Composable
fun WellBeingDialog(
    onDismiss: () -> Unit,
    onSubmit: (Mood, String) -> Unit
) {
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Daily Well-Being Check",
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "How are you feeling today?",
                    style = MaterialTheme.typography.bodyLarge
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Optional note (e.g. slept well, felt dizzy)") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 2
                )

                MoodButton(
                    mood = Mood.GREAT,
                    color = Color(0xFF1B5E20),
                    textColor = Color.White,
                    onClick = { onSubmit(Mood.GREAT, notes.trim()) }
                )
                MoodButton(
                    mood = Mood.GOOD,
                    color = Color(0xFF2E7D32),
                    textColor = Color.White,
                    onClick = { onSubmit(Mood.GOOD, notes.trim()) }
                )
                MoodButton(
                    mood = Mood.OKAY,
                    color = Color(0xFFD97706),
                    textColor = Color.White,
                    onClick = { onSubmit(Mood.OKAY, notes.trim()) }
                )
                MoodButton(
                    mood = Mood.NOT_GOOD,
                    color = Color(0xFFC2410C),
                    textColor = Color.White,
                    onClick = { onSubmit(Mood.NOT_GOOD, notes.trim()) }
                )
                MoodButton(
                    mood = Mood.BAD,
                    color = Color(0xFFB71C1C),
                    textColor = Color.White,
                    onClick = { onSubmit(Mood.BAD, notes.trim()) }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", style = MaterialTheme.typography.labelLarge)
            }
        }
    )
}

@Composable
fun MoodButton(
    mood: Mood,
    color: Color,
    textColor: Color,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color),
        shape = RoundedCornerShape(12.dp)
    ) {
        Text(
            text = mood.displayName,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = textColor
        )
    }
}
