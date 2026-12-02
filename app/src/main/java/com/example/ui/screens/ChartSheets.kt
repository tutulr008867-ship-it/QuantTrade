package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.CandleStyle
import com.example.domain.model.ChartSettings
import com.example.domain.model.IndicatorConfig
import com.example.domain.model.Instrument
import com.example.domain.model.InstrumentCatalog
import com.example.domain.model.MarketQuote
import com.example.domain.model.PriceFormatter
import com.example.domain.model.SmcConfig
import com.example.ui.theme.LocalTradingColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmcLayersBottomSheet(
    smcConfig: SmcConfig,
    onUpdate: ((SmcConfig) -> SmcConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val tc = LocalTradingColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = tc.surface,
        contentColor = tc.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Smart Money Concepts", style = MaterialTheme.typography.titleLarge, color = tc.textPrimary)
                    Text("Toggle institutional structure & liquidity overlays", style = MaterialTheme.typography.bodySmall, color = tc.textSecondary)
                }
                TextButton(onClick = { onUpdate { SmcConfig() } }) {
                    Text("Enable All", color = tc.cyan)
                }
            }
            Spacer(Modifier.height(12.dp))
            SmcToggleRow("BOS (Break of Structure)", "Trend continuation breaks", tc.bullGreen, smcConfig.showBos) { v ->
                onUpdate { it.copy(showBos = v) }
            }
            SmcToggleRow("CHoCH (Change of Character)", "Early structure reversal shifts", tc.amber, smcConfig.showChoch) { v ->
                onUpdate { it.copy(showChoch = v) }
            }
            SmcToggleRow("FVG (All Fair Value Gaps)", "Master imbalance toggle", tc.turquoise, smcConfig.showFvg) { v ->
                onUpdate { it.copy(showFvg = v) }
            }
            SmcToggleRow("Bullish FVG", "Unmitigated upside imbalances", tc.turquoise, smcConfig.showBullishFvg, enabled = smcConfig.showFvg) { v ->
                onUpdate { it.copy(showBullishFvg = v) }
            }
            SmcToggleRow("Bearish FVG", "Unmitigated downside imbalances", tc.bearRed, smcConfig.showBearishFvg, enabled = smcConfig.showFvg) { v ->
                onUpdate { it.copy(showBearishFvg = v) }
            }
            SmcToggleRow("Buyside Liquidity (BSL)", "Stop clusters above swing highs", tc.cyan, smcConfig.showBuysideLiquidity) { v ->
                onUpdate { it.copy(showBuysideLiquidity = v) }
            }
            SmcToggleRow("Sellside Liquidity (SSL)", "Stop clusters below swing lows", tc.amber, smcConfig.showSellsideLiquidity) { v ->
                onUpdate { it.copy(showSellsideLiquidity = v) }
            }
            SmcToggleRow("Order Blocks (+OB / -OB)", "Institutional supply & demand origins", tc.bullGreen, smcConfig.showOrderBlocks) { v ->
                onUpdate { it.copy(showOrderBlocks = v) }
            }
            SmcToggleRow("Support & Resistance", "Multi-touch horizontal key levels", tc.blue, smcConfig.showSupportResistance) { v ->
                onUpdate { it.copy(showSupportResistance = v) }
            }
            SmcToggleRow("Premium & Discount Zones", "50% equilibrium dealing range", tc.violet, smcConfig.showPremiumDiscount) { v ->
                onUpdate { it.copy(showPremiumDiscount = v) }
            }
            SmcToggleRow("Entry, SL & Take Profit", "Educational trade setup projection", tc.cyan, smcConfig.showTradeSetup) { v ->
                onUpdate { it.copy(showTradeSetup = v) }
            }
        }
    }
}

