package com.example.data.engine

import com.example.domain.engine.TranslatorEngine
import com.example.domain.model.LanguageItem
import com.example.domain.model.SupportedLanguages
import com.example.domain.model.TranslationError
import com.example.domain.model.TranslationOutput
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.languageid.LanguageIdentifier
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MlKitTranslatorEngine @Inject constructor() : TranslatorEngine {

    private val modelManager: RemoteModelManager by lazy { RemoteModelManager.getInstance() }
    private var languageIdentifierInstance: LanguageIdentifier? = null

    private fun getOrCreateLanguageIdentifier(): LanguageIdentifier {
        return languageIdentifierInstance ?: LanguageIdentification.getClient(
            LanguageIdentificationOptions.Builder()
                .setConfidenceThreshold(0.45f)
                .build()
        ).also { languageIdentifierInstance = it }
    }

    // Keep at most 2 active native translators open to limit mmap/mlock memory pressure.
    private val translatorCache = LinkedHashMap<String, Translator>(4, 0.75f, true)
    private val translateMutex = Mutex()

    private val cachedSupportedLanguages: List<LanguageItem> by lazy {
        val mlKitCodes = TranslateLanguage.getAllLanguages().toSet()
        SupportedLanguages.all.filter { it.code in mlKitCodes }
    }

    override fun getSupportedLanguages(): List<LanguageItem> = cachedSupportedLanguages

    override suspend fun getDownloadedModelCodes(): Set<String> {
        return try {
            val models = modelManager.getDownloadedModels(TranslateRemoteModel::class.java).await()
            models.map { it.language }.toSet()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptySet()
        }
    }

    override suspend fun downloadModel(languageCode: String): Result<Unit> {
        val mlKitCode = TranslateLanguage.fromLanguageTag(languageCode)
            ?: return Result.failure(TranslationError.UnsupportedLanguagePair(languageCode, languageCode))

        return try {
            val model = TranslateRemoteModel.Builder(mlKitCode).build()
            val conditions = DownloadConditions.Builder().build()
            modelManager.download(model, conditions).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(
                TranslationError.ModelDownloadFailed(
                    languageCode = languageCode,
                    detail = e.localizedMessage
                )
            )
        }
    }

    override suspend fun deleteModel(languageCode: String): Result<Unit> {
        val mlKitCode = TranslateLanguage.fromLanguageTag(languageCode)
            ?: return Result.failure(TranslationError.ModelDeleteFailed(languageCode, "Unsupported language"))

        return try {
            val model = TranslateRemoteModel.Builder(mlKitCode).build()
            modelManager.deleteDownloadedModel(model).await()
            translateMutex.withLock {
                evictTranslatorsUsing(mlKitCode)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(
                TranslationError.ModelDeleteFailed(
                    languageCode = languageCode,
                    detail = e.localizedMessage
                )
            )
        }
    }

    override suspend fun detectLanguage(text: String): String? {
        if (text.isBlank()) return null
        return try {
            val rawCode = getOrCreateLanguageIdentifier().identifyLanguage(text).await()
            if (rawCode == "und") return null
            val normalized = normalizeLanguageTag(rawCode)
            val mlKitCode = TranslateLanguage.fromLanguageTag(normalized)
            if (mlKitCode != null && SupportedLanguages.isSupported(mlKitCode)) {
                mlKitCode
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun translate(
        text: String,
        sourceLanguageCode: String,
        targetLanguageCode: String
    ): Result<TranslationOutput> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(TranslationError.EmptyInput)
        }

        val sourceCode = TranslateLanguage.fromLanguageTag(sourceLanguageCode)
        val targetCode = TranslateLanguage.fromLanguageTag(targetLanguageCode)
        if (sourceCode == null || targetCode == null) {
            return Result.failure(
                TranslationError.UnsupportedLanguagePair(sourceLanguageCode, targetLanguageCode)
            )
        }

        if (sourceCode == targetCode) {
            return Result.success(
                TranslationOutput(
                    sourceText = trimmed,
                    translatedText = trimmed,
                    sourceLanguageCode = sourceCode,
                    targetLanguageCode = targetCode
                )
            )
        }

        // Strict offline guard: check only the two requested models, never trigger silent downloads.
        val missing = buildList {
            if (!isModelDownloadedSafe(sourceCode)) add(sourceCode)
            if (!isModelDownloadedSafe(targetCode)) add(targetCode)
        }
        if (missing.isNotEmpty()) {
            return Result.failure(TranslationError.ModelNotDownloaded(missing))
        }

        return try {
            val translated = translateMutex.withLock {
                val translator = getOrCreateTranslatorLocked(sourceCode, targetCode)
                translator.translate(trimmed).await()
            }
            Result.success(
                TranslationOutput(
                    sourceText = trimmed,
                    translatedText = translated,
                    sourceLanguageCode = sourceCode,
                    targetLanguageCode = targetCode
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(TranslationError.TranslationFailed(e.localizedMessage))
        }
    }

    override fun close() {
        synchronized(translatorCache) {
            translatorCache.values.forEach { translator ->
                runCatching { translator.close() }
            }
            translatorCache.clear()
        }
        languageIdentifierInstance?.let { identifier ->
            runCatching { identifier.close() }
        }
        languageIdentifierInstance = null
    }

    private suspend fun isModelDownloadedSafe(mlKitCode: String): Boolean {
        return try {
            val model = TranslateRemoteModel.Builder(mlKitCode).build()
            modelManager.isModelDownloaded(model).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    private fun getOrCreateTranslatorLocked(sourceCode: String, targetCode: String): Translator {
        val key = "${sourceCode}_$targetCode"
        synchronized(translatorCache) {
            translatorCache[key]?.let { return it }
            while (translatorCache.size >= MAX_CACHED_TRANSLATORS) {
                val eldest = translatorCache.entries.iterator().next()
                runCatching { eldest.value.close() }
                translatorCache.remove(eldest.key)
            }
            val options = TranslatorOptions.Builder()
                .setSourceLanguage(sourceCode)
                .setTargetLanguage(targetCode)
                .build()
            return Translation.getClient(options).also { translatorCache[key] = it }
        }
    }

    private fun evictTranslatorsUsing(languageCode: String) {
        synchronized(translatorCache) {
            val iterator = translatorCache.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                val parts = entry.key.split("_")
                if (languageCode in parts) {
                    runCatching { entry.value.close() }
                    iterator.remove()
                }
            }
        }
    }

    private fun normalizeLanguageTag(tag: String): String {
        val base = tag.substringBefore("-").lowercase()
        return when (base) {
            "iw" -> "he"
            "in" -> "id"
            "ji" -> "yi"
            else -> base
        }
    }

    private companion object {
        const val MAX_CACHED_TRANSLATORS = 2
    }
}
