package com.veiren.elderease

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veiren.elderease.ai.AssistantClient
import com.veiren.elderease.ui.theme.ElderEaseAppTheme
import com.veiren.elderease.ui.theme.tr

class AboutActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ElderEaseAppTheme { AboutScreen(onBack = { finish() }) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("About ElderEase", "Tungkol sa ElderEase"), fontWeight = FontWeight.Bold, fontSize = 24.sp) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Back", "Bumalik")) }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("ElderEase", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text(tr("Version", "Bersyon") + " ${BuildConfig.VERSION_NAME}", fontSize = 18.sp)
            Text(
                tr(
                    "ElderEase is a friendly assistant for seniors who live independently. It helps with medicine reminders, daily check-ins, and getting help quickly in an emergency.",
                    "Ang ElderEase ay isang magiliw na katulong para sa mga nakatatandang mag-isang namumuhay. Tumutulong ito sa paalala sa gamot, araw-araw na kumustahan, at mabilis na paghingi ng tulong kapag may emergency."
                ),
                fontSize = 19.sp,
                textAlign = TextAlign.Center
            )
            Text(tr("Features", "Mga Tampok"), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(
                tr(
                    "• Talk or type in English or Filipino\n• AI assistant powered by Claude (with offline replies)\n• Medicine reminders with \"I took it\" button\n• Family is texted if a dose is missed\n• SOS calls and texts your family with your location\n• Mood history\n• Large text and high-contrast modes",
                    "• Magsalita o mag-type sa English o Filipino\n• AI assistant na pinapagana ng Claude (may offline na sagot)\n• Paalala sa gamot na may \"Nainom ko na\" button\n• Ite-text ang pamilya kapag hindi nainom ang gamot\n• Tatawagan at ite-text ng SOS ang pamilya kasama ang lokasyon\n• Kasaysayan ng pakiramdam\n• Malaking text at high contrast"
                ),
                fontSize = 18.sp,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                if (AssistantClient().isOnlineConfigured) tr("AI assistant: online", "AI assistant: online")
                else tr("AI assistant: offline replies only", "AI assistant: offline na sagot lamang"),
                fontSize = 17.sp
            )
            Text(
                tr("ElderEase does not replace a doctor or emergency services. In immediate danger, call 911.",
                    "Hindi kapalit ng doktor o emergency services ang ElderEase. Kung may agarang panganib, tumawag sa 911."),
                fontSize = 17.sp,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.error
            )
            Spacer(Modifier.height(8.dp))
            Text(tr("Author", "May-akda"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("Junerie N. Vicoy", fontSize = 18.sp)
        }
    }
}
