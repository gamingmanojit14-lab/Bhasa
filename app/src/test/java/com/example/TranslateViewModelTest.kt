package com.example

import com.example.data.repository.DefaultTranslationRepository
import com.example.domain.model.HistoryItem
import com.example.domain.model.TranslationError
import com.example.ui.screens.translate.TranslateViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TranslateViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun emptyTranslate_setsEmptyInputError() = runTest {
        val repo = DefaultTranslationRepository(
            translatorEngine = FakeTranslatorEngine(setOf("bn", "en")),
            historyDao = FakeHistoryDao(),
            settingsPreferences = FakeSettingsPreferences(),
            networkMonitor = FakeNetworkMonitor(initialOnline = false)
        )
        val viewModel = TranslateViewModel(repo)
        advanceUntilIdle()

        viewModel.onTranslate()
        assertTrue(viewModel.uiState.value.error is TranslationError.EmptyInput)
    }

    @Test
    fun translateAndSwap_swapsLanguagesAndTexts() = runTest {
        val repo = DefaultTranslationRepository(
            translatorEngine = FakeTranslatorEngine(setOf("bn", "en")),
            historyDao = FakeHistoryDao(),
            settingsPreferences = FakeSettingsPreferences(),
            networkMonitor = FakeNetworkMonitor(initialOnline = false)
        )
        val viewModel = TranslateViewModel(repo)
        advanceUntilIdle()

        viewModel.onSourceTextChange("কেমন আছেন?")
        viewModel.onTranslate()
        advanceUntilIdle()

        assertEquals("How are you?", viewModel.uiState.value.translatedText)
        assertNull(viewModel.uiState.value.error)

        viewModel.onSwapLanguages()
        assertEquals("en", viewModel.uiState.value.sourceLanguageCode)
        assertEquals("bn", viewModel.uiState.value.targetLanguageCode)
        assertEquals("How are you?", viewModel.uiState.value.sourceText)
        assertEquals("কেমন আছেন?", viewModel.uiState.value.translatedText)
    }

    @Test
    fun loadFromHistory_restoresTranslationState() = runTest {
        val repo = DefaultTranslationRepository(
            translatorEngine = FakeTranslatorEngine(setOf("bn", "en")),
            historyDao = FakeHistoryDao(),
            settingsPreferences = FakeSettingsPreferences(),
            networkMonitor = FakeNetworkMonitor(initialOnline = false)
        )
        val viewModel = TranslateViewModel(repo)
        advanceUntilIdle()

        viewModel.onLoadFromHistory(
            HistoryItem(
                id = 7L,
                sourceText = "How are you?",
                translatedText = "কেমন আছেন?",
                sourceLanguageCode = "en",
                targetLanguageCode = "bn",
                timestamp = 12345L
            )
        )

        val state = viewModel.uiState.value
        assertEquals("en", state.sourceLanguageCode)
        assertEquals("bn", state.targetLanguageCode)
        assertEquals("How are you?", state.sourceText)
        assertEquals("কেমন আছেন?", state.translatedText)
        assertTrue(state.hasTranslatedResult)
        assertFalse(state.isTranslating)
    }

    @Test
    fun instantTranslateEnabled_translatesAsUserTypesWithoutSpammingHistory() = runTest {
        val prefs = FakeSettingsPreferences(
            com.example.domain.model.AppSettings(instantTranslateEnabled = true)
        )
        val repo = DefaultTranslationRepository(
            translatorEngine = FakeTranslatorEngine(setOf("bn", "en")),
            historyDao = FakeHistoryDao(),
            settingsPreferences = prefs,
            networkMonitor = FakeNetworkMonitor(initialOnline = false)
        )
        val viewModel = TranslateViewModel(repo)
        advanceUntilIdle()

        viewModel.onSourceTextChange("কেমন আছেন?")
        advanceTimeBy(TranslateViewModel.INSTANT_DEBOUNCE_MS + 50L)
        advanceUntilIdle()

        assertEquals("How are you?", viewModel.uiState.value.translatedText)
        assertTrue(viewModel.uiState.value.hasTranslatedResult)
        assertTrue(repo.historyFlow.first().isEmpty())

        viewModel.onSaveCurrentToHistory()
        advanceUntilIdle()
        assertEquals(1, repo.historyFlow.first().size)
    }

    @Test
    fun instantTranslateDisabled_waitsForManualTranslateButton() = runTest {
        val prefs = FakeSettingsPreferences(
            com.example.domain.model.AppSettings(instantTranslateEnabled = false)
        )
        val repo = DefaultTranslationRepository(
            translatorEngine = FakeTranslatorEngine(setOf("bn", "en")),
            historyDao = FakeHistoryDao(),
            settingsPreferences = prefs,
            networkMonitor = FakeNetworkMonitor(initialOnline = false)
        )
        val viewModel = TranslateViewModel(repo)
        advanceUntilIdle()

        viewModel.onSourceTextChange("কেমন আছেন?")
        advanceTimeBy(TranslateViewModel.INSTANT_DEBOUNCE_MS + 200L)
        advanceUntilIdle()

        assertEquals("", viewModel.uiState.value.translatedText)
        assertFalse(viewModel.uiState.value.hasTranslatedResult)

        viewModel.onTranslate()
        advanceUntilIdle()

        assertEquals("How are you?", viewModel.uiState.value.translatedText)
        assertEquals(1, repo.historyFlow.first().size)
    }
}
