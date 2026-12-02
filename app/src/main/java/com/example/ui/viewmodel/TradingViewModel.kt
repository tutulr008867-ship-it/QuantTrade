package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.ai.GeminiRestQuantAiRepository
import com.example.data.ai.QuantAiRepository
import com.example.data.ai.QuantAnalysisReport
import com.example.data.ai.QuantChatMessage
import com.example.data.local.PreferencesRepository
import com.example.data.local.PriceAlertEntity
import com.example.data.local.QuantTradeDatabase
import com.example.data.local.SavedDrawingEntity
import com.example.data.local.UserPreferencesState
import com.example.data.local.WatchlistItemEntity
import com.example.data.remote.MarketRepository
import com.example.data.remote.RealtimePriceStream
import com.example.domain.model.ChartDrawing
import com.example.domain.model.ChartSettings
import com.example.domain.model.DrawingTool
import com.example.domain.model.IndicatorConfig
import com.example.domain.model.Instrument
import com.example.domain.model.InstrumentCatalog
import com.example.domain.model.MarketChartData
import com.example.domain.model.MarketQuote
import com.example.domain.model.PriceFormatter
import com.example.domain.model.QuantModelOption
import com.example.domain.model.SmcConfig
import com.example.domain.model.ThemeVariant
import com.example.domain.model.Timeframe
import com.example.domain.smc.SmcAnalysis
import com.example.domain.smc.SmcAnalyzer
import com.example.domain.smc.StructureBias
import com.example.notifications.AlertNotificationManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class NavTab(val route: String, val label: String) {
    WATCHLIST("watchlist", "Watchlist"),
    CHART("chart", "Chart"),
    QUANT("quant", "Quant"),
    ALERTS("alerts", "Alerts"),
    MENU("menu", "Menu")
}

data class PendingDrawingAnchor(
    val index: Int,
    val price: Double
)

data class ChartUiState(
    val activeInstrument: Instrument = InstrumentCatalog.coreInstruments.first(),
    val activeTimeframe: Timeframe = Timeframe.M15,
    val chartData: MarketChartData? = null,
    val smcAnalysis: SmcAnalysis? = null,
    val isLoading: Boolean = true,
    val activeDrawingTool: DrawingTool = DrawingTool.NONE,
    val pendingAnchor: PendingDrawingAnchor? = null,
    val drawings: List<ChartDrawing> = emptyList(),
    val undoStack: List<List<ChartDrawing>> = emptyList(),
    val redoStack: List<List<ChartDrawing>> = emptyList(),
    val isFullScreen: Boolean = false,
    val candleCountdownText: String = "00:00"
)

data class QuantUiState(
    val selectedModel: QuantModelOption = QuantModelOption.QUANT_PRO,
    val messages: List<QuantChatMessage> = emptyList(),
    val isGenerating: Boolean = false,
    val inputText: String = "",
    val latestReport: QuantAnalysisReport? = null,
    val isLiveAiConfigured: Boolean = false
)

