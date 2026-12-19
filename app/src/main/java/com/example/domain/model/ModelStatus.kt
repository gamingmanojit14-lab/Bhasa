package com.example.domain.model

enum class ModelStatus {
    NOT_DOWNLOADED,
    DOWNLOADING,
    DOWNLOADED
}

data class LanguageModelInfo(
    val language: LanguageItem,
    val status: ModelStatus
) {
    val isDownloaded: Boolean get() = status == ModelStatus.DOWNLOADED
    val isDownloading: Boolean get() = status == ModelStatus.DOWNLOADING
}
