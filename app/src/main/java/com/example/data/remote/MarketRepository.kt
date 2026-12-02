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
            val high24h = fresh.candles.takeLast(96).maxOfOrNull { it.high } ?: fresh.currentPrice
            val low24h = fresh.candles.takeLast(96).minOfOrNull { it.low } ?: fresh.currentPrice
            quoteCache[instrument.symbol] = MarketQuote(
                symbol = instrument.symbol,
                price = fresh.currentPrice,
                change = fresh.change,
                changePercent = fresh.changePercent,
                high24h = high24h,
                low24h = low24h,
                isLive = fresh.isLive,
                sourceLabel = fresh.sourceLabel,
                sparkline = fresh.candles.takeLast(24).map { it.close },
                updatedAtMillis = fresh.lastUpdatedMillis
            )
        }
        return fresh
    }

    suspend fun getQuotesForSymbols(symbols: List<String>): Map<String, MarketQuote> = coroutineScope {
        val results = symbols.map { sym ->
            async {
                val instrument = InstrumentCatalog.find(sym)
                sym to service.fetchQuote(instrument)
            }
        }.awaitAll()

        mutex.withLock {
            results.forEach { (sym, quote) -> quoteCache[sym] = quote }
            quoteCache.toMap()
        }
    }
}
