package com.example

import com.example.data.local.db.TranslationHistoryDao
import com.example.data.local.db.TranslationHistoryEntity
import com.example.data.local.preferences.SettingsPreferences
import com.example.data.network.NetworkMonitor
import com.example.domain.engine.TranslatorEngine
import com.example.domain.model.AppSettings
import com.example.domain.model.LanguageItem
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

class FakeTranslatorEngine(
    private val initialDownloaded: Set<String> = emptySet()
) : TranslatorEngine {

    val downloadedCodes = initialDownloaded.toMutableSet()
    var shouldFailDownload: Boolean = false
    var detectedLanguageResult: String? = SupportedLanguages.BANGLA_CODE
    var translations: Map<Triple<String, String, String>, String> = mapOf(
        Triple("কেমন আছেন?", "bn", "en") to "How are you?",
        Triple("How are you?", "en", "bn") to "কেমন আছেন?"
    )

    override fun getSupportedLanguages(): List<LanguageItem> = SupportedLanguages.all

    override suspend fun getDownloadedModelCodes(): Set<String> = downloadedCodes.toSet()

    override suspend fun downloadModel(languageCode: String): Result<Unit> {
        if (shouldFailDownload) {
            return Result.failure(TranslationError.ModelDownloadFailed(languageCode, "Network error"))
        }
        downloadedCodes.add(languageCode)
        return Result.success(Unit)
    }

    override suspend fun deleteModel(languageCode: String): Result<Unit> {
        downloadedCodes.remove(languageCode)
        return Result.success(Unit)
    }

    override suspend fun detectLanguage(text: String): String? = detectedLanguageResult

    override suspend fun translate(
        text: String,
        sourceLanguageCode: String,
        targetLanguageCode: String
    ): Result<TranslationOutput> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return Result.failure(TranslationError.EmptyInput)

        val missing = buildList {
            if (sourceLanguageCode !in downloadedCodes) add(sourceLanguageCode)
            if (targetLanguageCode !in downloadedCodes) add(targetLanguageCode)
        }
        if (missing.isNotEmpty()) {
            return Result.failure(TranslationError.ModelNotDownloaded(missing))
        }

        val translated = translations[Triple(trimmed, sourceLanguageCode, targetLanguageCode)]
            ?: "[$targetLanguageCode] $trimmed"

        return Result.success(
            TranslationOutput(
                sourceText = trimmed,
                translatedText = translated,
                sourceLanguageCode = sourceLanguageCode,
                targetLanguageCode = targetLanguageCode
            )
        )
    }

    override fun close() = Unit
}

class FakeHistoryDao : TranslationHistoryDao {
    private var nextId = 1L
    private val items = MutableStateFlow<List<TranslationHistoryEntity>>(emptyList())

    override fun observeAll(): Flow<List<TranslationHistoryEntity>> =
        items.map { list -> list.sortedByDescending { it.timestamp } }

    override suspend fun insert(entity: TranslationHistoryEntity): Long {
        val id = if (entity.id == 0L) nextId++ else entity.id
        items.update { it + entity.copy(id = id) }
        return id
    }

    override suspend fun deleteById(id: Long) {
        items.update { list -> list.filterNot { it.id == id } }
    }

    override suspend fun clearAll() {
        items.value = emptyList()
    }
}

class FakeSettingsPreferences(
    initial: AppSettings = AppSettings()
) : SettingsPreferences {
    private val _settings = MutableStateFlow(initial)
    override val settingsFlow: Flow<AppSettings> = _settings.asStateFlow()

    override suspend fun setDefaultSourceLanguage(code: String) {
        _settings.update { it.copy(defaultSourceLanguageCode = code) }
    }

    override suspend fun setDefaultTargetLanguage(code: String) {
        _settings.update { it.copy(defaultTargetLanguageCode = code) }
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        _settings.update { it.copy(themeMode = mode) }
    }

    override suspend fun setInstantTranslateEnabled(enabled: Boolean) {
        _settings.update { it.copy(instantTranslateEnabled = enabled) }
    }
}

class FakeNetworkMonitor(initialOnline: Boolean = true) : NetworkMonitor {
    private val _isOnline = MutableStateFlow(initialOnline)
    override val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    override fun checkIsOnline(): Boolean = _isOnline.value

    fun setOnline(online: Boolean) {
        _isOnline.value = online
    }
}
