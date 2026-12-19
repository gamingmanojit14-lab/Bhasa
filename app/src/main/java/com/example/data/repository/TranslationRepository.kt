package com.example.data.repository

import com.example.data.local.db.TranslationHistoryDao
import com.example.data.local.db.TranslationHistoryEntity
import com.example.data.local.preferences.SettingsPreferences
import com.example.data.network.NetworkMonitor
import com.example.domain.engine.TranslatorEngine
import com.example.domain.model.AppSettings
import com.example.domain.model.HistoryItem
import com.example.domain.model.LanguageItem
import com.example.domain.model.ModelStatus
import com.example.domain.model.SupportedLanguages
import com.example.domain.model.ThemeMode
import com.example.domain.model.TranslationError
import com.example.domain.model.TranslationOutput
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

interface TranslationRepository {
    val isOnline: StateFlow<Boolean>
    val modelStatuses: StateFlow<Map<String, ModelStatus>>
    val historyFlow: Flow<List<HistoryItem>>
    val settingsFlow: Flow<AppSettings>

    fun getSupportedLanguages(): List<LanguageItem>
    suspend fun refreshDownloadedModels()
    suspend fun downloadModel(languageCode: String): Result<Unit>
    suspend fun deleteModel(languageCode: String): Result<Unit>
    suspend fun translate(
        text: String,
        sourceLanguageCode: String,
        targetLanguageCode: String,
        saveToHistory: Boolean = true
    ): Result<TranslationOutput>

    suspend fun saveHistory(output: TranslationOutput)
    suspend fun deleteHistoryItem(id: Long)
    suspend fun clearHistory()
    suspend fun setDefaultSourceLanguage(code: String)
    suspend fun setDefaultTargetLanguage(code: String)
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setInstantTranslateEnabled(enabled: Boolean)
}

@Singleton
class DefaultTranslationRepository @Inject constructor(
    private val translatorEngine: TranslatorEngine,
    private val historyDao: TranslationHistoryDao,
    private val settingsPreferences: SettingsPreferences,
    private val networkMonitor: NetworkMonitor,
    private val timeProvider: () -> Long = { System.currentTimeMillis() }
) : TranslationRepository {

    override val isOnline: StateFlow<Boolean> = networkMonitor.isOnline

    private val _modelStatuses = MutableStateFlow<Map<String, ModelStatus>>(
        translatorEngine.getSupportedLanguages().associate { it.code to ModelStatus.NOT_DOWNLOADED }
    )
    override val modelStatuses: StateFlow<Map<String, ModelStatus>> = _modelStatuses.asStateFlow()

    override val historyFlow: Flow<List<HistoryItem>> =
        historyDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override val settingsFlow: Flow<AppSettings> = settingsPreferences.settingsFlow

    override fun getSupportedLanguages(): List<LanguageItem> =
        translatorEngine.getSupportedLanguages()

    override suspend fun refreshDownloadedModels() {
        val downloaded = translatorEngine.getDownloadedModelCodes()
        _modelStatuses.update { current ->
            val supported = translatorEngine.getSupportedLanguages()
            supported.associate { lang ->
                val status = when {
                    current[lang.code] == ModelStatus.DOWNLOADING -> ModelStatus.DOWNLOADING
                    lang.code in downloaded -> ModelStatus.DOWNLOADED
                    else -> ModelStatus.NOT_DOWNLOADED
                }
                lang.code to status
            }
        }
    }

    override suspend fun downloadModel(languageCode: String): Result<Unit> {
        if (!networkMonitor.checkIsOnline()) {
            return Result.failure(TranslationError.NoInternetForDownload)
        }
        if (_modelStatuses.value[languageCode] == ModelStatus.DOWNLOADING) {
            return Result.success(Unit)
        }

        _modelStatuses.update { it + (languageCode to ModelStatus.DOWNLOADING) }
        val result = translatorEngine.downloadModel(languageCode)
        _modelStatuses.update {
            it + (languageCode to if (result.isSuccess) ModelStatus.DOWNLOADED else ModelStatus.NOT_DOWNLOADED)
        }
        return result
    }

    override suspend fun deleteModel(languageCode: String): Result<Unit> {
        val result = translatorEngine.deleteModel(languageCode)
        if (result.isSuccess) {
            _modelStatuses.update { it + (languageCode to ModelStatus.NOT_DOWNLOADED) }
        }
        return result
    }

    override suspend fun translate(
        text: String,
        sourceLanguageCode: String,
        targetLanguageCode: String,
        saveToHistory: Boolean
    ): Result<TranslationOutput> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(TranslationError.EmptyInput)
        }

        val wasAutoDetected = sourceLanguageCode == SupportedLanguages.AUTO_DETECT_CODE
        val resolvedSource = if (wasAutoDetected) {
            translatorEngine.detectLanguage(trimmed)
                ?: return Result.failure(TranslationError.AutoDetectFailed)
        } else {
            sourceLanguageCode
        }

        val result = translatorEngine.translate(
            text = trimmed,
            sourceLanguageCode = resolvedSource,
            targetLanguageCode = targetLanguageCode
        )

        return result.map { output ->
            val finalOutput = output.copy(wasAutoDetected = wasAutoDetected)
            if (saveToHistory && trimmed.isNotEmpty() && finalOutput.translatedText.isNotBlank()) {
                saveHistory(finalOutput)
            }
            finalOutput
        }
    }

    override suspend fun saveHistory(output: TranslationOutput) {
        if (output.sourceText.isBlank() || output.translatedText.isBlank()) return
        historyDao.insert(
            TranslationHistoryEntity(
                sourceText = output.sourceText,
                translatedText = output.translatedText,
                sourceLanguageCode = output.sourceLanguageCode,
                targetLanguageCode = output.targetLanguageCode,
                timestamp = timeProvider()
            )
        )
    }

    override suspend fun deleteHistoryItem(id: Long) {
        historyDao.deleteById(id)
    }

    override suspend fun clearHistory() {
        historyDao.clearAll()
    }

    override suspend fun setDefaultSourceLanguage(code: String) {
        settingsPreferences.setDefaultSourceLanguage(code)
    }

    override suspend fun setDefaultTargetLanguage(code: String) {
        settingsPreferences.setDefaultTargetLanguage(code)
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        settingsPreferences.setThemeMode(mode)
    }

    override suspend fun setInstantTranslateEnabled(enabled: Boolean) {
        settingsPreferences.setInstantTranslateEnabled(enabled)
    }
}
