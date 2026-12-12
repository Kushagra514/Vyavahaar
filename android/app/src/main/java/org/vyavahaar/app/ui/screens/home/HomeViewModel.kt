package org.vyavahaar.app.ui.screens.home

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.vyavahaar.app.data.local.PreferencesDataStore
import org.vyavahaar.app.data.remote.AllowlistedToolCallDto
import org.vyavahaar.app.data.remote.ApiClient
import org.vyavahaar.app.data.remote.SosAlertRequestDto
import org.vyavahaar.app.data.remote.SosAlertResponseDto
import org.vyavahaar.app.data.remote.VoiceCommandResponseDto
import org.vyavahaar.app.data.repository.AssistantRepository
import org.vyavahaar.app.data.repository.EventsRepository
import org.vyavahaar.app.data.repository.TransportRepository
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

enum class VoiceAssistantState {
    IDLE,
    LISTENING,
    TRANSCRIBING,
    INTERPRETING,
    AWAITING_CONFIRMATION,
    EXECUTING,
    RESPONDING,
    ERROR
}

enum class SosEmergencyState {
    IDLE,
    CONFIRMING,
    DISPATCHING,
    DISPATCHED_TEST,
    DISPATCHED_LIVE,
    DIALING_112,
    ERROR_OFFLINE_FALLBACK
}

data class HomeUiState(
    val userName: String = "Sadasya",
    val preferredLanguage: String = "hi",
    val fontScale: Float = 1.2f,
    val voiceState: VoiceAssistantState = VoiceAssistantState.IDLE,
    val isSpeaking: Boolean = false,
    val recognizedTranscript: String = "",
    val assistantFeedback: String = "",
    val activeToolCall: AllowlistedToolCallDto? = null,
    val showConfirmationDialog: Boolean = false,
    val confirmationPrompt: String = "",
    val statusMessage: String = "Sabhi sevaayein taiyaar hain (All services ready)",
    val sosState: SosEmergencyState = SosEmergencyState.IDLE,
    val sosDemoMode: Boolean = true,
    val sosEmergencyType: String = "GENERAL_SOS",
    val sosAlertResponse: SosAlertResponseDto? = null,
    val sosErrorReason: String? = null
) {
    val isListening: Boolean get() = voiceState == VoiceAssistantState.LISTENING
}

