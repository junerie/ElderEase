package com.veiren.elderease

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.veiren.elderease.data.AppLanguage
import com.veiren.elderease.data.UserPreferencesRepository
import com.veiren.elderease.ui.theme.ElderEaseAppTheme
import com.veiren.elderease.ui.theme.LocalAppLanguage
import com.veiren.elderease.ui.theme.tr
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** App entry point: asks for the user's name and language the first time, then opens the main screen. */
class AliasSetupActivity : ComponentActivity() {
    private lateinit var repository: UserPreferencesRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        repository = UserPreferencesRepository(applicationContext)

        lifecycleScope.launch {
            val done = repository.isFirstTimeSetupCompleted().first() || !repository.getUserAlias().first().isNullOrBlank()
            if (done) {
                openMain()
                return@launch
            }
            setContent {
                ElderEaseAppTheme {
                    AliasSetupScreen(
                        onLanguage = { language -> lifecycleScope.launch { repository.setLanguage(language) } },
                        onContinue = { alias ->
                            lifecycleScope.launch {
                                repository.saveUserAlias(alias)
                                repository.setFirstTimeSetupCompleted()
                                openMain()
                            }
                        }
                    )
                }
            }
        }
    }

    private fun openMain() {
        startActivity(Intent(this, ElderEaseMainActivity::class.java))
        finish()
    }
}

@Composable
fun AliasSetupScreen(onLanguage: (AppLanguage) -> Unit, onContinue: (String) -> Unit) {
    var alias by remember { mutableStateOf("") }
    val language = LocalAppLanguage.current

    Scaffold { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                tr("Welcome to ElderEase!", "Maligayang pagdating sa ElderEase!"),
                fontSize = 30.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
            Text(tr("Choose your language", "Piliin ang iyong wika"), fontSize = 20.sp)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AppLanguage.entries.forEach { option ->
                    val selected = option == language
                    if (selected) {
                        Button(onClick = { onLanguage(option) }, modifier = Modifier.heightIn(min = 56.dp)) { Text(option.displayName, fontSize = 18.sp) }
                    } else {
                        OutlinedButton(onClick = { onLanguage(option) }, modifier = Modifier.heightIn(min = 56.dp)) { Text(option.displayName, fontSize = 18.sp) }
                    }
                }
            }
            Spacer(Modifier.height(32.dp))
            Text(
                tr("What should I call you?", "Ano ang itatawag ko sa iyo?"),
                fontSize = 22.sp, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = alias,
                onValueChange = { alias = it },
                label = { Text(tr("Your name (e.g. Lola Nena)", "Ang pangalan mo (hal. Lola Nena)")) },
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(fontSize = 22.sp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(32.dp))
            Button(
                onClick = { onContinue(alias.trim()) },
                enabled = alias.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(64.dp)
            ) { Text(tr("Continue", "Magpatuloy"), fontSize = 22.sp) }
        }
    }
}
