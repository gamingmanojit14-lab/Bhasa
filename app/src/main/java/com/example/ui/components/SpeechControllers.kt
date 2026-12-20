package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.R
import com.example.domain.model.SupportedLanguages
import java.util.Locale
import java.util.UUID

/**
 * Maps app BCP-47 language codes to preferred [Locale] values for SpeechRecognizer and TTS.
 */
object SpeechLocales {
    fun candidatesFor(languageCode: String): List<Locale> {
        return when (languageCode.lowercase()) {
            SupportedLanguages.AUTO_DETECT_CODE -> listOf(Locale.getDefault())
            "bn" -> listOf(Locale.forLanguageTag("bn-BD"), Locale.forLanguageTag("bn-IN"))
            "en" -> listOf(Locale.US, Locale.UK)
            "hi" -> listOf(Locale.forLanguageTag("hi-IN"))
            "ur" -> listOf(Locale.forLanguageTag("ur-PK"), Locale.forLanguageTag("ur-IN"))
            "ar" -> listOf(Locale.forLanguageTag("ar-SA"), Locale.forLanguageTag("ar"))
            "zh" -> listOf(Locale.SIMPLIFIED_CHINESE, Locale.CHINESE)
            "pt" -> listOf(Locale.forLanguageTag("pt-BR"), Locale.forLanguageTag("pt-PT"))
            "es" -> listOf(Locale.forLanguageTag("es-ES"), Locale.forLanguageTag("es-US"))
            "fr" -> listOf(Locale.FRANCE, Locale.FRENCH)
            "de" -> listOf(Locale.GERMANY, Locale.GERMAN)
            "ja" -> listOf(Locale.JAPAN, Locale.JAPANESE)
            "ko" -> listOf(Locale.KOREA, Locale.KOREAN)
            "it" -> listOf(Locale.ITALY, Locale.ITALIAN)
            "ru" -> listOf(Locale.forLanguageTag("ru-RU"))
            "tr" -> listOf(Locale.forLanguageTag("tr-TR"))
            "ta" -> listOf(Locale.forLanguageTag("ta-IN"))
            "te" -> listOf(Locale.forLanguageTag("te-IN"))
            "mr" -> listOf(Locale.forLanguageTag("mr-IN"))
            "gu" -> listOf(Locale.forLanguageTag("gu-IN"))
            "kn" -> listOf(Locale.forLanguageTag("kn-IN"))
            "id" -> listOf(Locale.forLanguageTag("id-ID"))
            "ms" -> listOf(Locale.forLanguageTag("ms-MY"))
            "vi" -> listOf(Locale.forLanguageTag("vi-VN"))
            "th" -> listOf(Locale.forLanguageTag("th-TH"))
            "fa" -> listOf(Locale.forLanguageTag("fa-IR"))
            else -> listOf(Locale.forLanguageTag(languageCode))
        }
    }

    fun primaryTagFor(languageCode: String): String {
        return candidatesFor(languageCode).first().toLanguageTag()
    }
}

/**
 * Lifecycle-safe wrapper around Android's [SpeechRecognizer].
 *
 * Fixes key reliability issues:
 * - Destroys any previous recognizer synchronously on the main thread before creating a new one
 *   (prevents an async destroy runnable from wiping out the newly started session).
 * - Guards all callbacks with a session token so stale callbacks cannot corrupt active state.
 * - Sets [RecognizerIntent.EXTRA_PREFER_OFFLINE] only when offline, avoiding failures on online
 *   devices that lack downloaded offline voice packs.
 * - Retries fallback locales (e.g. `bn-BD` -> `bn-IN`) when a regional voice pack is missing.
 * - Invokes [onFallbackToIntent] when inline [SpeechRecognizer] is unavailable or returns a
 *   service/client/busy error so the UI can fall back to the system speech prompt dialog.
 */
