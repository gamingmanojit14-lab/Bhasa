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
 * Lifecycle-safe wrapper around Android's on-device [SpeechRecognizer].
 * Prefers offline speech recognition when installed on the device.
 */
class VoiceInputController(
    context: Context,
    private val onListeningChanged: (Boolean) -> Unit,
    private val onPartialResult: (String) -> Unit,
    private val onFinalResult: (String) -> Unit,
    private val onErrorMessage: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var isListening = false

    fun start(languageCode: String) {
        if (isListening) {
            stop()
            return
        }

        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            onErrorMessage(appContext.getString(R.string.voice_error_unavailable))
            return
        }

        releaseRecognizer()
        val recognizer = try {
            SpeechRecognizer.createSpeechRecognizer(appContext)
        } catch (_: Exception) {
            onErrorMessage(appContext.getString(R.string.voice_error_unavailable))
            return
        }

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                isListening = true
                onListeningChanged(true)
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                isListening = false
                onListeningChanged(false)
            }

            override fun onError(error: Int) {
                isListening = false
                onListeningChanged(false)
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

            override fun onResults(results: Bundle?) {
                isListening = false
                onListeningChanged(false)
                val best = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                if (!best.isNullOrEmpty()) {
                    onFinalResult(best)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                if (!partial.isNullOrEmpty()) {
                    onPartialResult(partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        speechRecognizer = recognizer

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, SpeechLocales.primaryTagFor(languageCode))
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, SpeechLocales.primaryTagFor(languageCode))
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }

        try {
            isListening = true
            onListeningChanged(true)
            recognizer.startListening(intent)
        } catch (_: Exception) {
            isListening = false
            onListeningChanged(false)
            onErrorMessage(appContext.getString(R.string.voice_error_generic))
        }
    }

    fun stop() {
        isListening = false
        onListeningChanged(false)
        runCatching { speechRecognizer?.stopListening() }
    }

    fun release() {
        isListening = false
        onListeningChanged(false)
        releaseRecognizer()
    }

    private fun releaseRecognizer() {
        mainHandler.post {
            runCatching { speechRecognizer?.cancel() }
            runCatching { speechRecognizer?.destroy() }
            speechRecognizer = null
        }
    }
}

/**
 * Lifecycle-safe wrapper around Android's on-device [TextToSpeech] engine.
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
    private var isSpeaking = false
    private var pendingSpeech: Pair<String, String>? = null

    init {
        tts = TextToSpeech(appContext) { status ->
            isInitialized = status == TextToSpeech.SUCCESS
            if (!isInitialized) {
                mainHandler.post {
                    onErrorMessage(appContext.getString(R.string.tts_error_unavailable))
                }
                return@TextToSpeech
            }
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    mainHandler.post {
                        isSpeaking = true
                        onSpeakingChanged(true)
                    }
                }

                override fun onDone(utteranceId: String?) {
                    mainHandler.post {
                        isSpeaking = false
                        onSpeakingChanged(false)
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    mainHandler.post {
                        isSpeaking = false
                        onSpeakingChanged(false)
                        onErrorMessage(appContext.getString(R.string.tts_error_generic))
                    }
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    mainHandler.post {
                        isSpeaking = false
                        onSpeakingChanged(false)
                        onErrorMessage(appContext.getString(R.string.tts_error_generic))
                    }
                }
            })

            pendingSpeech?.let { (text, langCode) ->
                pendingSpeech = null
                mainHandler.post { speak(text, langCode) }
            }
        }
    }

    fun toggleSpeak(text: String, languageCode: String) {
        if (isSpeaking) {
            stop()
        } else {
            speak(text, languageCode)
        }
    }

    fun speak(text: String, languageCode: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return

        val engine = tts
        if (engine == null) {
            onErrorMessage(appContext.getString(R.string.tts_error_unavailable))
            return
        }
        if (!isInitialized) {
            pendingSpeech = trimmed to languageCode
            return
        }

        val candidates = SpeechLocales.candidatesFor(languageCode)
        var languageReady = false
        for (locale in candidates) {
            val result = engine.setLanguage(locale)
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
        val status = engine.speak(trimmed, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (status != TextToSpeech.SUCCESS) {
            onErrorMessage(appContext.getString(R.string.tts_error_generic))
        }
    }

    fun stop() {
        pendingSpeech = null
        isSpeaking = false
        onSpeakingChanged(false)
        runCatching { tts?.stop() }
    }

    fun release() {
        pendingSpeech = null
        isSpeaking = false
        onSpeakingChanged(false)
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
        tts = null
        isInitialized = false
    }
}
