package com.veiren.elderease

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veiren.elderease.data.Mood
import com.veiren.elderease.ui.theme.LocalAppLanguage
import com.veiren.elderease.ui.theme.tr

@Composable
fun WellBeingDialog(onDismiss: () -> Unit, onSubmit: (Mood) -> Unit) {
    val language = LocalAppLanguage.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                tr("How are you feeling today?", "Kumusta ang pakiramdam mo ngayon?"),
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Mood.entries.forEach { mood ->
                    Button(
                        onClick = { onSubmit(mood) },
                        modifier = Modifier.fillMaxWidth().height(64.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(mood.color), contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(mood.label(language), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(tr("Cancel", "Kanselahin"), fontSize = 18.sp) }
        }
    )
}
