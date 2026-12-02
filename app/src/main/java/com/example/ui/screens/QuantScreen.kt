package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ai.QuantAnalysisReport
import com.example.data.ai.QuantChatMessage
import com.example.data.local.UserPreferencesState
import com.example.domain.model.PriceFormatter
import com.example.domain.model.QuantModelOption
import com.example.ui.components.LiveStatusPill
import com.example.ui.components.QuantLogo
import com.example.ui.theme.LocalTradingColors
import com.example.ui.viewmodel.ChartUiState
import com.example.ui.viewmodel.QuantUiState
import java.util.Calendar

@Composable
fun QuantScreen(
    quantState: QuantUiState,
    chartState: ChartUiState,
    preferences: UserPreferencesState,
    onSelectModel: (QuantModelOption) -> Unit,
    onInputChange: (String) -> Unit,
    onAnalyzeChart: () -> Unit,
    onSendMessage: (String?) -> Unit,
    onClearChat: () -> Unit,
    onPlotSetupOnChart: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tc = LocalTradingColors.current
    val context = LocalContext.current
    var modelDropdownExpanded by remember { mutableStateOf(false) }
    var voiceStatusNote by remember { mutableStateOf<String?>(null) }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                onInputChange(spoken)
                voiceStatusNote = null
            }
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(quantState.messages.size) {
        if (quantState.messages.isNotEmpty()) {
            listState.animateScrollToItem(quantState.messages.lastIndex)
        }
    }

    val activeSymbol = chartState.activeInstrument.symbol
    val activeTf = chartState.activeTimeframe.label
    val activePrice = chartState.chartData?.currentPrice ?: chartState.activeInstrument.referencePrice
    val isLive = chartState.chartData?.isLive ?: false

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(tc.bgDeep)
    ) {
        // Top Bar: Quant Brand + Model Dropdown + Active Chart Pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            QuantLogo(size = 34.dp)
            Spacer(Modifier.width(10.dp))
            Text("Quant", style = MaterialTheme.typography.titleLarge, color = tc.textPrimary, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(10.dp))

            // Model Selector Dropdown
            Box {
                Row(
                    modifier = Modifier
                        .testTag("quant_model_dropdown")
                        .clip(RoundedCornerShape(10.dp))
                        .background(tc.card)
                        .border(1.dp, tc.border, RoundedCornerShape(10.dp))
                        .clickable { modelDropdownExpanded = true }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        quantState.selectedModel.displayName,
                        style = MaterialTheme.typography.labelMedium,
                        color = tc.cyan
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Select AI model", tint = tc.textSecondary, modifier = Modifier.size(16.dp))
                }
                DropdownMenu(
                    expanded = modelDropdownExpanded,
                    onDismissRequest = { modelDropdownExpanded = false },
                    containerColor = tc.cardElevated
                ) {
                    QuantModelOption.entries.forEach { opt ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(opt.displayName, style = MaterialTheme.typography.titleSmall, color = if (opt == quantState.selectedModel) tc.cyan else tc.textPrimary)
                                    Text(opt.subtitle, style = MaterialTheme.typography.bodySmall, color = tc.textSecondary)
                                }
                            },
                            onClick = {
                                onSelectModel(opt)
                                modelDropdownExpanded = false
                            }
                        )
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            if (quantState.messages.isNotEmpty()) {
                IconButton(
                    onClick = onClearChat,
                    modifier = Modifier.testTag("quant_clear_chat")
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Clear Quant chat", tint = tc.textSecondary)
                }
            }
        }

        // AI Mode Notice Banner (only shown when GEMINI_API_KEY is not configured in Secrets)
        if (!quantState.isLiveAiConfigured) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tc.blue.copy(alpha = 0.12f))
                    .border(1.dp, tc.blue.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Info, contentDescription = null, tint = tc.cyan, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.quant_secrets_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = tc.textSecondary
                )
            }
        }

        // Active Chart Context Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tc.card)
                .border(1.dp, tc.border, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.CandlestickChart, contentDescription = null, tint = tc.turquoise, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                "$activeSymbol • $activeTf",
                style = MaterialTheme.typography.labelLarge,
                color = tc.textPrimary
            )
            Spacer(Modifier.width(8.dp))
            Text(
                PriceFormatter.formatPrice(activePrice, chartState.activeInstrument.decimals),
                style = MaterialTheme.typography.labelMedium,
                color = tc.cyan
            )
            Spacer(Modifier.weight(1f))
            LiveStatusPill(isLive = isLive, sourceLabel = chartState.chartData?.sourceLabel ?: "Demo Mode")
        }

        // Main Body: Initial Greeting Screen OR Active Conversation
        if (quantState.messages.isEmpty()) {
            QuantInitialLanding(
                userName = preferences.profileName,
                activeSymbol = activeSymbol,
                activeTf = activeTf,
                onTryMyChart = onAnalyzeChart,
                onQuickPrompt = { onSendMessage(it) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                items(quantState.messages, key = { it.id }) { msg ->
                    QuantMessageBubble(
                        message = msg,
                        showDisclaimer = preferences.showEducationalDisclaimer,
                        onPlotSetup = onPlotSetupOnChart
                    )
                }
                if (quantState.isGenerating) {
                    item {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(tc.card)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = tc.cyan, strokeWidth = 2.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Quant is reading $activeSymbol ($activeTf) structure...", style = MaterialTheme.typography.bodySmall, color = tc.textSecondary)
                        }
                    }
                }
            }
        }

        // Quick "Analyze my chart" pill above input when already in conversation
        if (quantState.messages.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickPromptChip("Analyze my chart", onClick = onAnalyzeChart)
                QuickPromptChip("Where is liquidity?", onClick = { onSendMessage("Where are the BSL and SSL liquidity pools?") })
                QuickPromptChip("Open FVGs?", onClick = { onSendMessage("Explain the open Fair Value Gaps") })
                QuickPromptChip("Entry & R:R?", onClick = { onSendMessage("What are the entry, stop loss, and take profit levels?") })
            }
        }

        voiceStatusNote?.let { note ->
            Text(
                note,
                style = MaterialTheme.typography.bodySmall,
                color = tc.amber,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
            )
        }

        // Bottom Input Bar: "Ask Quant anything" + Mic + Send
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = quantState.inputText,
                onValueChange = onInputChange,
                placeholder = { Text(stringResource(R.string.quant_ask_hint), color = tc.textMuted) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSendMessage(null) }),
                trailingIcon = {
                    IconButton(
                        onClick = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Ask Quant about $activeSymbol")
                            }
                            runCatching {
                                if (intent.resolveActivity(context.packageManager) != null) {
                                    speechLauncher.launch(intent)
                                } else {
                                    voiceStatusNote = "Voice recognition unavailable on this device — type your question below."
                                }
                            }.onFailure {
                                voiceStatusNote = "Voice recognition unavailable — please type your question."
                            }
                        },
                        modifier = Modifier.testTag("quant_mic_button")
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = "Voice input", tint = tc.cyan)
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = tc.card,
                    unfocusedContainerColor = tc.card,
                    focusedBorderColor = tc.cyan,
                    unfocusedBorderColor = tc.border,
                    focusedTextColor = tc.textPrimary,
                    unfocusedTextColor = tc.textPrimary
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("quant_input_field")
            )

            Spacer(Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .size(50.dp)
                    .testTag("quant_send_button")
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (quantState.inputText.isNotBlank()) Brush.linearGradient(listOf(tc.cyan, tc.turquoise))
                        else Brush.linearGradient(listOf(tc.cardElevated, tc.cardElevated))
                    )
                    .clickable(enabled = quantState.inputText.isNotBlank() && !quantState.isGenerating) {
                        onSendMessage(null)
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send to Quant",
                    tint = if (quantState.inputText.isNotBlank()) tc.bgDeep else tc.textMuted,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun QuantInitialLanding(
    userName: String,
    activeSymbol: String,
    activeTf: String,
    onTryMyChart: () -> Unit,
    onQuickPrompt: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tc = LocalTradingColors.current
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greetingPrefix = when {
        hour < 12 -> "Good morning"
        hour < 17 -> "Good afternoon"
        else -> "Good evening"
    }

    Column(
        modifier = modifier.padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        QuantLogo(size = 68.dp)
        Spacer(Modifier.height(18.dp))
        Text(
            text = "$greetingPrefix, $userName",
            style = MaterialTheme.typography.headlineLarge,
            color = tc.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Ready to inspect $activeSymbol ($activeTf) market structure, liquidity pools, FVGs, and risk-defined setups.",
            style = MaterialTheme.typography.bodyMedium,
            color = tc.textSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(22.dp))

        Button(
            onClick = onTryMyChart,
            colors = ButtonDefaults.buttonColors(
                containerColor = tc.cyan,
                contentColor = tc.bgDeep
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth(0.76f)
                .height(50.dp)
                .testTag("quant_try_my_chart_button")
        ) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.quant_try_chart), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(10.dp))

        OutlinedButton(
            onClick = onTryMyChart,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth(0.76f)
                .height(46.dp)
                .testTag("quant_analyze_chart_button")
        ) {
            Text("Analyze My Chart ($activeSymbol $activeTf)", style = MaterialTheme.typography.labelLarge, color = tc.cyan)
        }

        Spacer(Modifier.height(22.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickPromptChip("Where is BSL & SSL?") { onQuickPrompt("Where are the Buyside and Sellside Liquidity pools?") }
            QuickPromptChip("Check open FVGs") { onQuickPrompt("Are there any unmitigated Fair Value Gaps?") }
            QuickPromptChip("Trend & RSI") { onQuickPrompt("What is the current trend and RSI reading?") }
        }
    }
}

@Composable
private fun QuickPromptChip(text: String, onClick: () -> Unit) {
    val tc = LocalTradingColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(tc.card)
            .border(1.dp, tc.border, RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = tc.textSecondary)
    }
}

