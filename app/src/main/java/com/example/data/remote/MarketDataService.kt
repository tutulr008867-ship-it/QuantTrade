package com.example.data.remote

import android.util.Log
import com.example.domain.model.Candle
import com.example.domain.model.Instrument
import com.example.domain.model.MarketChartData
import com.example.domain.model.MarketQuote
import com.example.domain.model.Timeframe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

class MarketDataService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun fetchChartData(instrument: Instrument, timeframe: Timeframe): MarketChartData =
        withContext(Dispatchers.IO) {
            // 1. Crypto: prefer 24/7 Kraken Spot OHLC + live Kraken/Coinbase spot tick
            if (instrument.symbol in CRYPTO_SYMBOLS) {
                val krakenChart = runCatching { fetchFromKraken(instrument, timeframe) }
                    .onFailure { Log.w(TAG, "Kraken OHLC failed for ${instrument.symbol}: ${it.message}") }
                    .getOrNull()
                if (krakenChart != null && krakenChart.candles.size >= 20) {
                    val liveCrypto = runCatching { fetchCryptoLiveTick(instrument) }.getOrNull()
                    return@withContext if (liveCrypto != null) {
                        applyPriceTickToChart(krakenChart, liveCrypto.price, true, liveCrypto.sourceLabel)
                    } else {
                        krakenChart
                    }
                }
            }

            // 2. Gold & Forex: fetch real-time Spot BBO from Swissquote (plus Gold-API fallback)
            val liveSpotTick = if (instrument.swissquotePair != null) {
                runCatching { fetchSwissquoteTick(instrument) }.getOrNull()
                    ?: if (instrument.symbol == "XAUUSD") runCatching { fetchGoldApiTick(instrument) }.getOrNull() else null
            } else {
                null
            }

            // 3. Historical candles from Yahoo Finance (try spot XAUUSD=X before GC=F; freshest cash/futures for indices)
            val yahooResult = runCatching { fetchBestYahooChart(instrument, timeframe) }
                .onFailure { Log.w(TAG, "Yahoo fetch failed for ${instrument.symbol}: ${it.message}") }
                .getOrNull()

            if (yahooResult != null && yahooResult.first.candles.size >= 20) {
                val (chart, usedFuturesFallback) = yahooResult
                if (liveSpotTick != null) {
                    val lastClose = chart.candles.lastOrNull()?.close ?: 0.0
                    val basis = liveSpotTick.price - lastClose
                    val shouldShift = chart.candles.isNotEmpty() &&
                        lastClose > 0.0 &&
                        (usedFuturesFallback || instrument.symbol == "XAUUSD") &&
                        abs(basis) < lastClose * 0.15 &&
                        abs(basis) > lastClose * 0.001
                    val alignedChart = if (shouldShift) {
                        // Shift historical candles by basis so SMC levels & price match live Spot XAU/USD
                        val shifted = chart.candles.map { c ->
                            c.copy(
                                open = c.open + basis,
                                high = c.high + basis,
                                low = c.low + basis,
                                close = c.close + basis
                            )
                        }
                        chart.copy(
                            candles = shifted,
                            previousClose = chart.previousClose + basis
                        )
                    } else {
                        chart
                    }
                    return@withContext applyPriceTickToChart(
                        current = alignedChart,
                        newPrice = liveSpotTick.price,
                        isLive = true,
                        sourceLabel = liveSpotTick.sourceLabel
                    )
                }
                return@withContext chart
            }

            // 4. Fallback to Demo Mode synthetic dataset (never labeled as live)
            generateDemoChartData(instrument, timeframe)
        }

    suspend fun fetchQuote(instrument: Instrument): MarketQuote = withContext(Dispatchers.IO) {
        val chart = fetchChartData(instrument, Timeframe.M15)
        val candles = chart.candles
        val high24h = candles.takeLast(96).maxOfOrNull { it.high } ?: chart.currentPrice
        val low24h = candles.takeLast(96).minOfOrNull { it.low } ?: chart.currentPrice
        val spark = candles.takeLast(24).map { it.close }
        MarketQuote(
            symbol = instrument.symbol,
            price = chart.currentPrice,
            change = chart.change,
            changePercent = chart.changePercent,
            high24h = high24h,
            low24h = low24h,
            isLive = chart.isLive,
            sourceLabel = chart.sourceLabel,
            sparkline = spark,
            updatedAtMillis = chart.lastUpdatedMillis
        )
    }

    suspend fun fetchLatestLivePrice(instrument: Instrument): LiveTick? = withContext(Dispatchers.IO) {
        if (instrument.swissquotePair != null) {
            fetchSwissquoteTick(instrument)?.let { return@withContext it }
            if (instrument.symbol == "XAUUSD") {
                fetchGoldApiTick(instrument)?.let { return@withContext it }
            }
        }
        if (instrument.symbol in CRYPTO_SYMBOLS) {
            fetchCryptoLiveTick(instrument)?.let { return@withContext it }
        }
        if (instrument.cashYahooSymbol != null) {
            val cash = fetchYahooTick(instrument, instrument.cashYahooSymbol)
            val fut = fetchYahooTick(instrument, instrument.yahooSymbol)
            return@withContext pickFresherTick(cash, fut)
        }
        fetchYahooTick(instrument, instrument.yahooSymbol)?.tick
    }

    suspend fun fetchBatchedYahooQuotes(
        instruments: List<Instrument>,
        existingQuotes: Map<String, MarketQuote>
    ): Map<String, MarketQuote> = withContext(Dispatchers.IO) {
        if (instruments.isEmpty()) return@withContext emptyMap()
        val resultMap = mutableMapOf<String, MarketQuote>()

        coroutineScope {
            // 1. Batched Yahoo Spark for baseline 24h & Indices
            val yahooTask = async {
                val symbolsList = instruments.flatMap { inst ->
                    listOfNotNull(
                        inst.yahooSymbol,
                        inst.cashYahooSymbol,
                        if (inst.symbol == "XAUUSD") "XAUUSD=X" else null
                    )
                }.distinct()
                fetchYahooSparkRaw(symbolsList)
            }

            // 2. Real-time Swissquote Spot BBO for Gold & Forex concurrently
            val swissquoteTasks = instruments
                .filter { it.swissquotePair != null }
                .map { inst -> async { inst.symbol to runCatching { fetchSwissquoteTick(inst) }.getOrNull() } }

            // 3. Real-time Kraken Spot Ticker for Crypto in one call
            val cryptoTask = async {
                val hasCrypto = instruments.any { it.symbol in CRYPTO_SYMBOLS }
                if (hasCrypto) runCatching { fetchKrakenAllTickers() }.getOrNull() ?: emptyMap()
                else emptyMap()
            }

            val sparkRaw = yahooTask.await()
            val sqMap = swissquoteTasks.awaitAll().toMap()
            val krakenMap = cryptoTask.await()

            for (inst in instruments) {
                val existing = existingQuotes[inst.symbol]
                val sqTick = sqMap[inst.symbol]
                val krTick = krakenMap[inst.symbol]

                // Choose Yahoo cash vs futures for indices based on fresher market timestamp
                val yahooData = if (inst.cashYahooSymbol != null) {
                    val cashSpark = sparkRaw[inst.cashYahooSymbol]
                    val futSpark = sparkRaw[inst.yahooSymbol]
                    when {
                        cashSpark != null && futSpark != null ->
                            if (futSpark.marketTimeSec - cashSpark.marketTimeSec > 120L) futSpark else cashSpark
                        else -> cashSpark ?: futSpark
                    }
                } else if (inst.symbol == "XAUUSD") {
                    sparkRaw["XAUUSD=X"] ?: sparkRaw[inst.yahooSymbol]
                } else {
                    sparkRaw[inst.yahooSymbol]
                }

                val liveTick = sqTick ?: krTick
                if (liveTick != null) {
                    val liveExisting = existing?.takeIf { it.isLive }
                    val price = liveTick.price
                    val prevClose = yahooData?.prevClose ?: liveExisting?.let { it.price - it.change } ?: price
                    val change = liveTick.change ?: (price - prevClose)
                    val pct = liveTick.changePercent
                        ?: if (prevClose != 0.0) (change / prevClose) * 100.0 else 0.0
                    val spark = yahooData?.sparkPoints?.takeIf { it.isNotEmpty() }
                        ?.let { pts ->
                            if (inst.symbol == "XAUUSD" && sqTick != null && pts.isNotEmpty()) {
                                val shift = price - pts.last()
                                if (abs(shift) < price * 0.15) pts.map { it + shift } else pts
                            } else {
                                pts.dropLast(1) + price
                            }
                        }
                        ?: liveExisting?.sparkline?.let { if (it.isNotEmpty()) it.dropLast(1) + price else listOf(price) }
                        ?: listOf(price)

                    resultMap[inst.symbol] = MarketQuote(
                        symbol = inst.symbol,
                        price = price,
                        change = change,
                        changePercent = pct,
                        high24h = max(liveTick.high24h ?: price, liveExisting?.high24h ?: price),
                        low24h = min(liveTick.low24h ?: price, liveExisting?.low24h ?: price),
                        isLive = true,
                        sourceLabel = liveTick.sourceLabel,
                        sparkline = spark.takeLast(24),
                        updatedAtMillis = liveTick.timestampMillis
                    )
                } else if (yahooData != null) {
                    val liveExisting = existing?.takeIf { it.isLive }
                    val price = yahooData.price
                    val prevClose = yahooData.prevClose
                    val change = price - prevClose
                    val pct = if (prevClose != 0.0) (change / prevClose) * 100.0 else 0.0
                    resultMap[inst.symbol] = MarketQuote(
                        symbol = inst.symbol,
                        price = price,
                        change = change,
                        changePercent = pct,
                        high24h = max(liveExisting?.high24h ?: price, yahooData.sparkPoints.maxOrNull() ?: price),
                        low24h = min(liveExisting?.low24h ?: price, yahooData.sparkPoints.minOrNull() ?: price),
                        isLive = true,
                        sourceLabel = "Yahoo Finance Live",
                        sparkline = yahooData.sparkPoints.takeLast(24).ifEmpty { liveExisting?.sparkline ?: listOf(price) },
                        updatedAtMillis = System.currentTimeMillis()
                    )
                }
            }
        }
        resultMap
    }

    private data class SparkRawItem(
        val price: Double,
        val prevClose: Double,
        val marketTimeSec: Long,
        val sparkPoints: List<Double>
    )

    private fun fetchYahooSparkRaw(symbols: List<String>): Map<String, SparkRawItem> {
        if (symbols.isEmpty()) return emptyMap()
        val symbolsParam = symbols.joinToString(",")
        for (host in YAHOO_HOSTS) {
            val parsed = runCatching {
                val url =
                    "https://$host/v8/finance/spark" +
                        "?symbols=$symbolsParam&range=1d&interval=5m&indicators=close"
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", BROWSER_USER_AGENT)
                    .header("Accept", "application/json")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@runCatching null
                    val body = response.body?.string() ?: return@runCatching null
                    val root = JSONObject(body)
                    val results = root.optJSONObject("spark")?.optJSONArray("result") ?: return@runCatching null
                    val map = mutableMapOf<String, SparkRawItem>()
                    for (i in 0 until results.length()) {
                        val item = results.optJSONObject(i) ?: continue
                        val sym = item.optString("symbol")
                        val resp = item.optJSONArray("response")?.optJSONObject(0) ?: continue
                        val meta = resp.optJSONObject("meta")
                        val closes = resp.optJSONObject("indicators")
                            ?.optJSONArray("quote")
                            ?.optJSONObject(0)
                            ?.optJSONArray("close")

                        val sparkPoints = ArrayList<Double>()
                        if (closes != null) {
                            for (j in 0 until closes.length()) {
                                if (!closes.isNull(j)) {
                                    val v = closes.optDouble(j, Double.NaN)
                                    if (!v.isNaN() && v > 0.0) sparkPoints.add(v)
                                }
                            }
                        }

                        val price = meta?.optDouble("regularMarketPrice", Double.NaN)
                            ?.takeIf { !it.isNaN() && it > 0.0 }
                            ?: sparkPoints.lastOrNull()
                            ?: continue
                        val prevClose = meta?.optDouble("chartPreviousClose", Double.NaN)
                            ?.takeIf { !it.isNaN() && it > 0.0 }
                            ?: sparkPoints.firstOrNull()
                            ?: price
                        val marketTime = meta?.optLong("regularMarketTime", 0L) ?: 0L
                        map[sym] = SparkRawItem(price, prevClose, marketTime, sparkPoints)
                    }
                    map
                }
            }.getOrNull()
            if (!parsed.isNullOrEmpty()) return parsed
        }
        return emptyMap()
    }

    private fun fetchSwissquoteTick(instrument: Instrument): LiveTick? {
        val pair = instrument.swissquotePair ?: return null
        val url = "https://forex-data-feed.swissquote.com/public-quotes/bboquotes/instrument/$pair"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "application/json")
            .build()

        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string() ?: return null
            val arr = JSONArray(body)
            if (arr.length() == 0) return null
            val block = arr.getJSONObject(0)
            val profiles = block.optJSONArray("spreadProfilePrices") ?: return null
            if (profiles.length() == 0) return null

            var chosen = profiles.getJSONObject(0)
            for (i in 0 until profiles.length()) {
                val p = profiles.getJSONObject(i)
                if (p.optString("spreadProfile").equals("prime", ignoreCase = true)) {
                    chosen = p
                    break
                }
            }
            val bid = chosen.optDouble("bid", Double.NaN)
            val ask = chosen.optDouble("ask", Double.NaN)
            if (bid.isNaN() || ask.isNaN() || bid <= 0.0 || ask <= 0.0) return null
            val mid = (bid + ask) / 2.0
            LiveTick(
                symbol = instrument.symbol,
                price = mid,
                timestampMillis = System.currentTimeMillis(),
                sourceLabel = "Swissquote Spot Live"
            )
        }
    }

    private fun fetchGoldApiTick(instrument: Instrument): LiveTick? {
        if (instrument.symbol != "XAUUSD") return null
        val request = Request.Builder()
            .url("https://api.gold-api.com/price/XAU")
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "application/json")
            .build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string() ?: return null
            val obj = JSONObject(body)
            val price = obj.optDouble("price", Double.NaN)
            if (price.isNaN() || price <= 0.0) return null
            LiveTick(
                symbol = instrument.symbol,
                price = price,
                timestampMillis = System.currentTimeMillis(),
                sourceLabel = "Gold Spot Live"
            )
        }
    }

    private fun fetchCryptoLiveTick(instrument: Instrument): LiveTick? {
        val krakenPair = when (instrument.symbol) {
            "BTCUSD" -> "XBTUSD"
            "ETHUSD" -> "ETHUSD"
            "SOLUSD" -> "SOLUSD"
            else -> null
        }
        if (krakenPair != null) {
            val krakenTick = runCatching { fetchKrakenAllTickers()[instrument.symbol] }.getOrNull()
            if (krakenTick != null) return krakenTick
        }
        val coinbasePair = when (instrument.symbol) {
            "BTCUSD" -> "BTC-USD"
            "ETHUSD" -> "ETH-USD"
            "SOLUSD" -> "SOL-USD"
            else -> return null
        }
        return runCatching {
            val request = Request.Builder()
                .url("https://api.coinbase.com/v2/prices/$coinbasePair/spot")
                .header("Accept", "application/json")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching null
                val body = response.body?.string() ?: return@runCatching null
                val amount = JSONObject(body).optJSONObject("data")?.optString("amount")?.toDoubleOrNull()
                    ?: return@runCatching null
                if (amount <= 0.0) return@runCatching null
                LiveTick(
                    symbol = instrument.symbol,
                    price = amount,
                    timestampMillis = System.currentTimeMillis(),
                    sourceLabel = "Coinbase Spot Live"
                )
            }
        }.getOrNull()
    }

    private fun fetchKrakenAllTickers(): Map<String, LiveTick> {
        val request = Request.Builder()
            .url("https://api.kraken.com/0/public/Ticker?pair=XBTUSD,ETHUSD,SOLUSD")
            .header("Accept", "application/json")
            .build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyMap()
            val body = response.body?.string() ?: return emptyMap()
            val result = JSONObject(body).optJSONObject("result") ?: return emptyMap()
            val map = mutableMapOf<String, LiveTick>()
            val keys = result.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val appSym = when {
                    key.contains("XBT") || key.contains("BTC") -> "BTCUSD"
                    key.contains("ETH") -> "ETHUSD"
                    key.contains("SOL") -> "SOLUSD"
                    else -> continue
                }
                val item = result.optJSONObject(key) ?: continue
                val last = item.optJSONArray("c")?.optString(0)?.toDoubleOrNull() ?: continue
                val open = item.optString("o").toDoubleOrNull() ?: last
                val high = item.optJSONArray("h")?.optString(1)?.toDoubleOrNull()
                val low = item.optJSONArray("l")?.optString(1)?.toDoubleOrNull()
                val change = last - open
                val pct = if (open != 0.0) (change / open) * 100.0 else 0.0
                map[appSym] = LiveTick(
                    symbol = appSym,
                    price = last,
                    change = change,
                    changePercent = pct,
                    high24h = high,
                    low24h = low,
                    timestampMillis = System.currentTimeMillis(),
                    sourceLabel = "Kraken Spot Live"
                )
            }
            map
        }
    }

    private fun fetchYahooTick(instrument: Instrument, yahooSymbol: String): LiveTickWithTime? {
        for (host in YAHOO_HOSTS) {
            val tick = runCatching {
                val url = "https://$host/v8/finance/chart/$yahooSymbol?interval=1m&range=1d"
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", BROWSER_USER_AGENT)
                    .header("Accept", "application/json")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@runCatching null
                    val body = response.body?.string() ?: return@runCatching null
                    val root = JSONObject(body)
                    val resultArr = root.optJSONObject("chart")?.optJSONArray("result") ?: return@runCatching null
                    if (resultArr.length() == 0) return@runCatching null
                    val meta = resultArr.getJSONObject(0).optJSONObject("meta") ?: return@runCatching null
                    val price = meta.optDouble("regularMarketPrice", Double.NaN)
                        .takeIf { !it.isNaN() && it > 0.0 } ?: return@runCatching null
                    val prevClose = meta.optDouble("chartPreviousClose", Double.NaN)
                        .takeIf { !it.isNaN() && it > 0.0 }
                    val high = meta.optDouble("regularMarketDayHigh", Double.NaN)
                        .takeIf { !it.isNaN() && it > 0.0 }
                    val low = meta.optDouble("regularMarketDayLow", Double.NaN)
                        .takeIf { !it.isNaN() && it > 0.0 }
                    val marketTime = meta.optLong("regularMarketTime", 0L)
                    val change = prevClose?.let { price - it }
                    val pct = if (prevClose != null && prevClose != 0.0) ((price - prevClose) / prevClose) * 100.0 else null
                    LiveTickWithTime(
                        tick = LiveTick(
                            symbol = instrument.symbol,
                            price = price,
                            change = change,
                            changePercent = pct,
                            high24h = high,
                            low24h = low,
                            timestampMillis = System.currentTimeMillis(),
                            sourceLabel = "Yahoo Finance Live"
                        ),
                        marketTimeSec = marketTime
                    )
                }
            }.getOrNull()
            if (tick != null) return tick
        }
        return null
    }

    private data class LiveTickWithTime(
        val tick: LiveTick,
        val marketTimeSec: Long
    )

    private fun pickFresherTick(cash: LiveTickWithTime?, fut: LiveTickWithTime?): LiveTick? {
        return when {
            cash != null && fut != null ->
                if (fut.marketTimeSec - cash.marketTimeSec > 120L) fut.tick else cash.tick
            else -> cash?.tick ?: fut?.tick
        }
    }

    private fun fetchBestYahooChart(instrument: Instrument, timeframe: Timeframe): Pair<MarketChartData, Boolean>? {
        if (instrument.symbol == "XAUUSD") {
            val spot = fetchFromYahoo(instrument, timeframe, "XAUUSD=X")?.first
            if (spot != null && spot.candles.size >= 20) return spot to false
            val futures = fetchFromYahoo(instrument, timeframe, instrument.yahooSymbol)?.first
            if (futures != null && futures.candles.size >= 20) return futures to true
            return null
        }

        if (instrument.cashYahooSymbol != null) {
            val cash = fetchFromYahoo(instrument, timeframe, instrument.cashYahooSymbol)
            val fut = fetchFromYahoo(instrument, timeframe, instrument.yahooSymbol)
            return when {
                cash != null && fut != null -> {
                    if (fut.second - cash.second > 120L) fut.first to true
                    else cash.first to false
                }
                cash != null -> cash.first to false
                fut != null -> fut.first to true
                else -> null
            }
        }

        return fetchFromYahoo(instrument, timeframe, instrument.yahooSymbol)?.first?.let { it to false }
    }

    private fun fetchFromYahoo(
        instrument: Instrument,
        timeframe: Timeframe,
        yahooSymbol: String
    ): Pair<MarketChartData, Long>? {
        for (host in YAHOO_HOSTS) {
            val parsed = runCatching {
                val url =
                    "https://$host/v8/finance/chart/$yahooSymbol" +
                        "?interval=${timeframe.yahooInterval}&range=${timeframe.yahooRange}"
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", BROWSER_USER_AGENT)
                    .header("Accept", "application/json")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@runCatching null
                    val body = response.body?.string() ?: return@runCatching null
                    val root = JSONObject(body)
                    val chart = root.optJSONObject("chart") ?: return@runCatching null
                    val resultArr = chart.optJSONArray("result") ?: return@runCatching null
                    if (resultArr.length() == 0) return@runCatching null
                    val result = resultArr.getJSONObject(0)
                    val meta = result.optJSONObject("meta")
                    val timestamps = result.optJSONArray("timestamp") ?: return@runCatching null
                    val indicators = result.optJSONObject("indicators") ?: return@runCatching null
                    val quoteArr = indicators.optJSONArray("quote") ?: return@runCatching null
                    if (quoteArr.length() == 0) return@runCatching null
                    val quoteObj = quoteArr.getJSONObject(0)

                    val opens = quoteObj.optJSONArray("open") ?: return@runCatching null
                    val highs = quoteObj.optJSONArray("high") ?: return@runCatching null
                    val lows = quoteObj.optJSONArray("low") ?: return@runCatching null
                    val closes = quoteObj.optJSONArray("close") ?: return@runCatching null
                    val volumes = quoteObj.optJSONArray("volume")

                    val rawCandles = ArrayList<Candle>(timestamps.length())
                    for (i in 0 until timestamps.length()) {
                        if (opens.isNull(i) || highs.isNull(i) || lows.isNull(i) || closes.isNull(i)) continue
                        val o = opens.optDouble(i, Double.NaN)
                        val h = highs.optDouble(i, Double.NaN)
                        val l = lows.optDouble(i, Double.NaN)
                        val c = closes.optDouble(i, Double.NaN)
                        if (o.isNaN() || h.isNaN() || l.isNaN() || c.isNaN()) continue
                        val v = if (volumes != null && !volumes.isNull(i)) volumes.optDouble(i, 0.0) else 0.0
                        rawCandles.add(
                            Candle(
                                timestampSec = timestamps.getLong(i),
                                open = o,
                                high = h,
                                low = l,
                                close = c,
                                volume = v
                            )
                        )
                    }

                    val candles = if (timeframe == Timeframe.H4) aggregateToFourHour(rawCandles) else rawCandles
                    val trimmed = candles.takeLast(140).toMutableList()
                    if (trimmed.isEmpty()) return@runCatching null

                    val lastClose = meta?.optDouble("regularMarketPrice")?.takeIf { !it.isNaN() && it > 0.0 }
                        ?: trimmed.last().close
                    val prevClose = meta?.optDouble("chartPreviousClose")?.takeIf { !it.isNaN() && it > 0.0 }
                        ?: trimmed.first().open
                    val marketTime = meta?.optLong("regularMarketTime", 0L) ?: 0L

                    // Align last candle close with regularMarketPrice so chart bar & price badge match
                    val last = trimmed.last()
                    trimmed[trimmed.lastIndex] = last.copy(
                        close = lastClose,
                        high = max(last.high, lastClose),
                        low = min(last.low, lastClose)
                    )

                    val change = lastClose - prevClose
                    val changePct = if (prevClose != 0.0) (change / prevClose) * 100.0 else 0.0

                    MarketChartData(
                        instrument = instrument,
                        timeframe = timeframe,
                        candles = trimmed,
                        currentPrice = lastClose,
                        previousClose = prevClose,
                        change = change,
                        changePercent = changePct,
                        isLive = true,
                        sourceLabel = "Yahoo Finance Live"
                    ) to marketTime
                }
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun fetchFromKraken(instrument: Instrument, timeframe: Timeframe): MarketChartData? {
        val pair = when (instrument.symbol) {
            "BTCUSD" -> "XBTUSD"
            "ETHUSD" -> "ETHUSD"
            "SOLUSD" -> "SOLUSD"
            else -> return null
        }
        val intervalMinutes = when (timeframe) {
            Timeframe.M1 -> 1
            Timeframe.M5 -> 5
            Timeframe.M15 -> 15
            Timeframe.M30 -> 30
            Timeframe.H1 -> 60
            Timeframe.H4 -> 240
            Timeframe.D1 -> 1440
            Timeframe.W1 -> 10080
        }
        val url = "https://api.kraken.com/0/public/OHLC?pair=$pair&interval=$intervalMinutes"
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string() ?: return null
            val root = JSONObject(body)
            val result = root.optJSONObject("result") ?: return null
            val keys = result.keys()
            var dataKey: String? = null
            while (keys.hasNext()) {
                val k = keys.next()
                if (k != "last") {
                    dataKey = k
                    break
                }
            }
            val arr = dataKey?.let { result.optJSONArray(it) } ?: return null
            val candles = ArrayList<Candle>(arr.length())
            for (i in 0 until arr.length()) {
                val row = arr.getJSONArray(i)
                candles.add(
                    Candle(
                        timestampSec = row.getLong(0),
                        open = row.getString(1).toDouble(),
                        high = row.getString(2).toDouble(),
                        low = row.getString(3).toDouble(),
                        close = row.getString(4).toDouble(),
                        volume = row.getString(6).toDoubleOrNull() ?: 0.0
                    )
                )
            }
            val trimmed = candles.takeLast(140)
            if (trimmed.isEmpty()) return null
            val current = trimmed.last().close
            val prev = trimmed.first().open
            val change = current - prev
            val pct = if (prev != 0.0) (change / prev) * 100.0 else 0.0
            return MarketChartData(
                instrument = instrument,
                timeframe = timeframe,
                candles = trimmed,
                currentPrice = current,
                previousClose = prev,
                change = change,
                changePercent = pct,
                isLive = true,
                sourceLabel = "Kraken Spot Live"
            )
        }
    }

    private fun aggregateToFourHour(hourly: List<Candle>): List<Candle> {
        if (hourly.isEmpty()) return emptyList()
        val grouped = ArrayList<Candle>()
        var i = 0
        while (i < hourly.size) {
            val chunk = hourly.subList(i, min(i + 4, hourly.size))
            grouped.add(
                Candle(
                    timestampSec = chunk.first().timestampSec,
                    open = chunk.first().open,
                    high = chunk.maxOf { it.high },
                    low = chunk.minOf { it.low },
                    close = chunk.last().close,
                    volume = chunk.sumOf { it.volume }
                )
            )
            i += 4
        }
        return grouped
    }

    fun generateDemoChartData(instrument: Instrument, timeframe: Timeframe): MarketChartData {
        val count = 120
        val nowSec = System.currentTimeMillis() / 1000L
        val seed = instrument.symbol.hashCode().toLong() * 31L + timeframe.ordinal * 997L
        val rng = Random(seed)

        val base = instrument.referencePrice
        val volatility = base * when (timeframe) {
            Timeframe.M1 -> 0.0007
            Timeframe.M5 -> 0.0012
            Timeframe.M15 -> 0.0020
            Timeframe.M30 -> 0.0028
            Timeframe.H1 -> 0.0038
            Timeframe.H4 -> 0.0060
            Timeframe.D1 -> 0.0095
            Timeframe.W1 -> 0.0160
        }

        val candles = ArrayList<Candle>(count)
        var price = base * (1.0 - 0.012)

        for (idx in 0 until count) {
            val ts = nowSec - (count - 1 - idx) * timeframe.seconds
            // Structured wave so SMC engine finds clean swings, BOS/CHoCH, FVGs, and OBs
            val wave = sin(idx / 9.5) * volatility * 0.65 +
                sin(idx / 23.0 + PI / 4.0) * volatility * 0.45
            val impulse = when (idx) {
                in 32..35 -> volatility * 1.45
                in 62..64 -> -volatility * 1.35
                in 88..91 -> volatility * 1.55
                else -> 0.0
            }
            val drift = (rng.nextDouble() - 0.47) * volatility * 1.2 + wave * 0.25 + impulse * 0.55
            val open = price
            val close = max(instrument.pipSize * 10, open + drift)
            val bodyHigh = max(open, close)
            val bodyLow = min(open, close)
            val wickUp = rng.nextDouble() * volatility * 0.75
            val wickDown = rng.nextDouble() * volatility * 0.75
            val high = bodyHigh + wickUp
            val low = max(instrument.pipSize * 5, bodyLow - wickDown)
            val vol = (1500.0 + rng.nextDouble() * 8500.0) * (1.0 + if (impulse != 0.0) 1.4 else 0.0)

            candles.add(
                Candle(
                    timestampSec = ts,
                    open = open,
                    high = high,
                    low = low,
                    close = close,
                    volume = vol
                )
            )
            price = close
        }

        val current = candles.last().close
        val prev = candles[max(0, candles.size - 24)].open
        val change = current - prev
        val pct = if (prev != 0.0) (change / prev) * 100.0 else 0.0

        return MarketChartData(
            instrument = instrument,
            timeframe = timeframe,
            candles = candles,
            currentPrice = current,
            previousClose = prev,
            change = change,
            changePercent = pct,
            isLive = false,
            sourceLabel = "Demo Mode"
        )
    }

    fun applyPriceTickToChart(
        current: MarketChartData,
        newPrice: Double,
        isLive: Boolean = current.isLive,
        sourceLabel: String = current.sourceLabel
    ): MarketChartData {
        if (current.candles.isEmpty() || newPrice <= 0.0) return current
        val nowSec = System.currentTimeMillis() / 1000L
        val tfSec = current.timeframe.seconds
        val last = current.candles.last()
        val lastBucket = last.timestampSec / tfSec
        val nowBucket = nowSec / tfSec

        val updatedCandles = if (nowBucket > lastBucket && tfSec < 86400L) {
            val open = last.close
            val newCandle = Candle(
                timestampSec = nowBucket * tfSec,
                open = open,
                high = max(open, newPrice),
                low = min(open, newPrice),
                close = newPrice,
                volume = if (!isLive || newPrice != last.close) 120.0 + Random.nextDouble() * 480.0 else 0.0
            )
            (current.candles + newCandle).takeLast(140)
        } else {
            val volDelta = if (!isLive || newPrice != last.close) 45.0 + Random.nextDouble() * 180.0 else 0.0
            val patchedLast = last.copy(
                high = max(last.high, newPrice),
                low = min(last.low, newPrice),
                close = newPrice,
                volume = last.volume + volDelta
            )
            current.candles.dropLast(1) + patchedLast
        }

        val change = newPrice - current.previousClose
        val pct = if (current.previousClose != 0.0) (change / current.previousClose) * 100.0 else 0.0

        return current.copy(
            candles = updatedCandles,
            currentPrice = newPrice,
            change = change,
            changePercent = pct,
            isLive = isLive,
            sourceLabel = sourceLabel,
            lastUpdatedMillis = System.currentTimeMillis()
        )
    }

    fun advanceDemoChartTick(current: MarketChartData): MarketChartData {
        if (current.candles.isEmpty()) return current
        val inst = current.instrument
        val step = max(inst.pipSize * 0.6, current.currentPrice * 0.00018)
        val anchor = inst.referencePrice
        val pullToAnchor = ((anchor - current.currentPrice) / max(1e-9, anchor)) * step * 1.4
        val delta = (Random.nextDouble() - 0.5) * 2.0 * step + pullToAnchor
        val nextPrice = max(inst.pipSize * 10, current.currentPrice + delta)
        return applyPriceTickToChart(
            current = current,
            newPrice = nextPrice,
            isLive = false,
            sourceLabel = "Demo Mode"
        )
    }

    fun advanceDemoQuote(quote: MarketQuote, instrument: Instrument): MarketQuote {
        val step = max(instrument.pipSize * 0.6, quote.price * 0.00018)
        val pullToAnchor = ((instrument.referencePrice - quote.price) / max(1e-9, instrument.referencePrice)) * step * 1.4
        val delta = (Random.nextDouble() - 0.5) * 2.0 * step + pullToAnchor
        val nextPrice = max(instrument.pipSize * 10, quote.price + delta)
        val prevOpen = quote.price - quote.change
        val newChange = nextPrice - prevOpen
        val newPct = if (prevOpen != 0.0) (newChange / prevOpen) * 100.0 else quote.changePercent
        val newSpark = if (quote.sparkline.isNotEmpty()) {
            quote.sparkline.dropLast(1) + nextPrice
        } else {
            listOf(nextPrice)
        }
        return quote.copy(
            price = nextPrice,
            change = newChange,
            changePercent = newPct,
            high24h = max(quote.high24h, nextPrice),
            low24h = min(quote.low24h, nextPrice),
            isLive = false,
            sourceLabel = "Demo Mode",
            sparkline = newSpark,
            updatedAtMillis = System.currentTimeMillis()
        )
    }

    private companion object {
        const val TAG = "MarketDataService"
        val CRYPTO_SYMBOLS = setOf("BTCUSD", "ETHUSD", "SOLUSD")
        val YAHOO_HOSTS = listOf("query1.finance.yahoo.com", "query2.finance.yahoo.com")
        const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}
