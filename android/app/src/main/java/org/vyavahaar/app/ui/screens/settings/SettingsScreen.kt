package org.vyavahaar.app.ui.screens.settings

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.vyavahaar.app.R
import org.vyavahaar.app.data.local.PreferencesDataStore
import org.vyavahaar.app.data.remote.ApiClient
import org.vyavahaar.app.data.repository.AuthRepository
import org.vyavahaar.app.theme.*
import org.vyavahaar.app.ui.components.VyavahaarTopBar
import java.util.Locale

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val preferences = remember { PreferencesDataStore(context) }
    val authRepo = remember { AuthRepository(ApiClient.apiService, preferences) }

    val currentLang by preferences.preferredLanguage.collectAsState(initial = "hi")
    val currentScale by preferences.fontScale.collectAsState(initial = 1.1f)
    val currentSpeed by preferences.voiceSpeed.collectAsState(initial = 0.9f)
    val currentTheme by preferences.themeMode.collectAsState(initial = "light")

    var selectedLang by remember { mutableStateOf(currentLang) }
    var fontScale by remember { mutableFloatStateOf(currentScale) }
    var voiceSpeed by remember { mutableFloatStateOf(currentSpeed) }
    var selectedTheme by remember { mutableStateOf(currentTheme) }

    LaunchedEffect(currentLang, currentScale, currentSpeed, currentTheme) {
        selectedLang = currentLang
        fontScale = currentScale
        voiceSpeed = currentSpeed
        selectedTheme = currentTheme
    }

    Scaffold(
        topBar = { VyavahaarTopBar(title = stringResource(R.string.settings_title), onBackClick = onBack) },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .padding(20.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_accessibility),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(16.dp))

            // Language Selector Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = stringResource(R.string.settings_language),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(
                            selected = selectedLang == "hi",
                            onClick = {
                                selectedLang = "hi"
                                coroutineScope.launch {
                                    preferences.saveAccessibilitySettings(selectedLang, fontScale, voiceSpeed, selectedTheme)
                                    updateAppLocale(context, selectedLang)
                                }
                            },
                            label = { Text("हिंदी (Hindi)", style = MaterialTheme.typography.labelLarge) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        FilterChip(
                            selected = selectedLang == "en",
                            onClick = {
                                selectedLang = "en"
                                coroutineScope.launch {
                                    preferences.saveAccessibilitySettings(selectedLang, fontScale, voiceSpeed, selectedTheme)
                                    updateAppLocale(context, selectedLang)
                                }
                            },
                            label = { Text("English", style = MaterialTheme.typography.labelLarge) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Font Scale Slider Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = stringResource(R.string.settings_text_size),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Slider(
                        value = fontScale,
                        onValueChange = {
                            fontScale = it
                            coroutineScope.launch {
                                preferences.saveAccessibilitySettings(selectedLang, fontScale, voiceSpeed, selectedTheme)
                            }
                        },
                        valueRange = 1.0f..1.5f,
                        steps = 2
                    )
                    Text(
                        text = stringResource(R.string.settings_text_size_preview),
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = (17 * fontScale).sp),
                        color = TerracottaPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Theme Mode Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = stringResource(R.string.settings_theme),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(
                            selected = selectedTheme == "light",
                            onClick = {
                                selectedTheme = "light"
                                coroutineScope.launch {
                                    preferences.saveAccessibilitySettings(selectedLang, fontScale, voiceSpeed, selectedTheme)
                                }
                            },
                            label = { Text(stringResource(R.string.settings_theme_light), style = MaterialTheme.typography.labelLarge) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        FilterChip(
                            selected = selectedTheme == "dark",
                            onClick = {
                                selectedTheme = "dark"
                                coroutineScope.launch {
                                    preferences.saveAccessibilitySettings(selectedLang, fontScale, voiceSpeed, selectedTheme)
                                }
                            },
                            label = { Text(stringResource(R.string.settings_theme_dark), style = MaterialTheme.typography.labelLarge) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))

            // Logout Button
            OutlinedButton(
                onClick = {
                    coroutineScope.launch {
                        authRepo.logout()
                        onLogout()
                    }
                },
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MutedTerracotta),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = EmergencyTerracotta
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.settings_logout),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Suppress("DEPRECATION")
private fun updateAppLocale(context: android.content.Context, languageCode: String) {
    val locale = Locale(languageCode)
    Locale.setDefault(locale)
    val config = Configuration()
    config.setLocale(locale)
    context.createConfigurationContext(config)
    val resources = context.resources
    val dm = resources.displayMetrics
    val conf = resources.configuration
    conf.setLocale(locale)
    resources.updateConfiguration(conf, dm)
}