@Composable
private fun SmcToggleRow(
    title: String,
    subtitle: String,
    accent: Color,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    val tc = LocalTradingColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(tc.card)
            .border(1.dp, tc.border, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(if (enabled) accent else tc.textMuted)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = if (enabled) tc.textPrimary else tc.textMuted)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = tc.textSecondary)
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = tc.bgDeep,
                checkedTrackColor = tc.cyan,
                uncheckedThumbColor = tc.textSecondary,
                uncheckedTrackColor = tc.cardElevated
            )
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IndicatorsBottomSheet(
    indicatorConfig: IndicatorConfig,
    onUpdate: ((IndicatorConfig) -> IndicatorConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val tc = LocalTradingColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = tc.surface,
        contentColor = tc.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text("Technical Indicators", style = MaterialTheme.typography.titleLarge, color = tc.textPrimary)
            Text("Overlays & momentum oscillators", style = MaterialTheme.typography.bodySmall, color = tc.textSecondary)
            Spacer(Modifier.height(12.dp))
            SmcToggleRow("EMA 20", "20-period Exponential Moving Average", tc.cyan, indicatorConfig.ema20) { v ->
                onUpdate { it.copy(ema20 = v) }
            }
            SmcToggleRow("EMA 50", "50-period Exponential Moving Average", tc.amber, indicatorConfig.ema50) { v ->
                onUpdate { it.copy(ema50 = v) }
            }
            SmcToggleRow("SMA 200", "200-period Simple Moving Average", tc.violet, indicatorConfig.sma200) { v ->
                onUpdate { it.copy(sma200 = v) }
            }
            SmcToggleRow("Bollinger Bands (20, 2)", "Volatility envelope bands", tc.blue, indicatorConfig.bollingerBands) { v ->
                onUpdate { it.copy(bollingerBands = v) }
            }
            SmcToggleRow("RSI (14) Oscillator", "Bottom momentum sub-pane", tc.violet, indicatorConfig.rsiPane) { v ->
                onUpdate { it.copy(rsiPane = v) }
            }
            SmcToggleRow("Volume Histogram", "Relative tick/bar volume", tc.bullGreen, indicatorConfig.volumeHistogram) { v ->
                onUpdate { it.copy(volumeHistogram = v) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChartSettingsBottomSheet(
    settings: ChartSettings,
    onUpdate: ((ChartSettings) -> ChartSettings) -> Unit,
    onDismiss: () -> Unit
) {
    val tc = LocalTradingColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = tc.surface,
        contentColor = tc.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text("Chart Settings", style = MaterialTheme.typography.titleLarge, color = tc.textPrimary)
            Spacer(Modifier.height(12.dp))
            Text("Candle Style", style = MaterialTheme.typography.titleSmall, color = tc.textSecondary)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                CandleStyle.entries.forEach { style ->
                    val selected = settings.candleStyle == style
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) tc.cyan.copy(alpha = 0.18f) else tc.card)
                            .border(1.dp, if (selected) tc.cyan else tc.border, RoundedCornerShape(10.dp))
                            .clickable { onUpdate { it.copy(candleStyle = style) } }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            style.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) tc.cyan else tc.textSecondary
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            SmcToggleRow("Gridlines", "Show horizontal chart gridlines", tc.cyan, settings.showGridlines) { v ->
                onUpdate { it.copy(showGridlines = v) }
            }
            SmcToggleRow("Candle Countdown", "Show time remaining until bar close", tc.turquoise, settings.showCountdown) { v ->
                onUpdate { it.copy(showCountdown = v) }
            }
            SmcToggleRow("Auto-Fit Price Scale", "Automatically scale high/low range", tc.blue, settings.autoFitPriceScale) { v ->
                onUpdate { it.copy(autoFitPriceScale = v) }
            }
            SmcToggleRow("OHLC HUD Overlay", "Display Open/High/Low/Close readout", tc.bullGreen, settings.showOhlcHud) { v ->
                onUpdate { it.copy(showOhlcHud = v) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InstrumentPickerSheet(
    activeInstrument: Instrument,
    quotes: Map<String, MarketQuote>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val tc = LocalTradingColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = tc.surface,
        contentColor = tc.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text("Select Instrument", style = MaterialTheme.typography.titleLarge, color = tc.textPrimary)
            Text("Switch trading chart symbol", style = MaterialTheme.typography.bodySmall, color = tc.textSecondary)
            Spacer(Modifier.height(12.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(InstrumentCatalog.allInstruments, key = { it.symbol }) { inst ->
                    val quote = quotes[inst.symbol]
                    val isSelected = inst.symbol == activeInstrument.symbol
                    val isPos = (quote?.changePercent ?: 0.0) >= 0.0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pick_symbol_${inst.symbol}")
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) tc.cyan.copy(alpha = 0.14f) else tc.card)
                            .border(1.dp, if (isSelected) tc.cyan else tc.border, RoundedCornerShape(12.dp))
                            .clickable {
                                onSelect(inst.symbol)
                                onDismiss()
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(inst.symbol, style = MaterialTheme.typography.titleMedium, color = tc.textPrimary, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    inst.category.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tc.cyan,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(tc.cyan.copy(alpha = 0.12f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Text(inst.name, style = MaterialTheme.typography.bodySmall, color = tc.textSecondary)
                        }
                        if (quote != null) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    PriceFormatter.formatPrice(quote.price, inst.decimals),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = tc.textPrimary
                                )
                                Text(
                                    PriceFormatter.formatPercent(quote.changePercent),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isPos) tc.bullGreen else tc.bearRed
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
