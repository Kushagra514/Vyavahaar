package org.vyavahaar.app.ui.screens.home

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Emergency
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import org.vyavahaar.app.R
import org.vyavahaar.app.theme.*

@OptIn(ExperimentalLayoutApi::class)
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

    var showPermissionRationaleDialog by remember { mutableStateOf(false) }
    var sosCountdownSeconds by remember { mutableIntStateOf(5) }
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
    val currentOnNavigateToAppointments by rememberUpdatedState(onNavigateToAppointments)
    val currentOnNavigateToPrescriptions by rememberUpdatedState(onNavigateToPrescriptions)
    val currentOnNavigateToContacts by rememberUpdatedState(onNavigateToContacts)
    val currentOnNavigateToSettings by rememberUpdatedState(onNavigateToSettings)

    // Execute allowlisted voice tools only from explicit one-shot ViewModel events
    LaunchedEffect(viewModel) {
        viewModel.executionEvents.collect { event ->
            when (event) {
                is ToolExecutionEvent.ExecuteTool -> {
                    val handlers = HomeToolHandlers(
                        onNavigateToEvents = currentOnNavigateToEvents,
                        onLaunchCabRide = currentLaunchRideApp,
                        onNavigateToTransport = currentOnNavigateToTransport,
                        onNavigateToAppointments = currentOnNavigateToAppointments,
                        onNavigateToPrescriptions = currentOnNavigateToPrescriptions,
                        onNavigateToContacts = currentOnNavigateToContacts,
                        onNavigateToSettings = currentOnNavigateToSettings,
                        onOpenSosConfirmation = {
                            sosCountdownPaused = false
                            viewModel.openSosConfirmation()
                        }
                    )
                    when (val result = HomeToolRouter.execute(event.toolCall, handlers)) {
                        is ToolExecutionResult.Success -> viewModel.onToolExecutionSucceeded(event)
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
                onPartialResult = { partialText -> viewModel.onPartialTranscript(partialText) },
                onResult = { spokenText, detectedLang ->
                    viewModel.stopListeningAndProcess(spokenText, detectedLang)
                },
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
            } else if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.syncSpeechState()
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

    val greetingLine = if (uiState.userName.isBlank() || uiState.userName == "Sadasya") {
        "${stringResource(R.string.home_greeting)} ${stringResource(R.string.welcome_title)}"
    } else {
        "${stringResource(R.string.home_greeting)} ${uiState.userName}"
    }

    val isBusyVoiceState = uiState.voiceState == VoiceAssistantState.TRANSCRIBING ||
        uiState.voiceState == VoiceAssistantState.INTERPRETING ||
        uiState.voiceState == VoiceAssistantState.EXECUTING

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            HomeBottomNavigationBar(
                onEventsClick = {
                    voiceInputController.cancel()
                    onNavigateToEvents()
                },
                onSettingsClick = {
                    voiceInputController.cancel()
                    onNavigateToSettings()
                }
            )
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

            // 1. Header — understated wordmark + warm conversational greeting
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = greetingLine,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            // 2. SOS Action — muted emergency terracotta-red, flat and comfortable to tap
            Button(
                onClick = {
                    voiceInputController.cancel()
                    sosCountdownPaused = false
                    viewModel.openSosConfirmation()
                },
                shape = RoundedCornerShape(14.dp),
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = 0.dp,
                    pressedElevation = 0.dp
                ),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmergencyTerracotta,
                    contentColor = WarmWhite
                ),
                modifier = Modifier
                    .width(220.dp)
                    .heightIn(min = 56.dp)
                    .semantics {
                        contentDescription = "SOS emergency button. Opens accidental-trigger protected 112 and caregiver alert menu"
                        role = Role.Button
                    }
            ) {
                Icon(
                    imageVector = Icons.Default.Emergency,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.sos_label),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // "+ Parivaar" outlined pill directly below SOS
            OutlinedButton(
                onClick = {
                    voiceInputController.cancel()
                    onNavigateToContacts()
                },
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, MutedTerracotta),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = EmergencyTerracotta
                ),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics {
                        contentDescription = "Parivaar trusted family contacts"
                        role = Role.Button
                    }
            ) {
                Text(
                    text = stringResource(R.string.home_parivaar),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(if (uiState.voiceState == VoiceAssistantState.IDLE && !uiState.isSpeaking) 36.dp else 22.dp))

            // 3. Voice State Indicator Pill (shown for all non-IDLE / speaking states)
            VoiceStateIndicatorPill(
                voiceState = uiState.voiceState,
                isSpeaking = uiState.isSpeaking
            )

            if (uiState.voiceState != VoiceAssistantState.IDLE || uiState.isSpeaking) {
                Spacer(modifier = Modifier.height(14.dp))
            }

            // 4. Primary Voice Interaction — circular terracotta microphone
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(182.dp)
            ) {
                // Single restrained concentric ring only while actively listening
                if (uiState.isListening) {
                    Box(
                        modifier = Modifier
                            .size(182.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(1.dp, MutedTerracotta, CircleShape)
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(162.dp)
                        .clip(CircleShape)
                        .background(
                            if (isBusyVoiceState) TerracottaPrimary.copy(alpha = 0.78f)
                            else TerracottaPrimary
                        )
                        .clickable(enabled = !isBusyVoiceState) {
                            if (uiState.isListening) {
                                voiceInputController.cancel()
                                viewModel.onSpeechCancelled()
                            } else if (uiState.voiceState == VoiceAssistantState.IDLE ||
                                uiState.voiceState == VoiceAssistantState.ERROR ||
                                uiState.voiceState == VoiceAssistantState.RESPONDING
                            ) {
                                launchSpeechRecognition()
                            }
                        }
                        .semantics {
                            contentDescription = when {
                                uiState.isListening -> "Microphone listening. Tap to stop listening"
                                isBusyVoiceState -> "Processing your voice request"
                                else -> "Microphone button. Tap and tell me what you need"
                            }
                            role = Role.Button
                        }
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = null,
                        tint = WarmWhite,
                        modifier = Modifier.size(66.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // 5. Contextual area below the microphone (Listening vs Idle vs Transcript/Response)
            when {
                uiState.isListening -> {
                    // Live recognized transcript box (matches reference listening screen)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (uiState.recognizedTranscript.isNotBlank()) {
                                "\"${uiState.recognizedTranscript}\""
                            } else {
                                stringResource(R.string.mic_listening_hint)
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (uiState.recognizedTranscript.isNotBlank()) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 16.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Explicit Stop Listening pill button
                    OutlinedButton(
                        onClick = {
                            voiceInputController.cancel()
                            viewModel.onSpeechCancelled()
                        },
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, MutedTerracotta),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = EmergencyTerracotta
                        ),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.mic_stop_listening),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                else -> {
                    // Readable prompt directly beneath the microphone
                    Text(
                        text = stringResource(R.string.mic_tap_prompt),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )

                    // Distinct User Transcript Card (when speech was recognized)
                    if (uiState.recognizedTranscript.isNotBlank()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.Mic,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.voice_you_said),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "\"${uiState.recognizedTranscript}\"",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    // Distinct Assistant Response or Error Card
                    if (uiState.assistantFeedback.isNotBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        val isError = uiState.voiceState == VoiceAssistantState.ERROR
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isError) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (isError) MutedTerracotta else MaterialTheme.colorScheme.outline
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = if (isError) {
                                                Icons.Outlined.ErrorOutline
                                            } else {
                                                Icons.AutoMirrored.Filled.VolumeUp
                                            },
                                            contentDescription = null,
                                            tint = if (isError) EmergencyTerracotta else TerracottaPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = if (isError) {
                                                stringResource(R.string.voice_state_error)
                                            } else {
                                                stringResource(R.string.app_name)
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isError) EmergencyTerracotta else TerracottaPrimary
                                        )
                                        if (uiState.isSpeaking && !isError) {
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "• ${stringResource(R.string.voice_state_speaking)}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = EarthySage
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { viewModel.dismissAssistant() },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = stringResource(R.string.home_dismiss),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = uiState.assistantFeedback,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (isError) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Button(
                                            onClick = { launchSpeechRecognition() },
                                            shape = RoundedCornerShape(12.dp),
                                            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = TerracottaPrimary,
                                                contentColor = WarmWhite
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.common_retry),
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { viewModel.dismissAssistant() },
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, MutedTerracotta),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                containerColor = MaterialTheme.colorScheme.surface,
                                                contentColor = MaterialTheme.colorScheme.onSurface
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                        ) {
                                            Text(
                                                text = stringResource(R.string.home_dismiss),
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(28.dp))

                    // 6. Quick Actions — secondary compact rounded containers matching reference
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickActionButton(
                            icon = Icons.Outlined.CalendarToday,
                            label = stringResource(R.string.events_tab),
                            onClick = {
                                voiceInputController.cancel()
                                onNavigateToEvents()
                            }
                        )
                        QuickActionButton(
                            icon = Icons.Outlined.DirectionsCar,
                            label = stringResource(R.string.cab_ambulance),
                            onClick = {
                                voiceInputController.cancel()
                                onNavigateToTransport()
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }

        // Consequential Action Confirmation Dialog
        if (uiState.showConfirmationDialog && uiState.activeToolCall != null) {
            val destinationHint = uiState.activeToolCall?.parameters?.get("suggested_destination")?.toString()
            AlertDialog(
                onDismissRequest = { viewModel.dismissAssistant() },
                containerColor = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                title = {
                    Text(
                        text = stringResource(R.string.home_confirm_action_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = uiState.confirmationPrompt,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!destinationHint.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DirectionsCar,
                                        contentDescription = null,
                                        tint = TerracottaPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = destinationHint,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.confirmConsequentialAction() },
                        shape = RoundedCornerShape(12.dp),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TerracottaPrimary,
                            contentColor = WarmWhite
                        ),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.home_confirm_yes),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                },
                dismissButton = {
                    OutlinedButton(
                        onClick = { viewModel.cancelConsequentialAction() },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MutedTerracotta),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.common_cancel),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            )
        }

        // Microphone Permission Rationale Dialog
        if (showPermissionRationaleDialog) {
            AlertDialog(
                onDismissRequest = { showPermissionRationaleDialog = false },
                containerColor = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                title = {
                    Text(
                        text = stringResource(R.string.common_permission_needed),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                text = {
                    Text(
                        text = stringResource(R.string.common_grant_permission),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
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
                        shape = RoundedCornerShape(12.dp),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TerracottaPrimary,
                            contentColor = WarmWhite
                        ),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_open),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                },
                dismissButton = {
                    OutlinedButton(
                        onClick = { showPermissionRationaleDialog = false },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.common_cancel),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            )
        }

        // 1. Accidental-Trigger Protected Emergency SOS Confirmation Dialog
        if (uiState.sosState == SosEmergencyState.CONFIRMING || uiState.sosState == SosEmergencyState.DISPATCHING) {
            AlertDialog(
                onDismissRequest = { viewModel.cancelSos(autoTimeout = false) },
                containerColor = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                title = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Live",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (!uiState.sosDemoMode) EmergencyTerracotta else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = !uiState.sosDemoMode,
                                onCheckedChange = { viewModel.toggleSosDemoMode() }
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = EmergencyTerracotta,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = stringResource(R.string.sos_protected_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = EmergencyTerracotta
                            )
                        }
                    }
                },
                text = {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "Sending alert in ${sosCountdownSeconds}s",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = EmergencyTerracotta
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { sosCountdownSeconds / 5f },
                                color = EmergencyTerracotta,
                                trackColor = SoftBeige,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(
                                onClick = { viewModel.cancelSos(autoTimeout = false) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EarthySage,
                                    contentColor = WarmWhite
                                ),
                                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.common_cancel),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {}
            )
        }

        // 2. Clean SOS Result Dialog
        if (uiState.sosState == SosEmergencyState.DISPATCHED_TEST ||
            uiState.sosState == SosEmergencyState.DISPATCHED_LIVE ||
            uiState.sosState == SosEmergencyState.ERROR_OFFLINE_FALLBACK
        ) {
            val isOfflineError = uiState.sosState == SosEmergencyState.ERROR_OFFLINE_FALLBACK
            val alert = uiState.sosAlertResponse
            AlertDialog(
                onDismissRequest = { viewModel.closeSosResult() },
                containerColor = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Emergency,
                            contentDescription = null,
                            tint = EmergencyTerracotta,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.home_sos_alert),
                            style = MaterialTheme.typography.titleLarge,
                            color = EmergencyTerracotta
                        )
                    }
                },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Phone,
                                contentDescription = null,
                                tint = EmergencyTerracotta,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Emergency (112) ready",
                                style = MaterialTheme.typography.titleMedium,
                                color = EmergencyTerracotta
                            )
                        }

                        if (isOfflineError) {
                            Text(
                                text = "No internet connection — guardians could not be notified online. Dial 112 directly.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        } else if (alert != null) {
                            val names = if (alert.guardianDispatches.isNotEmpty()) {
                                alert.guardianDispatches.map { it.name }
                            } else {
                                alert.notifiedContacts.map { it.substringBefore(" (").trim() }
                            }

                            if (names.isNotEmpty()) {
                                names.forEach { personName ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Outlined.CheckCircle,
                                            contentDescription = null,
                                            tint = EarthySage,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "$personName notified",
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = EarthySage,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = "No guardians added yet in + Parivaar.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.closeSosResult() },
                        shape = RoundedCornerShape(12.dp),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EarthySage,
                            contentColor = WarmWhite
                        ),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.common_ok),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            )
        }
    }
}

