package com.example.data.local.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.domain.model.AppSettings
import com.example.domain.model.SupportedLanguages
import com.example.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

interface SettingsPreferences {
    val settingsFlow: Flow<AppSettings>
    suspend fun setDefaultSourceLanguage(code: String)
    suspend fun setDefaultTargetLanguage(code: String)
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setInstantTranslateEnabled(enabled: Boolean)
}

@Singleton
class SettingsDataStore @Inject constructor(
    private val dataStore: DataStore<Preferences>
) : SettingsPreferences {

    private object Keys {
        val DEFAULT_SOURCE_LANG = stringPreferencesKey("default_source_language")
        val DEFAULT_TARGET_LANG = stringPreferencesKey("default_target_language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val INSTANT_TRANSLATE_ENABLED = booleanPreferencesKey("instant_translate_enabled")
    }

    override val settingsFlow: Flow<AppSettings> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            AppSettings(
                defaultSourceLanguageCode = prefs[Keys.DEFAULT_SOURCE_LANG]
                    ?: SupportedLanguages.BANGLA_CODE,
                defaultTargetLanguageCode = prefs[Keys.DEFAULT_TARGET_LANG]
                    ?: SupportedLanguages.ENGLISH_CODE,
                themeMode = ThemeMode.fromStorage(prefs[Keys.THEME_MODE]),
                instantTranslateEnabled = prefs[Keys.INSTANT_TRANSLATE_ENABLED] ?: true
            )
        }

    override suspend fun setDefaultSourceLanguage(code: String) {
        dataStore.edit { prefs ->
            prefs[Keys.DEFAULT_SOURCE_LANG] = code
        }
    }

    override suspend fun setDefaultTargetLanguage(code: String) {
        dataStore.edit { prefs ->
            prefs[Keys.DEFAULT_TARGET_LANG] = code
        }
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.storageValue
        }
    }

    override suspend fun setInstantTranslateEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[Keys.INSTANT_TRANSLATE_ENABLED] = enabled
        }
    }
}
