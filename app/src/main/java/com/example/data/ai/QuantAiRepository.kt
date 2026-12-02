package com.example.data.ai

import android.util.Log
import com.example.domain.model.MarketChartData
import com.example.domain.model.PriceFormatter
import com.example.domain.model.QuantModelOption
import com.example.domain.smc.SmcAnalysis
import com.example.domain.smc.StructureBias
import com.example.domain.smc.TradeSetup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

data class QuantAnalysisReport(
    val symbol: String,
    val timeframeLabel: String,
    val modelUsed: String,
    val isSampleResponse: Boolean,
    val isLiveMarketData: Boolean,
    val marketStructure: String,
    val currentTrend: String,
    val liquidityAreas: String,
    val supportResistance: String,
    val orderBlocks: String,
    val fairValueGaps: String,
    val potentialEntryAreas: String,
    val stopLossPlacement: String,
    val takeProfitTargets: String,
    val riskToRewardRatio: String,
    val educationalDisclaimer: String,
    val suggestedSetup: TradeSetup?
)

data class QuantChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val report: QuantAnalysisReport? = null,
    val isSampleOutput: Boolean = true,
    val timestampMillis: Long = System.currentTimeMillis()
)

interface QuantAiRepository {
    val isLiveAiConfigured: Boolean

    suspend fun analyzeChart(
        chartData: MarketChartData,
        smc: SmcAnalysis,
        model: QuantModelOption
    ): QuantAnalysisReport

    suspend fun askFollowUp(
        question: String,
        chartData: MarketChartData,
        smc: SmcAnalysis,
        model: QuantModelOption,
        history: List<QuantChatMessage>
    ): String
}