class TradingViewModel @JvmOverloads constructor(
    application: Application
) : AndroidViewModel(application) {

    private val db = QuantTradeDatabase.getInstance(application)
    private val watchlistDao = db.watchlistDao()
    private val alertDao = db.alertDao()
    private val drawingDao = db.drawingDao()
    private val prefsRepo = PreferencesRepository(application)
    private val marketRepo = MarketRepository()
    private val realtimeStream = RealtimePriceStream()
    private val aiRepo: QuantAiRepository = GeminiRestQuantAiRepository(BuildConfig.GEMINI_API_KEY)
    private val notificationManager = AlertNotificationManager(application)

    val preferences: StateFlow<UserPreferencesState> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferencesState())

    val alerts: StateFlow<List<PriceAlertEntity>> = alertDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _watchlistSymbols = MutableStateFlow<List<String>>(emptyList())
    val watchlistSymbols: StateFlow<List<String>> = _watchlistSymbols.asStateFlow()

    private val _quotes = MutableStateFlow<Map<String, MarketQuote>>(emptyMap())
    val quotes: StateFlow<Map<String, MarketQuote>> = _quotes.asStateFlow()

    private val _watchlistLoading = MutableStateFlow(true)
    val watchlistLoading: StateFlow<Boolean> = _watchlistLoading.asStateFlow()

    private val _chartState = MutableStateFlow(ChartUiState())
    val chartState: StateFlow<ChartUiState> = _chartState.asStateFlow()

    private val _quantState = MutableStateFlow(
        QuantUiState(isLiveAiConfigured = aiRepo.isLiveAiConfigured)
    )
    val quantState: StateFlow<QuantUiState> = _quantState.asStateFlow()

    private val _activeTab = MutableStateFlow(NavTab.CHART)
    val activeTab: StateFlow<NavTab> = _activeTab.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    init {
        seedWatchlistIfNeeded()
        observeWatchlistAndDrawings()
        observeRealtimeStream()
        startLivePollingLoop()
        startCountdownTicker()
        loadInitialChart()
    }

    private fun seedWatchlistIfNeeded() {
        viewModelScope.launch {
            val existing = watchlistDao.getAllOnce()
            if (existing.isEmpty()) {
                val seeded = InstrumentCatalog.coreInstruments.mapIndexed { idx, inst ->
                    WatchlistItemEntity(symbol = inst.symbol, sortOrder = idx)
                }
                watchlistDao.insertAll(seeded)
            }
            val initialPrefs = prefsRepo.preferencesFlow.first()
            _chartState.update { it.copy(activeTimeframe = initialPrefs.defaultTimeframe) }
            _quantState.update { it.copy(selectedModel = initialPrefs.defaultModel) }
        }
    }

    private fun observeWatchlistAndDrawings() {
        viewModelScope.launch {
            watchlistDao.observeAll().collectLatest { entities ->
                val syms = entities.map { it.symbol }
                _watchlistSymbols.value = syms
                if (syms.isNotEmpty()) {
                    refreshWatchlistQuotes(syms)
                }
            }
        }

        viewModelScope.launch {
            _chartState
                .map { it.activeInstrument.symbol to it.activeTimeframe }
                .distinctUntilChanged()
                .collectLatest { (sym, tf) ->
                    drawingDao.observeForChart(sym, tf.label).collectLatest { rows ->
                        val mapped = rows.map { r ->
                            ChartDrawing(
                                id = r.id,
                                symbol = r.symbol,
                                timeframe = tf,
                                tool = DrawingTool.entries.firstOrNull { it.name == r.toolName }
                                    ?: DrawingTool.TRENDLINE,
                                startIndex = r.startIndex,
                                startPrice = r.startPrice,
                                endIndex = r.endIndex,
                                endPrice = r.endPrice
                            )
                        }
                        _chartState.update { it.copy(drawings = mapped) }
                    }
                }
        }
    }

    private fun observeRealtimeStream() {
        realtimeStream.start()
        viewModelScope.launch {
            var lastActiveSmcUpdateMs = 0L
            realtimeStream.ticks.collect { tick ->
                val updatedQuote = marketRepo.recordExternalQuoteTick(tick)
                _quotes.update { it + (tick.symbol to updatedQuote) }
                _watchlistLoading.value = false

                val currentChart = _chartState.value.chartData
                if (currentChart != null && currentChart.instrument.symbol == tick.symbol) {
                    val now = System.currentTimeMillis()
                    if (!currentChart.isLive) {
                        if (now - lastActiveSmcUpdateMs >= 3_000L) {
                            lastActiveSmcUpdateMs = now
                            refreshActiveChart(forceRefresh = true)
                        }
                    } else if (now - lastActiveSmcUpdateMs >= 400L) {
                        lastActiveSmcUpdateMs = now
                        val patched = marketRepo.applyExternalTickToChart(currentChart, tick)
                        val smc = withContext(Dispatchers.Default) {
                            SmcAnalyzer.analyze(patched.candles)
                        }
                        if (_chartState.value.activeInstrument.symbol == tick.symbol &&
                            _chartState.value.activeTimeframe == patched.timeframe
                        ) {
                            _chartState.update {
                                it.copy(chartData = patched, smcAnalysis = smc, isLoading = false)
                            }
                        }
                        evaluateAlerts(tick.symbol, patched.currentPrice, smc)
                    }
                } else {
                    evaluatePriceOnlyAlerts(tick.symbol, tick.price)
                }
            }
        }
    }

    private fun loadInitialChart() {
        refreshActiveChart(forceRefresh = true)
    }

    private fun startLivePollingLoop() {
        viewModelScope.launch {
            var tickCount = 0
            while (isActive) {
                val intervalSec = preferences.value.refreshIntervalSec.coerceIn(1, 60)
                delay(intervalSec * 1000L)
                tickCount++

                val currentData = _chartState.value.chartData
                if (currentData == null || tickCount % 30 == 0) {
                    refreshActiveChart(forceRefresh = true)
                } else {
                    val inst = currentData.instrument
                    val tf = currentData.timeframe
                    val updated = marketRepo.refreshChartTick(
                        current = currentData,
                        probeLive = currentData.isLive || (tickCount % 5 == 0)
                    )
                    val smc = withContext(Dispatchers.Default) {
                        SmcAnalyzer.analyze(updated.candles)
                    }
                    if (_chartState.value.activeInstrument.symbol == inst.symbol &&
                        _chartState.value.activeTimeframe == tf
                    ) {
                        _chartState.update {
                            it.copy(chartData = updated, smcAnalysis = smc, isLoading = false)
                        }
                    }
                    evaluateAlerts(inst.symbol, updated.currentPrice, smc)
                }

                val syms = _watchlistSymbols.value
                if (syms.isNotEmpty()) {
                    val hasAnyLive = _quotes.value.values.any { it.isLive }
                    val shouldFetchRemote = (tickCount % 2 == 0 && hasAnyLive) || (tickCount % 5 == 0)
                    val map = marketRepo.refreshQuotesTick(syms, fetchRemote = shouldFetchRemote)
                    _quotes.value = map
                    _watchlistLoading.value = false
                    map.forEach { (sym, quote) ->
                        evaluatePriceOnlyAlerts(sym, quote.price)
                    }
                }
            }
        }
    }

    private fun startCountdownTicker() {
        viewModelScope.launch {
            while (isActive) {
                val tfSec = _chartState.value.activeTimeframe.seconds
                val nowSec = System.currentTimeMillis() / 1000L
                val rem = (tfSec - (nowSec % tfSec)).coerceAtLeast(0L)
                val hrs = rem / 3600L
                val mins = (rem % 3600L) / 60L
                val secs = rem % 60L
                val formatted = if (hrs > 0) {
                    "%02d:%02d:%02d".format(hrs, mins, secs)
                } else {
                    "%02d:%02d".format(mins, secs)
                }
                _chartState.update { it.copy(candleCountdownText = formatted) }
                delay(1000L)
            }
        }
    }

    fun selectTab(tab: NavTab) {
        _activeTab.value = tab
    }

    fun openInstrumentInChart(symbol: String) {
        val instrument = InstrumentCatalog.find(symbol)
        _chartState.update {
            it.copy(
                activeInstrument = instrument,
                isLoading = true,
                pendingAnchor = null,
                undoStack = emptyList(),
                redoStack = emptyList()
            )
        }
        _activeTab.value = NavTab.CHART
        refreshActiveChart(forceRefresh = true)
    }

    fun selectTimeframe(timeframe: Timeframe) {
        if (_chartState.value.activeTimeframe == timeframe) return
        _chartState.update {
            it.copy(
                activeTimeframe = timeframe,
                isLoading = true,
                pendingAnchor = null,
                undoStack = emptyList(),
                redoStack = emptyList()
            )
        }
        refreshActiveChart(forceRefresh = true)
    }

    fun refreshActiveChart(forceRefresh: Boolean = true) {
        val inst = _chartState.value.activeInstrument
        val tf = _chartState.value.activeTimeframe
        viewModelScope.launch {
            val data = marketRepo.getChartData(inst, tf, forceRefresh = forceRefresh)
            val smc = SmcAnalyzer.analyze(data.candles)
            // Ignore stale response if user switched instrument/timeframe mid-flight,
            // and avoid downgrading an already-live chart on a brief background refresh glitch
            val current = _chartState.value
            if (current.activeInstrument.symbol == inst.symbol &&
                current.activeTimeframe == tf
            ) {
                val existingChart = current.chartData
                val keepExistingLive = !data.isLive &&
                    existingChart != null &&
                    existingChart.instrument.symbol == inst.symbol &&
                    existingChart.timeframe == tf &&
                    existingChart.isLive &&
                    System.currentTimeMillis() - existingChart.lastUpdatedMillis <= 15_000L
                if (!keepExistingLive) {
                    _chartState.update {
                        it.copy(
                            chartData = data,
                            smcAnalysis = smc,
                            isLoading = false
                        )
                    }
                }
            }
            evaluateAlerts(inst.symbol, data.currentPrice, smc)
        }
    }

    private suspend fun refreshWatchlistQuotes(symbols: List<String>) {
        val map = marketRepo.getQuotesForSymbols(symbols)
        _quotes.value = map
        _watchlistLoading.value = false
        map.forEach { (sym, quote) ->
            evaluatePriceOnlyAlerts(sym, quote.price)
        }
    }

    // --- Watchlist CRUD ---
    fun addToWatchlist(symbol: String) {
        viewModelScope.launch {
            val current = _watchlistSymbols.value
            if (symbol !in current) {
                watchlistDao.insert(WatchlistItemEntity(symbol = symbol, sortOrder = current.size))
                refreshWatchlistQuotes(current + symbol)
            }
        }
    }

    fun removeFromWatchlist(symbol: String) {
        viewModelScope.launch {
            if (_watchlistSymbols.value.size <= 1) {
                _statusBanner.value = "Keep at least one symbol in your watchlist"
                return@launch
            }
            watchlistDao.deleteBySymbol(symbol)
        }
    }

    // --- Chart Tools, Undo / Redo, Fullscreen ---
    fun setDrawingTool(tool: DrawingTool) {
        _chartState.update {
            it.copy(activeDrawingTool = tool, pendingAnchor = null)
        }
    }

    fun onChartPointTapped(candleIndex: Int, price: Double) {
        val state = _chartState.value
        val tool = state.activeDrawingTool
        if (tool == DrawingTool.NONE) return

        val inst = state.activeInstrument
        val tf = state.activeTimeframe

        if (tool == DrawingTool.HORIZONTAL_LINE) {
            val drawing = ChartDrawing(
                id = UUID.randomUUID().toString(),
                symbol = inst.symbol,
                timeframe = tf,
                tool = tool,
                startIndex = candleIndex,
                startPrice = price,
                endIndex = candleIndex,
                endPrice = price
            )
            commitDrawingAdd(drawing)
            _chartState.update { it.copy(activeDrawingTool = DrawingTool.NONE, pendingAnchor = null) }
            return
        }

        val anchor = state.pendingAnchor
        if (anchor == null) {
            _chartState.update { it.copy(pendingAnchor = PendingDrawingAnchor(candleIndex, price)) }
        } else {
            val drawing = ChartDrawing(
                id = UUID.randomUUID().toString(),
                symbol = inst.symbol,
                timeframe = tf,
                tool = tool,
                startIndex = anchor.index,
                startPrice = anchor.price,
                endIndex = candleIndex,
                endPrice = price
            )
            commitDrawingAdd(drawing)
            _chartState.update { it.copy(activeDrawingTool = DrawingTool.NONE, pendingAnchor = null) }
        }
    }

    private fun commitDrawingAdd(drawing: ChartDrawing) {
        val prev = _chartState.value.drawings
        val next = prev + drawing
        _chartState.update {
            it.copy(
                drawings = next,
                undoStack = it.undoStack + listOf(prev),
                redoStack = emptyList()
            )
        }
        persistDrawing(drawing)
    }

    fun undoDrawing() {
        val state = _chartState.value
        val previous = state.undoStack.lastOrNull() ?: return
        val current = state.drawings
        _chartState.update {
            it.copy(
                drawings = previous,
                undoStack = it.undoStack.dropLast(1),
                redoStack = it.redoStack + listOf(current)
            )
        }
        syncDrawingsInDb(state.activeInstrument.symbol, state.activeTimeframe, previous)
    }

    fun redoDrawing() {
        val state = _chartState.value
        val next = state.redoStack.lastOrNull() ?: return
        val current = state.drawings
        _chartState.update {
            it.copy(
                drawings = next,
                undoStack = it.undoStack + listOf(current),
                redoStack = it.redoStack.dropLast(1)
            )
        }
        syncDrawingsInDb(state.activeInstrument.symbol, state.activeTimeframe, next)
    }

    fun clearAllDrawings() {
        val state = _chartState.value
        if (state.drawings.isEmpty()) return
        val prev = state.drawings
        _chartState.update {
            it.copy(
                drawings = emptyList(),
                undoStack = it.undoStack + listOf(prev),
                redoStack = emptyList(),
                pendingAnchor = null
            )
        }
        viewModelScope.launch {
            drawingDao.deleteAllForChart(state.activeInstrument.symbol, state.activeTimeframe.label)
        }
    }

    private fun persistDrawing(d: ChartDrawing) {
        viewModelScope.launch {
            drawingDao.insert(
                SavedDrawingEntity(
                    id = d.id,
                    symbol = d.symbol,
                    timeframeLabel = d.timeframe.label,
                    toolName = d.tool.name,
                    startIndex = d.startIndex,
                    startPrice = d.startPrice,
                    endIndex = d.endIndex,
                    endPrice = d.endPrice
                )
            )
        }
    }

    private fun syncDrawingsInDb(symbol: String, tf: Timeframe, drawings: List<ChartDrawing>) {
        viewModelScope.launch {
            drawingDao.deleteAllForChart(symbol, tf.label)
            drawings.forEach { d ->
                drawingDao.insert(
                    SavedDrawingEntity(
                        id = d.id,
                        symbol = d.symbol,
                        timeframeLabel = d.timeframe.label,
                        toolName = d.tool.name,
                        startIndex = d.startIndex,
                        startPrice = d.startPrice,
                        endIndex = d.endIndex,
                        endPrice = d.endPrice
                    )
                )
            }
        }
    }

    fun toggleFullScreen() {
        _chartState.update { it.copy(isFullScreen = !it.isFullScreen) }
    }

    fun exitFullScreen() {
        _chartState.update { it.copy(isFullScreen = false) }
    }

    // --- SMC, Indicator, & Chart Settings Updates ---
    fun updateSmcConfig(transform: (SmcConfig) -> SmcConfig) {
        viewModelScope.launch {
            prefsRepo.updateSmcConfig(transform(preferences.value.smcConfig))
        }
    }

    fun updateIndicatorConfig(transform: (IndicatorConfig) -> IndicatorConfig) {
        viewModelScope.launch {
            prefsRepo.updateIndicatorConfig(transform(preferences.value.indicatorConfig))
        }
    }

    fun updateChartSettings(transform: (ChartSettings) -> ChartSettings) {
        viewModelScope.launch {
            prefsRepo.updateChartSettings(transform(preferences.value.chartSettings))
        }
    }

    // --- Quant AI Assistant ---
    fun selectQuantModel(model: QuantModelOption) {
        _quantState.update { it.copy(selectedModel = model) }
        viewModelScope.launch {
            val p = preferences.value
            prefsRepo.updateAiPrefs(model, p.showEducationalDisclaimer, p.autoPlotAiSetup)
        }
    }

    fun updateQuantInput(text: String) {
        _quantState.update { it.copy(inputText = text) }
    }

    fun analyzeActiveChartWithQuant(switchToQuantTab: Boolean = false) {
        if (switchToQuantTab) {
            _activeTab.value = NavTab.QUANT
        }
        val data = _chartState.value.chartData ?: return
        val smc = _chartState.value.smcAnalysis ?: SmcAnalyzer.analyze(data.candles)
        val model = _quantState.value.selectedModel

        val userMsg = QuantChatMessage(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text = "Analyze my ${data.instrument.symbol} (${data.timeframe.label}) chart"
        )
        _quantState.update {
            it.copy(
                messages = it.messages + userMsg,
                isGenerating = true
            )
        }

        viewModelScope.launch {
            val report = aiRepo.analyzeChart(data, smc, model)
            val aiMsg = QuantChatMessage(
                id = UUID.randomUUID().toString(),
                isUser = false,
                text = "${report.symbol} (${report.timeframeLabel}) Smart Money Analysis",
                report = report,
                isSampleOutput = report.isSampleResponse
            )
            _quantState.update {
                it.copy(
                    messages = it.messages + aiMsg,
                    isGenerating = false,
                    latestReport = report
                )
            }
        }
    }

    fun sendQuantMessage(customText: String? = null) {
        val text = (customText ?: _quantState.value.inputText).trim()
        if (text.isBlank()) return
        val data = _chartState.value.chartData ?: return
        val smc = _chartState.value.smcAnalysis ?: SmcAnalyzer.analyze(data.candles)
        val model = _quantState.value.selectedModel

        val userMsg = QuantChatMessage(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text = text
        )
        _quantState.update {
            it.copy(
                inputText = if (customText == null) "" else it.inputText,
                messages = it.messages + userMsg,
                isGenerating = true
            )
        }

        viewModelScope.launch {
            val reply = aiRepo.askFollowUp(text, data, smc, model, _quantState.value.messages)
            val aiMsg = QuantChatMessage(
                id = UUID.randomUUID().toString(),
                isUser = false,
                text = reply,
                isSampleOutput = !aiRepo.isLiveAiConfigured
            )
            _quantState.update {
                it.copy(
                    messages = it.messages + aiMsg,
                    isGenerating = false
                )
            }
        }
    }

    fun clearQuantChat() {
        _quantState.update { it.copy(messages = emptyList(), latestReport = null) }
    }

    fun plotSetupOnChart() {
        viewModelScope.launch {
            prefsRepo.updateSmcConfig(preferences.value.smcConfig.copy(showTradeSetup = true))
            _activeTab.value = NavTab.CHART
            _statusBanner.value = "Entry, Stop Loss & Take Profit plotted on chart"
        }
    }

    // --- Alerts Management & Triggering ---
    fun saveAlert(
        existingId: Long = 0L,
        symbol: String,
        timeframeLabel: String,
        alertType: String,
        condition: String,
        bias: String,
        targetPrice: Double,
        note: String
    ) {
        viewModelScope.launch {
            alertDao.insert(
                PriceAlertEntity(
                    id = existingId,
                    symbol = symbol,
                    timeframeLabel = timeframeLabel,
                    alertType = alertType,
                    condition = condition,
                    bias = bias,
                    targetPrice = targetPrice,
                    note = note.ifBlank { "$symbol $condition" },
                    isEnabled = true,
                    isTriggered = false,
                    triggeredAtMillis = null
                )
            )
        }
    }

    fun toggleAlertEnabled(alert: PriceAlertEntity) {
        viewModelScope.launch {
            alertDao.update(alert.copy(isEnabled = !alert.isEnabled))
        }
    }

    fun deleteAlert(id: Long) {
        viewModelScope.launch {
            alertDao.deleteById(id)
        }
    }

    fun testTriggerAlert(alert: PriceAlertEntity) {
        viewModelScope.launch {
            triggerAlertNow(alert, _quotes.value[alert.symbol]?.price ?: alert.targetPrice)
        }
    }

    private suspend fun evaluatePriceOnlyAlerts(symbol: String, price: Double) {
        val active = alerts.value.filter { it.symbol == symbol && it.isEnabled && !it.isTriggered && it.alertType == "PRICE" }
        for (alert in active) {
            val hit = when (alert.condition) {
                "ABOVE" -> price >= alert.targetPrice
                "BELOW" -> price <= alert.targetPrice
                "CROSSES" -> kotlin.math.abs(price - alert.targetPrice) <= InstrumentCatalog.find(symbol).pipSize * 5
                else -> false
            }
            if (hit) triggerAlertNow(alert, price)
        }
    }

    private suspend fun evaluateAlerts(symbol: String, price: Double, smc: SmcAnalysis) {
        evaluatePriceOnlyAlerts(symbol, price)
        val indicatorAlerts = alerts.value.filter {
            it.symbol == symbol && it.isEnabled && !it.isTriggered && it.alertType == "INDICATOR"
        }
        for (alert in indicatorAlerts) {
            val hit = when (alert.condition) {
                "BOS" -> smc.structureBreaks.lastOrNull()?.type == "BOS" &&
                    ((alert.bias == "BULLISH" && smc.trendBias == StructureBias.BULLISH) ||
                        (alert.bias == "BEARISH" && smc.trendBias == StructureBias.BEARISH))
                "CHOCH" -> smc.structureBreaks.lastOrNull()?.type == "CHoCH"
                "BULL_FVG" -> smc.bullishFvgs.any { price in it.bottomPrice..it.topPrice }
                "BEAR_FVG" -> smc.bearishFvgs.any { price in it.bottomPrice..it.topPrice }
                "RSI_OB" -> (smc.latestRsi ?: 50.0) >= 70.0
                "RSI_OS" -> (smc.latestRsi ?: 50.0) <= 30.0
                else -> false
            }
            if (hit) triggerAlertNow(alert, price)
        }
    }

    private suspend fun triggerAlertNow(alert: PriceAlertEntity, price: Double) {
        alertDao.update(
            alert.copy(
                isTriggered = true,
                triggeredAtMillis = System.currentTimeMillis()
            )
        )
        val inst = InstrumentCatalog.find(alert.symbol)
        val priceStr = PriceFormatter.formatPrice(price, inst.decimals)
        val title = "${alert.symbol} ${alert.bias} Alert Triggered"
        val body = "${alert.condition} @ $priceStr (${alert.timeframeLabel}) — ${alert.note}"
        _statusBanner.value = "$title: $body"
        if (preferences.value.notificationsEnabled) {
            notificationManager.sendAlertNotification(alert.id.toInt().coerceAtLeast(100), title, body)
        }
    }

    // --- Menu & Settings Updates ---
    fun updateProfile(name: String, email: String) {
        viewModelScope.launch { prefsRepo.updateProfile(name, email) }
    }

    fun updateGeneralSettings(currency: String, refreshSec: Int, haptics: Boolean) {
        viewModelScope.launch { prefsRepo.updateGeneral(currency, refreshSec, haptics) }
    }

    fun updateNotificationSettings(enabled: Boolean, sound: Boolean) {
        viewModelScope.launch { prefsRepo.updateNotifications(enabled, sound) }
    }

    fun updateThemeVariant(variant: ThemeVariant) {
        viewModelScope.launch { prefsRepo.updateTheme(variant) }
    }

    fun updateDefaultTimeframe(tf: Timeframe) {
        viewModelScope.launch { prefsRepo.updateDefaultTimeframe(tf) }
    }

    fun updateAiSettings(model: QuantModelOption, showDisclaimer: Boolean, autoPlot: Boolean) {
        _quantState.update { it.copy(selectedModel = model) }
        viewModelScope.launch { prefsRepo.updateAiPrefs(model, showDisclaimer, autoPlot) }
    }

    fun dismissBanner() {
        _statusBanner.value = null
    }

    override fun onCleared() {
        realtimeStream.close()
        super.onCleared()
    }
}
