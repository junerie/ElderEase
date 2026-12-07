package com.veiren.elderease

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veiren.elderease.data.Mood
import com.veiren.elderease.data.WellBeingRepository
import com.veiren.elderease.data.WellBeingResponse
import com.veiren.elderease.ui.theme.ElderEaseAppTheme
import com.veiren.elderease.ui.theme.LocalAppLanguage
import com.veiren.elderease.ui.theme.tr
import java.text.SimpleDateFormat

class MoodHistoryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = WellBeingRepository(applicationContext)
        setContent {
            ElderEaseAppTheme { MoodHistoryScreen(repository, onBack = { finish() }) }
        }
    }
}

private const val DAYS_SHOWN = 14

/**
 * Last two weeks of check-ins, newest first. Each row is a bar whose length is the mood
 * (1 = Bad … 5 = Great) with the label written out, so it reads without relying on colour.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoodHistoryScreen(repository: WellBeingRepository, onBack: () -> Unit) {
    val history by repository.getHistory().collectAsState(initial = emptyList())
    val language = LocalAppLanguage.current
    val recent = history.takeLast(DAYS_SHOWN).reversed()
    val dateFormat = remember(language) { SimpleDateFormat("EEE, MMM d", language.locale) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("My mood history", "Kasaysayan ng pakiramdam"), fontWeight = FontWeight.Bold, fontSize = 24.sp) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Back", "Bumalik")) }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (recent.isEmpty()) {
                item {
                    Text(
                        tr("No check-ins yet. Tap \"How are you feeling?\" on the main screen.",
                            "Wala pang naitala. Pindutin ang \"Kumusta ang pakiramdam mo?\" sa main screen."),
                        fontSize = 20.sp
                    )
                }
            } else {
                item { SummaryCard(recent) }
                items(recent, key = { it.id }) { entry ->
                    MoodRow(dateFormat.format(entry.date), entry)
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(recent: List<WellBeingResponse>) {
    val language = LocalAppLanguage.current
    val average = recent.map { it.mood.score }.average()
    val typical = Mood.entries.minBy { kotlin.math.abs(it.score - average) }
    val lowDays = recent.count { it.mood.score <= 2 }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(tr("Last ${recent.size} check-ins", "Huling ${recent.size} na tala"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(tr("Mostly: ", "Kadalasan: ") + typical.label(language), fontSize = 20.sp)
            if (lowDays >= 3) {
                Spacer(Modifier.height(6.dp))
                Text(
                    tr("You've had $lowDays hard days. Consider talking to your family or doctor.",
                        "May $lowDays araw na mabigat ang pakiramdam mo. Makabubuting kausapin ang pamilya o doktor."),
                    fontSize = 18.sp, color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun MoodRow(date: String, entry: WellBeingResponse) {
    val language = LocalAppLanguage.current
    val label = entry.mood.label(language)
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "$date: $label" },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(date, fontSize = 17.sp, modifier = Modifier.width(110.dp))
        Box(Modifier.weight(1f).height(32.dp)) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(entry.mood.score / 5f)
                    .clip(RoundedCornerShape(topEnd = 6.dp, bottomEnd = 6.dp))
                    .background(Color(entry.mood.color))
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(label, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(120.dp))
    }
}
