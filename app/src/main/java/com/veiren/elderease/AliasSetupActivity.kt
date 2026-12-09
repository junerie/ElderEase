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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.veiren.elderease.ui.theme.ElderEaseTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

class AliasSetupActivity : ComponentActivity() {
    private val container: AppContainer
        get() = (application as ElderEaseApplication).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        checkExistingAlias()

        setContent {
            ElderEaseTheme {
                AliasSetupScreen(
                    onAliasSaved = { alias, scope ->
                        scope.launch {
                            container.userPreferencesRepository.saveUserAlias(alias)
                            container.userPreferencesRepository.setFirstTimeSetupCompleted()
                            container.ragIngestionManager.syncUserProfile()
                            startActivity(Intent(this@AliasSetupActivity, ElderEaseMainActivity::class.java))
                            finish()
                        }
                    }
                )
            }
        }
    }

    private fun checkExistingAlias() {
        lifecycleScope.launch {
            val isCompleted = container.userPreferencesRepository.isFirstTimeSetupCompletedOnce()
            val alias = container.userPreferencesRepository.getUserAliasOnce()
            if (isCompleted || !alias.isNullOrBlank()) {
                if (!isCompleted) {
                    container.userPreferencesRepository.setFirstTimeSetupCompleted()
                }
                startActivity(Intent(this@AliasSetupActivity, ElderEaseMainActivity::class.java))
                finish()
            }
        }
    }
}

@Composable
fun AliasSetupScreen(onAliasSaved: (String, CoroutineScope) -> Unit) {
    var alias by remember { mutableStateOf("") }
    var isError by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "Welcome to ElderEase!",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 16.dp)
            )

            Text(
                text = "To personalize your experience, please tell us what we should call you:",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 28.dp)
            )

            OutlinedTextField(
                value = alias,
                onValueChange = {
                    alias = it
                    isError = false
                },
                label = { Text("Your Name / Alias") },
                isError = isError,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                singleLine = true
            )

            if (isError) {
                Text(
                    text = "Please enter a name",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = {
                    if (alias.isNotBlank()) {
                        onAliasSaved(alias.trim(), scope)
                    } else {
                        isError = true
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
            ) {
                Text(text = "Continue", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
