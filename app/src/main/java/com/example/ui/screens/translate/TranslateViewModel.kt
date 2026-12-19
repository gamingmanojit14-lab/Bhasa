package com.example.ui.screens.translate

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.TranslationRepository
import com.example.domain.model.HistoryItem
import com.example.domain.model.LanguageItem
import com.example.domain.model.ModelStatus
import com.example.domain.model.SupportedLanguages
import com.example.domain.model.TranslationError
import com.example.domain.model.TranslationOutput
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TranslateUiState(
    val sourceLanguageCode: String = SupportedLanguages.BANGLA_CODE,
    val targetLanguageCode: String = SupportedLanguages.ENGLISH_CODE,
    val sourceText: String = "",
    val translatedText: String = "",
    val detectedSourceLanguageCode: String? = null,
    val isTranslating: Boolean = false,
    val isOnline: Boolean = false,
    val instantTranslateEnabled: Boolean = true,
    val modelStatuses: Map<String, ModelStatus> = emptyMap(),
    val supportedLanguages: List<LanguageItem> = SupportedLanguages.all,
    val error: TranslationError? = null,
    val hasTranslatedResult: Boolean = false
) {
    val isPairOfflineReady: Boolean
        get() {
            val targetReady = modelStatuses[targetLanguageCode] == ModelStatus.DOWNLOADED
            if (sourceLanguageCode == SupportedLanguages.AUTO_DETECT_CODE) {
                val detected = detectedSourceLanguageCode
                return if (detected != null) {
                    modelStatuses[detected] == ModelStatus.DOWNLOADED && targetReady
                } else {
                    targetReady && modelStatuses.values.any { it == ModelStatus.DOWNLOADED }
                }
            }
            return modelStatuses[sourceLanguageCode] == ModelStatus.DOWNLOADED && targetReady
        }

    val missingModelCodes: List<String>
        get() = (error as? TranslationError.ModelNotDownloaded)?.languageCodes.orEmpty()

    val isDownloadingMissingModel: Boolean
        get() = missingModelCodes.any { modelStatuses[it] == ModelStatus.DOWNLOADING }

    val canSwap: Boolean
        get() = if (sourceLanguageCode == SupportedLanguages.AUTO_DETECT_CODE) {
            detectedSourceLanguageCode != null
        } else {
            true
        }
}

