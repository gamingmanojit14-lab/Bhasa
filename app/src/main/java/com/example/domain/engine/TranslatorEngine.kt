package com.example.domain.engine

import com.example.domain.model.LanguageItem
import com.example.domain.model.TranslationOutput

/**
 * Engine abstraction decoupling translation, language identification, and model management
 * from any specific SDK. Allows swapping ML Kit for ONNX Runtime / MarianNMT later without
 * modifying repositories, ViewModels, or UI code.
 */
interface TranslatorEngine {

    /**
     * Returns all languages supported by the backing on-device translation engine.
     */
    fun getSupportedLanguages(): List<LanguageItem>

    /**
     * Returns the set of BCP-47 language codes whose models are currently stored on device.
     */
    suspend fun getDownloadedModelCodes(): Set<String>

    /**
     * Downloads the on-device model for the given language code.
     * Requires an active internet connection.
     */
    suspend fun downloadModel(languageCode: String): Result<Unit>

    /**
     * Deletes a previously downloaded on-device model from local storage.
     */
    suspend fun deleteModel(languageCode: String): Result<Unit>

    /**
     * Identifies the source language of [text] completely on device.
     * Returns the matching supported BCP-47 language code, or null if undetermined.
     */
    suspend fun detectLanguage(text: String): String?

    /**
     * Translates [text] from [sourceLanguageCode] to [targetLanguageCode] strictly offline.
     * Must NOT silently download models; returns [Result.failure] with a typed
     * [com.example.domain.model.TranslationError] if required models are missing.
     */
    suspend fun translate(
        text: String,
        sourceLanguageCode: String,
        targetLanguageCode: String
    ): Result<TranslationOutput>

    /**
     * Releases native resources and cached translator handles.
     */
    fun close()
}
