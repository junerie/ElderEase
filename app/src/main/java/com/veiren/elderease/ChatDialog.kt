package com.veiren.elderease

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veiren.elderease.ai.AssistantClient
import com.veiren.elderease.ai.ChatTurn
import com.veiren.elderease.ai.VoiceCommand
import com.veiren.elderease.ai.VoiceCommandParser
import com.veiren.elderease.ui.theme.LocalAppLanguage
import com.veiren.elderease.ui.theme.tr
import kotlinx.coroutines.launch

/**
 * Typed conversation with the assistant. Commands such as "tulong" or "nainom ko na"
 * are handed to [onCommand]; everything else is answered by the AI (or the offline replies).
 */
@Composable
fun ChatDialog(
    assistant: AssistantClient,
    alias: String?,
    onSpeak: (String) -> Unit,
    onCommand: (VoiceCommand) -> Unit,
    onDismiss: () -> Unit,
) {
    val welcome = tr(
        "Hello! Type your question or how you're feeling, and I'll answer.",
        "Kumusta! I-type ang tanong mo o ang nararamdaman mo, at sasagot ako."
    )
    val messages = remember { mutableStateListOf(ChatTurn(welcome, fromUser = false)) }
    var input by remember { mutableStateOf("") }
    var isProcessing by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val language = LocalAppLanguage.current

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.size - 1)
    }

    fun send() {
        val text = input.trim()
        if (text.isEmpty() || isProcessing) return
        input = ""
        messages += ChatTurn(text, fromUser = true)
        val command = VoiceCommandParser.parse(text)
        if (command !is VoiceCommand.Chat) {
            onCommand(command)
            return
        }
        isProcessing = true
        scope.launch {
            // Skip the local welcome line: the conversation sent to the AI starts with the user.
            val reply = assistant.reply(messages.drop(1), alias, language)
            messages += ChatTurn(reply.text, fromUser = false)
            isProcessing = false
            onSpeak(reply.text)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Chat with Assistant", "Makipag-chat sa Assistant"), fontWeight = FontWeight.Bold, fontSize = 22.sp) },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(min = 300.dp, max = 520.dp)) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(messages) { ChatBubble(it) }
                    if (isProcessing) {
                        item { Text(tr("Thinking…", "Nag-iisip…"), fontSize = 18.sp, color = MaterialTheme.colorScheme.primary) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text(tr("Type here…", "Mag-type dito…"), fontSize = 18.sp) },
                        textStyle = LocalTextStyle.current.copy(fontSize = 18.sp),
                        enabled = !isProcessing,
                        shape = RoundedCornerShape(24.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    FilledIconButton(
                        onClick = { send() },
                        enabled = input.isNotBlank() && !isProcessing,
                        modifier = Modifier.size(56.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = tr("Send", "Ipadala"))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(tr("Close", "Isara"), fontSize = 18.sp) }
        }
    )
}

@Composable
private fun ChatBubble(turn: ChatTurn) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (turn.fromUser) Alignment.End else Alignment.Start) {
        Card(
            modifier = Modifier.widthIn(max = 300.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (turn.fromUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (turn.fromUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(turn.text, modifier = Modifier.padding(12.dp), fontSize = 18.sp)
        }
    }
}
