package org.vyavahaar.app.ui.screens.home

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import org.vyavahaar.app.R
import org.vyavahaar.app.theme.*

@Composable
fun HomeScreen(
    onNavigateToEvents: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToTransport: () -> Unit,
    onNavigateToAppointments: () -> Unit,
    onNavigateToPrescriptions: () -> Unit,
    onNavigateToContacts: () -> Unit,
    viewModel: HomeViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // String resources for non-Composable lambdas
    val homeFindEvents = stringResource(R.string.home_find_events)
    val homeBookCab = stringResource(R.string.home_book_cab)
    val homeCallContact = stringResource(R.string.home_call_contact)
    val eventsTab = stringResource(R.string.events_tab)
    val cabAmbulance = stringResource(R.string.cab_ambulance)
    val contactsCall = stringResource(R.string.contacts_call)

    var showPermissionRationaleDialog by remember { mutableStateOf(false) }
    var sosCountdownSeconds by remember { mutableStateOf(5) }
    var sosCountdownPaused by remember { mutableStateOf(false) }

    // 5-second accidental-trigger safety countdown when SOS confirmation modal opens
    LaunchedEffect(uiState.sosState, sosCountdownPaused) {
        if (uiState.sosState == SosEmergencyState.CONFIRMING && !sosCountdownPaused) {
            sosCountdownSeconds = 5
            while (sosCountdownSeconds > 0 && uiState.sosState == SosEmergencyState.CONFIRMING && !sosCountdownPaused) {
                kotlinx.coroutines.delay(1000)
                sosCountdownSeconds -= 1
            }
            if (sosCountdownSeconds <= 0 && uiState.sosState == SosEmergencyState.CONFIRMING && !sosCountdownPaused) {
                val isTest = uiState.sosDemoMode
                viewModel.triggerSosAlertBackend(isTestMode = isTest)
                if (!isTest) {
                    viewModel.triggerSos { intent -> context.startActivity(intent) }
                }
            }
        }
    }

    // Helper: open an installed ride-hailing app (Uber -> Rapido -> Ola), fallback to Transport screen
    val launchRideApp = {
        val ridePackages = listOf("com.ubercab", "com.rapido.passenger", "com.olacabs.consumer")
        var launched = false
        for (pkg in ridePackages) {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)
            if (launchIntent != null) {
                try {
                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launchIntent)
                    launched = true
                    break
                } catch (_: Exception) {
                    // Try next ride-hailing app, or fall back to Transport screen
                }
            }
        }
        if (!launched) onNavigateToTransport()
    }

    val currentOnNavigateToEvents by rememberUpdatedState(onNavigateToEvents)
    val currentLaunchRideApp by rememberUpdatedState(launchRideApp)
    val currentOnNavigateToTransport by rememberUpdatedState(onNavigateToTransport)
    val currentOnNavigateToPrescriptions by rememberUpdatedState(onNavigateToPrescriptions)
    val currentOnNavigateToContacts by rememberUpdatedState(onNavigateToContacts)

    // Execute allowlisted voice tools only from explicit one-shot ViewModel events
    LaunchedEffect(viewModel) {
        viewModel.executionEvents.collect { event ->
            when (event) {
                is ToolExecutionEvent.ExecuteTool -> {
                    val handlers = HomeToolHandlers(
                        onNavigateToEvents = currentOnNavigateToEvents,
                        onExecuteEventsRsvp = {
                            viewModel.executeEventsRsvp(event, currentOnNavigateToEvents)
                        },
                        onLaunchCabRide = currentLaunchRideApp,
                        onNavigateToTransport = currentOnNavigateToTransport,
                        onExecuteTransportStatus = {
                            viewModel.executeTransportStatus(event, currentOnNavigateToTransport)
                        },
                        onNavigateToPrescriptions = currentOnNavigateToPrescriptions,
                        onNavigateToContacts = currentOnNavigateToContacts,
                        onOpenSosConfirmation = {
                            sosCountdownPaused = false
                            viewModel.openSosConfirmation()
                        }
                    )
                    when (val result = HomeToolRouter.execute(event.toolCall, handlers)) {
                        is ToolExecutionResult.Success -> viewModel.onToolExecutionSucceeded(event)
                        is ToolExecutionResult.PendingAsync -> Unit
                        is ToolExecutionResult.Failure -> viewModel.onToolExecutionFailed(event, result.reason)
                    }
                }
            }
        }
    }

    val speechRecognizerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spokenText = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spokenText.isNullOrBlank()) {
                viewModel.stopListeningAndProcess(spokenText)
            } else {
                viewModel.onSpeechSilence()
            }
        } else {
            viewModel.onSpeechCancelled()
        }
    }

    fun launchActivitySpeechFallback(primaryLanguage: String) {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, primaryLanguage)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                putExtra(
                    RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH,
                    RecognizerIntent.LANGUAGE_SWITCH_QUICK_RESPONSE
                )
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES,
                    arrayListOf("hi-IN", "en-IN")
                )
            }
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Boliye, main sun raha hoon... (Speak now...)")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        try {
            speechRecognizerLauncher.launch(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "Aawaz input is device par uplabdh nahi hai.", Toast.LENGTH_SHORT).show()
            viewModel.onSpeechError("Voice input not supported on this device.")
        }
    }

    val currentFallbackLauncher by rememberUpdatedState(::launchActivitySpeechFallback)

    val voiceInputController = remember(context, viewModel) {
        VoiceInputController(
            context = context,
            callbacks = VoiceInputCallbacks(
                onResult = { spokenText -> viewModel.stopListeningAndProcess(spokenText) },
                onSilence = { viewModel.onSpeechSilence() },
                onPermissionDenied = {
                    showPermissionRationaleDialog = true
                    viewModel.onPermissionDenied()
                },
                onError = { errorMsg -> viewModel.onSpeechError(errorMsg) },
                onFallbackToActivityIntent = { primaryLanguage ->
                    currentFallbackLauncher(primaryLanguage)
                }
            )
        )
    }

    DisposableEffect(lifecycleOwner, voiceInputController) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && voiceInputController.isUsingServiceRecognizer) {
                voiceInputController.cancel()
                viewModel.onSpeechCancelled()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            voiceInputController.destroy()
        }
    }

    fun startSpeechRecognitionIntent() {
        viewModel.startListening()
        voiceInputController.startListening(uiState.preferredLanguage)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            startSpeechRecognitionIntent()
        } else {
            showPermissionRationaleDialog = true
            viewModel.onPermissionDenied()
        }
    }

    fun launchSpeechRecognition() {
        val permissionCheck = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        )
        if (permissionCheck == PackageManager.PERMISSION_GRANTED) {
            startSpeechRecognitionIntent()
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // Pulsing animation for microphone when active
    val infiniteTransition = rememberInfiniteTransition(label = "mic_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (uiState.isListening) 1.15f else 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            // Accessible 3-Item Bottom Navigation Bar matching reference design
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 1. Plus in Circle (Care / Transport / Services)
                    IconButton(
                        onClick = onNavigateToTransport,
                        modifier = Modifier
                            .size(56.dp)
                            .semantics {
                                contentDescription = "Medical, Cab, and Care Services"
                                role = Role.Button
                            }
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(40.dp)
                        )
                    }

                    // 2. Calendar with Checkmark (Events & Community)
                    IconButton(
                        onClick = onNavigateToEvents,
                        modifier = Modifier
                            .size(56.dp)
                            .semantics {
                                contentDescription = "Community Events and Satsangs"
                                role = Role.Button
                            }
                    ) {
                        Icon(
                            imageVector = Icons.Default.DateRange,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(40.dp)
                        )
                    }

                    // 3. Gear (Settings & Accessibility)
                    IconButton(
                        onClick = onNavigateToSettings,
                        modifier = Modifier
                            .size(56.dp)
                            .semantics {
                                contentDescription = "Accessibility and Account Settings"
                                role = Role.Button
                            }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(20.dp))

            // Top Header: app name + elder greeting
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${stringResource(R.string.home_greeting)}\n${if (uiState.userName == "Sadasya") stringResource(R.string.welcome_title) else uiState.userName}",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 30.sp
                )
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Upper-middle: Red SOS Button matching reference screenshot
            Button(
                onClick = {
                    voiceInputController.cancel()
                    sosCountdownPaused = false
                    viewModel.openSosConfirmation()
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SosCrimson,
                    contentColor = OnSosCrimson
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp),
                modifier = Modifier
                    .width(200.dp)
                    .height(62.dp)
                    .semantics {
                        contentDescription = "SOS emergency button. Opens accidental-trigger protected 112 and caregiver alert menu"
                        role = Role.Button
                    }
            ) {
                Text(
                    text = "🚨 " + stringResource(R.string.sos_label),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.sp
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // "+ Parivaar" (Add Guardian) button below SOS button
            OutlinedButton(
                onClick = onNavigateToContacts,
                shape = RoundedCornerShape(20.dp),
                border = androidx.compose.foundation.BorderStroke(2.dp, SosCrimson),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                modifier = Modifier.height(36.dp)
            ) {
                Text(
                    text = "+ Parivaar",
                    style = MaterialTheme.typography.labelLarge,
                    color = SosCrimson,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            Spacer(modifier = Modifier.height(36.dp))

            // Center: Large Push-to-Talk Microphone Button (Matching orange-yellow circle)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(170.dp)
                    .scale(pulseScale)
                    .clip(CircleShape)
                    .background(MicOrangeYellow)
                    .clickable {
                        if (uiState.isListening) {
                            voiceInputController.cancel()
                            viewModel.onSpeechCancelled()
                        } else if (uiState.voiceState == VoiceAssistantState.IDLE || 
                                   uiState.voiceState == VoiceAssistantState.ERROR || 
                                   uiState.voiceState == VoiceAssistantState.RESPONDING) {
                            launchSpeechRecognition()
                        }
                    }
                    .semantics {
                        contentDescription = if (uiState.isListening) {
                            "Microphone listening. Tap to finish speaking"
                        } else {
                            "Large microphone button. Tap and speak your request"
                        }
                        role = Role.Button
                    }
            ) {
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(80.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Microphone prompt text
            Text(
                text = if (uiState.isListening) {
                    stringResource(R.string.mic_listening)
                } else {
                    stringResource(R.string.mic_tap_prompt)
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            // Voice command chips for quick senior access
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AssistChip(
                    onClick = {
                        voiceInputController.cancel()
                        viewModel.stopListeningAndProcess(homeFindEvents)
                    },
                    label = { Text(eventsTab, style = MaterialTheme.typography.bodyMedium) },
                    leadingIcon = { Icon(Icons.Default.DateRange, contentDescription = null, Modifier.size(18.dp)) }
                )
                AssistChip(
                    onClick = {
                        voiceInputController.cancel()
                        viewModel.stopListeningAndProcess(homeBookCab)
                    },
                    label = { Text(cabAmbulance, style = MaterialTheme.typography.bodyMedium) },
                    leadingIcon = { Icon(Icons.Default.DirectionsCar, contentDescription = null, Modifier.size(18.dp)) }
                )
                AssistChip(
                    onClick = {
                        voiceInputController.cancel()
                        viewModel.stopListeningAndProcess(homeCallContact)
                    },
                    label = { Text(contactsCall, style = MaterialTheme.typography.bodyMedium) },
                    leadingIcon = { Icon(Icons.Default.Call, contentDescription = null, Modifier.size(18.dp)) }
                )
            }

            // Live Assistant Feedback Card
            AnimatedVisibility(visible = uiState.assistantFeedback.isNotEmpty()) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.VolumeUp,
                                    contentDescription = null,
                                    tint = if (uiState.isSpeaking) ForestGreen else TerracottaPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.app_name) + " " + stringResource(R.string.home_voice_assistant),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = TerracottaPrimary
                                )
                            }
                            if (uiState.isSpeaking) {
                                Text(
                                    text = "Bol rahe hain...",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = ForestGreen
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = uiState.assistantFeedback,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))
        }

        // Consequential Action Confirmation Dialog
        if (uiState.showConfirmationDialog && uiState.activeToolCall != null) {
            AlertDialog(
                onDismissRequest = { viewModel.dismissAssistant() },
                title = {
                    Text(
                        text = stringResource(R.string.home_confirm),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        text = uiState.confirmationPrompt,
                        style = MaterialTheme.typography.bodyLarge
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.confirmConsequentialAction() },
                        colors = ButtonDefaults.buttonColors(containerColor = TerracottaPrimary)
                    ) {
                        Text(stringResource(R.string.common_yes) + ", " + stringResource(R.string.common_ok), fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.cancelConsequentialAction() }) {
                        Text(stringResource(R.string.common_cancel), color = TextHighContrast)
                    }
                }
            )
        }

        // Microphone Permission Rationale Dialog
        if (showPermissionRationaleDialog) {
            AlertDialog(
                onDismissRequest = { showPermissionRationaleDialog = false },
                title = {
                    Text(
                        text = stringResource(R.string.common_permission_needed),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        text = stringResource(R.string.common_grant_permission),
                        style = MaterialTheme.typography.bodyLarge
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showPermissionRationaleDialog = false
                            val appSettingsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                            }
                            context.startActivity(appSettingsIntent)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = TerracottaPrimary)
                    ) {
                        Text(stringResource(R.string.settings_open), fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showPermissionRationaleDialog = false }) {
                        Text(stringResource(R.string.common_cancel), color = TextHighContrast)
                    }
                }
            )
        }

        // 1. Accidental-Trigger Protected Emergency SOS Confirmation Dialog
        if (uiState.sosState == SosEmergencyState.CONFIRMING || uiState.sosState == SosEmergencyState.DISPATCHING) {
            AlertDialog(
                onDismissRequest = { viewModel.cancelSos(autoTimeout = false) },
                title = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Small Live Toggle on Top
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Live",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (!uiState.sosDemoMode) SosCrimson else TextHighContrast
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = !uiState.sosDemoMode,
                                onCheckedChange = { viewModel.toggleSosDemoMode() }
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        // Heading
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = SosCrimson)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.sos_protected_title),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = SosCrimson
                            )
                        }
                    }
                },
                text = {
                    // Cancel Timer Just Below Heading
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = WarmCreamBackground,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "⏳ Cancel Timer: ${sosCountdownSeconds}s",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = SosCrimson
                                )
                                Button(
                                    onClick = { viewModel.cancelSos(autoTimeout = false) },
                                    colors = ButtonDefaults.buttonColors(containerColor = SosCrimson),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "✕ " + stringResource(R.string.common_cancel),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { sosCountdownSeconds / 5f },
                                color = SosCrimson,
                                trackColor = Color.LightGray,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {}
            )
        }

        // 2. Simple SOS Result Dialog
        if (uiState.sosState == SosEmergencyState.DISPATCHED_TEST ||
            uiState.sosState == SosEmergencyState.DISPATCHED_LIVE ||
            uiState.sosState == SosEmergencyState.ERROR_OFFLINE_FALLBACK
        ) {
            val isOfflineError = uiState.sosState == SosEmergencyState.ERROR_OFFLINE_FALLBACK
            val alert = uiState.sosAlertResponse
            AlertDialog(
                onDismissRequest = { viewModel.closeSosResult() },
                title = {
                    Text(
                        text = "🚨 Emergency Called",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = SosCrimson
                    )
                },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "📞 Emergency (112) Called",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = SosCrimson
                        )

                        if (isOfflineError) {
                            Text(
                                text = "⚠️ No one notified — No internet connection.",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold,
                                color = TerracottaPrimary
                            )
                        } else if (alert != null) {
                            val names = if (alert.guardianDispatches.isNotEmpty()) {
                                alert.guardianDispatches.map { it.name }
                            } else {
                                alert.notifiedContacts.map { it.substringBefore(" (").trim() }
                            }

                            if (names.isNotEmpty()) {
                                names.forEach { personName ->
                                    Text(
                                        text = "✅ $personName Notified",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = ForestGreen
                                    )
                                }
                            } else {
                                Text(
                                    text = "⚠️ No one notified — No guardians added in + Parivaar.",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = TerracottaPrimary
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.closeSosResult() },
                        colors = ButtonDefaults.buttonColors(containerColor = ForestGreen)
                    ) {
                        Text("✓ Done", fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    }
}