class VoiceInputController(
    context: Context,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onPartialResult: (String) -> Unit,
    private val onFinalResult: (String) -> Unit,
    private val onFallbackToIntent: (Intent) -> Unit,
    private val onErrorMessage: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false
    private var isUserStopped = false
    private var hasDeliveredFinal = false
    private var activeSessionId = 0
    private var currentCandidates: List<String> = emptyList()
    private var currentCandidateIndex = 0
    private var currentIsOnline = false
    private var isReleased = false

    fun start(languageCode: String, isOnline: Boolean) {
        runOnMain {
            if (isReleased) return@runOnMain
            if (isListening) {
                stop()
                return@runOnMain
            }

            currentCandidates = SpeechLocales.candidatesFor(languageCode)
                .map { it.toLanguageTag() }
                .distinct()
            currentCandidateIndex = 0
            currentIsOnline = isOnline
            isUserStopped = false
            hasDeliveredFinal = false

            if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
                launchIntentFallback(currentCandidates.first(), currentIsOnline)
                return@runOnMain
            }

            startWithCandidate(currentCandidates[currentCandidateIndex], currentIsOnline)
        }
    }

    private fun startWithCandidate(languageTag: String, isOnline: Boolean) {
        val sessionId = ++activeSessionId
        destroyRecognizerNow()

        val recognizer = try {
            SpeechRecognizer.createSpeechRecognizer(appContext)
        } catch (_: Exception) {
            setListening(false)
            launchIntentFallback(languageTag, isOnline)
            return
        }

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                runOnMain {
                    if (isReleased || sessionId != activeSessionId) return@runOnMain
                    setListening(true)
                }
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                runOnMain {
                    if (isReleased || sessionId != activeSessionId) return@runOnMain
                    setListening(false)
                }
            }

            override fun onError(error: Int) {
                runOnMain {
                    if (isReleased || sessionId != activeSessionId) return@runOnMain
                    setListening(false)

                    // Suppress expected cancellation errors when the user manually tapped stop.
                    if (isUserStopped && (
                            error == SpeechRecognizer.ERROR_NO_MATCH ||
                                error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                                error == SpeechRecognizer.ERROR_CLIENT
                            )
                    ) {
                        isUserStopped = false
                        destroyRecognizerNow()
                        return@runOnMain
                    }

                    // If a final result was already delivered, ignore trailing errors.
                    if (hasDeliveredFinal) {
                        destroyRecognizerNow()
                        return@runOnMain
                    }

                    // Try next regional locale candidate (e.g., bn-BD -> bn-IN) if language is missing.
                    if ((error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                            error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE) &&
                        currentCandidateIndex + 1 < currentCandidates.size
                    ) {
                        currentCandidateIndex++
                        startWithCandidate(currentCandidates[currentCandidateIndex], currentIsOnline)
                        return@runOnMain
                    }

                    destroyRecognizerNow()

                    // On service/client/busy errors, fall back to Android's built-in speech dialog.
                    if (error == SpeechRecognizer.ERROR_CLIENT ||
                        error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                        error == SpeechRecognizer.ERROR_SERVER ||
                        error == SpeechRecognizer.ERROR_SERVER_DISCONNECTED
                    ) {
                        launchIntentFallback(languageTag, isOnline)
                        return@runOnMain
                    }

                    val messageRes = when (error) {
                        SpeechRecognizer.ERROR_AUDIO -> R.string.voice_error_audio
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> R.string.voice_permission_denied
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> R.string.voice_error_no_speech
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> R.string.voice_error_offline_pack
                        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> R.string.voice_error_language_unavailable
                        else -> R.string.voice_error_generic
                    }
                    onErrorMessage(appContext.getString(messageRes))
                }
            }

            override fun onResults(results: Bundle?) {
                runOnMain {
                    if (isReleased || sessionId != activeSessionId) return@runOnMain
                    setListening(false)
                    if (hasDeliveredFinal) return@runOnMain

                    val best = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull { !it.isNullOrBlank() }
                        ?.trim()

                    destroyRecognizerNow()
                    if (!best.isNullOrEmpty()) {
                        hasDeliveredFinal = true
                        onFinalResult(best)
                    } else if (!isUserStopped) {
                        onErrorMessage(appContext.getString(R.string.voice_error_no_speech))
                    }
                    isUserStopped = false
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                runOnMain {
                    if (isReleased || sessionId != activeSessionId || hasDeliveredFinal || isUserStopped) {
                        return@runOnMain
                    }
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull { !it.isNullOrBlank() }
                        ?.trim()
                    if (!partial.isNullOrEmpty()) {
                        onPartialResult(partial)
                    }
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        speechRecognizer = recognizer
        val intent = buildRecognizeIntent(
            languageTag = languageTag,
            isOnline = isOnline,
            includePartialResults = true
        )

        try {
            setListening(true)
            recognizer.startListening(intent)
        } catch (_: Exception) {
            setListening(false)
            destroyRecognizerNow()
            launchIntentFallback(languageTag, isOnline)
        }
    }

    /**
     * Soft-stops listening so Android can finalize speech already spoken into [onFinalResult].
     */
    fun stop() {
        runOnMain {
            if (!isListening && speechRecognizer == null) return@runOnMain
            isUserStopped = true
            setListening(false)
            runCatching { speechRecognizer?.stopListening() }
        }
    }

    /**
     * Immediately cancels any active listening session without delivering results or errors.
     */
    fun cancel() {
        runOnMain {
            activeSessionId++
            isUserStopped = true
            setListening(false)
            destroyRecognizerNow()
        }
    }

    fun release() {
        runOnMain {
            isReleased = true
            activeSessionId++
            isUserStopped = true
            setListening(false)
            destroyRecognizerNow()
        }
    }

    private fun launchIntentFallback(languageTag: String, isOnline: Boolean) {
        val intent = buildRecognizeIntent(
            languageTag = languageTag,
            isOnline = isOnline,
            includePartialResults = false
        ).apply {
            putExtra(RecognizerIntent.EXTRA_PROMPT, appContext.getString(R.string.voice_prompt_speak))
        }
        onFallbackToIntent(intent)
    }

    private fun buildRecognizeIntent(
        languageTag: String,
        isOnline: Boolean,
        includePartialResults: Boolean
    ): Intent {
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, includePartialResults)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
            if (!isOnline) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
        }
    }

    private fun setListening(listening: Boolean) {
        if (isListening != listening) {
            isListening = listening
            onListeningChanged(listening)
        }
    }

    private fun destroyRecognizerNow() {
        val existing = speechRecognizer
        speechRecognizer = null
        if (existing != null) {
            runCatching { existing.cancel() }
            runCatching { existing.destroy() }
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}

/**
 * Lifecycle-safe wrapper around Android's on-device [TextToSpeech] engine.
 * All mutable state transitions are confined to the main thread to avoid init/release races.
 */
class TextToSpeechController(
    context: Context,
    private val onSpeakingChanged: (Boolean) -> Unit,
    private val onErrorMessage: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private var isInitializing = false
    private var isSpeaking = false
    private var isReleased = false
    private var pendingSpeech: Pair<String, String>? = null

    init {
        initEngine()
    }

    private fun initEngine() {
        if (isReleased || isInitializing) return
        isInitializing = true
        val created = try {
            TextToSpeech(appContext) { status ->
                mainHandler.post {
                    isInitializing = false
                    if (isReleased) return@post

                    isInitialized = status == TextToSpeech.SUCCESS
                    if (!isInitialized) {
                        val queued = pendingSpeech != null
                        pendingSpeech = null
                        if (queued) {
                            onErrorMessage(appContext.getString(R.string.tts_error_unavailable))
                        }
                        return@post
                    }

                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            mainHandler.post {
                                if (isReleased) return@post
                                setSpeaking(true)
                            }
                        }

                        override fun onDone(utteranceId: String?) {
                            mainHandler.post {
                                if (isReleased) return@post
                                setSpeaking(false)
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            mainHandler.post {
                                if (isReleased) return@post
                                setSpeaking(false)
                                onErrorMessage(appContext.getString(R.string.tts_error_generic))
                            }
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            mainHandler.post {
                                if (isReleased) return@post
                                setSpeaking(false)
                                onErrorMessage(appContext.getString(R.string.tts_error_generic))
                            }
                        }
                    })

                    pendingSpeech?.let { (text, langCode) ->
                        pendingSpeech = null
                        speak(text, langCode)
                    }
                }
            }
        } catch (_: Exception) {
            isInitializing = false
            isInitialized = false
            null
        }
        tts = created
    }

    fun toggleSpeak(text: String, languageCode: String) {
        if (isSpeaking) {
            stop()
        } else {
            speak(text, languageCode)
        }
    }

    fun speak(text: String, languageCode: String) {
        if (isReleased) return
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return

        if (tts == null || (!isInitialized && !isInitializing)) {
            pendingSpeech = trimmed to languageCode
            initEngine()
            if (tts == null) {
                pendingSpeech = null
                onErrorMessage(appContext.getString(R.string.tts_error_unavailable))
            }
            return
        }

        if (!isInitialized) {
            pendingSpeech = trimmed to languageCode
            return
        }

        val engine = tts ?: return
        val candidates = SpeechLocales.candidatesFor(languageCode)
        var languageReady = false
        for (locale in candidates) {
            val result = try {
                engine.setLanguage(locale)
            } catch (_: Exception) {
                TextToSpeech.LANG_NOT_SUPPORTED
            }
            if (result != TextToSpeech.LANG_MISSING_DATA &&
                result != TextToSpeech.LANG_NOT_SUPPORTED
            ) {
                languageReady = true
                break
            }
        }

        if (!languageReady) {
            val displayName = SupportedLanguages.displayNameFor(languageCode)
            onErrorMessage(appContext.getString(R.string.tts_error_language_missing, displayName))
            return
        }

        val utteranceId = UUID.randomUUID().toString()
        val status = try {
            engine.speak(trimmed, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        } catch (_: Exception) {
            TextToSpeech.ERROR
        }
        if (status != TextToSpeech.SUCCESS) {
            setSpeaking(false)
            onErrorMessage(appContext.getString(R.string.tts_error_generic))
        }
    }

    fun stop() {
        pendingSpeech = null
        setSpeaking(false)
        runCatching { tts?.stop() }
    }

    fun release() {
        isReleased = true
        pendingSpeech = null
        setSpeaking(false)
        val engine = tts
        tts = null
        isInitialized = false
        isInitializing = false
        if (engine != null) {
            runCatching { engine.stop() }
            runCatching { engine.shutdown() }
        }
    }

    private fun setSpeaking(speaking: Boolean) {
        if (isSpeaking != speaking) {
            isSpeaking = speaking
            onSpeakingChanged(speaking)
        }
    }
}