class GeminiRestQuantAiRepository(
    private val apiKey: String,
    private val fallbackSample: SampleQuantAiRepository = SampleQuantAiRepository()
) : QuantAiRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    override val isLiveAiConfigured: Boolean
        get() = apiKey.isNotBlank() && apiKey != "MY_GEMINI_API_KEY"

    override suspend fun analyzeChart(
        chartData: MarketChartData,
        smc: SmcAnalysis,
        model: QuantModelOption
    ): QuantAnalysisReport = withContext(Dispatchers.IO) {
        if (!isLiveAiConfigured) {
            return@withContext fallbackSample.analyzeChart(chartData, smc, model)
        }

        val contextPrompt = buildChartContextPrompt(chartData, smc)
        val systemInstruction = """
            You are Quant, an institutional Smart Money Concepts (SMC) chart analyst.
            Strictly analyze ONLY the supplied market candles and computed SMC metrics below.
            Never invent prices or claim guaranteed profits. Clearly frame setups as educational technical analysis.
            Return JSON matching the exact schema with concise, high-signal trading desk prose.
        """.trimIndent()

        val schemaObj = JSONObject().apply {
            put("type", "OBJECT")
            put("properties", JSONObject().apply {
                put("marketStructure", JSONObject().put("type", "STRING"))
                put("currentTrend", JSONObject().put("type", "STRING"))
                put("liquidityAreas", JSONObject().put("type", "STRING"))
                put("supportResistance", JSONObject().put("type", "STRING"))
                put("orderBlocks", JSONObject().put("type", "STRING"))
                put("fairValueGaps", JSONObject().put("type", "STRING"))
                put("potentialEntryAreas", JSONObject().put("type", "STRING"))
                put("stopLossPlacement", JSONObject().put("type", "STRING"))
                put("takeProfitTargets", JSONObject().put("type", "STRING"))
                put("riskToRewardRatio", JSONObject().put("type", "STRING"))
            })
            put("required", JSONArray(listOf(
                "marketStructure", "currentTrend", "liquidityAreas", "supportResistance",
                "orderBlocks", "fairValueGaps", "potentialEntryAreas", "stopLossPlacement",
                "takeProfitTargets", "riskToRewardRatio"
            )))
        }

        val payload = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
            })
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", "Analyze this active chart:\n$contextPrompt")))
            }))
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
                put("responseSchema", schemaObj)
                put("temperature", 0.25)
            })
        }

        val rawText = callGeminiWithModelFallback(model, payload)
        if (rawText == null) {
            return@withContext fallbackSample.analyzeChart(chartData, smc, model)
        }

        return@withContext runCatching {
            val json = JSONObject(rawText)
            QuantAnalysisReport(
                symbol = chartData.instrument.symbol,
                timeframeLabel = chartData.timeframe.label,
                modelUsed = "${model.displayName} (Gemini)",
                isSampleResponse = false,
                isLiveMarketData = chartData.isLive,
                marketStructure = json.optString("marketStructure", smc.marketStructureSummary),
                currentTrend = json.optString("currentTrend", smc.trendBias.name),
                liquidityAreas = json.optString("liquidityAreas", "See chart BSL/SSL overlays"),
                supportResistance = json.optString("supportResistance", "See chart S/R levels"),
                orderBlocks = json.optString("orderBlocks", "See chart OB zones"),
                fairValueGaps = json.optString("fairValueGaps", "See chart FVG zones"),
                potentialEntryAreas = json.optString("potentialEntryAreas", "See chart Entry level"),
                stopLossPlacement = json.optString("stopLossPlacement", "See chart SL level"),
                takeProfitTargets = json.optString("takeProfitTargets", "See chart TP targets"),
                riskToRewardRatio = json.optString("riskToRewardRatio", "1:2.0"),
                educationalDisclaimer = "Educational technical analysis generated from live chart data — not financial advice or a guaranteed trading prediction.",
                suggestedSetup = smc.tradeSetup
            )
        }.getOrElse { e ->
            Log.e(TAG, "Failed to parse Gemini JSON response", e)
            fallbackSample.analyzeChart(chartData, smc, model)
        }
    }

    override suspend fun askFollowUp(
        question: String,
        chartData: MarketChartData,
        smc: SmcAnalysis,
        model: QuantModelOption,
        history: List<QuantChatMessage>
    ): String = withContext(Dispatchers.IO) {
        if (!isLiveAiConfigured) {
            return@withContext fallbackSample.askFollowUp(question, chartData, smc, model, history)
        }

        val contextPrompt = buildChartContextPrompt(chartData, smc)
        val systemInstruction = """
            You are Quant, a professional Smart Money Concepts trading assistant.
            Answer concisely using ONLY the supplied real chart levels and SMC metrics.
            Never fabricate prices. Include a brief reminder that this is educational analysis, not financial advice.
            Active Chart Data:
            $contextPrompt
        """.trimIndent()

        val contents = JSONArray()
        history.takeLast(6).forEach { msg ->
            contents.put(JSONObject().apply {
                put("role", if (msg.isUser) "user" else "model")
                put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
            })
        }
        contents.put(JSONObject().apply {
            put("role", "user")
            put("parts", JSONArray().put(JSONObject().put("text", question)))
        })

        val payload = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
            })
            put("contents", contents)
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.3)
            })
        }

        val reply = callGeminiWithModelFallback(model, payload)
        reply ?: fallbackSample.askFollowUp(question, chartData, smc, model, history)
    }

    private fun callGeminiWithModelFallback(model: QuantModelOption, payload: JSONObject): String? {
        val candidateModels = when (model) {
            QuantModelOption.QUANT_PRO -> listOf("gemini-2.5-pro", "gemini-2.5-flash")
            QuantModelOption.QUANT_FLASH -> listOf("gemini-2.5-flash", "gemini-2.5-flash-lite")
            QuantModelOption.QUANT_LITE -> listOf("gemini-2.5-flash-lite", "gemini-2.5-flash")
        }
        val bodyBytes = payload.toString().toByteArray()
        val mediaType = "application/json; charset=utf-8".toMediaType()

        for (modelId in candidateModels) {
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$apiKey"
            val req = Request.Builder()
                .url(url)
                .post(bodyBytes.toRequestBody(mediaType))
                .build()
            val result = runCatching {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        Log.w(TAG, "Gemini REST $modelId returned HTTP ${resp.code}")
                        return@use null
                    }
                    val respBody = resp.body?.string() ?: return@use null
                    val root = JSONObject(respBody)
                    val candidates = root.optJSONArray("candidates") ?: return@use null
                    if (candidates.length() == 0) return@use null
                    val content = candidates.getJSONObject(0).optJSONObject("content") ?: return@use null
                    val parts = content.optJSONArray("parts") ?: return@use null
                    if (parts.length() == 0) return@use null
                    parts.getJSONObject(0).optString("text").takeIf { it.isNotBlank() }
                }
            }.onFailure {
                Log.e(TAG, "Gemini REST request error for $modelId", it)
            }.getOrNull()

            if (result != null) return result
        }
        return null
    }

    private fun buildChartContextPrompt(chartData: MarketChartData, smc: SmcAnalysis): String {
        val dec = chartData.instrument.decimals
        fun fmt(p: Double) = PriceFormatter.formatPrice(p, dec)

        val recentCandles = chartData.candles.takeLast(12).joinToString("\n") { c ->
            "O:${fmt(c.open)} H:${fmt(c.high)} L:${fmt(c.low)} C:${fmt(c.close)}"
        }
        val bsl = smc.buysideLiquidity.joinToString(", ") { "${it.label}=${fmt(it.price)}" }.ifBlank { "None" }
        val ssl = smc.sellsideLiquidity.joinToString(", ") { "${it.label}=${fmt(it.price)}" }.ifBlank { "None" }
        val bullFvg = smc.bullishFvgs.joinToString(", ") { "${fmt(it.bottomPrice)}-${fmt(it.topPrice)}" }.ifBlank { "None" }
        val bearFvg = smc.bearishFvgs.joinToString(", ") { "${fmt(it.bottomPrice)}-${fmt(it.topPrice)}" }.ifBlank { "None" }
        val obs = smc.orderBlocks.joinToString(", ") { "${it.label}:${fmt(it.bottomPrice)}-${fmt(it.topPrice)}" }.ifBlank { "None" }
        val sr = smc.supportResistance.joinToString(", ") { "${if (it.isResistance) "RES" else "SUP"}=${fmt(it.price)}" }.ifBlank { "None" }
        val pd = smc.premiumDiscount?.let {
            "Range=${fmt(it.rangeLow)}..${fmt(it.rangeHigh)}, Eq=${fmt(it.equilibrium)}, Zone=${it.currentZoneLabel}"
        } ?: "N/A"
        val setup = smc.tradeSetup?.let {
            "Bias=${it.bias}, Entry=${fmt(it.entryPrice)}, SL=${fmt(it.stopLoss)}, TP1=${fmt(it.takeProfit1)}, TP2=${fmt(it.takeProfit2)}, RR=1:${"%.2f".format(it.riskRewardRatio)}"
        } ?: "N/A"

        return """
            Instrument: ${chartData.instrument.symbol} (${chartData.instrument.name})
            Timeframe: ${chartData.timeframe.label}
            DataFeed: ${if (chartData.isLive) chartData.sourceLabel else "Demo Mode"}
            CurrentPrice: ${fmt(chartData.currentPrice)} (Change: ${PriceFormatter.formatSignedChange(chartData.change, dec)} / ${PriceFormatter.formatPercent(chartData.changePercent)})
            TrendBias: ${smc.trendBias} (${smc.marketStructureSummary})
            RSI14: ${smc.latestRsi?.let { "%.1f".format(it) } ?: "N/A"}
            EMA20: ${smc.ema20.lastOrNull()?.let { fmt(it) } ?: "N/A"}
            BSL: $bsl | SSL: $ssl
            BullishFVG: $bullFvg | BearishFVG: $bearFvg
            OrderBlocks: $obs
            SupportResistance: $sr
            PremiumDiscount: $pd
            ComputedSetup: $setup
            Last12Candles:
            $recentCandles
        """.trimIndent()
    }

    private companion object {
        const val TAG = "GeminiQuantRepo"
    }
}

