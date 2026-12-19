package com.example.ui.screens.models

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.TranslationRepository
import com.example.domain.model.LanguageItem
import com.example.domain.model.LanguageModelInfo
import com.example.domain.model.ModelStatus
import com.example.domain.model.TranslationError
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface ModelsEvent {
    data class Downloaded(val languageCode: String) : ModelsEvent
    data class Deleted(val languageCode: String) : ModelsEvent
    data class Error(val error: TranslationError) : ModelsEvent
}

data class ModelsUiState(
    val searchQuery: String = "",
    val isOnline: Boolean = false,
    val isRefreshing: Boolean = false,
    val allModels: List<LanguageModelInfo> = emptyList()
) {
    private val filtered: List<LanguageModelInfo>
        get() {
            val q = searchQuery.trim().lowercase()
            if (q.isEmpty()) return allModels
            return allModels.filter {
                it.language.displayName.lowercase().contains(q) ||
                    it.language.nativeName.lowercase().contains(q) ||
                    it.language.code.lowercase().contains(q)
            }
        }

    val priorityModels: List<LanguageModelInfo>
        get() = filtered.filter { it.language.isPriority }

    val otherModels: List<LanguageModelInfo>
        get() = filtered.filter { !it.language.isPriority }

    val downloadedCount: Int
        get() = allModels.count { it.isDownloaded }
}

@HiltViewModel
class ModelsViewModel @Inject constructor(
    private val repository: TranslationRepository
) : ViewModel() {

    private val supportedLanguages: List<LanguageItem> = repository.getSupportedLanguages()

    private val _uiState = MutableStateFlow(
        ModelsUiState(
            isOnline = repository.isOnline.value,
            allModels = buildModelList(repository.modelStatuses.value)
        )
    )
    val uiState: StateFlow<ModelsUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<ModelsEvent>()
    val events: SharedFlow<ModelsEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            repository.isOnline.collect { online ->
                _uiState.update { it.copy(isOnline = online) }
            }
        }
        viewModelScope.launch {
            repository.modelStatuses.collect { statuses ->
                _uiState.update { it.copy(allModels = buildModelList(statuses)) }
            }
        }
        refresh()
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            repository.refreshDownloadedModels()
            _uiState.update { it.copy(isRefreshing = false) }
        }
    }

    fun onDownloadModel(languageCode: String) {
        viewModelScope.launch {
            val result = repository.downloadModel(languageCode)
            result.onSuccess {
                _events.emit(ModelsEvent.Downloaded(languageCode))
            }.onFailure { throwable ->
                val error = (throwable as? TranslationError)
                    ?: TranslationError.ModelDownloadFailed(languageCode, throwable.localizedMessage)
                _events.emit(ModelsEvent.Error(error))
            }
        }
    }

    fun onDeleteModel(languageCode: String) {
        viewModelScope.launch {
            val result = repository.deleteModel(languageCode)
            result.onSuccess {
                _events.emit(ModelsEvent.Deleted(languageCode))
            }.onFailure { throwable ->
                val error = (throwable as? TranslationError)
                    ?: TranslationError.ModelDeleteFailed(languageCode, throwable.localizedMessage)
                _events.emit(ModelsEvent.Error(error))
            }
        }
    }

    private fun buildModelList(statuses: Map<String, ModelStatus>): List<LanguageModelInfo> {
        return supportedLanguages.map { language ->
            LanguageModelInfo(
                language = language,
                status = statuses[language.code] ?: ModelStatus.NOT_DOWNLOADED
            )
        }
    }
}
