package com.example.data.remote

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class LiveTick(
    val symbol: String,
    val price: Double,
    val change: Double? = null,
    val changePercent: Double? = null,
    val high24h: Double? = null,
    val low24h: Double? = null,
    val timestampMillis: Long = System.currentTimeMillis(),
    val sourceLabel: String = "Kraken WS Live"
)

/**
 * Connects to Kraken WebSocket v2 for real-time sub-second crypto ticks (BTCUSD, ETHUSD, SOLUSD).
 */
class RealtimePriceStream(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .connectTimeout(8, TimeUnit.SECONDS)
        .build()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _ticks = MutableSharedFlow<LiveTick>(extraBufferCapacity = 64)
    val ticks: SharedFlow<LiveTick> = _ticks.asSharedFlow()

    @Volatile
    private var activeSocket: WebSocket? = null

    @Volatile
    private var started = false

    fun start() {
        if (started) return
        started = true
        scope.launch {
            var backoffMs = 2_000L
            while (isActive && started) {
                val connected = connectAndWait()
                backoffMs = if (connected) 2_000L else (backoffMs * 2).coerceAtMost(30_000L)
                if (isActive && started) {
                    delay(backoffMs)
                }
            }
        }
    }

    private suspend fun connectAndWait(): Boolean {
        val latch = kotlinx.coroutines.CompletableDeferred<Boolean>()
        var hadMessage = false

        val request = Request.Builder()
            .url("wss://ws.kraken.com/v2")
            .build()

        val ws = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val subscribeMsg = JSONObject().apply {
                    put("method", "subscribe")
                    put("params", JSONObject().apply {
                        put("channel", "ticker")
                        put("symbol", JSONArray(listOf("BTC/USD", "ETH/USD", "SOL/USD")))
                    })
                    put("req_id", 1)
                }
                webSocket.send(subscribeMsg.toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                hadMessage = true
                parseKrakenMessage(text)?.let { tick ->
                    _ticks.tryEmit(tick)
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                if (!latch.isCompleted) latch.complete(hadMessage)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!latch.isCompleted) latch.complete(hadMessage)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.w(TAG, "Kraken WS closed/failed: ${t.message}")
                if (!latch.isCompleted) latch.complete(hadMessage)
            }
        })

        activeSocket = ws
        return latch.await()
    }

    private fun parseKrakenMessage(raw: String): LiveTick? {
        return runCatching {
            val root = JSONObject(raw)
            if (root.optString("channel") != "ticker") return null
            val dataArr = root.optJSONArray("data") ?: return null
            if (dataArr.length() == 0) return null
            val item = dataArr.getJSONObject(0)
            val pair = item.optString("symbol")
            val appSymbol = when (pair) {
                "BTC/USD", "XBT/USD" -> "BTCUSD"
                "ETH/USD" -> "ETHUSD"
                "SOL/USD" -> "SOLUSD"
                else -> return null
            }
            val lastPrice = item.optDouble("last", Double.NaN)
            if (lastPrice.isNaN() || lastPrice <= 0.0) return null

            val change = item.optDouble("change", Double.NaN).takeIf { !it.isNaN() }
            val changePct = item.optDouble("change_pct", Double.NaN).takeIf { !it.isNaN() }
            val high = item.optDouble("high", Double.NaN).takeIf { !it.isNaN() }
            val low = item.optDouble("low", Double.NaN).takeIf { !it.isNaN() }

            LiveTick(
                symbol = appSymbol,
                price = lastPrice,
                change = change,
                changePercent = changePct,
                high24h = high,
                low24h = low,
                timestampMillis = System.currentTimeMillis(),
                sourceLabel = "Kraken WS Live"
            )
        }.getOrNull()
    }

    fun close() {
        started = false
        activeSocket?.close(1000, "Shutdown")
        activeSocket = null
        scope.cancel()
    }

    private companion object {
        const val TAG = "RealtimePriceStream"
    }
}
