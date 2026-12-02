package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.screens.AlertsScreen
import com.example.ui.screens.ChartScreen
import com.example.ui.screens.MenuScreen
import com.example.ui.screens.QuantScreen
import com.example.ui.screens.WatchlistScreen
import com.example.ui.theme.LocalTradingColors
import com.example.ui.theme.QuantTradeTheme
import com.example.ui.viewmodel.NavTab
import com.example.ui.viewmodel.TradingViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            val viewModel: TradingViewModel = viewModel()
            val preferences by viewModel.preferences.collectAsStateWithLifecycle()

            QuantTradeTheme(variant = preferences.themeVariant) {
                QuantTradeApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun QuantTradeApp(viewModel: TradingViewModel) {
    val tc = LocalTradingColors.current
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val chartState by viewModel.chartState.collectAsStateWithLifecycle()
    val quantState by viewModel.quantState.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val watchlistSymbols by viewModel.watchlistSymbols.collectAsStateWithLifecycle()
    val quotes by viewModel.quotes.collectAsStateWithLifecycle()
    val watchlistLoading by viewModel.watchlistLoading.collectAsStateWithLifecycle()
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    if (activeTab != NavTab.CHART && !chartState.isFullScreen) {
        BackHandler { viewModel.selectTab(NavTab.CHART) }
    }

    val showBottomChrome = !(activeTab == NavTab.CHART && chartState.isFullScreen)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(tc.bgDeep)
    ) {
        val isExpandedWidth = maxWidth >= 640.dp

        Scaffold(
            containerColor = tc.bgDeep,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (showBottomChrome && !isExpandedWidth) {
                    QuantBottomNavBar(
                        activeTab = activeTab,
                        onSelectTab = viewModel::selectTab
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showBottomChrome && isExpandedWidth) {
                    NavigationRail(
                        containerColor = tc.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        NavTab.entries.forEach { tab ->
                            val selected = tab == activeTab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = tc.cyan,
                                    selectedTextColor = tc.cyan,
                                    indicatorColor = tc.cyan.copy(alpha = 0.16f),
                                    unselectedIconColor = tc.textMuted,
                                    unselectedTextColor = tc.textMuted
                                ),
                                modifier = Modifier.testTag("nav_rail_${tab.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (activeTab) {
                        NavTab.WATCHLIST -> WatchlistScreen(
                            watchlistSymbols = watchlistSymbols,
                            quotes = quotes,
                            isLoading = watchlistLoading,
                            onOpenChart = viewModel::openInstrumentInChart,
                            onAddSymbol = viewModel::addToWatchlist,
                            onRemoveSymbol = viewModel::removeFromWatchlist
                        )
                        NavTab.CHART -> ChartScreen(
                            chartState = chartState,
                            preferences = preferences,
                            quotes = quotes,
                            onSelectInstrument = viewModel::openInstrumentInChart,
                            onSelectTimeframe = viewModel::selectTimeframe,
                            onRefreshChart = { viewModel.refreshActiveChart(forceRefresh = true) },
                            onSetDrawingTool = viewModel::setDrawingTool,
                            onChartPointTapped = viewModel::onChartPointTapped,
                            onUndo = viewModel::undoDrawing,
                            onRedo = viewModel::redoDrawing,
                            onClearDrawings = viewModel::clearAllDrawings,
                            onToggleFullScreen = viewModel::toggleFullScreen,
                            onExitFullScreen = viewModel::exitFullScreen,
                            onUpdateSmc = viewModel::updateSmcConfig,
                            onUpdateIndicators = viewModel::updateIndicatorConfig,
                            onUpdateChartSettings = viewModel::updateChartSettings,
                            onAnalyzeWithQuant = { viewModel.analyzeActiveChartWithQuant(switchToQuantTab = true) }
                        )
                        NavTab.QUANT -> QuantScreen(
                            quantState = quantState,
                            chartState = chartState,
                            preferences = preferences,
                            onSelectModel = viewModel::selectQuantModel,
                            onInputChange = viewModel::updateQuantInput,
                            onAnalyzeChart = { viewModel.analyzeActiveChartWithQuant(switchToQuantTab = false) },
                            onSendMessage = viewModel::sendQuantMessage,
                            onClearChat = viewModel::clearQuantChat,
                            onPlotSetupOnChart = viewModel::plotSetupOnChart
                        )
                        NavTab.ALERTS -> AlertsScreen(
                            alerts = alerts,
                            quotes = quotes,
                            activeSymbol = chartState.activeInstrument.symbol,
                            onSaveAlert = viewModel::saveAlert,
                            onToggleAlert = viewModel::toggleAlertEnabled,
                            onDeleteAlert = viewModel::deleteAlert,
                            onTestTrigger = viewModel::testTriggerAlert
                        )
                        NavTab.MENU -> MenuScreen(
                            preferences = preferences,
                            onUpdateProfile = viewModel::updateProfile,
                            onUpdateGeneral = viewModel::updateGeneralSettings,
                            onUpdateChartSettings = viewModel::updateChartSettings,
                            onUpdateDefaultTimeframe = viewModel::updateDefaultTimeframe,
                            onUpdateAiPrefs = viewModel::updateAiSettings,
                            onUpdateNotifications = viewModel::updateNotificationSettings,
                            onUpdateTheme = viewModel::updateThemeVariant
                        )
                    }

                    // Transient Alert / Action Banner
                    androidx.compose.animation.AnimatedVisibility(
                        visible = statusBanner != null,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        statusBanner?.let { msg ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(tc.cardElevated)
                                    .border(1.dp, tc.cyan.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tc.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = viewModel::dismissBanner,
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = tc.cyan, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuantBottomNavBar(
    activeTab: NavTab,
    onSelectTab: (NavTab) -> Unit
) {
    val tc = LocalTradingColors.current
    NavigationBar(
        containerColor = tc.surface,
        contentColor = tc.textPrimary,
        tonalElevation = 0.dp,
        modifier = Modifier
            .border(width = 0.5.dp, color = tc.border)
            .navigationBarsPadding()
    ) {
        NavTab.entries.forEach { tab ->
            val selected = tab == activeTab
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = {
                    Icon(
                        imageVector = tabIcon(tab, selected),
                        contentDescription = tab.label,
                        modifier = Modifier.size(22.dp)
                    )
                },
                label = {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = tc.cyan,
                    selectedTextColor = tc.cyan,
                    indicatorColor = tc.cyan.copy(alpha = 0.16f),
                    unselectedIconColor = tc.textMuted,
                    unselectedTextColor = tc.textMuted
                ),
                modifier = Modifier.testTag("nav_tab_${tab.route}")
            )
        }
    }
}

private fun tabIcon(tab: NavTab, selected: Boolean) = when (tab) {
    NavTab.WATCHLIST -> if (selected) Icons.Filled.FormatListBulleted else Icons.Outlined.FormatListBulleted
    NavTab.CHART -> if (selected) Icons.Filled.CandlestickChart else Icons.Outlined.CandlestickChart
    NavTab.QUANT -> if (selected) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome
    NavTab.ALERTS -> if (selected) Icons.Filled.Notifications else Icons.Outlined.Notifications
    NavTab.MENU -> if (selected) Icons.Filled.Menu else Icons.Outlined.Menu
}