@Composable
private fun QuantMessageBubble(
    message: QuantChatMessage,
    showDisclaimer: Boolean,
    onPlotSetup: () -> Unit
) {
    val tc = LocalTradingColors.current
    if (message.isUser) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(tc.cyan.copy(alpha = 0.16f))
                    .border(1.dp, tc.cyan.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(message.text, style = MaterialTheme.typography.bodyMedium, color = tc.textPrimary)
            }
        }
    } else if (message.report != null) {
        QuantReportCard(
            report = message.report,
            showDisclaimer = showDisclaimer,
            onPlotSetup = onPlotSetup
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(tc.card)
                .border(1.dp, tc.border, RoundedCornerShape(14.dp))
                .padding(14.dp)
        ) {
            Text(message.text, style = MaterialTheme.typography.bodyMedium, color = tc.textPrimary)
        }
    }
}

@Composable
private fun QuantReportCard(
    report: QuantAnalysisReport,
    showDisclaimer: Boolean,
    onPlotSetup: () -> Unit
) {
    val tc = LocalTradingColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(tc.card)
            .border(1.dp, tc.cyan.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    "${report.symbol} (${report.timeframeLabel}) • ${report.modelUsed}",
                    style = MaterialTheme.typography.titleMedium,
                    color = tc.cyan,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    if (report.isLiveMarketData) "Grounded in live market candles" else "Grounded in Demo Mode chart candles",
                    style = MaterialTheme.typography.labelSmall,
                    color = tc.textSecondary
                )
            }
            val badgeColor = if (report.isSampleResponse) tc.amber else tc.bullGreen
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(badgeColor.copy(alpha = 0.18f))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    if (report.isSampleResponse) "SAMPLE AI" else "GEMINI LIVE",
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeColor
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = tc.border)
        Spacer(Modifier.height(10.dp))

        ReportSection("1. Market Structure", report.marketStructure, tc.textPrimary)
        ReportSection("2. Current Trend", report.currentTrend, tc.turquoise)
        ReportSection("3. Liquidity Areas", report.liquidityAreas, tc.cyan)
        ReportSection("4. Support & Resistance", report.supportResistance, tc.blue)
        ReportSection("5. Order Blocks", report.orderBlocks, tc.textPrimary)
        ReportSection("6. Fair Value Gaps", report.fairValueGaps, tc.turquoise)
        ReportSection("7. Potential Entry Areas", report.potentialEntryAreas, tc.cyan)
        ReportSection("8. Stop-Loss Placement", report.stopLossPlacement, tc.bearRed)
        ReportSection("9. Take-Profit Targets", report.takeProfitTargets, tc.bullGreen)
        ReportSection("10. Risk-to-Reward Ratio", report.riskToRewardRatio, tc.amber)

        if (report.suggestedSetup != null) {
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onPlotSetup,
                colors = ButtonDefaults.buttonColors(containerColor = tc.cyan.copy(alpha = 0.18f), contentColor = tc.cyan),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quant_plot_setup_button")
            ) {
                Text("Plot Entry / SL / TP on Chart", style = MaterialTheme.typography.labelLarge)
            }
        }

        if (showDisclaimer) {
            Spacer(Modifier.height(8.dp))
            Text(
                report.educationalDisclaimer,
                style = MaterialTheme.typography.bodySmall,
                color = tc.textMuted
            )
        }
    }
}

@Composable
private fun ReportSection(title: String, value: String, valueColor: androidx.compose.ui.graphics.Color) {
    val tc = LocalTradingColors.current
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = tc.textSecondary)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = valueColor)
    }
}
