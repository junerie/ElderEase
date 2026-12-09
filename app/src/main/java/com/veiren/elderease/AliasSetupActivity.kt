package com.veiren.elderease

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.veiren.elderease.ui.components.AvatarMode
import com.veiren.elderease.ui.components.ElderCard
import com.veiren.elderease.ui.components.ElderPrimaryButton
import com.veiren.elderease.ui.components.IsometricAvatarView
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
            IsometricAvatarView(
                mode = AvatarMode.IDLE,
                modifier = Modifier.size(144.dp)
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Welcome to ElderEase",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Please tell us your name or preferred nickname so we can greet you warmly.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(24.dp))

            ElderCard(contentPadding = PaddingValues(18.dp)) {
                OutlinedTextField(
                    value = alias,
                    onValueChange = {
                        alias = it
                        isError = false
                    },
                    label = { Text("Your Name / Alias") },
                    isError = isError,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                if (isError) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Please enter your name to continue",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                ElderPrimaryButton(
                    text = "Continue",
                    onClick = {
                        if (alias.isNotBlank()) {
                            onAliasSaved(alias.trim(), scope)
                        } else {
                            isError = true
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                )
            }
        }
    }
}
