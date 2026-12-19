package com.example.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.domain.model.HistoryItem

@Entity(tableName = "translation_history")
data class TranslationHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceText: String,
    val translatedText: String,
    val sourceLanguageCode: String,
    val targetLanguageCode: String,
    val timestamp: Long
) {
    fun toDomain(): HistoryItem = HistoryItem(
        id = id,
        sourceText = sourceText,
        translatedText = translatedText,
        sourceLanguageCode = sourceLanguageCode,
        targetLanguageCode = targetLanguageCode,
        timestamp = timestamp
    )

    companion object {
        fun fromDomain(item: HistoryItem): TranslationHistoryEntity = TranslationHistoryEntity(
            id = item.id,
            sourceText = item.sourceText,
            translatedText = item.translatedText,
            sourceLanguageCode = item.sourceLanguageCode,
            targetLanguageCode = item.targetLanguageCode,
            timestamp = item.timestamp
        )
    }
}
