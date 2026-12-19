package com.example

import com.example.data.repository.DefaultTranslationRepository
import com.example.domain.model.ModelStatus
import com.example.domain.model.SupportedLanguages
import com.example.domain.model.TranslationError
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationRepositoryTest {

    @Test
    fun translate_whenModelsMissing_returnsModelNotDownloaded() = runTest {
        val repo = DefaultTranslationRepository(
            translatorEngine = FakeTranslatorEngine(),
            historyDao = FakeHistoryDao(),
            settingsPreferences = FakeSettingsPreferences(),
            networkMonitor = FakeNetworkMonitor(initialOnline = false),
            timeProvider = { 1000L }
        )

        val result = repo.translate("কেমন আছেন?", "bn", "en")

        assertTrue(result.isFailure)
        val error = result.exceptionOrNull() as TranslationError.ModelNotDownloaded
        assertEquals(listOf("bn", "en"), error.languageCodes)
    }

    @Test
    fun downloadModel_whenOffline_returnsNoInternetError() = runTest {
        val repo = DefaultTranslationRepository(
            translatorEngine = FakeTranslatorEngine(),
            historyDao = FakeHistoryDao(),
            settingsPreferences = FakeSettingsPreferences(),
            networkMonitor = FakeNetworkMonitor(initialOnline = false)
        )

        val result = repo.downloadModel("bn")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is TranslationError.NoInternetForDownload)
        assertEquals(ModelStatus.NOT_DOWNLOADED, repo.modelStatuses.value["bn"])
    }

    @Test
    fun translateBanglaToEnglishOffline_succeedsAndSavesHistory() = runTest {
        val engine = FakeTranslatorEngine(initialDownloaded = setOf("bn", "en"))
        val historyDao = FakeHistoryDao()
        val repo = DefaultTranslationRepository(
            translatorEngine = engine,
            historyDao = historyDao,
            settingsPreferences = FakeSettingsPreferences(),
            networkMonitor = FakeNetworkMonitor(initialOnline = false),
            timeProvider = { 5000L }
        )

        repo.refreshDownloadedModels()
        assertEquals(ModelStatus.DOWNLOADED, repo.modelStatuses.value["bn"])
        assertEquals(ModelStatus.DOWNLOADED, repo.modelStatuses.value["en"])

        val result = repo.translate("কেমন আছেন?", "bn", "en")

        assertTrue(result.isSuccess)
        assertEquals("How are you?", result.getOrNull()?.translatedText)

        val history = repo.historyFlow.first()
        assertEquals(1, history.size)
        assertEquals("কেমন আছেন?", history[0].sourceText)
        assertEquals("How are you?", history[0].translatedText)
        assertEquals("bn", history[0].sourceLanguageCode)
        assertEquals("en", history[0].targetLanguageCode)

        repo.deleteHistoryItem(history[0].id)
        assertTrue(repo.historyFlow.first().isEmpty())
    }

    @Test
    fun translateWithAutoDetect_resolvesSourceLanguage() = runTest {
        val engine = FakeTranslatorEngine(initialDownloaded = setOf("bn", "en")).apply {
            detectedLanguageResult = "bn"
        }
        val repo = DefaultTranslationRepository(
            translatorEngine = engine,
            historyDao = FakeHistoryDao(),
            settingsPreferences = FakeSettingsPreferences(),
            networkMonitor = FakeNetworkMonitor(initialOnline = false)
        )

        val result = repo.translate("কেমন আছেন?", SupportedLanguages.AUTO_DETECT_CODE, "en")

        assertTrue(result.isSuccess)
        val output = result.getOrThrow()
        assertTrue(output.wasAutoDetected)
        assertEquals("bn", output.sourceLanguageCode)
        assertEquals("How are you?", output.translatedText)
    }

    @Test
    fun translateEmptyInput_returnsEmptyInputError() = runTest {
        val repo = DefaultTranslationRepository(
            translatorEngine = FakeTranslatorEngine(setOf("bn", "en")),
            historyDao = FakeHistoryDao(),
            settingsPreferences = FakeSettingsPreferences(),
            networkMonitor = FakeNetworkMonitor(initialOnline = false)
        )

        val result = repo.translate("   ", "bn", "en")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is TranslationError.EmptyInput)
    }

    @Test
    fun deleteModel_updatesStatusToNotDownloaded() = runTest {
        val repo = DefaultTranslationRepository(
            translatorEngine = FakeTranslatorEngine(setOf("bn")),
            historyDao = FakeHistoryDao(),
            settingsPreferences = FakeSettingsPreferences(),
            networkMonitor = FakeNetworkMonitor(initialOnline = true)
        )

        repo.refreshDownloadedModels()
        assertEquals(ModelStatus.DOWNLOADED, repo.modelStatuses.value["bn"])

        val result = repo.deleteModel("bn")
        assertTrue(result.isSuccess)
        assertEquals(ModelStatus.NOT_DOWNLOADED, repo.modelStatuses.value["bn"])
    }
}