@Composable
private fun VoiceStateIndicatorPill(
    voiceState: VoiceAssistantState,
    isSpeaking: Boolean
) {
    val label: String
    val icon: ImageVector?
    val showSpinner: Boolean
    val containerColor: Color
    val contentColor: Color

    when {
        voiceState == VoiceAssistantState.LISTENING -> {
            label = stringResource(R.string.mic_listening)
            icon = Icons.Default.GraphicEq
            showSpinner = false
            containerColor = MaterialTheme.colorScheme.surfaceVariant
            contentColor = EmergencyTerracotta
        }
        voiceState == VoiceAssistantState.TRANSCRIBING ||
            voiceState == VoiceAssistantState.INTERPRETING -> {
            label = stringResource(R.string.voice_state_processing)
            icon = null
            showSpinner = true
            containerColor = MaterialTheme.colorScheme.surfaceVariant
            contentColor = TerracottaPrimary
        }
        voiceState == VoiceAssistantState.EXECUTING -> {
            label = stringResource(R.string.voice_state_executing)
            icon = null
            showSpinner = true
            containerColor = MaterialTheme.colorScheme.surfaceVariant
            contentColor = TerracottaPrimary
        }
        voiceState == VoiceAssistantState.AWAITING_CONFIRMATION -> {
            label = stringResource(R.string.voice_state_confirming)
            icon = Icons.AutoMirrored.Outlined.HelpOutline
            showSpinner = false
            containerColor = MaterialTheme.colorScheme.surfaceVariant
            contentColor = TerracottaPrimary
        }
        voiceState == VoiceAssistantState.RESPONDING || isSpeaking -> {
            label = if (isSpeaking) {
                stringResource(R.string.voice_state_speaking)
            } else {
                stringResource(R.string.voice_state_responding)
            }
            icon = Icons.AutoMirrored.Filled.VolumeUp
            showSpinner = false
            containerColor = MaterialTheme.colorScheme.surfaceVariant
            contentColor = TerracottaPrimary
        }
        voiceState == VoiceAssistantState.ERROR -> {
            label = stringResource(R.string.voice_state_error)
            icon = Icons.Outlined.ErrorOutline
            showSpinner = false
            containerColor = MaterialTheme.colorScheme.errorContainer
            contentColor = EmergencyTerracotta
        }
        else -> return
    }

    Surface(
        shape = RoundedCornerShape(50),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showSpinner) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = contentColor,
                    modifier = Modifier.size(16.dp)
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor
            )
        }
    }
}

@Composable
private fun QuickActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
            .heightIn(min = 52.dp)
            .semantics {
                contentDescription = label
                role = Role.Button
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HomeBottomNavigationBar(
    onEventsClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outline
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomNavItem(
                    icon = Icons.Default.Home,
                    label = stringResource(R.string.home_tab),
                    selected = true,
                    onClick = {}
                )
                BottomNavItem(
                    icon = Icons.Outlined.CalendarToday,
                    label = stringResource(R.string.events_tab),
                    selected = false,
                    onClick = onEventsClick
                )
                BottomNavItem(
                    icon = Icons.Outlined.Settings,
                    label = stringResource(R.string.settings_tab),
                    selected = false,
                    onClick = onSettingsClick
                )
            }
        }
    }
}

@Composable
private fun BottomNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .semantics {
                contentDescription = label
                role = Role.Tab
            }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .width(56.dp)
                .height(32.dp)
                .clip(RoundedCornerShape(50))
                .background(if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) TerracottaPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) TerracottaPrimary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
