package com.veiren.elderease

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.veiren.elderease.data.UserPreferencesRepository
import com.veiren.elderease.ui.theme.ElderEaseTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
class AliasSetupActivity : ComponentActivity() {
    private lateinit var userPreferencesRepository: UserPreferencesRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        userPreferencesRepository = UserPreferencesRepository(this)
        
        // Check if alias already exists
        checkExistingAlias()

        setContent {
            ElderEaseTheme {
                AliasSetupScreen(
                    onAliasSaved = { alias, scope ->
                        // Save the alias and mark setup as completed
                        scope.launch {
                            userPreferencesRepository.saveUserAlias(alias)
                            userPreferencesRepository.setFirstTimeSetupCompleted()

                            // Navigate to main activity
                            val intent = Intent(this@AliasSetupActivity, ElderEaseMainActivity::class.java)
                            startActivity(intent)
                            finish()
                        }
                    }
                )
            }
        }
    }
    
    private fun checkExistingAlias() {
        // Check if first-time setup is already completed or alias exists
        kotlinx.coroutines.CoroutineScope(kotlin.coroutines.Dispatchers.Main).launch {
            userPreferencesRepository.isFirstTimeSetupCompleted().collect { isCompleted ->
                if (isCompleted == true) {
                    // Setup already completed, go to main activity
                    val intent = Intent(this@AliasSetupActivity, ElderEaseMainActivity::class.java)
                    startActivity(intent)
                    finish()
                } else {
                    // Check if alias already exists
                    userPreferencesRepository.getUserAlias().collect { alias ->
                        if (!alias.isNullOrEmpty()) {
                            // Alias exists but setup not marked as completed, mark it now
                            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                                userPreferencesRepository.setFirstTimeSetupCompleted()
                            }
                            
                            // Navigate to main activity
                            val intent = Intent(this@AliasSetupActivity, ElderEaseMainActivity::class.java)
                            startActivity(intent)
                            finish()
                        }
                    }
                }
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
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "Welcome to ElderEase!",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 16.dp)
            )

            Text(
                text = "To personalize your experience, please tell us what we should call you:",
                fontSize = 18.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 32.dp)
            )

            OutlinedTextField(
                value = alias,
                onValueChange = {
                    alias = it
                    isError = false
                },
                label = { Text("Your Name/Alias") },
                isError = isError,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            )

            if (isError) {
                Text(
                    text = "Please enter a name",
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            }

            Spacer(modifier = Modifier.height(32.dp))

            Button(
                onClick = {
                    if (alias.isNotBlank()) {
                        onAliasSaved(alias, scope)
                    } else {
                        isError = true
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
            ) {
                Text(
                    text = "Continue",
                    fontSize = 20.sp
                )
            }
        }
    }
}