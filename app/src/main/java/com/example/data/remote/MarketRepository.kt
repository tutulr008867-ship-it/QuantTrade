package com.example.data.remote

import com.example.domain.model.Instrument
import com.example.domain.model.InstrumentCatalog
import com.example.domain.model.MarketChartData
import com.example.domain.model.MarketQuote
import com.example.domain.model.Timeframe
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.max
import kotlin.math.min

class MarketRepository(
    private val service: MarketDataService = MarketDataService()
) {
    private val chartCache = mutableMapOf<Pair<String, Timeframe>, MarketChartData>()
    private val quoteCache = mutableMapOf<String, MarketQuote>()
    private val mutex = Mutex()

    suspend fun getChartData(
        instrument: Instrument,
        timeframe: Timeframe,
        forceRefresh: Boolean = false
    ): MarketChartData {
        val key = instrument.symbol to timeframe
        if (!forceRefresh) {
            mutex.withLock {
                chartCache[key]?.let { cached ->
                    if (System.currentTimeMillis() - cached.lastUpdatedMillis < 4_000L) {
                        return cached
                    }
                }
            }
        }
        val fresh = service.fetchChartData(instrument, timeframe)
        mutex.withLock {
            chartCache[key] = fresh
            updateQuoteCacheFromChart(fresh)
        }
        return fresh
    }

    suspend fun refreshChartTick(
        current: MarketChartData,
        probeLive: Boolean = true
    ): MarketChartData {
        val inst = current.instrument
        val now = System.currentTimeMillis()

        val wsRecent = mutex.withLock {
            quoteCache[inst.symbol]?.takeIf {
                it.isLive && it.sourceLabel.contains("WS", ignoreCase = true) && now - it.updatedAtMillis <= 2_500L
            }
        }
        if (wsRecent != null) {
            if (!current.isLive) {
                return getChartData(inst, current.timeframe, forceRefresh = true)
            }
            val updated = service.applyPriceTickToChart(
                current = current,
                newPrice = wsRecent.price,
                isLive = true,
                sourceLabel = wsRecent.sourceLabel
            )
            mutex.withLock { chartCache[inst.symbol to current.timeframe] = updated }
            return updated
        }

        val liveTick = if (probeLive) service.fetchLatestLivePrice(inst) else null
        if (liveTick != null && !current.isLive) {
            return getChartData(inst, current.timeframe, forceRefresh = true)
        }

        val updated = if (liveTick != null) {
            service.applyPriceTickToChart(
                current = current,
                newPrice = liveTick.price,
                isLive = true,
                sourceLabel = liveTick.sourceLabel
            )
        } else if (!current.isLive) {
            service.advanceDemoChartTick(current)
        } else {
            // Keep real last live data briefly; switch to Demo Mode only if disconnected > 15s
            if (now - current.lastUpdatedMillis > 15_000L) {
                service.advanceDemoChartTick(current.copy(isLive = false, sourceLabel = "Demo Mode"))
            } else {
                current
            }
        }

        mutex.withLock {
            chartCache[inst.symbol to current.timeframe] = updated
            updateQuoteCacheFromChart(updated)
        }
        return updated
    }

    suspend fun applyExternalTickToChart(current: MarketChartData, tick: LiveTick): MarketChartData {
        val updated = service.applyPriceTickToChart(
            current = current,
            newPrice = tick.price,
            isLive = true,
            sourceLabel = tick.sourceLabel
        )
        mutex.withLock {
            chartCache[current.instrument.symbol to current.timeframe] = updated
        }
        return updated
    }

    suspend fun recordExternalQuoteTick(tick: LiveTick): MarketQuote {
        return mutex.withLock {
            val liveExisting = quoteCache[tick.symbol]?.takeIf { it.isLive }
            val baseOpen = liveExisting?.let { it.price - it.change } ?: tick.price
            val change = tick.change ?: (tick.price - baseOpen)
            val changePct = tick.changePercent
                ?: if (baseOpen != 0.0) (change / baseOpen) * 100.0 else 0.0
            val spark = liveExisting?.sparkline?.let {
                if (it.isNotEmpty()) it.dropLast(1) + tick.price else listOf(tick.price)
            } ?: listOf(tick.price)

            val updated = MarketQuote(
                symbol = tick.symbol,
                price = tick.price,
                change = change,
                changePercent = changePct,
                high24h = max(tick.high24h ?: tick.price, liveExisting?.high24h ?: tick.price),
                low24h = min(tick.low24h ?: tick.price, liveExisting?.low24h ?: tick.price),
                isLive = true,
                sourceLabel = tick.sourceLabel,
                sparkline = spark,
                updatedAtMillis = tick.timestampMillis
            )
            quoteCache[tick.symbol] = updated
            updated
        }
    }

    suspend fun getQuotesForSymbols(symbols: List<String>): Map<String, MarketQuote> = coroutineScope {
        val results = symbols.map { sym ->
            async {
                val instrument = InstrumentCatalog.find(sym)
                sym to service.fetchQuote(instrument)
            }
        }.awaitAll()

        mutex.withLock {
            results.forEach { (sym, quote) ->
                val existing = quoteCache[sym]
                if (existing == null || !existing.sourceLabel.contains("WS") ||
                    System.currentTimeMillis() - existing.updatedAtMillis > 2_500L
                ) {
                    quoteCache[sym] = quote
                }
            }
            quoteCache.toMap()
        }
    }

    suspend fun refreshQuotesTick(symbols: List<String>, fetchRemote: Boolean): Map<String, MarketQuote> {
        val instruments = symbols.map { InstrumentCatalog.find(it) }
        val snapshot = mutex.withLock { quoteCache.toMap() }
        val remoteQuotes = if (fetchRemote) {
            service.fetchBatchedYahooQuotes(instruments, snapshot)
        } else {
            emptyMap()
        }

        val now = System.currentTimeMillis()
        return mutex.withLock {
            for (inst in instruments) {
                val existing = quoteCache[inst.symbol]
                if (existing != null && existing.isLive &&
                    existing.sourceLabel.contains("WS") &&
                    now - existing.updatedAtMillis <= 2_500L
                ) {
                    continue
                }
                val live = remoteQuotes[inst.symbol]
                if (live != null) {
                    quoteCache[inst.symbol] = live
                } else if (existing != null && !existing.isLive) {
                    quoteCache[inst.symbol] = service.advanceDemoQuote(existing, inst)
                } else if (existing == null) {
                    val demo = service.generateDemoChartData(inst, Timeframe.M15)
                    quoteCache[inst.symbol] = MarketQuote(
                        symbol = inst.symbol,
                        price = demo.currentPrice,
                        change = demo.change,
                        changePercent = demo.changePercent,
                        high24h = demo.candles.takeLast(96).maxOfOrNull { it.high } ?: demo.currentPrice,
                        low24h = demo.candles.takeLast(96).minOfOrNull { it.low } ?: demo.currentPrice,
                        isLive = false,
                        sourceLabel = "Demo Mode",
                        sparkline = demo.candles.takeLast(24).map { it.close },
                        updatedAtMillis = now
                    )
                }
            }
            quoteCache.toMap()
        }
    }

    private fun updateQuoteCacheFromChart(chart: MarketChartData) {
        val high24h = chart.candles.takeLast(96).maxOfOrNull { it.high } ?: chart.currentPrice
        val low24h = chart.candles.takeLast(96).minOfOrNull { it.low } ?: chart.currentPrice
        val existing = quoteCache[chart.instrument.symbol]
        if (existing != null && existing.isLive && !chart.isLive) {
            return
        }
        if (existing != null && existing.isLive && existing.sourceLabel.contains("WS") &&
            System.currentTimeMillis() - existing.updatedAtMillis <= 2_500L
        ) {
            return
        }
        quoteCache[chart.instrument.symbol] = MarketQuote(
            symbol = chart.instrument.symbol,
            price = chart.currentPrice,
            change = chart.change,
            changePercent = chart.changePercent,
            high24h = high24h,
            low24h = low24h,
            isLive = chart.isLive,
            sourceLabel = chart.sourceLabel,
            sparkline = chart.candles.takeLast(24).map { it.close },
            updatedAtMillis = chart.lastUpdatedMillis
        )
    }
}
