package com.example.ui.components

import android.content.Context
import com.example.R
import com.example.domain.model.SupportedLanguages
import com.example.domain.model.TranslationError

fun TranslationError.toUserMessage(context: Context): String {
    return when (this) {
        is TranslationError.EmptyInput -> context.getString(R.string.error_empty_input)
        is TranslationError.ModelNotDownloaded -> {
            if (languageCodes.size >= 2) {
                context.getString(
                    R.string.error_models_not_downloaded,
                    SupportedLanguages.displayNameFor(languageCodes[0]),
                    SupportedLanguages.displayNameFor(languageCodes[1])
                )
            } else {
                val name = SupportedLanguages.displayNameFor(languageCodes.firstOrNull().orEmpty())
                context.getString(R.string.error_model_not_downloaded, name)
            }
        }
        is TranslationError.NoInternetForDownload ->
            context.getString(R.string.error_no_internet_download)
        is TranslationError.ModelDownloadFailed ->
            context.getString(
                R.string.error_model_download_failed,
                SupportedLanguages.displayNameFor(languageCode)
            )
        is TranslationError.ModelDeleteFailed ->
            context.getString(
                R.string.error_model_delete_failed,
                SupportedLanguages.displayNameFor(languageCode)
            )
        is TranslationError.UnsupportedLanguagePair ->
            context.getString(R.string.error_unsupported_pair)
        is TranslationError.AutoDetectFailed ->
            context.getString(R.string.error_auto_detect_failed)
        is TranslationError.TranslationFailed ->
            context.getString(R.string.error_translation_failed)
    }
}
