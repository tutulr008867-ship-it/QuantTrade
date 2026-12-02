package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.UserPreferencesState
import com.example.domain.model.ChartSettings
import com.example.domain.model.DrawingTool
import com.example.domain.model.IndicatorConfig
import com.example.domain.model.MarketQuote
import com.example.domain.model.PriceFormatter
import com.example.domain.model.SmcConfig
import com.example.domain.model.Timeframe
import com.example.ui.components.LiveStatusPill
import com.example.ui.theme.LocalTradingColors
import com.example.ui.viewmodel.ChartUiState

@Composable
fun ChartScreen(
    chartState: ChartUiState,
    preferences: UserPreferencesState,
    quotes: Map<String, MarketQuote>,
    onSelectInstrument: (String) -> Unit,
    onSelectTimeframe: (Timeframe) -> Unit,
    onRefreshChart: () -> Unit,
    onSetDrawingTool: (DrawingTool) -> Unit,
    onChartPointTapped: (Int, Double) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClearDrawings: () -> Unit,
    onToggleFullScreen: () -> Unit,
    onExitFullScreen: () -> Unit,
    onUpdateSmc: ((SmcConfig) -> SmcConfig) -> Unit,
    onUpdateIndicators: ((IndicatorConfig) -> IndicatorConfig) -> Unit,
    onUpdateChartSettings: ((ChartSettings) -> ChartSettings) -> Unit,
    onAnalyzeWithQuant: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tc = LocalTradingColors.current

    if (chartState.isFullScreen) {
        BackHandler { onExitFullScreen() }
    }

    var showSmcSheet by remember { mutableStateOf(false) }
    var showIndicatorsSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showInstrumentPicker by remember { mutableStateOf(false) }
    var showDrawingBar by remember { mutableStateOf(false) }

    val data = chartState.chartData
    val inst = chartState.activeInstrument
    val currentPrice = data?.currentPrice ?: quotes[inst.symbol]?.price ?: inst.referencePrice
    val change = data?.change ?: quotes[inst.symbol]?.change ?: 0.0
    val changePct = data?.changePercent ?: quotes[inst.symbol]?.changePercent ?: 0.0
    val isPos = change >= 0.0
    val isLive = data?.isLive ?: false

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(tc.bgDeep)
    ) {
        // Header (Compact in Fullscreen, Full in Standard mode)
        if (!chartState.isFullScreen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Instrument Selector Pill
                Row(
                    modifier = Modifier
                        .testTag("chart_instrument_selector")
                        .clip(RoundedCornerShape(10.dp))
                        .background(tc.card)
                        .border(1.dp, tc.border, RoundedCornerShape(10.dp))
                        .clickable { showInstrumentPicker = true }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.CandlestickChart,
                        contentDescription = "Select symbol",
                        tint = tc.cyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = inst.symbol,
                        style = MaterialTheme.typography.titleMedium,
                        color = tc.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = tc.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = PriceFormatter.formatPrice(currentPrice, inst.decimals),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isPos) tc.bullGreen else tc.bearRed,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(6.dp))
                        LiveStatusPill(isLive = isLive, sourceLabel = data?.sourceLabel ?: "Demo Mode")
                    }
                    Text(
                        text = "${PriceFormatter.formatSignedChange(change, inst.decimals)} (${PriceFormatter.formatPercent(changePct)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isPos) tc.bullGreen else tc.bearRed
                    )
                }

                // Analyze with Quant button
                Row(
                    modifier = Modifier
                        .testTag("chart_analyze_quant_button")
                        .clip(RoundedCornerShape(10.dp))
                        .background(tc.cyan.copy(alpha = 0.16f))
                        .border(1.dp, tc.cyan.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .clickable { onAnalyzeWithQuant() }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = "Analyze with Quant",
                        tint = tc.cyan,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Quant", style = MaterialTheme.typography.labelMedium, color = tc.cyan, fontWeight = FontWeight.Bold)
                }

                IconButton(
                    onClick = onToggleFullScreen,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("chart_fullscreen_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Fullscreen,
                        contentDescription = "Fullscreen chart",
                        tint = tc.textSecondary
                    )
                }
            }
        }

        // Timeframes Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Timeframe.entries.forEach { tf ->
                val selected = tf == chartState.activeTimeframe
                Box(
                    modifier = Modifier
                        .testTag("tf_${tf.label}")
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) tc.cyan.copy(alpha = 0.2f) else tc.card)
                        .border(1.dp, if (selected) tc.cyan else tc.border, RoundedCornerShape(8.dp))
                        .clickable { onSelectTimeframe(tf) }
                        .padding(horizontal = 11.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tf.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) tc.cyan else tc.textSecondary,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        // Chart Tools & Undo/Redo Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val activeSmcCount = countEnabledSmc(preferences.smcConfig)
            ToolChip(
                icon = Icons.Default.Layers,
                label = "SMC ($activeSmcCount)",
                active = activeSmcCount > 0,
                testTag = "chart_smc_button",
                onClick = { showSmcSheet = true }
            )
            ToolChip(
                icon = Icons.Default.ShowChart,
                label = "Ind",
                active = preferences.indicatorConfig.ema20 || preferences.indicatorConfig.ema50 ||
                    preferences.indicatorConfig.sma200 || preferences.indicatorConfig.bollingerBands ||
                    preferences.indicatorConfig.rsiPane,
                testTag = "chart_indicators_button",
                onClick = { showIndicatorsSheet = true }
            )
            ToolChip(
                icon = Icons.Default.Brush,
                label = "Draw",
                active = showDrawingBar || chartState.activeDrawingTool != DrawingTool.NONE,
                testTag = "chart_draw_button",
                onClick = { showDrawingBar = !showDrawingBar }
            )

            Spacer(Modifier.weight(1f))

            IconButton(
                onClick = onUndo,
                enabled = chartState.undoStack.isNotEmpty(),
                modifier = Modifier
                    .size(38.dp)
                    .testTag("chart_undo_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Undo,
                    contentDescription = "Undo drawing",
                    tint = if (chartState.undoStack.isNotEmpty()) tc.textPrimary else tc.textMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = onRedo,
                enabled = chartState.redoStack.isNotEmpty(),
                modifier = Modifier
                    .size(38.dp)
                    .testTag("chart_redo_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Redo,
                    contentDescription = "Redo drawing",
                    tint = if (chartState.redoStack.isNotEmpty()) tc.textPrimary else tc.textMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = onRefreshChart,
                modifier = Modifier
                    .size(38.dp)
                    .testTag("chart_refresh_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Refresh chart",
                    tint = tc.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = { showSettingsSheet = true },
                modifier = Modifier
                    .size(38.dp)
                    .testTag("chart_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Chart settings",
                    tint = tc.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Expandable Drawing Tools Row
        AnimatedVisibility(visible = showDrawingBar) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DrawingTool.entries.forEach { tool ->
                    val selected = chartState.activeDrawingTool == tool
                    Box(
                        modifier = Modifier
                            .testTag("draw_tool_${tool.name}")
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) tc.cyan.copy(alpha = 0.22f) else tc.card)
                            .border(1.dp, if (selected) tc.cyan else tc.border, RoundedCornerShape(8.dp))
                            .clickable { onSetDrawingTool(tool) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            tool.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) tc.cyan else tc.textSecondary
                        )
                    }
                }
                if (chartState.drawings.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .testTag("clear_drawings_button")
                            .clip(RoundedCornerShape(8.dp))
                            .background(tc.bearRed.copy(alpha = 0.16f))
                            .border(1.dp, tc.bearRed.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .clickable { onClearDrawings() }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "Clear drawings", tint = tc.bearRed, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Clear", style = MaterialTheme.typography.labelSmall, color = tc.bearRed)
                        }
                    }
                }
            }
        }

        // Main Candlestick Chart Canvas Area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(top = 4.dp)
        ) {
            if (chartState.isLoading && data == null) {
                CircularProgressIndicator(
                    color = tc.cyan,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else if (data != null) {
                CandlestickChartCanvas(
                    candles = data.candles,
                    instrument = inst,
                    timeframe = chartState.activeTimeframe,
                    smc = chartState.smcAnalysis,
                    smcConfig = preferences.smcConfig,
                    indicatorConfig = preferences.indicatorConfig,
                    chartSettings = preferences.chartSettings,
                    drawings = chartState.drawings,
                    activeDrawingTool = chartState.activeDrawingTool,
                    pendingAnchor = chartState.pendingAnchor,
                    countdownText = chartState.candleCountdownText,
                    onPointTapped = onChartPointTapped,
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (chartState.isFullScreen) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(tc.surface.copy(alpha = 0.9f))
                        .border(1.dp, tc.border, RoundedCornerShape(10.dp))
                        .clickable { onExitFullScreen() }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.FullscreenExit, contentDescription = "Exit fullscreen", tint = tc.cyan, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("${inst.symbol} • Exit", style = MaterialTheme.typography.labelMedium, color = tc.textPrimary)
                }
            }
        }
    }

    if (showSmcSheet) {
        SmcLayersBottomSheet(
            smcConfig = preferences.smcConfig,
            onUpdate = onUpdateSmc,
            onDismiss = { showSmcSheet = false }
        )
    }
    if (showIndicatorsSheet) {
        IndicatorsBottomSheet(
            indicatorConfig = preferences.indicatorConfig,
            onUpdate = onUpdateIndicators,
            onDismiss = { showIndicatorsSheet = false }
        )
    }
    if (showSettingsSheet) {
        ChartSettingsBottomSheet(
            settings = preferences.chartSettings,
            onUpdate = onUpdateChartSettings,
            onDismiss = { showSettingsSheet = false }
        )
    }
    if (showInstrumentPicker) {
        InstrumentPickerSheet(
            activeInstrument = inst,
            quotes = quotes,
            onSelect = onSelectInstrument,
            onDismiss = { showInstrumentPicker = false }
        )
    }
}

@Composable
private fun ToolChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val tc = LocalTradingColors.current
    Row(
        modifier = Modifier
            .testTag(testTag)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) tc.cyan.copy(alpha = 0.14f) else tc.card)
            .border(1.dp, if (active) tc.cyan.copy(alpha = 0.55f) else tc.border, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = if (active) tc.cyan else tc.textSecondary, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = if (active) tc.cyan else tc.textSecondary)
    }
}

private fun countEnabledSmc(c: SmcConfig): Int {
    return listOf(
        c.showBos, c.showChoch, c.showBullishFvg && c.showFvg, c.showBearishFvg && c.showFvg,
        c.showBuysideLiquidity, c.showSellsideLiquidity, c.showOrderBlocks,
        c.showSupportResistance, c.showPremiumDiscount, c.showTradeSetup
    ).count { it }
}
