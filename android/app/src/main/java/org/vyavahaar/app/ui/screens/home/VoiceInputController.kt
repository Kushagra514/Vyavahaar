package org.vyavahaar.app.ui.screens.home

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat

data class VoiceInputCallbacks(
    val onPartialResult: (String) -> Unit = {},
    val onResult: (String, String?) -> Unit,
    val onSilence: () -> Unit,
    val onPermissionDenied: () -> Unit,
    val onError: (String) -> Unit,
    val onFallbackToActivityIntent: (String) -> Unit
)

/**
 * Manages SpeechRecognizer lifecycle with safe fallback chain:
 * 1. On-device SpeechRecognizer (API 33+ when available AND both hi-IN and en-IN models are installed)
 * 2. Regular SpeechRecognizer (with API 34+ language-switching extras when supported)
 * 3. Final fallback to ACTION_RECOGNIZE_SPEECH activity launcher
 *
 * Always destroys the previous SpeechRecognizer before creating a new one and on cancel/dispose
 * to prevent microphone leaks and stale listener callbacks.
 */
class VoiceInputController(
    context: Context,
    private val callbacks: VoiceInputCallbacks
) {
    companion object {
        private const val TAG = "VyavahaarVoice"
        private val SWITCH_LANGUAGES = listOf("hi-IN", "en-IN")
    }

    private val appContext = context.applicationContext
    private var activeRecognizer: SpeechRecognizer? = null
    private var activeSessionId: Long = 0L
    private var lastDetectedLanguage: String? = null
    private var isDisposed: Boolean = false
    private val downloadRequestedLanguages = mutableSetOf<String>()

    var isUsingServiceRecognizer: Boolean = false
        private set

    fun startListening(preferredLanguage: String) {
        if (isDisposed) return

        val primaryLanguage = resolvePrimaryLanguage(preferredLanguage)
        val sessionId = ++activeSessionId
        lastDetectedLanguage = null
        releaseRecognizer()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)
        ) {
            startWithOnDeviceCheck(sessionId, primaryLanguage)
        } else {
            startWithRegularRecognizer(
                sessionId = sessionId,
                primaryLanguage = primaryLanguage,
                enableLanguageSwitch = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
            )
        }
    }

    fun cancel() {
        ++activeSessionId
        releaseRecognizer()
    }

    fun destroy() {
        isDisposed = true
        ++activeSessionId
        releaseRecognizer()
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun startWithOnDeviceCheck(sessionId: Long, primaryLanguage: String) {
        val onDeviceRecognizer = try {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to create on-device SpeechRecognizer; falling back", e)
            startWithRegularRecognizer(
                sessionId = sessionId,
                primaryLanguage = primaryLanguage,
                enableLanguageSwitch = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
            )
            return
        }

        activeRecognizer = onDeviceRecognizer
        isUsingServiceRecognizer = true

        val probeIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, primaryLanguage)
        }

        try {
            onDeviceRecognizer.checkRecognitionSupport(
                probeIntent,
                ContextCompat.getMainExecutor(appContext),
                object : RecognitionSupportCallback {
                    override fun onSupportResult(recognitionSupport: RecognitionSupport) {
                        if (sessionId != activeSessionId || isDisposed) return

                        val installed = recognitionSupport.installedOnDeviceLanguages
                        val pending = recognitionSupport.pendingOnDeviceLanguages
                        val supported = recognitionSupport.supportedOnDeviceLanguages
                        Log.d(
                            TAG,
                            "On-device support: installed=$installed, pending=$pending, supported=$supported"
                        )

                        val installedNormalized = installed.map { it.lowercase() }.toSet()
                        val pendingNormalized = pending.map { it.lowercase() }.toSet()
                        val supportedNormalized = supported.map { it.lowercase() }.toSet()

                        val missingLanguages = SWITCH_LANGUAGES.filter { lang ->
                            lang.lowercase() !in installedNormalized
                        }

                        // Trigger model downloads for any missing supported language not already pending
                        for (lang in missingLanguages) {
                            val key = lang.lowercase()
                            if (key in supportedNormalized &&
                                key !in pendingNormalized &&
                                downloadRequestedLanguages.add(key)
                            ) {
                                try {
                                    Log.i(TAG, "Triggering on-device model download for $lang")
                                    val downloadIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
                                    }
                                    onDeviceRecognizer.triggerModelDownload(downloadIntent)
                                } catch (e: Exception) {
                                    Log.w(TAG, "Failed to trigger model download for $lang", e)
                                }
                            }
                        }

                        if (missingLanguages.isEmpty()) {
                            Log.d(TAG, "Both hi-IN and en-IN installed on-device; starting on-device recognizer")
                            beginListening(
                                recognizer = onDeviceRecognizer,
                                sessionId = sessionId,
                                primaryLanguage = primaryLanguage,
                                isOnDevice = true,
                                enableLanguageSwitch = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
                            )
                        } else {
                            Log.i(
                                TAG,
                                "Missing on-device models $missingLanguages; falling back to regular SpeechRecognizer"
                            )
                            releaseRecognizer()
                            startWithRegularRecognizer(
                                sessionId = sessionId,
                                primaryLanguage = primaryLanguage,
                                enableLanguageSwitch = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
                            )
                        }
                    }

                    override fun onError(error: Int) {
                        if (sessionId != activeSessionId || isDisposed) return
                        Log.w(TAG, "checkRecognitionSupport error=$error; falling back to regular SpeechRecognizer")
                        releaseRecognizer()
                        startWithRegularRecognizer(
                            sessionId = sessionId,
                            primaryLanguage = primaryLanguage,
                            enableLanguageSwitch = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
                        )
                    }
                }
            )
        } catch (e: Exception) {
            Log.w(TAG, "checkRecognitionSupport threw; falling back to regular SpeechRecognizer", e)
            releaseRecognizer()
            startWithRegularRecognizer(
                sessionId = sessionId,
                primaryLanguage = primaryLanguage,
                enableLanguageSwitch = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
            )
        }
    }

    private fun startWithRegularRecognizer(
        sessionId: Long,
        primaryLanguage: String,
        enableLanguageSwitch: Boolean
    ) {
        if (sessionId != activeSessionId || isDisposed) return

        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            Log.i(TAG, "Regular SpeechRecognizer unavailable; falling back to ACTION_RECOGNIZE_SPEECH")
            releaseRecognizer()
            callbacks.onFallbackToActivityIntent(primaryLanguage)
            return
        }

        val recognizer = try {
            SpeechRecognizer.createSpeechRecognizer(appContext)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to create regular SpeechRecognizer; falling back to ACTION_RECOGNIZE_SPEECH", e)
            releaseRecognizer()
            callbacks.onFallbackToActivityIntent(primaryLanguage)
            return
        }

        activeRecognizer = recognizer
        isUsingServiceRecognizer = true
        beginListening(
            recognizer = recognizer,
            sessionId = sessionId,
            primaryLanguage = primaryLanguage,
            isOnDevice = false,
            enableLanguageSwitch = enableLanguageSwitch
        )
    }

    private fun beginListening(
        recognizer: SpeechRecognizer,
        sessionId: Long,
        primaryLanguage: String,
        isOnDevice: Boolean,
        enableLanguageSwitch: Boolean
    ) {
        if (sessionId != activeSessionId || isDisposed) {
            releaseRecognizer()
            return
        }

        val intent = buildRecognizerIntent(primaryLanguage, enableLanguageSwitch)
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (sessionId != activeSessionId || isDisposed) return
                Log.d(
                    TAG,
                    "onReadyForSpeech (onDevice=$isOnDevice, primary=$primaryLanguage, switch=$enableLanguageSwitch)"
                )
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onPartialResults(partialResults: Bundle?) {
                if (sessionId != activeSessionId || isDisposed) return
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                if (!partial.isNullOrBlank()) {
                    callbacks.onPartialResult(partial)
                }
            }
            override fun onEvent(eventType: Int, params: Bundle?) = Unit

            override fun onLanguageDetection(results: Bundle) {
                if (sessionId != activeSessionId || isDisposed) return
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val detected = results.getString(SpeechRecognizer.DETECTED_LANGUAGE)
                    if (!detected.isNullOrBlank()) {
                        lastDetectedLanguage = detected
                    }
                    val confidence = results.getInt(
                        SpeechRecognizer.LANGUAGE_DETECTION_CONFIDENCE_LEVEL,
                        SpeechRecognizer.LANGUAGE_DETECTION_CONFIDENCE_LEVEL_UNKNOWN
                    )
                    val switchResult = results.getInt(
                        SpeechRecognizer.LANGUAGE_SWITCH_RESULT,
                        SpeechRecognizer.LANGUAGE_SWITCH_RESULT_NOT_ATTEMPTED
                    )
                    Log.d(
                        TAG,
                        "onLanguageDetection: detected=$detected, confidence=$confidence, switchResult=$switchResult"
                    )
                }
            }

            override fun onResults(results: Bundle?) {
                if (sessionId != activeSessionId || isDisposed) return
                val detectedLang = lastDetectedLanguage
                releaseRecognizer()
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val spokenText = matches?.firstOrNull()
                Log.d(TAG, "onResults (onDevice=$isOnDevice, detectedLang=$detectedLang): matches=$matches")
                if (!spokenText.isNullOrBlank()) {
                    callbacks.onResult(spokenText, detectedLang)
                } else {
                    callbacks.onSilence()
                }
            }

            override fun onError(error: Int) {
                if (sessionId != activeSessionId || isDisposed) return
                Log.w(TAG, "onError (onDevice=$isOnDevice, switch=$enableLanguageSwitch): code=$error")
                releaseRecognizer()

                val isLanguageConfigError =
                    error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                        error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE

                if (isLanguageConfigError && isOnDevice) {
                    Log.i(TAG, "On-device language error=$error; falling back to regular SpeechRecognizer")
                    startWithRegularRecognizer(
                        sessionId = sessionId,
                        primaryLanguage = primaryLanguage,
                        enableLanguageSwitch = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
                    )
                    return
                }

                if (isLanguageConfigError && enableLanguageSwitch) {
                    Log.i(TAG, "Language switch unsupported (code=$error); retrying regular recognizer without switch")
                    startWithRegularRecognizer(
                        sessionId = sessionId,
                        primaryLanguage = primaryLanguage,
                        enableLanguageSwitch = false
                    )
                    return
                }

                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> callbacks.onSilence()
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> callbacks.onPermissionDenied()
                    else -> callbacks.onError(mapErrorMessage(error))
                }
            }
        })

        try {
            recognizer.startListening(intent)
        } catch (e: Exception) {
            Log.w(TAG, "startListening failed (onDevice=$isOnDevice)", e)
            releaseRecognizer()
            if (isOnDevice) {
                startWithRegularRecognizer(
                    sessionId = sessionId,
                    primaryLanguage = primaryLanguage,
                    enableLanguageSwitch = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
                )
            } else {
                callbacks.onFallbackToActivityIntent(primaryLanguage)
            }
        }
    }

    private fun buildRecognizerIntent(
        primaryLanguage: String,
        enableLanguageSwitch: Boolean
    ): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, primaryLanguage)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true)
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES,
                    ArrayList(SWITCH_LANGUAGES)
                )
            }
            if (enableLanguageSwitch && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                putExtra(
                    RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH,
                    RecognizerIntent.LANGUAGE_SWITCH_QUICK_RESPONSE
                )
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES,
                    ArrayList(SWITCH_LANGUAGES)
                )
            }
        }
    }

    private fun releaseRecognizer() {
        val recognizer = activeRecognizer
        activeRecognizer = null
        isUsingServiceRecognizer = false
        if (recognizer != null) {
            try {
                recognizer.cancel()
            } catch (_: Exception) {
            }
            try {
                recognizer.destroy()
            } catch (_: Exception) {
            }
        }
    }

    private fun resolvePrimaryLanguage(preferredLanguage: String): String {
        return if (preferredLanguage.lowercase().startsWith("en")) "en-IN" else "hi-IN"
    }

    private fun mapErrorMessage(error: Int): String {
        return when (error) {
            SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
            SpeechRecognizer.ERROR_CLIENT -> "Speech recognizer client error."
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error during speech recognition."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy. Please try again."
            SpeechRecognizer.ERROR_SERVER,
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> "Speech recognition service unavailable."
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "Selected speech language is not supported."
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "Selected speech language is currently unavailable."
            else -> "Speech recognition failed (error $error)."
        }
    }
}
