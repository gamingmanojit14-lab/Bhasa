package com.example.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ui.screens.history.HistoryScreen
import com.example.ui.screens.history.HistoryViewModel
import com.example.ui.screens.models.ModelsScreen
import com.example.ui.screens.models.ModelsViewModel
import com.example.ui.screens.settings.SettingsScreen
import com.example.ui.screens.settings.SettingsViewModel
import com.example.ui.screens.translate.TranslateScreen
import com.example.ui.screens.translate.TranslateViewModel

object Routes {
    const val TRANSLATE = "translate"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val MODELS = "models"
}

private enum class TopLevelTab(
    val route: String,
    @StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    TRANSLATE(
        route = Routes.TRANSLATE,
        labelRes = R.string.nav_translate,
        selectedIcon = Icons.Rounded.Translate,
        unselectedIcon = Icons.Outlined.Translate,
        testTag = "nav_tab_translate"
    ),
    HISTORY(
        route = Routes.HISTORY,
        labelRes = R.string.nav_history,
        selectedIcon = Icons.Rounded.History,
        unselectedIcon = Icons.Outlined.History,
        testTag = "nav_tab_history"
    ),
    SETTINGS(
        route = Routes.SETTINGS,
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_tab_settings"
    )
}

@Composable
fun BhashaApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val currentRoute = currentDestination?.route
    val showTopLevelChrome = currentRoute != Routes.MODELS

    val translateViewModel: TranslateViewModel = hiltViewModel()

    val navigateToTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (showTopLevelChrome && !useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        TopLevelTab.entries.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showTopLevelChrome && useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                    ) {
                        TopLevelTab.entries.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = Routes.TRANSLATE,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(Routes.TRANSLATE) {
                        val uiState by translateViewModel.uiState.collectAsStateWithLifecycle()
                        TranslateScreen(
                            uiState = uiState,
                            onSourceTextChange = translateViewModel::onSourceTextChange,
                            onClearSourceText = translateViewModel::onClearSourceText,
                            onSelectSourceLanguage = translateViewModel::onSelectSourceLanguage,
                            onSelectTargetLanguage = translateViewModel::onSelectTargetLanguage,
                            onSwapLanguages = translateViewModel::onSwapLanguages,
                            onApplyQuickPhrase = translateViewModel::onApplyQuickPhrase,
                            onTranslate = translateViewModel::onTranslate,
                            onSaveCurrentToHistory = translateViewModel::onSaveCurrentToHistory,
                            onDownloadMissingModels = translateViewModel::onDownloadMissingModels,
                            onOpenModelManager = { navController.navigate(Routes.MODELS) }
                        )
                    }

                    composable(Routes.HISTORY) {
                        val historyViewModel: HistoryViewModel = hiltViewModel()
                        val items by historyViewModel.historyItems.collectAsStateWithLifecycle()
                        HistoryScreen(
                            items = items,
                            onItemClick = { item ->
                                translateViewModel.onLoadFromHistory(item)
                                navigateToTab(Routes.TRANSLATE)
                            },
                            onDeleteItem = historyViewModel::onDeleteItem,
                            onClearAll = historyViewModel::onClearAll
                        )
                    }

                    composable(Routes.SETTINGS) {
                        val settingsViewModel: SettingsViewModel = hiltViewModel()
                        val uiState by settingsViewModel.uiState.collectAsStateWithLifecycle()
                        SettingsScreen(
                            uiState = uiState,
                            onSetDefaultSourceLanguage = settingsViewModel::onSetDefaultSourceLanguage,
                            onSetDefaultTargetLanguage = settingsViewModel::onSetDefaultTargetLanguage,
                            onSetThemeMode = settingsViewModel::onSetThemeMode,
                            onSetInstantTranslateEnabled = settingsViewModel::onSetInstantTranslateEnabled,
                            onOpenModelManager = { navController.navigate(Routes.MODELS) },
                            onClearHistory = settingsViewModel::onClearHistory
                        )
                    }

                    composable(Routes.MODELS) {
                        val modelsViewModel: ModelsViewModel = hiltViewModel()
                        val uiState by modelsViewModel.uiState.collectAsStateWithLifecycle()
                        ModelsScreen(
                            uiState = uiState,
                            events = modelsViewModel.events,
                            onSearchQueryChange = modelsViewModel::onSearchQueryChange,
                            onDownloadModel = modelsViewModel::onDownloadModel,
                            onDeleteModel = modelsViewModel::onDeleteModel,
                            onBack = {
                                translateViewModel.onRefreshModels()
                                navController.popBackStack()
                            }
                        )
                    }
                }
            }
        }
    }
}
