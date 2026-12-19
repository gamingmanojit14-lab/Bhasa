package com.example.domain.model

data class TranslationOutput(
    val sourceText: String,
    val translatedText: String,
    val sourceLanguageCode: String,
    val targetLanguageCode: String,
    val wasAutoDetected: Boolean = false
)

data class HistoryItem(
    val id: Long = 0,
    val sourceText: String,
    val translatedText: String,
    val sourceLanguageCode: String,
    val targetLanguageCode: String,
    val timestamp: Long
)

enum class ThemeMode(val storageValue: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromStorage(value: String?): ThemeMode =
            entries.firstOrNull { it.storageValue == value } ?: DARK
    }
}

data class AppSettings(
    val defaultSourceLanguageCode: String = SupportedLanguages.BANGLA_CODE,
    val defaultTargetLanguageCode: String = SupportedLanguages.ENGLISH_CODE,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val instantTranslateEnabled: Boolean = true
)

sealed class TranslationError : Exception() {
    data object EmptyInput : TranslationError()

    data class ModelNotDownloaded(
        val languageCodes: List<String>
    ) : TranslationError()

    data object NoInternetForDownload : TranslationError()

    data class ModelDownloadFailed(
        val languageCode: String,
        val detail: String? = null
    ) : TranslationError()

    data class ModelDeleteFailed(
        val languageCode: String,
        val detail: String? = null
    ) : TranslationError()

    data class UnsupportedLanguagePair(
        val sourceCode: String,
        val targetCode: String
    ) : TranslationError()

    data object AutoDetectFailed : TranslationError()

    data class TranslationFailed(
        val detail: String? = null
    ) : TranslationError()
}