/**
 * Chart-grounded local sample implementation used when GEMINI_API_KEY is not configured in Secrets.
 * All prices, levels, and SMC structures come strictly from the active chart's real candles and SmcAnalyzer output.
 */
class SampleQuantAiRepository : QuantAiRepository {

    override val isLiveAiConfigured: Boolean = false

    override suspend fun analyzeChart(
        chartData: MarketChartData,
        smc: SmcAnalysis,
        model: QuantModelOption
    ): QuantAnalysisReport {
        delay(350)
        val dec = chartData.instrument.decimals
        fun fmt(p: Double) = PriceFormatter.formatPrice(p, dec)

        val currentStr = fmt(chartData.currentPrice)
        val lastCandle = chartData.candles.lastOrNull()
        val lastBreak = smc.structureBreaks.lastOrNull()
        val bslText = smc.buysideLiquidity.joinToString(", ") { "${it.label} @ ${fmt(it.price)}" }
            .ifBlank { "No nearby BSL above $currentStr" }
        val sslText = smc.sellsideLiquidity.joinToString(", ") { "${it.label} @ ${fmt(it.price)}" }
            .ifBlank { "No nearby SSL below $currentStr" }

        val srRes = smc.supportResistance.filter { it.isResistance }
            .joinToString(", ") { "${fmt(it.price)} (${it.touches}x)" }
            .ifBlank { fmt(smc.premiumDiscount?.rangeHigh ?: chartData.currentPrice) }
        val srSup = smc.supportResistance.filter { !it.isResistance }
            .joinToString(", ") { "${fmt(it.price)} (${it.touches}x)" }
            .ifBlank { fmt(smc.premiumDiscount?.rangeLow ?: chartData.currentPrice) }

        val obText = smc.orderBlocks.joinToString(" | ") { ob ->
            val kind = if (ob.isBullish) "Bullish OB" else "Bearish OB"
            "$kind ${fmt(ob.bottomPrice)}–${fmt(ob.topPrice)}"
        }.ifBlank { "No unmitigated order blocks in current lookback window" }

        val bullFvgStr = smc.bullishFvgs.joinToString(", ") { "${fmt(it.bottomPrice)}–${fmt(it.topPrice)}" }
        val bearFvgStr = smc.bearishFvgs.joinToString(", ") { "${fmt(it.bottomPrice)}–${fmt(it.topPrice)}" }
        val fvgText = buildString {
            append(if (bullFvgStr.isNotBlank()) "Bullish FVG: $bullFvgStr" else "Bullish FVG: None open")
            append(" | ")
            append(if (bearFvgStr.isNotBlank()) "Bearish FVG: $bearFvgStr" else "Bearish FVG: None open")
        }

        val setup = smc.tradeSetup
        val pdZone = smc.premiumDiscount?.currentZoneLabel ?: "Equilibrium"
        val trendText = when (smc.trendBias) {
            StructureBias.BULLISH -> "Bullish (${chartData.timeframe.label}) — Price at $currentStr trading in $pdZone zone"
            StructureBias.BEARISH -> "Bearish (${chartData.timeframe.label}) — Price at $currentStr trading in $pdZone zone"
            StructureBias.NEUTRAL -> "Consolidating (${chartData.timeframe.label}) — Price at $currentStr near $pdZone"
        }

        val structureText = buildString {
            append("[Sample Analysis • ${model.displayName}] ")
            if (lastBreak != null) {
                val dir = if (lastBreak.bias == StructureBias.BULLISH) "Bullish" else "Bearish"
                append("Latest ${lastBreak.type} ($dir) triggered at ${fmt(lastBreak.price)}. ")
            }
            if (lastCandle != null) {
                append("Active candle range ${fmt(lastCandle.low)}–${fmt(lastCandle.high)}. ")
            }
            smc.latestRsi?.let { append("RSI(14): ${String.format(Locale.US, "%.1f", it)}.") }
        }

        val entryText = if (setup != null) {
            val side = if (setup.bias == StructureBias.BULLISH) "Long" else "Short"
            "$side Pullback Zone near ${fmt(setup.entryPrice)} (${setup.rationale})"
        } else {
            "Wait for a clean BOS/FVG retest around ${fmt(chartData.currentPrice)}"
        }

        val slText = if (setup != null) {
            "${fmt(setup.stopLoss)} (beyond structural invalidation)"
        } else {
            "Beyond nearest swing invalidation"
        }

        val tpText = if (setup != null) {
            "TP1: ${fmt(setup.takeProfit1)} | TP2: ${fmt(setup.takeProfit2)}"
        } else {
            "Nearest liquidity pool"
        }

        val rrText = if (setup != null) {
            "1 : ${String.format(Locale.US, "%.2f", setup.riskRewardRatio)} (Educational projection)"
        } else {
            "N/A"
        }

        return QuantAnalysisReport(
            symbol = chartData.instrument.symbol,
            timeframeLabel = chartData.timeframe.label,
            modelUsed = model.displayName,
            isSampleResponse = true,
            isLiveMarketData = chartData.isLive,
            marketStructure = structureText,
            currentTrend = trendText,
            liquidityAreas = "Buyside (BSL): $bslText\nSellside (SSL): $sslText",
            supportResistance = "Resistance: $srRes\nSupport: $srSup",
            orderBlocks = obText,
            fairValueGaps = fvgText,
            potentialEntryAreas = entryText,
            stopLossPlacement = slText,
            takeProfitTargets = tpText,
            riskToRewardRatio = rrText,
            educationalDisclaimer = "Sample AI output (configure GEMINI_API_KEY in AI Studio Secrets for live Gemini). Educational chart breakdown only — not financial advice.",
            suggestedSetup = setup
        )
    }

