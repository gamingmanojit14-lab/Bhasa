package com.example.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import com.example.data.engine.MlKitTranslatorEngine
import com.example.data.local.db.BhashaDatabase
import com.example.data.local.db.TranslationHistoryDao
import com.example.data.local.preferences.SettingsDataStore
import com.example.data.local.preferences.SettingsPreferences
import com.example.data.network.ConnectivityNetworkMonitor
import com.example.data.network.NetworkMonitor
import com.example.data.repository.DefaultTranslationRepository
import com.example.data.repository.TranslationRepository
import com.example.domain.engine.TranslatorEngine
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "bhasha_settings"
)

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): BhashaDatabase {
        return Room.databaseBuilder(
            context,
            BhashaDatabase::class.java,
            BhashaDatabase.DATABASE_NAME
        ).build()
    }

    @Provides
    fun provideTranslationHistoryDao(database: BhashaDatabase): TranslationHistoryDao {
        return database.translationHistoryDao()
    }

    @Provides
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> {
        return context.settingsDataStore
    }

    @Provides
    @Singleton
    fun provideSettingsPreferences(dataStore: DataStore<Preferences>): SettingsPreferences {
        return SettingsDataStore(dataStore)
    }

    @Provides
    @Singleton
    fun provideNetworkMonitor(@ApplicationContext context: Context): NetworkMonitor {
        return ConnectivityNetworkMonitor(context)
    }

    @Provides
    @Singleton
    fun provideTranslatorEngine(): TranslatorEngine {
        return MlKitTranslatorEngine()
    }

    @Provides
    @Singleton
    fun provideTranslationRepository(
        translatorEngine: TranslatorEngine,
        historyDao: TranslationHistoryDao,
        settingsPreferences: SettingsPreferences,
        networkMonitor: NetworkMonitor
    ): TranslationRepository {
        return DefaultTranslationRepository(
            translatorEngine = translatorEngine,
            historyDao = historyDao,
            settingsPreferences = settingsPreferences,
            networkMonitor = networkMonitor
        )
    }
}
