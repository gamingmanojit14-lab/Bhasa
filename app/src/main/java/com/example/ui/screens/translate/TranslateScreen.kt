package com.example.ui.screens.translate

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.domain.model.SupportedLanguages
import com.example.domain.model.TranslationError
import com.example.ui.components.AnimatedSwapButton
import com.example.ui.components.ConnectivityPillBadge
import com.example.ui.components.DiagnosticsStrip
import com.example.ui.components.LanguagePickerBottomSheet
import com.example.ui.components.LanguageSelectorPill
import com.example.ui.components.TextToSpeechController
import com.example.ui.components.VoiceInputController
import com.example.ui.components.pressScale
import com.example.ui.components.toUserMessage
import com.example.ui.theme.BhashaThemeTokens
import com.example.ui.theme.bilingualFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class QuickPhrase(
    val text: String,
    val sourceCode: String,
    val targetCode: String
)

private val sampleQuickPhrases = listOf(
    QuickPhrase("কেমন আছেন?", SupportedLanguages.BANGLA_CODE, SupportedLanguages.ENGLISH_CODE),
    QuickPhrase("ধন্যবাদ, আপনি খুব দয়ালু।", SupportedLanguages.BANGLA_CODE, SupportedLanguages.ENGLISH_CODE),
    QuickPhrase("Good morning, friend!", SupportedLanguages.ENGLISH_CODE, SupportedLanguages.BANGLA_CODE),
    QuickPhrase("Where is the train station?", SupportedLanguages.ENGLISH_CODE, SupportedLanguages.BANGLA_CODE)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslateScreen(
    uiState: TranslateUiState,
    onSourceTextChange: (String) -> Unit,
    onClearSourceText: () -> Unit,
    onSelectSourceLanguage: (String) -> Unit,
    onSelectTargetLanguage: (String) -> Unit,
    onSwapLanguages: () -> Unit,
    onApplyQuickPhrase: (text: String, sourceCode: String, targetCode: String) -> Unit,
    onTranslate: () -> Unit,
    onSaveCurrentToHistory: () -> Unit,
    onDownloadMissingModels: () -> Unit,
    onOpenModelManager: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val extended = BhashaThemeTokens.colors

    var showSourcePicker by remember { mutableStateOf(false) }
    var showTargetPicker by remember { mutableStateOf(false) }
    var justCopied by remember { mutableStateOf(false) }
    var isListening by remember { mutableStateOf(false) }
    var isSpeaking by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val currentInstantEnabled by rememberUpdatedState(uiState.instantTranslateEnabled)
    val currentSourceLang by rememberUpdatedState(uiState.sourceLanguageCode)
    val currentIsOnline by rememberUpdatedState(uiState.isOnline)
    val currentOnSourceTextChange by rememberUpdatedState(onSourceTextChange)
    val currentOnTranslate by rememberUpdatedState(onTranslate)

    val showMessage: (String) -> Unit = remember(scope, snackbarHostState) {
        { message ->
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(message)
            }
        }
    }

    val deliverFinalSpokenText: (String) -> Unit = remember {
        { spokenText ->
            currentOnSourceTextChange(spokenText)
            if (!currentInstantEnabled) {
                currentOnTranslate()
            }
        }
    }

    val speechIntentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isListening = false
        if (result.resultCode == Activity.RESULT_OK) {
            val spokenText = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull { !it.isNullOrBlank() }
                ?.trim()
            if (!spokenText.isNullOrEmpty()) {
                deliverFinalSpokenText(spokenText)
            } else {
                showMessage(context.getString(R.string.voice_error_no_speech))
            }
        }
    }

    val voiceController = remember(context) {
        VoiceInputController(
            context = context,
            onListeningChanged = { isListening = it },
            onPartialResult = { partial -> currentOnSourceTextChange(partial) },
            onFinalResult = deliverFinalSpokenText,
            onFallbackToIntent = { fallbackIntent ->
                try {
                    speechIntentLauncher.launch(fallbackIntent)
                } catch (_: ActivityNotFoundException) {
                    showMessage(context.getString(R.string.voice_error_unavailable))
                } catch (_: SecurityException) {
                    showMessage(context.getString(R.string.voice_permission_denied))
                }
            },
            onErrorMessage = showMessage
        )
    }

    val ttsController = remember(context) {
        TextToSpeechController(
            context = context,
            onSpeakingChanged = { isSpeaking = it },
            onErrorMessage = showMessage
        )
    }

    DisposableEffect(voiceController, ttsController) {
        onDispose {
            voiceController.release()
            ttsController.release()
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            ttsController.stop()
            keyboardController?.hide()
            voiceController.start(currentSourceLang, currentIsOnline)
        } else {
            showMessage(context.getString(R.string.voice_permission_denied))
        }
    }

    val onVoiceButtonClick: () -> Unit = {
        if (isListening) {
            voiceController.stop()
        } else {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                ttsController.stop()
                keyboardController?.hide()
                voiceController.start(uiState.sourceLanguageCode, uiState.isOnline)
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    LaunchedEffect(uiState.translatedText) {
        if (uiState.translatedText.isBlank() && isSpeaking) {
            ttsController.stop()
        }
    }

    LaunchedEffect(justCopied) {
        if (justCopied) {
            delay(1_800)
            justCopied = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
    ) {
        TopAppBar(
            title = {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            actions = {
                ConnectivityPillBadge(
                    isOnline = uiState.isOnline,
                    isPairOfflineReady = uiState.isPairOfflineReady,
                    onClick = onOpenModelManager
                )
                IconButton(
                    onClick = onOpenModelManager,
                    modifier = Modifier.testTag("open_models_top_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CloudDownload,
                        contentDescription = stringResource(R.string.action_manage_models_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
            )
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Compact real-time RAM / CPU / GPU / Battery diagnostics bar
                DiagnosticsStrip()

                // Language selector pill row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LanguageSelectorPill(
                        label = SupportedLanguages.displayNameFor(uiState.sourceLanguageCode),
                        languageCode = uiState.sourceLanguageCode,
                        onClick = { showSourcePicker = true },
                        modifier = Modifier.weight(1f),
                        testTag = "source_language_selector"
                    )
                    AnimatedSwapButton(
                        enabled = uiState.canSwap,
                        onClick = {
                            ttsController.stop()
                            voiceController.cancel()
                            onSwapLanguages()
                        }
                    )
                    LanguageSelectorPill(
                        label = SupportedLanguages.displayNameFor(uiState.targetLanguageCode),
                        languageCode = uiState.targetLanguageCode,
                        onClick = { showTargetPicker = true },
                        modifier = Modifier.weight(1f),
                        testTag = "target_language_selector"
                    )
                }

                // Source input card
                SourceInputCard(
                    sourceText = uiState.sourceText,
                    sourceLanguageCode = uiState.sourceLanguageCode,
                    detectedLanguageCode = uiState.detectedSourceLanguageCode,
                    instantTranslateEnabled = uiState.instantTranslateEnabled,
                    isTranslating = uiState.isTranslating,
                    isListening = isListening,
                    onSourceTextChange = onSourceTextChange,
                    onVoiceClick = onVoiceButtonClick,
                    onClear = {
                        ttsController.stop()
                        voiceController.cancel()
                        onClearSourceText()
                    },
                    onTranslate = {
                        voiceController.cancel()
                        keyboardController?.hide()
                        onTranslate()
                    }
                )

                // Quick phrases when input is blank for effortless first-run exploration
                AnimatedVisibility(
                    visible = uiState.sourceText.isBlank() && uiState.error == null && !uiState.hasTranslatedResult,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.quick_phrases_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            sampleQuickPhrases.forEachIndexed { index, phrase ->
                                val interactionSource = remember { MutableInteractionSource() }
                                Surface(
                                    onClick = {
                                        onApplyQuickPhrase(
                                            phrase.text,
                                            phrase.sourceCode,
                                            phrase.targetCode
                                        )
                                    },
                                    interactionSource = interactionSource,
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, extended.cardBorder),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .padding(vertical = 4.dp)
                                        .pressScale(interactionSource, 0.96f)
                                        .testTag("quick_phrase_$index")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            text = phrase.text,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontFamily = bilingualFontFamily(
                                                    phrase.text,
                                                    phrase.sourceCode
                                                )
                                            ),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Error / missing model banner
                AnimatedVisibility(
                    visible = uiState.error != null,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    val error = uiState.error
                    if (error != null) {
                        TranslationErrorBanner(
                            error = error,
                            message = error.toUserMessage(context),
                            isOnline = uiState.isOnline,
                            isDownloading = uiState.isDownloadingMissingModel,
                            onDownloadClick = {
                                if (uiState.isOnline) {
                                    onDownloadMissingModels()
                                } else {
                                    onOpenModelManager()
                                }
                            },
                            onManageModelsClick = onOpenModelManager
                        )
                    }
                }

                // Translated output card
                AnimatedVisibility(
                    visible = uiState.hasTranslatedResult && uiState.translatedText.isNotEmpty(),
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    TranslatedOutputCard(
                        translatedText = uiState.translatedText,
                        targetLanguageCode = uiState.targetLanguageCode,
                        justCopied = justCopied,
                        isSpeaking = isSpeaking,
                        onSpeakToggle = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            ttsController.toggleSpeak(
                                uiState.translatedText,
                                uiState.targetLanguageCode
                            )
                        },
                        onCopy = {
                            onSaveCurrentToHistory()
                            copyToClipboard(context, uiState.translatedText)
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            justCopied = true
                        },
                        onShare = {
                            onSaveCurrentToHistory()
                            shareTranslation(context, uiState.translatedText)
                        }
                    )
                }

                Spacer(Modifier.height(16.dp))
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }
    }

    if (showSourcePicker) {
        LanguagePickerBottomSheet(
            title = stringResource(R.string.select_source_language),
            languages = uiState.supportedLanguages,
            selectedCode = uiState.sourceLanguageCode,
            modelStatuses = uiState.modelStatuses,
            includeAutoDetect = true,
            onSelect = onSelectSourceLanguage,
            onDismiss = { showSourcePicker = false }
        )
    }

    if (showTargetPicker) {
        LanguagePickerBottomSheet(
            title = stringResource(R.string.select_target_language),
            languages = uiState.supportedLanguages,
            selectedCode = uiState.targetLanguageCode,
            modelStatuses = uiState.modelStatuses,
            includeAutoDetect = false,
            onSelect = onSelectTargetLanguage,
            onDismiss = { showTargetPicker = false }
        )
    }
}

@Composable
private fun SourceInputCard(
    sourceText: String,
    sourceLanguageCode: String,
    detectedLanguageCode: String?,
    instantTranslateEnabled: Boolean,
    isTranslating: Boolean,
    isListening: Boolean,
    onSourceTextChange: (String) -> Unit,
    onVoiceClick: () -> Unit,
    onClear: () -> Unit,
    onTranslate: () -> Unit
) {
    val extended = BhashaThemeTokens.colors
    val buttonInteraction = remember { MutableInteractionSource() }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("source_input_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 124.dp)
                        .padding(top = 6.dp, end = 4.dp)
                ) {
                    if (sourceText.isEmpty()) {
                        Text(
                            text = stringResource(R.string.input_placeholder),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 22.sp,
                                lineHeight = 30.sp,
                                fontWeight = FontWeight.Normal,
                                fontFamily = bilingualFontFamily(languageCode = sourceLanguageCode)
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                        )
                    }
                    BasicTextField(
                        value = sourceText,
                        onValueChange = onSourceTextChange,
                        textStyle = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = 22.sp,
                            lineHeight = 32.sp,
                            fontWeight = FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontFamily = bilingualFontFamily(sourceText, sourceLanguageCode)
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 116.dp)
                            .testTag("source_text_input")
                    )
                }

                if (sourceText.isNotEmpty()) {
                    IconButton(
                        onClick = onClear,
                        modifier = Modifier.testTag("clear_source_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.clear_input_cd),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isListening) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.testTag("voice_listening_badge")
                        ) {
                            Text(
                                text = stringResource(R.string.voice_listening_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    } else if (instantTranslateEnabled) {
                        Surface(
                            shape = CircleShape,
                            color = extended.offlineContainer,
                            modifier = Modifier.testTag("instant_translate_live_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = extended.offlineAccent,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = stringResource(R.string.instant_translate_live_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extended.offlineAccent,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    if (!isListening && detectedLanguageCode != null && sourceLanguageCode == SupportedLanguages.AUTO_DETECT_CODE) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(
                                    R.string.detected_language_prefix,
                                    SupportedLanguages.displayNameFor(detectedLanguageCode)
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else if (!isListening && sourceText.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.char_count_format, sourceText.length),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onVoiceClick,
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = if (isListening) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            contentColor = if (isListening) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("voice_input_button")
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            contentDescription = stringResource(
                                if (isListening) R.string.voice_stop_cd else R.string.voice_input_cd
                            ),
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Button(
                        onClick = onTranslate,
                        enabled = !isTranslating,
                        interactionSource = buttonInteraction,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .pressScale(buttonInteraction, 0.96f)
                            .testTag("translate_button")
                    ) {
                        if (isTranslating) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.translating_label),
                                style = MaterialTheme.typography.labelLarge
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Translate,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_translate),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TranslatedOutputCard(
    translatedText: String,
    targetLanguageCode: String,
    justCopied: Boolean,
    isSpeaking: Boolean,
    onSpeakToggle: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit
) {
    val extended = BhashaThemeTokens.colors
    Surface(
        shape = MaterialTheme.shapes.large,
        color = extended.outputCardBackground,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("translated_output_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = SupportedLanguages.displayNameFor(targetLanguageCode),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.OfflinePin,
                        contentDescription = null,
                        tint = extended.offlineAccent,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.offline_pair_ready),
                        style = MaterialTheme.typography.labelSmall,
                        color = extended.offlineAccent
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            SelectionContainer {
                Text(
                    text = translatedText,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 22.sp,
                        lineHeight = 32.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = bilingualFontFamily(translatedText, targetLanguageCode)
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 8.dp)
                        .testTag("translated_output_text")
                )
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onSpeakToggle,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("speak_translation_button")
                ) {
                    Icon(
                        imageVector = if (isSpeaking) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = stringResource(
                            if (isSpeaking) R.string.tts_stop_cd else R.string.tts_listen_cd
                        ),
                        tint = if (isSpeaking) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            if (isSpeaking) R.string.tts_stop else R.string.tts_listen
                        ),
                        color = if (isSpeaking) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onCopy,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("copy_translation_button")
                    ) {
                        Icon(
                            imageVector = if (justCopied) Icons.Rounded.Check else Icons.Outlined.ContentCopy,
                            contentDescription = null,
                            tint = if (justCopied) extended.offlineAccent else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(
                                if (justCopied) R.string.action_copied else R.string.action_copy
                            ),
                            color = if (justCopied) extended.offlineAccent else MaterialTheme.colorScheme.primary
                        )
                    }
                    TextButton(
                        onClick = onShare,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("share_translation_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(text = stringResource(R.string.action_share))
                    }
                }
            }
        }
    }
}

@Composable
private fun TranslationErrorBanner(
    error: TranslationError,
    message: String,
    isOnline: Boolean,
    isDownloading: Boolean,
    onDownloadClick: () -> Unit,
    onManageModelsClick: () -> Unit
) {
    val extended = BhashaThemeTokens.colors
    val isMissingModel = error is TranslationError.ModelNotDownloaded
    val isWarning = isMissingModel || error is TranslationError.NoInternetForDownload
    val containerColor = if (isWarning) extended.warningContainer else MaterialTheme.colorScheme.errorContainer
    val accentColor = if (isWarning) extended.warningAccent else MaterialTheme.colorScheme.error

    Surface(
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("translation_error_banner")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = if (isMissingModel) Icons.Rounded.CloudOff else Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(22.dp)
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }

            if (isMissingModel) {
                val missingCount = error.languageCodes.size
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = onDownloadClick,
                        enabled = !isDownloading,
                        shape = CircleShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = accentColor.copy(alpha = 0.2f),
                            contentColor = accentColor
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("error_download_model_button")
                    ) {
                        if (isDownloading) {
                            CircularProgressIndicator(
                                color = accentColor,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.model_status_downloading))
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.CloudDownload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(
                                    if (missingCount > 1) {
                                        R.string.action_download_missing_models
                                    } else {
                                        R.string.action_download_model
                                    }
                                ),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (!isOnline) {
                        TextButton(
                            onClick = onManageModelsClick,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.action_manage_models),
                                color = accentColor
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("translation", text)
    clipboard.setPrimaryClip(clip)
}

private fun shareTranslation(context: Context, text: String) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        putExtra(Intent.EXTRA_TEXT, text)
        type = "text/plain"
    }
    val shareIntent = Intent.createChooser(sendIntent, context.getString(R.string.share_chooser_title))
    context.startActivity(shareIntent)
}