sealed class ToolExecutionEvent {
    data class ExecuteTool(
        val toolCall: AllowlistedToolCallDto,
        val spokenFeedback: String,
        val wasConfirmed: Boolean
    ) : ToolExecutionEvent()
}

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = PreferencesDataStore(application)
    private val assistantRepo = AssistantRepository(ApiClient.apiService, preferences)
    private val eventsRepo = EventsRepository(ApiClient.apiService, preferences)
    private val transportRepo = TransportRepository(ApiClient.apiService, preferences)

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _executionEvents = Channel<ToolExecutionEvent>(Channel.BUFFERED)
    val executionEvents: Flow<ToolExecutionEvent> = _executionEvents.receiveAsFlow()

    private var tts: TextToSpeech? = null
    @Volatile
    private var isTtsReady: Boolean = false
    private val utteranceSequence = AtomicLong(0L)
    private val activeUtteranceId = AtomicReference<String?>(null)

    init {
        initTts()
        viewModelScope.launch {
            preferences.userName.collect { name ->
                _uiState.update { it.copy(userName = name) }
            }
        }
        viewModelScope.launch {
            preferences.preferredLanguage.collect { lang ->
                _uiState.update { it.copy(preferredLanguage = lang) }
            }
        }
        viewModelScope.launch {
            preferences.fontScale.collect { scale ->
                _uiState.update { it.copy(fontScale = scale) }
            }
        }
    }

    private fun initTts() {
        tts = TextToSpeech(getApplication()) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isTtsReady = true
                // Tiered Fallback: hi-IN -> en-IN -> en-US/ENGLISH
                val hiResult = tts?.setLanguage(Locale("hi", "IN"))
                if (hiResult == TextToSpeech.LANG_MISSING_DATA || hiResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                    val enInResult = tts?.setLanguage(Locale("en", "IN"))
                    if (enInResult == TextToSpeech.LANG_MISSING_DATA || enInResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                        tts?.language = Locale.ENGLISH
                    }
                }
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        if (utteranceId == null || utteranceId != activeUtteranceId.get()) return
                        _uiState.update { it.copy(isSpeaking = true) }
                    }

                    override fun onDone(utteranceId: String?) {
                        if (utteranceId == null || !activeUtteranceId.compareAndSet(utteranceId, null)) return
                        finishSpeech(errorOccurred = false)
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        if (utteranceId == null || !activeUtteranceId.compareAndSet(utteranceId, null)) return
                        finishSpeech(errorOccurred = true)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        if (utteranceId == null || !activeUtteranceId.compareAndSet(utteranceId, null)) return
                        finishSpeech(errorOccurred = true)
                    }

                    override fun onStop(utteranceId: String?, interrupted: Boolean) {
                        if (utteranceId == null || !activeUtteranceId.compareAndSet(utteranceId, null)) return
                        finishSpeech(errorOccurred = false)
                    }
                })
            } else {
                isTtsReady = false
                activeUtteranceId.set(null)
                finishSpeech(errorOccurred = true)
            }
        }
    }

    private fun stopSpeech() {
        activeUtteranceId.set(null)
        tts?.stop()
        _uiState.update { it.copy(isSpeaking = false) }
    }

    private fun finishSpeech(errorOccurred: Boolean) {
        _uiState.update { current ->
            val returnToIdle = current.voiceState == VoiceAssistantState.RESPONDING
            current.copy(
                isSpeaking = false,
                voiceState = if (returnToIdle) VoiceAssistantState.IDLE else current.voiceState,
                statusMessage = when {
                    errorOccurred && returnToIdle -> "Aawaz bolne mein samasya"
                    returnToIdle -> "Taiyaar"
                    else -> current.statusMessage
                }
            )
        }
    }

    fun speak(text: String) {
        if (text.isBlank()) {
            stopSpeech()
            finishSpeech(errorOccurred = false)
            return
        }

        val engine = tts
        if (engine == null || !isTtsReady) {
            activeUtteranceId.set(null)
            finishSpeech(errorOccurred = true)
            return
        }

        val utteranceId = "VyavahaarTts-${utteranceSequence.incrementAndGet()}"
        activeUtteranceId.set(utteranceId)
        val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (result != TextToSpeech.SUCCESS) {
            if (activeUtteranceId.compareAndSet(utteranceId, null)) {
                finishSpeech(errorOccurred = true)
            }
        }
    }

    fun startListening() {
        // Prevent acoustic feedback echo: stop TTS engine before opening mic
        stopSpeech()

        _uiState.update {
            it.copy(
                voiceState = VoiceAssistantState.LISTENING,
                recognizedTranscript = "",
                assistantFeedback = "Suniye, main sun raha hoon... (Listening...)",
                statusMessage = "Listening..."
            )
        }
    }

    fun stopListeningAndProcess(spokenText: String) {
        // Stop any active TTS
        stopSpeech()

        val trimmed = spokenText.trim()

        if (trimmed.isBlank()) {
            onSpeechSilence()
            return
        }

        val lower = trimmed.lowercase(Locale.ROOT)

        // If awaiting confirmation, process negation / affirmative responses directly
        if (_uiState.value.voiceState == VoiceAssistantState.AWAITING_CONFIRMATION || _uiState.value.showConfirmationDialog) {
            when (classifyConfirmationResponse(lower)) {
                false -> {
                    cancelConsequentialAction()
                    return
                }
                true -> {
                    confirmConsequentialAction()
                    return
                }
                null -> Unit
            }
        }

        _uiState.update {
            it.copy(
                voiceState = VoiceAssistantState.INTERPRETING,
                recognizedTranscript = trimmed,
                statusMessage = "Anurodh samajh rahe hain... (Interpreting request...)"
            )
        }

        viewModelScope.launch {
            val result = assistantRepo.processVoiceCommand(trimmed)
            result.onSuccess { response ->
                handleAssistantResponse(response)
            }.onFailure { error ->
                val msg = error.message ?: ""
                if (msg.startsWith("NOT_AUTHENTICATED")) {
                    _uiState.update {
                        it.copy(
                            voiceState = VoiceAssistantState.ERROR,
                            activeToolCall = null,
                            showConfirmationDialog = false,
                            confirmationPrompt = "",
                            assistantFeedback = "Please log in first to use voice commands. Open Login screen and use OTP 123456.",
                            statusMessage = "Login required"
                        )
                    }
                    speak("Please log in first to use voice commands.")
                } else {
                    val fallbackMsg = "Kshama karein, network error aayi. Kripya punah prayas karein."
                    _uiState.update {
                        it.copy(
                            voiceState = VoiceAssistantState.ERROR,
                            activeToolCall = null,
                            showConfirmationDialog = false,
                            confirmationPrompt = "",
                            assistantFeedback = fallbackMsg,
                            statusMessage = "Sampark nahi ho saka"
                        )
                    }
                    speak(fallbackMsg)
                }
            }
        }
    }

    private fun classifyConfirmationResponse(lowerText: String): Boolean? {
        val tokens = lowerText.split(Regex("[\\s,।.!?]+")).filter { it.isNotBlank() }

        val negativeTokens = setOf(
            "nahi", "na", "no", "cancel", "abort",
            "नहीं", "नही", "ना", "रद्द", "रुको"
        )
        val negativePhrases = listOf(
            "mat karo", "mat karna", "rok do", "band karo", "rehne do",
            "don't", "dont", "do not",
            "मत करो", "मत करना", "रोक दो", "बंद करो", "रद्द करो", "छोड़ दो", "नहीं चाहिए"
        )

        if (tokens.any { it in negativeTokens } || negativePhrases.any { lowerText.contains(it) }) {
            return false
        }

        val affirmativeTokens = setOf(
            "haan", "ha", "yes", "confirm", "ok", "okay", "sure",
            "हाँ", "हां", "जी", "पुष्टि"
        )
        val affirmativePhrases = listOf(
            "theek hai", "sahi hai", "kar do", "aage badho",
            "ठीक है", "सही है", "कर दो", "आगे बढ़ो", "शुरू करो", "बढ़ाओ"
        )

        if (tokens.any { it in affirmativeTokens } || affirmativePhrases.any { lowerText.contains(it) }) {
            return true
        }

        return null
    }

    private fun handleAssistantResponse(resp: VoiceCommandResponseDto) {
        val toolCall = resp.toolCall
        when {
            toolCall != null && toolCall.toolName !in HomeToolRouter.ALLOWED_TOOL_NAMES -> {
                stopSpeech()
                val msg = "Kshama karein, yeh karya samarthit nahi hai."
                _uiState.update {
                    it.copy(
                        voiceState = VoiceAssistantState.ERROR,
                        activeToolCall = null,
                        showConfirmationDialog = false,
                        confirmationPrompt = "",
                        assistantFeedback = msg,
                        statusMessage = "Unsupported tool: ${toolCall.toolName}"
                    )
                }
                speak(msg)
            }
            toolCall != null && toolCall.requiresConfirmation -> {
                _uiState.update {
                    it.copy(
                        voiceState = VoiceAssistantState.AWAITING_CONFIRMATION,
                        assistantFeedback = resp.spokenFeedback,
                        activeToolCall = toolCall,
                        showConfirmationDialog = true,
                        confirmationPrompt = toolCall.confirmationPrompt ?: resp.spokenFeedback,
                        statusMessage = "Pushti ka intezaar hai (Confirmation required)"
                    )
                }
                speak(resp.spokenFeedback)
            }
            toolCall != null -> {
                _uiState.update {
                    it.copy(
                        voiceState = VoiceAssistantState.EXECUTING,
                        activeToolCall = null,
                        showConfirmationDialog = false,
                        confirmationPrompt = "",
                        statusMessage = "Karya shuru kiya ja raha hai... (Executing...)"
                    )
                }
                _executionEvents.trySend(
                    ToolExecutionEvent.ExecuteTool(
                        toolCall = toolCall,
                        spokenFeedback = resp.spokenFeedback,
                        wasConfirmed = false
                    )
                )
            }
            else -> {
                val hasSpeech = resp.spokenFeedback.isNotBlank()
                _uiState.update {
                    it.copy(
                        voiceState = if (hasSpeech) VoiceAssistantState.RESPONDING else VoiceAssistantState.IDLE,
                        assistantFeedback = resp.spokenFeedback,
                        activeToolCall = null,
                        showConfirmationDialog = false,
                        confirmationPrompt = "",
                        statusMessage = if (hasSpeech) "Anurodh poora hua (Request completed)" else "Taiyaar"
                    )
                }
                if (hasSpeech) {
                    speak(resp.spokenFeedback)
                }
            }
        }
    }

    fun confirmConsequentialAction() {
        val pendingTool = _uiState.value.activeToolCall
        if (pendingTool == null) {
            _uiState.update {
                it.copy(
                    voiceState = VoiceAssistantState.IDLE,
                    activeToolCall = null,
                    showConfirmationDialog = false,
                    confirmationPrompt = "",
                    statusMessage = "Taiyaar"
                )
            }
            return
        }

        stopSpeech()
        _uiState.update {
            it.copy(
                voiceState = VoiceAssistantState.EXECUTING,
                showConfirmationDialog = false,
                activeToolCall = null,
                confirmationPrompt = "",
                statusMessage = "Karya shuru kiya ja raha hai... (Executing...)"
            )
        }
        _executionEvents.trySend(
            ToolExecutionEvent.ExecuteTool(
                toolCall = pendingTool,
                spokenFeedback = "Karya safaltapoorvak aage badha diya gaya hai.",
                wasConfirmed = true
            )
        )
    }

    fun onToolExecutionSucceeded(
        event: ToolExecutionEvent.ExecuteTool,
        customFeedback: String? = null
    ) {
        val status = if (event.wasConfirmed) {
            "Pushti safal"
        } else {
            "Anurodh poora hua (Request completed)"
        }
        val finalFeedback = customFeedback ?: event.spokenFeedback
        val shouldSpeakFeedback = event.toolCall.toolName != "sos_trigger" && finalFeedback.isNotBlank()
        val hasActiveSpeech = shouldSpeakFeedback ||
            (event.toolCall.toolName == "sos_trigger" && activeUtteranceId.get() != null)
        _uiState.update {
            it.copy(
                voiceState = if (hasActiveSpeech) VoiceAssistantState.RESPONDING else VoiceAssistantState.IDLE,
                activeToolCall = null,
                showConfirmationDialog = false,
                confirmationPrompt = "",
                assistantFeedback = finalFeedback,
                statusMessage = if (hasActiveSpeech) status else "Taiyaar"
            )
        }
        if (shouldSpeakFeedback) {
            speak(finalFeedback)
        }
    }

    fun executeEventsRsvp(
        event: ToolExecutionEvent.ExecuteTool,
        onNavigateToEvents: () -> Unit
    ) {
        val rawCategory = event.toolCall.parameters["category"]?.toString()
        val categoryFilter = if (rawCategory.isNullOrBlank() || rawCategory.equals("ALL", ignoreCase = true)) {
            null
        } else {
            rawCategory
        }
        viewModelScope.launch {
            val eventsResult = eventsRepo.getEvents(categoryFilter).let { initial ->
                if (initial.isSuccess && initial.getOrNull().isNullOrEmpty() && categoryFilter != null) {
                    eventsRepo.getEvents(null)
                } else {
                    initial
                }
            }
            val targetEvent = eventsResult.getOrNull()?.let { list ->
                list.firstOrNull { !it.isRegistered } ?: list.firstOrNull()
            }
            if (eventsResult.isFailure || targetEvent == null) {
                val err = eventsResult.exceptionOrNull()?.localizedMessage ?: "No matching event found"
                onToolExecutionFailed(event, err)
                return@launch
            }

            val rsvpResult = eventsRepo.registerForEvent(targetEvent.id)
            rsvpResult.onSuccess { reg ->
                val feedback = if (reg.message.isNotBlank()) {
                    "${targetEvent.title}: ${reg.message}"
                } else {
                    "${targetEvent.title} ke liye aapka RSVP safal ho gaya hai."
                }
                onNavigateToEvents()
                onToolExecutionSucceeded(event, customFeedback = feedback)
            }.onFailure { err ->
                onToolExecutionFailed(event, err.localizedMessage ?: "Event RSVP failed")
            }
        }
    }

    fun executeTransportStatus(
        event: ToolExecutionEvent.ExecuteTool,
        onNavigateToTransport: () -> Unit
    ) {
        viewModelScope.launch {
            val result = transportRepo.getTransportRequests()
            result.onSuccess { requests ->
                val latest = requests.firstOrNull { it.status != "CANCELLED" } ?: requests.firstOrNull()
                val feedback = if (latest == null) {
                    "Abhi aapki koi active transport booking nahi hai. Transport screen kholi ja rahi hai."
                } else {
                    val driverInfo = if (!latest.driverName.isNullOrBlank()) {
                        " Driver: ${latest.driverName}."
                    } else {
                        ""
                    }
                    "Aapki ${latest.requestType} booking (${latest.destinationAddress}) ki sthiti ${latest.status} hai.$driverInfo"
                }
                onNavigateToTransport()
                onToolExecutionSucceeded(event, customFeedback = feedback)
            }.onFailure { err ->
                onToolExecutionFailed(event, err.localizedMessage ?: "Could not fetch transport status")
            }
        }
    }

    fun onToolExecutionFailed(event: ToolExecutionEvent.ExecuteTool, reason: String) {
        stopSpeech()
        val fallbackMsg = "Kshama karein, yeh karya poora nahi ho saka. Kripya punah prayas karein."
        _uiState.update {
            it.copy(
                voiceState = VoiceAssistantState.ERROR,
                activeToolCall = null,
                showConfirmationDialog = false,
                confirmationPrompt = "",
                assistantFeedback = fallbackMsg,
                statusMessage = "Karya asafal: $reason"
            )
        }
        speak(fallbackMsg)
    }

    fun cancelConsequentialAction() {
        stopSpeech()
        val feedback = "Theek hai, karya radd kar diya gaya hai."
        _uiState.update {
            it.copy(
                voiceState = VoiceAssistantState.IDLE,
                showConfirmationDialog = false,
                activeToolCall = null,
                confirmationPrompt = "",
                assistantFeedback = feedback,
                statusMessage = "Radd kiya gaya"
            )
        }
        speak(feedback)
    }

    fun onPermissionDenied() {
        stopSpeech()
        val msg = "Aawaz suvidha ke liye microphone ki anumati avashyak hai."
        _uiState.update {
            it.copy(
                voiceState = VoiceAssistantState.ERROR,
                activeToolCall = null,
                showConfirmationDialog = false,
                confirmationPrompt = "",
                assistantFeedback = msg,
                statusMessage = "Microphone anumati asweekar"
            )
        }
    }

    fun onSpeechSilence() {
        stopSpeech()
        val msg = "Aapki aawaz nahi sunai di. Kripya punah prayas karein"
        _uiState.update {
            it.copy(
                voiceState = VoiceAssistantState.IDLE,
                activeToolCall = null,
                showConfirmationDialog = false,
                confirmationPrompt = "",
                assistantFeedback = msg,
                statusMessage = "Taiyaar"
            )
        }
        speak(msg)
    }

    fun onSpeechCancelled() {
        stopSpeech()
        _uiState.update {
            it.copy(
                voiceState = VoiceAssistantState.IDLE,
                recognizedTranscript = "",
                assistantFeedback = "",
                statusMessage = "Taiyaar",
                activeToolCall = null,
                showConfirmationDialog = false,
                confirmationPrompt = ""
            )
        }
    }

    fun onSpeechError(error: String) {
        stopSpeech()
        val msg = "Aawaz input mein samasya: $error"
        _uiState.update {
            it.copy(
                voiceState = VoiceAssistantState.ERROR,
                activeToolCall = null,
                showConfirmationDialog = false,
                confirmationPrompt = "",
                assistantFeedback = msg,
                statusMessage = "Aawaz asafal"
            )
        }
    }

    fun dismissAssistant() {
        stopSpeech()
        _uiState.update {
            it.copy(
                voiceState = VoiceAssistantState.IDLE,
                activeToolCall = null,
                showConfirmationDialog = false,
                confirmationPrompt = "",
                recognizedTranscript = "",
                assistantFeedback = "",
                statusMessage = "Sabhi sevaayein taiyaar hain"
            )
        }
    }

    fun dismissToolCall() {
        stopSpeech()
        _uiState.update { current ->
            val nextVoiceState = if (
                current.voiceState == VoiceAssistantState.AWAITING_CONFIRMATION ||
                current.voiceState == VoiceAssistantState.EXECUTING
            ) {
                VoiceAssistantState.IDLE
            } else {
                current.voiceState
            }
            current.copy(
                voiceState = nextVoiceState,
                activeToolCall = null,
                showConfirmationDialog = false,
                confirmationPrompt = "",
                statusMessage = if (nextVoiceState == VoiceAssistantState.IDLE) "Taiyaar" else current.statusMessage
            )
        }
    }

    fun openSosConfirmation() {
        stopSpeech()
        _uiState.update {
            it.copy(
                sosState = SosEmergencyState.CONFIRMING,
                sosAlertResponse = null,
                sosErrorReason = null,
                statusMessage = "SOS Suraksha Khuli Hai (SOS Protection Active)"
            )
        }
        speak("Aapatkaal suraksha khuli hai. Galti se daba ho toh hara cancel button dabayein, ya sahayata chunein.")
    }

    fun cancelSos(autoTimeout: Boolean = false) {
        stopSpeech()
        val feedback = if (autoTimeout) {
            "Koi vikalp nahi chuna gaya, aapatkaal window surakshit roop se band kar di gayi."
        } else {
            "Theek hai, aapatkaal alert radd kar diya gaya hai. Aap surakshit hain."
        }
        _uiState.update {
            it.copy(
                sosState = SosEmergencyState.IDLE,
                sosAlertResponse = null,
                sosErrorReason = null,
                assistantFeedback = feedback,
                statusMessage = "Sabhi sevaayein taiyaar hain"
            )
        }
        speak(feedback)
    }

    fun closeSosResult() {
        _uiState.value = _uiState.value.copy(
            sosState = SosEmergencyState.IDLE,
            sosAlertResponse = null,
            sosErrorReason = null
        )
    }

    fun toggleSosDemoMode() {
        _uiState.value = _uiState.value.copy(
            sosDemoMode = !_uiState.value.sosDemoMode
        )
    }

    fun selectSosEmergencyType(type: String) {
        _uiState.value = _uiState.value.copy(
            sosEmergencyType = type
        )
    }

    fun triggerSos(onDirectCall: (Intent) -> Unit) {
        stopSpeech()
        speak("112 emergency dialing shuru kar rahe hain.")
        val callIntent = Intent(Intent.ACTION_DIAL).apply {
            data = Uri.parse("tel:112")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        onDirectCall(callIntent)
    }

    fun buildParivaarSmsIntent(alert: SosAlertResponseDto): Intent {
        val recipients = alert.notifiedPhoneNumbers.joinToString(";")
        return Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("smsto:$recipients")
            putExtra("sms_body", alert.alertMessagePayload)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    }

    fun buildExternalUriIntent(url: String): Intent {
        return Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    }

    fun simulateSosOfflineFailure() {
        stopSpeech()
        val errMsg = "Internet sampark vifal raha, parantu ghabrayein nahi. Aap seedha 112 par call kar sakte hain."
        _uiState.update {
            it.copy(
                sosState = SosEmergencyState.ERROR_OFFLINE_FALLBACK,
                sosAlertResponse = null,
                sosErrorReason = "Simulated Offline / Server Unreachable (HTTP 503) — Direct 112 Fallback Active",
                assistantFeedback = errMsg,
                statusMessage = "OFFLINE_112_FALLBACK_ACTIVE"
            )
        }
        speak(errMsg)
    }

    fun triggerSosAlertBackend(isTestMode: Boolean, onComplete: (String) -> Unit = {}) {
        _uiState.value = _uiState.value.copy(
            sosState = SosEmergencyState.DISPATCHING,
            statusMessage = "SOS Alert bheja ja raha hai..."
        )
        viewModelScope.launch {
            try {
                val token = preferences.authToken.firstOrNull() ?: ""
                val selectedType = _uiState.value.sosEmergencyType
                val resp = ApiClient.apiService.triggerSosAlert(
                    token = "Bearer $token",
                    req = SosAlertRequestDto(
                        isTestMode = isTestMode,
                        emergencyType = selectedType,
                        locationName = "Indiranagar, Bengaluru (Elder Residence)"
                    )
                )
                if (resp.isSuccessful && resp.body() != null) {
                    val alert = resp.body()!!
                    val msg = if (alert.isTestMode) {
                        "Test Mode SOS Safal: Caregiver alert payload generated (${alert.notifiedContactsCount} contacts)."
                    } else {
                        "Emergency SOS Alert bheja gaya: 112 aur parivar ko soochit kiya gaya."
                    }
                    _uiState.value = _uiState.value.copy(
                        sosState = if (alert.isTestMode) SosEmergencyState.DISPATCHED_TEST else SosEmergencyState.DISPATCHED_LIVE,
                        sosAlertResponse = alert,
                        sosErrorReason = null,
                        assistantFeedback = msg,
                        statusMessage = alert.status
                    )
                    speak(msg)
                    onComplete(alert.alertMessagePayload)
                } else {
                    val errMsg = "SOS server sampark vifal raha (HTTP ${resp.code()}). Direct 112 dial karein."
                    _uiState.value = _uiState.value.copy(
                        sosState = SosEmergencyState.ERROR_OFFLINE_FALLBACK,
                        sosAlertResponse = null,
                        sosErrorReason = errMsg,
                        assistantFeedback = errMsg,
                        statusMessage = "OFFLINE_112_FALLBACK_ACTIVE"
                    )
                    speak(errMsg)
                    onComplete(errMsg)
                }
            } catch (e: Exception) {
                val errMsg = "SOS network error: ${e.localizedMessage ?: "Offline"}. Direct 112 dial karein."
                _uiState.value = _uiState.value.copy(
                    sosState = SosEmergencyState.ERROR_OFFLINE_FALLBACK,
                    sosAlertResponse = null,
                    sosErrorReason = errMsg,
                    assistantFeedback = errMsg,
                    statusMessage = "OFFLINE_112_FALLBACK_ACTIVE"
                )
                speak(errMsg)
                onComplete(errMsg)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopSpeech()
        isTtsReady = false
        tts?.setOnUtteranceProgressListener(null)
        tts?.shutdown()
        tts = null
    }
}