    override suspend fun askFollowUp(
        question: String,
        chartData: MarketChartData,
        smc: SmcAnalysis,
        model: QuantModelOption,
        history: List<QuantChatMessage>
    ): String {
        delay(280)
        val dec = chartData.instrument.decimals
        fun fmt(p: Double) = PriceFormatter.formatPrice(p, dec)
        val q = question.lowercase(Locale.US)
        val sym = chartData.instrument.symbol
        val tf = chartData.timeframe.label
        val price = fmt(chartData.currentPrice)
        val sourceTag = if (chartData.isLive) chartData.sourceLabel else "Demo Mode"

        val body = when {
            "liquidity" in q || "bsl" in q || "ssl" in q || "stop" in q -> {
                val bsl = smc.buysideLiquidity.firstOrNull()?.let { fmt(it.price) } ?: "N/A"
                val ssl = smc.sellsideLiquidity.firstOrNull()?.let { fmt(it.price) } ?: "N/A"
                "On $sym ($tf, $sourceTag), current price is $price. Nearest Buyside Liquidity (BSL) rests at $bsl, while Sellside Liquidity (SSL) sits at $ssl. Price often sweeps one pool before displacing toward the opposite zone."
            }
            "fvg" in q || "gap" in q || "imbalance" in q -> {
                val b = smc.bullishFvgs.lastOrNull()?.let { "${fmt(it.bottomPrice)}–${fmt(it.topPrice)}" } ?: "none open"
                val s = smc.bearishFvgs.lastOrNull()?.let { "${fmt(it.bottomPrice)}–${fmt(it.topPrice)}" } ?: "none open"
                "Active unmitigated Fair Value Gaps on $sym ($tf): Bullish FVG [$b], Bearish FVG [$s]. Unmitigated FVGs act as institutional rebalance magnets."
            }
            "entry" in q || "target" in q || "tp" in q || "sl" in q || "risk" in q || "buy" in q || "sell" in q -> {
                val setup = smc.tradeSetup
                if (setup != null) {
                    val side = if (setup.bias == StructureBias.BULLISH) "Bullish" else "Bearish"
                    "$side educational setup on $sym ($tf) based on ${setup.rationale}: Entry ~${fmt(setup.entryPrice)}, SL ${fmt(setup.stopLoss)}, TP1 ${fmt(setup.takeProfit1)}, TP2 ${fmt(setup.takeProfit2)} (R:R 1:${String.format(Locale.US, "%.2f", setup.riskRewardRatio)})."
                } else {
                    "No clean risk-defined setup detected on $sym ($tf) at $price right now."
                }
            }
            "rsi" in q || "ema" in q || "trend" in q || "structure" in q -> {
                val rsiStr = smc.latestRsi?.let { String.format(Locale.US, "%.1f", it) } ?: "N/A"
                val emaStr = smc.ema20.lastOrNull()?.let { fmt(it) } ?: "N/A"
                "$sym ($tf) structure is ${smc.marketStructureSummary}. Price is $price vs EMA(20) at $emaStr, with RSI(14) at $rsiStr."
            }
            else -> {
                val pd = smc.premiumDiscount
                val eq = pd?.let { fmt(it.equilibrium) } ?: price
                "On $sym ($tf, $sourceTag) at $price: ${smc.marketStructureSummary}. Range equilibrium (50%) sits near $eq. Tap 'Analyze My Chart' anytime for the full 10-point SMC breakdown."
            }
        }

        return "[Sample ${model.displayName} Response — Add GEMINI_API_KEY in AI Studio Secrets for live Gemini]\n\n$body\n\nEducational analysis only; not financial advice."
    }
}
