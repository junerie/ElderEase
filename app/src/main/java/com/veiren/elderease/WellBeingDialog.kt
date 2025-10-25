package com.veiren.elderease

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veiren.elderease.data.Mood

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WellBeingDialog(
    onDismiss: () -> Unit,
    onSubmit: (Mood) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Daily Well-being Check",
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "How are you feeling today?",
                    fontSize = 18.sp,
                    modifier = Modifier.padding(bottom = 24.dp)
                )
                
                // Mood selection buttons
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MoodButton(
                        mood = Mood.GREAT,
                        color = Color(0xFF4CAF50), // Green
                        textColor = Color.White,
                        onClick = { onSubmit(Mood.GREAT) }
                    )
                    
                    MoodButton(
                        mood = Mood.GOOD,
                        color = Color(0xFF8BC34A), // Light Green
                        textColor = Color.White,
                        onClick = { onSubmit(Mood.GOOD) }
                    )
                    
                    MoodButton(
                        mood = Mood.OKAY,
                        color = Color(0xFFFFC107), // Amber
                        textColor = Color.Black,
                        onClick = { onSubmit(Mood.OKAY) }
                    )
                    
                    MoodButton(
                        mood = Mood.NOT_GOOD,
                        color = Color(0xFFF44336), // Red
                        textColor = Color.White,
                        onClick = { onSubmit(Mood.NOT_GOOD) }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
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
            .height(60.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color),
        shape = RoundedCornerShape(12.dp)
    ) {
        Text(
            text = mood.displayName,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = textColor
        )
    }
}