@HiltViewModel
class TranslateViewModel @Inject constructor(
    private val repository: TranslationRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        TranslateUiState(
            supportedLanguages = repository.getSupportedLanguages(),
            isOnline = repository.isOnline.value,
            modelStatuses = repository.modelStatuses.value
        )
    )
    val uiState: StateFlow<TranslateUiState> = _uiState.asStateFlow()

    private var defaultsApplied = false
    private var instantTranslateJob: Job? = null
    private var activeTranslationJob: Job? = null
    private var lastSavedKey: Triple<String, String, String>? = null

    init {
        viewModelScope.launch {
            repository.settingsFlow.collect { settings ->
                val wasInstantEnabled = _uiState.value.instantTranslateEnabled
                _uiState.update { state ->
                    if (!defaultsApplied && state.sourceText.isEmpty() && !state.hasTranslatedResult) {
                        defaultsApplied = true
                        state.copy(
                            sourceLanguageCode = settings.defaultSourceLanguageCode,
                            targetLanguageCode = settings.defaultTargetLanguageCode,
                            instantTranslateEnabled = settings.instantTranslateEnabled
                        )
                    } else {
                        defaultsApplied = true
                        state.copy(instantTranslateEnabled = settings.instantTranslateEnabled)
                    }
                }
                if (!settings.instantTranslateEnabled) {
                    instantTranslateJob?.cancel()
                } else if (!wasInstantEnabled && _uiState.value.sourceText.isNotBlank()) {
                    scheduleInstantTranslate(debounceMs = 0L)
                }
            }
        }

        viewModelScope.launch {
            repository.isOnline.collect { online ->
                _uiState.update { it.copy(isOnline = online) }
            }
        }

        viewModelScope.launch {
            repository.modelStatuses.collect { statuses ->
                _uiState.update { it.copy(modelStatuses = statuses) }
            }
        }

        viewModelScope.launch {
            repository.refreshDownloadedModels()
        }
    }

    fun onSourceTextChange(text: String) {
        instantTranslateJob?.cancel()
        if (text.isBlank()) {
            activeTranslationJob?.cancel()
            _uiState.update {
                it.copy(
                    sourceText = text,
                    translatedText = "",
                    detectedSourceLanguageCode = null,
                    hasTranslatedResult = false,
                    isTranslating = false,
                    error = null
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                sourceText = text,
                error = null,
                detectedSourceLanguageCode = it.detectedSourceLanguageCode
            )
        }

        if (_uiState.value.instantTranslateEnabled) {
            scheduleInstantTranslate(debounceMs = INSTANT_DEBOUNCE_MS)
        }
    }

    fun onClearSourceText() {
        instantTranslateJob?.cancel()
        activeTranslationJob?.cancel()
        _uiState.update {
            it.copy(
                sourceText = "",
                translatedText = "",
                detectedSourceLanguageCode = null,
                hasTranslatedResult = false,
                isTranslating = false,
                error = null
            )
        }
    }

    fun onSelectSourceLanguage(code: String) {
        _uiState.update { state ->
            // Prevent identical explicit source and target by auto-swapping when possible.
            val newTarget = if (code != SupportedLanguages.AUTO_DETECT_CODE && code == state.targetLanguageCode) {
                if (state.sourceLanguageCode != SupportedLanguages.AUTO_DETECT_CODE) {
                    state.sourceLanguageCode
                } else {
                    if (code == SupportedLanguages.ENGLISH_CODE) {
                        SupportedLanguages.BANGLA_CODE
                    } else {
                        SupportedLanguages.ENGLISH_CODE
                    }
                }
            } else {
                state.targetLanguageCode
            }
            state.copy(
                sourceLanguageCode = code,
                targetLanguageCode = newTarget,
                detectedSourceLanguageCode = null,
                error = null
            )
        }
        if (_uiState.value.instantTranslateEnabled && _uiState.value.sourceText.isNotBlank()) {
            scheduleInstantTranslate(debounceMs = 0L)
        }
    }

    fun onSelectTargetLanguage(code: String) {
        _uiState.update { state ->
            val newSource = if (code == state.sourceLanguageCode) {
                state.targetLanguageCode
            } else {
                state.sourceLanguageCode
            }
            state.copy(
                sourceLanguageCode = newSource,
                targetLanguageCode = code,
                error = null
            )
        }
        if (_uiState.value.instantTranslateEnabled && _uiState.value.sourceText.isNotBlank()) {
            scheduleInstantTranslate(debounceMs = 0L)
        }
    }

    fun onSwapLanguages() {
        instantTranslateJob?.cancel()
        activeTranslationJob?.cancel()
        _uiState.update { state ->
            val effectiveSource = if (state.sourceLanguageCode == SupportedLanguages.AUTO_DETECT_CODE) {
                state.detectedSourceLanguageCode ?: return@update state
            } else {
                state.sourceLanguageCode
            }
            val newSourceText = if (state.hasTranslatedResult && state.translatedText.isNotBlank()) {
                state.translatedText
            } else {
                state.sourceText
            }
            val newTranslatedText = if (state.hasTranslatedResult && state.translatedText.isNotBlank()) {
                state.sourceText
            } else {
                ""
            }
            state.copy(
                sourceLanguageCode = state.targetLanguageCode,
                targetLanguageCode = effectiveSource,
                sourceText = newSourceText,
                translatedText = newTranslatedText,
                detectedSourceLanguageCode = null,
                hasTranslatedResult = newTranslatedText.isNotBlank(),
                isTranslating = false,
                error = null
            )
        }
    }

    fun onApplyQuickPhrase(text: String, sourceCode: String, targetCode: String) {
        instantTranslateJob?.cancel()
        _uiState.update {
            it.copy(
                sourceText = text,
                sourceLanguageCode = sourceCode,
                targetLanguageCode = targetCode,
                detectedSourceLanguageCode = null,
                translatedText = "",
                hasTranslatedResult = false,
                error = null
            )
        }
        if (_uiState.value.instantTranslateEnabled) {
            scheduleInstantTranslate(debounceMs = 0L)
        }
    }

    fun onTranslate() {
        instantTranslateJob?.cancel()
        executeTranslation(saveToHistory = true)
    }

    fun onSaveCurrentToHistory() {
        val state = _uiState.value
        val trimmedSource = state.sourceText.trim()
        val translated = state.translatedText
        if (!state.hasTranslatedResult || trimmedSource.isEmpty() || translated.isBlank()) return

        val resolvedSource = if (state.sourceLanguageCode == SupportedLanguages.AUTO_DETECT_CODE) {
            state.detectedSourceLanguageCode ?: return
        } else {
            state.sourceLanguageCode
        }
        val key = Triple(trimmedSource, resolvedSource, state.targetLanguageCode)
        if (lastSavedKey == key) return
        lastSavedKey = key

        viewModelScope.launch {
            repository.saveHistory(
                TranslationOutput(
                    sourceText = trimmedSource,
                    translatedText = translated,
                    sourceLanguageCode = resolvedSource,
                    targetLanguageCode = state.targetLanguageCode,
                    wasAutoDetected = state.sourceLanguageCode == SupportedLanguages.AUTO_DETECT_CODE
                )
            )
        }
    }

    private fun scheduleInstantTranslate(debounceMs: Long) {
        instantTranslateJob?.cancel()
        instantTranslateJob = viewModelScope.launch {
            if (debounceMs > 0L) {
                delay(debounceMs)
            }
            if (_uiState.value.instantTranslateEnabled && _uiState.value.sourceText.isNotBlank()) {
                executeTranslation(saveToHistory = false)
            }
        }
    }

    private fun executeTranslation(saveToHistory: Boolean) {
        val current = _uiState.value
        val trimmed = current.sourceText.trim()
        if (trimmed.isEmpty()) {
            _uiState.update {
                it.copy(
                    error = TranslationError.EmptyInput,
                    translatedText = "",
                    hasTranslatedResult = false,
                    isTranslating = false
                )
            }
            return
        }

        activeTranslationJob?.cancel()
        activeTranslationJob = viewModelScope.launch {
            _uiState.update { it.copy(isTranslating = true, error = null) }
            val result = repository.translate(
                text = trimmed,
                sourceLanguageCode = current.sourceLanguageCode,
                targetLanguageCode = current.targetLanguageCode,
                saveToHistory = saveToHistory
            )
            // Ignore stale results if user already cleared or edited the input while translating.
            if (_uiState.value.sourceText.trim() != trimmed) {
                return@launch
            }
            result.onSuccess { output ->
                if (saveToHistory) {
                    lastSavedKey = Triple(
                        output.sourceText,
                        output.sourceLanguageCode,
                        output.targetLanguageCode
                    )
                }
                _uiState.update {
                    it.copy(
                        isTranslating = false,
                        translatedText = output.translatedText,
                        detectedSourceLanguageCode = if (output.wasAutoDetected) {
                            output.sourceLanguageCode
                        } else {
                            null
                        },
                        hasTranslatedResult = true,
                        error = null
                    )
                }
            }.onFailure { throwable ->
                val typedError = (throwable as? TranslationError)
                    ?: TranslationError.TranslationFailed(throwable.localizedMessage)
                _uiState.update {
                    it.copy(
                        isTranslating = false,
                        error = typedError,
                        hasTranslatedResult = false,
                        translatedText = ""
                    )
                }
            }
        }
    }

    fun onDownloadMissingModels() {
        val missing = _uiState.value.missingModelCodes
        if (missing.isEmpty()) return

        viewModelScope.launch {
            for (code in missing) {
                val res = repository.downloadModel(code)
                if (res.isFailure) {
                    val err = (res.exceptionOrNull() as? TranslationError)
                        ?: TranslationError.ModelDownloadFailed(code)
                    _uiState.update { it.copy(error = err) }
                    return@launch
                }
            }
            _uiState.update { it.copy(error = null) }
            if (_uiState.value.sourceText.isNotBlank()) {
                executeTranslation(saveToHistory = !_uiState.value.instantTranslateEnabled)
            }
        }
    }

    fun onLoadFromHistory(item: HistoryItem) {
        instantTranslateJob?.cancel()
        activeTranslationJob?.cancel()
        lastSavedKey = Triple(item.sourceText, item.sourceLanguageCode, item.targetLanguageCode)
        _uiState.update {
            it.copy(
                sourceLanguageCode = item.sourceLanguageCode,
                targetLanguageCode = item.targetLanguageCode,
                sourceText = item.sourceText,
                translatedText = item.translatedText,
                detectedSourceLanguageCode = null,
                hasTranslatedResult = true,
                isTranslating = false,
                error = null
            )
        }
    }

    fun onRefreshModels() {
        viewModelScope.launch {
            repository.refreshDownloadedModels()
        }
    }

    companion object {
        const val INSTANT_DEBOUNCE_MS = 300L
    }
}
