# Bhasha — Offline Translator for Android

**Bhasha** is a privacy-first, Material 3 offline translator built with Kotlin, Jetpack Compose, Hilt, Room, DataStore, and Google ML Kit On-Device Translation.

- **Bangla ↔ English** priority pair pinned at the top of the model manager.
- Supports all **59 languages** offered by ML Kit On-Device Translation.
- **No user text is ever sent to any server.** No ads, no analytics, no tracking, and no API keys required.

## Architecture Overview

Bhasha follows **MVVM + Repository** with clean separation of concerns:

- **Domain Layer (`domain/`)**
  - `TranslatorEngine`: Engine-agnostic interface covering translation, language identification, and on-device model management. You can replace ML Kit with ONNX Runtime or MarianNMT by providing a new binding in `AppModule`.
  - Domain models (`LanguageItem`, `SupportedLanguages`, `ModelStatus`, `TranslationOutput`, `HistoryItem`, `ThemeMode`, `AppSettings`, and typed `TranslationError`).
- **Data Layer (`data/`)**
  - `MlKitTranslatorEngine`: On-device ML Kit Translation (`17.0.3`) + ML Kit Language ID (`17.0.6`). Enforces a strict offline check inside `translate()` so missing models return `TranslationError.ModelNotDownloaded` instead of triggering silent downloads.
  - `ConnectivityNetworkMonitor`: Real-time online/offline status via `ConnectivityManager.NetworkCallback`.
  - Room (`BhashaDatabase`, `TranslationHistoryDao`, `TranslationHistoryEntity`) for device-local translation history.
  - DataStore (`SettingsDataStore`) for default source/target languages and theme preference (`System` / `Light` / `Dark`).
  - `DefaultTranslationRepository`: Coordinates engine, network monitor, Room, and DataStore.
- **UI Layer (`ui/`)**
  - Jetpack Compose + Material 3 with curated OLED Dark (`#0E1014`) and Clean Snow Light (`#F8FAFC`) themes.
  - Bundled `Plus Jakarta Sans`, `Inter`, and `Noto Sans Bengali` fonts (`res/font/`) for crisp Bangla conjuncts and Latin UI typography.
  - Adaptive navigation (`NavigationBar` on phones, `NavigationRail` on expanded screens).
  - Screens: **Translate**, **Offline Models**, **History**, and **Settings & About**.

## Prerequisites & Build

- Android Studio (with JDK 11+ / Gradle 9.3.1 as pinned in `gradle/wrapper/gradle-wrapper.properties`)
- `minSdk = 24`, `compileSdk = 37`, `targetSdk = 37` (kept aligned with the template toolchain)

Build from the command line:

```bash
./gradlew :app:assembleDebug
```

Run unit & Robolectric tests:

```bash
./gradlew :app:testDebugUnitTest
```

## Downloading Language Models

1. Ensure the device or emulator has an active internet connection (Wi-Fi or mobile data).
2. Open **Bhasha** and tap the **Offline Models** icon (top right of Translate) or the **Connectivity Pill Badge**.
3. Under **Priority Pair**, tap the download icon next to **Bangla (বাংলা)** and **English** (~30 MB each).
4. Wait until each row displays the emerald **Offline** badge. You can also search and download any of the other 57 ML Kit languages.

## Testing Offline Mode (Airplane Mode)

1. Confirm both **Bangla** and **English** show **Offline** in the model manager.
2. Enable **Airplane Mode** (or disable Wi-Fi and mobile data).
3. Return to the **Translate** screen — the status badge updates to **Offline Ready** (emerald dot).
4. Enter Bangla text (e.g., `কেমন আছেন?`) or English text (e.g., `Good morning`) and tap **Translate**.
5. Translation runs entirely on device and is saved to **History** locally.
6. Selecting a language whose model is not downloaded shows an inline warning with a **Download model** action rather than failing silently.

## Replacing ML Kit with ONNX Runtime / MarianNMT

1. Implement `com.example.domain.engine.TranslatorEngine`.
2. Update `provideTranslatorEngine()` in `app/src/main/java/com/example/di/AppModule.kt` to return your new engine implementation.
3. No changes are required in `DefaultTranslationRepository`, ViewModels, or Compose screens.

## Permissions

- `android.permission.INTERNET`: Used exclusively to download ML Kit language models on demand.
- `android.permission.ACCESS_NETWORK_STATE`: Used to show live Offline / Online connectivity status.

## Privacy & Limitations

- All translations, auto-detection, history, and preferences remain strictly on device.
- On-device ML Kit models (~30 MB each) are downloaded on demand rather than bundled into the APK.
- On-device neural translation trades some nuance on idioms compared to cloud models in exchange for privacy and full offline availability.
