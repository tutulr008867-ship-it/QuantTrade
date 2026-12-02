package com.example.data.remote

import android.util.Log
import com.example.domain.model.Candle
import com.example.domain.model.Instrument
import com.example.domain.model.MarketChartData
import com.example.domain.model.MarketQuote
import com.example.domain.model.Timeframe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.PI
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
            // 1. Try Yahoo Finance v8 chart API (supports Gold, FX, Crypto, Indices without key)
            val yahooResult = runCatching { fetchFromYahoo(instrument, timeframe) }
                .onFailure { Log.w(TAG, "Yahoo fetch failed for ${instrument.symbol}: ${it.message}") }
                .getOrNull()
            if (yahooResult != null && yahooResult.candles.size >= 20) {
                return@withContext yahooResult
            }

            // 2. Fallback to Kraken Public API for Crypto pairs
            if (instrument.symbol in setOf("BTCUSD", "ETHUSD", "SOLUSD")) {
                val krakenResult = runCatching { fetchFromKraken(instrument, timeframe) }
                    .onFailure { Log.w(TAG, "Kraken fetch failed for ${instrument.symbol}: ${it.message}") }
                    .getOrNull()
                if (krakenResult != null && krakenResult.candles.size >= 20) {
                    return@withContext krakenResult
                }
            }

            // 3. Fallback to explicit Demo Mode synthetic market dataset (never labeled as live)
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

    private fun fetchFromYahoo(instrument: Instrument, timeframe: Timeframe): MarketChartData? {
        val url =
            "https://query1.finance.yahoo.com/v8/finance/chart/${instrument.yahooSymbol}" +
                "?interval=${timeframe.yahooInterval}&range=${timeframe.yahooRange}"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 15) QuantTrade/1.0")
            .header("Accept", "application/json")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string() ?: return null
            val root = JSONObject(body)
            val chart = root.optJSONObject("chart") ?: return null
            val resultArr = chart.optJSONArray("result") ?: return null
            if (resultArr.length() == 0) return null
            val result = resultArr.getJSONObject(0)
            val meta = result.optJSONObject("meta")
            val timestamps = result.optJSONArray("timestamp") ?: return null
            val indicators = result.optJSONObject("indicators") ?: return null
            val quoteArr = indicators.optJSONArray("quote") ?: return null
            if (quoteArr.length() == 0) return null
            val quoteObj = quoteArr.getJSONObject(0)

            val opens = quoteObj.optJSONArray("open") ?: return null
            val highs = quoteObj.optJSONArray("high") ?: return null
            val lows = quoteObj.optJSONArray("low") ?: return null
            val closes = quoteObj.optJSONArray("close") ?: return null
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
            val trimmed = candles.takeLast(140)
            if (trimmed.isEmpty()) return null

            val lastClose = meta?.optDouble("regularMarketPrice")?.takeIf { !it.isNaN() && it > 0.0 }
                ?: trimmed.last().close
            val prevClose = meta?.optDouble("chartPreviousClose")?.takeIf { !it.isNaN() && it > 0.0 }
                ?: trimmed.first().open
            val change = lastClose - prevClose
            val changePct = if (prevClose != 0.0) (change / prevClose) * 100.0 else 0.0

            return MarketChartData(
                instrument = instrument,
                timeframe = timeframe,
                candles = trimmed,
                currentPrice = lastClose,
                previousClose = prevClose,
                change = change,
                changePercent = changePct,
                isLive = true,
                sourceLabel = "Yahoo Finance Live"
            )
        }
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

    private companion object {
        const val TAG = "MarketDataService"
    }
}
