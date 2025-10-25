package com.veiren.elderease

import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDialog(
    onDismiss: () -> Unit,
    onVoiceAssistantActivate: () -> Unit
) {
    var messages by remember { 
        mutableStateOf<List<ChatMessage>>(listOf(
            ChatMessage(
                text = "Hello! I'm your ElderEase assistant. You can type your questions here or activate voice mode.",
                isUser = false
            )
        )) 
    }
    var textFieldValue by remember { mutableStateOf(TextFieldValue("")) }
    var isProcessing by remember { mutableStateOf(false) }
    val lazyListState = rememberLazyListState()
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Chat with Assistant",
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp
                )
                IconButton(onClick = onVoiceAssistantActivate) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Activate Voice Assistant",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(500.dp)
            ) {
                // Chat messages display
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFEFEFEF))
                ) {
                    LazyColumn(
                        state = lazyListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(messages) { message ->
                            ChatMessageItem(message = message)
                        }
                    }
                }
                
                Spacer(modifier = Modifier.height(8.dp))
                
                // Input area
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = textFieldValue,
                        onValueChange = { textFieldValue = it },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp),
                        placeholder = { Text("Type your message...") },
                        enabled = !isProcessing,
                        shape = RoundedCornerShape(24.dp)
                    )
                    
                    Spacer(modifier = Modifier.width(8.dp))
                    
                    IconButton(
                        onClick = {
                            if (textFieldValue.text.isNotBlank() && !isProcessing) {
                                // Add user message
                                val userMessage = ChatMessage(
                                    text = textFieldValue.text,
                                    isUser = true
                                )
                                messages = messages + userMessage
                                
                                // Process with simple response
                                processChatMessage(textFieldValue.text)
                                
                                isProcessing = true
                                textFieldValue = TextFieldValue("")
                            }
                        },
                        enabled = textFieldValue.text.isNotBlank() && !isProcessing
                    ) {
                        Icon(
                            imageVector = Icons.Default.Send,
                            contentDescription = "Send message",
                            tint = if (textFieldValue.text.isNotBlank() && !isProcessing) 
                                MaterialTheme.colorScheme.primary else Color.Gray
                        )
                    }
                }
                
                if (isProcessing) {
                    Text(
                        text = "Processing your request...",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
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
fun ChatMessageItem(message: ChatMessage) {
    val alignment = if (message.isUser) Alignment.End else Alignment.Start
    val backgroundColor = if (message.isUser) MaterialTheme.colorScheme.primary else Color(0xFFE0E0E0)
    val textColor = if (message.isUser) Color.White else Color.Black

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment
    ) {
        Card(
            modifier = Modifier
                .padding(horizontal = 4.dp, vertical = 2.dp)
                .widthIn(max = 280.dp),
            colors = CardDefaults.cardColors(containerColor = backgroundColor),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(
                text = message.text,
                modifier = Modifier.padding(12.dp),
                color = textColor,
                fontSize = 16.sp
            )
        }

        // Show timestamp for user messages
        if (message.isUser) {
            Text(
                text = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
                    .format(java.util.Date(message.timestamp)),
                modifier = Modifier.padding(end = 8.dp),
                fontSize = 10.sp,
                color = Color.Gray
            )
        }
    }
}

// Add data class for chat messages
data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val isUser: Boolean,
    val timestamp: Long = System.currentTimeMillis()
)

// Function to process chat messages with simple responses
private fun processChatMessage(message: String) {
    // In a real implementation, you would process the message and generate a response
    // For now, we'll just log the message
    Log.d("ChatDialog", "Processing message: $message")
    
    // Simulate processing delay
    CoroutineScope(Dispatchers.Main).launch {
        delay(1000) // Simulate network delay
        // In a real app, you would add the assistant's response here
    }
}