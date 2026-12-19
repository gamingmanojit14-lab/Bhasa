package com.example.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.TranslationRepository
import com.example.domain.model.AppSettings
import com.example.domain.model.LanguageItem
import com.example.domain.model.ModelStatus
import com.example.domain.model.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val downloadedModelsCount: Int = 0,
    val historyCount: Int = 0,
    val supportedLanguages: List<LanguageItem> = emptyList(),
    val modelStatuses: Map<String, ModelStatus> = emptyMap()
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: TranslationRepository
) : ViewModel() {

    private val supportedLanguages = repository.getSupportedLanguages()

    val uiState: StateFlow<SettingsUiState> = combine(
        repository.settingsFlow,
        repository.modelStatuses,
        repository.historyFlow
    ) { settings, statuses, history ->
        SettingsUiState(
            settings = settings,
            downloadedModelsCount = statuses.values.count { it == ModelStatus.DOWNLOADED },
            historyCount = history.size,
            supportedLanguages = supportedLanguages,
            modelStatuses = statuses
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(
            supportedLanguages = supportedLanguages,
            modelStatuses = repository.modelStatuses.value
        )
    )

    fun onSetDefaultSourceLanguage(code: String) {
        viewModelScope.launch {
            repository.setDefaultSourceLanguage(code)
        }
    }

    fun onSetDefaultTargetLanguage(code: String) {
        viewModelScope.launch {
            repository.setDefaultTargetLanguage(code)
        }
    }

    fun onSetThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            repository.setThemeMode(mode)
        }
    }

    fun onSetInstantTranslateEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setInstantTranslateEnabled(enabled)
        }
    }

    fun onClearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
        }
    }
}
