package com.example.domain.smc

import com.example.domain.model.Candle
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class StructureBias { BULLISH, BEARISH, NEUTRAL }

data class StructureBreak(
    val type: String, // "BOS" or "CHoCH"
    val bias: StructureBias,
    val price: Double,
    val startIndex: Int,
    val breakIndex: Int
)

data class FairValueGap(
    val isBullish: Boolean,
    val topPrice: Double,
    val bottomPrice: Double,
    val startIndex: Int,
    val endIndex: Int,
    val mitigated: Boolean
)

data class LiquidityLevel(
    val isBuyside: Boolean, // true = BSL, false = SSL
    val price: Double,
    val index: Int,
    val label: String
)

data class OrderBlock(
    val isBullish: Boolean,
    val topPrice: Double,
    val bottomPrice: Double,
    val startIndex: Int,
    val label: String
)

data class SupportResistanceLevel(
    val isResistance: Boolean,
    val price: Double,
    val touches: Int
)

data class PremiumDiscountZone(
    val rangeHigh: Double,
    val equilibrium: Double,
    val rangeLow: Double,
    val startIndex: Int,
    val currentZoneLabel: String // "Premium", "Discount", "Equilibrium"
)

data class TradeSetup(
    val bias: StructureBias,
    val entryPrice: Double,
    val stopLoss: Double,
    val takeProfit1: Double,
    val takeProfit2: Double,
    val riskRewardRatio: Double,
    val startIndex: Int,
    val rationale: String
)

data class BollingerPoint(
    val upper: Double,
    val middle: Double,
    val lower: Double
)

data class SmcAnalysis(
    val trendBias: StructureBias,
    val marketStructureSummary: String,
    val structureBreaks: List<StructureBreak>,
    val bullishFvgs: List<FairValueGap>,
    val bearishFvgs: List<FairValueGap>,
    val buysideLiquidity: List<LiquidityLevel>,
    val sellsideLiquidity: List<LiquidityLevel>,
    val orderBlocks: List<OrderBlock>,
    val supportResistance: List<SupportResistanceLevel>,
    val premiumDiscount: PremiumDiscountZone?,
    val tradeSetup: TradeSetup?,
    val ema20: List<Double?>,
    val ema50: List<Double?>,
    val sma200: List<Double?>,
    val bollinger: List<BollingerPoint?>,
    val rsi14: List<Double?>,
    val latestRsi: Double?
)

object SmcAnalyzer {

    fun analyze(candles: List<Candle>): SmcAnalysis {
        if (candles.size < 12) {
            return SmcAnalysis(
                trendBias = StructureBias.NEUTRAL,
                marketStructureSummary = "Insufficient candle history for structure detection.",
                structureBreaks = emptyList(),
                bullishFvgs = emptyList(),
                bearishFvgs = emptyList(),
                buysideLiquidity = emptyList(),
                sellsideLiquidity = emptyList(),
                orderBlocks = emptyList(),
                supportResistance = emptyList(),
                premiumDiscount = null,
                tradeSetup = null,
                ema20 = emptyList(),
                ema50 = emptyList(),
                sma200 = emptyList(),
                bollinger = emptyList(),
                rsi14 = emptyList(),
                latestRsi = null
            )
        }

        val lastIndex = candles.lastIndex
        val currentPrice = candles.last().close

        // 1. Detect Swing Highs & Swing Lows (lookback = 3)
        val swingHighs = mutableListOf<Pair<Int, Double>>()
        val swingLows = mutableListOf<Pair<Int, Double>>()
        val lookback = 3
        for (i in lookback until candles.size - lookback) {
            val h = candles[i].high
            val l = candles[i].low
            val isSwingHigh = (i - lookback..i + lookback).all { it == i || candles[it].high <= h }
            val isSwingLow = (i - lookback..i + lookback).all { it == i || candles[it].low >= l }
            if (isSwingHigh) swingHighs.add(i to h)
            if (isSwingLow) swingLows.add(i to l)
        }

        // 2. BOS & CHoCH detection
        val structureBreaks = mutableListOf<StructureBreak>()
        var currentTrend = StructureBias.NEUTRAL
        var lastSwingHigh: Pair<Int, Double>? = swingHighs.firstOrNull()
        var lastSwingLow: Pair<Int, Double>? = swingLows.firstOrNull()
        var highBroken = false
        var lowBroken = false

        var shPtr = 0
        var slPtr = 0
        for (i in 0 until candles.size) {
            while (shPtr < swingHighs.size && swingHighs[shPtr].first <= i - lookback) {
                lastSwingHigh = swingHighs[shPtr]
                highBroken = false
                shPtr++
            }
            while (slPtr < swingLows.size && swingLows[slPtr].first <= i - lookback) {
                lastSwingLow = swingLows[slPtr]
                lowBroken = false
                slPtr++
            }

            val close = candles[i].close
            val sh = lastSwingHigh
            if (sh != null && !highBroken && i > sh.first && close > sh.second) {
                val type = if (currentTrend == StructureBias.BEARISH) "CHoCH" else "BOS"
                structureBreaks.add(
                    StructureBreak(
                        type = type,
                        bias = StructureBias.BULLISH,
                        price = sh.second,
                        startIndex = sh.first,
                        breakIndex = i
                    )
                )
                currentTrend = StructureBias.BULLISH
                highBroken = true
            }

            val sl = lastSwingLow
            if (sl != null && !lowBroken && i > sl.first && close < sl.second) {
                val type = if (currentTrend == StructureBias.BULLISH) "CHoCH" else "BOS"
                structureBreaks.add(
                    StructureBreak(
                        type = type,
                        bias = StructureBias.BEARISH,
                        price = sl.second,
                        startIndex = sl.first,
                        breakIndex = i
                    )
                )
                currentTrend = StructureBias.BEARISH
                lowBroken = true
            }
        }

        val recentBreaks = structureBreaks.takeLast(6)

        // 3. Fair Value Gaps (3-candle imbalance)
        val bullishFvgs = mutableListOf<FairValueGap>()
        val bearishFvgs = mutableListOf<FairValueGap>()
        for (i in 2 until candles.size) {
            val c0 = candles[i - 2]
            val c2 = candles[i]
            if (c2.low > c0.high) {
                val minLaterLow = if (i < lastIndex) {
                    (i + 1..lastIndex).minOf { candles[it].low }
                } else {
                    c2.low
                }
                val mitigated = minLaterLow <= c0.high
                if (!mitigated) {
                    bullishFvgs.add(
                        FairValueGap(
                            isBullish = true,
                            topPrice = c2.low,
                            bottomPrice = c0.high,
                            startIndex = i - 2,
                            endIndex = lastIndex,
                            mitigated = false
                        )
                    )
                }
            } else if (c2.high < c0.low) {
                val maxLaterHigh = if (i < lastIndex) {
                    (i + 1..lastIndex).maxOf { candles[it].high }
                } else {
                    c2.high
                }
                val mitigated = maxLaterHigh >= c0.low
                if (!mitigated) {
                    bearishFvgs.add(
                        FairValueGap(
                            isBullish = false,
                            topPrice = c0.low,
                            bottomPrice = c2.high,
                            startIndex = i - 2,
                            endIndex = lastIndex,
                            mitigated = false
                        )
                    )
                }
            }
        }

        // Keep most recent 3 unmitigated each
        val activeBullFvgs = bullishFvgs.takeLast(3)
        val activeBearFvgs = bearishFvgs.takeLast(3)

        // 4. Buyside & Sellside Liquidity
        val bsl = swingHighs
            .filter { it.second > currentPrice }
            .sortedBy { it.second }
            .take(2)
            .ifEmpty { swingHighs.takeLast(2) }
            .mapIndexed { idx, pair ->
                LiquidityLevel(
                    isBuyside = true,
                    price = pair.second,
                    index = pair.first,
                    label = if (idx == 0) "BSL" else "BSL ${idx + 1}"
                )
            }

        val ssl = swingLows
            .filter { it.second < currentPrice }
            .sortedByDescending { it.second }
            .take(2)
            .ifEmpty { swingLows.takeLast(2) }
            .mapIndexed { idx, pair ->
                LiquidityLevel(
                    isBuyside = false,
                    price = pair.second,
                    index = pair.first,
                    label = if (idx == 0) "SSL" else "SSL ${idx + 1}"
                )
            }

        // 5. Order Blocks (last opposite candle before BOS/CHoCH impulse)
        val orderBlocks = mutableListOf<OrderBlock>()
        for (sb in recentBreaks.takeLast(4)) {
            val searchEnd = min(sb.breakIndex, candles.lastIndex)
            val searchStart = max(0, searchEnd - 12)
            if (sb.bias == StructureBias.BULLISH) {
                val obIdx = (searchEnd downTo searchStart).firstOrNull { !candles[it].isBullish }
                if (obIdx != null) {
                    val c = candles[obIdx]
                    orderBlocks.add(
                        OrderBlock(
                            isBullish = true,
                            topPrice = max(c.open, c.close),
                            bottomPrice = c.low,
                            startIndex = obIdx,
                            label = "+OB"
                        )
                    )
                }
            } else if (sb.bias == StructureBias.BEARISH) {
                val obIdx = (searchEnd downTo searchStart).firstOrNull { candles[it].isBullish }
                if (obIdx != null) {
                    val c = candles[obIdx]
                    orderBlocks.add(
                        OrderBlock(
                            isBullish = false,
                            topPrice = c.high,
                            bottomPrice = min(c.open, c.close),
                            startIndex = obIdx,
                            label = "-OB"
                        )
                    )
                }
            }
        }

        // 6. Support & Resistance levels
        val srLevels = mutableListOf<SupportResistanceLevel>()
        val recentHigh = candles.takeLast(60).maxOf { it.high }
        val recentLow = candles.takeLast(60).minOf { it.low }
        val tolerance = max(1e-6, (recentHigh - recentLow) * 0.015)

        val resistanceClusters = clusterLevels(swingHighs.map { it.second }, tolerance)
            .filter { it.first >= currentPrice * 0.995 }
            .take(2)
            .map { SupportResistanceLevel(isResistance = true, price = it.first, touches = it.second) }

        val supportClusters = clusterLevels(swingLows.map { it.second }, tolerance)
            .filter { it.first <= currentPrice * 1.005 }
            .take(2)
            .map { SupportResistanceLevel(isResistance = false, price = it.first, touches = it.second) }

        srLevels.addAll(resistanceClusters)
        srLevels.addAll(supportClusters)

        // 7. Premium & Discount Zone (over last 60 candles)
        val pdWindowStart = max(0, candles.size - 60)
        val pdSlice = candles.subList(pdWindowStart, candles.size)
        val pdHigh = pdSlice.maxOf { it.high }
        val pdLow = pdSlice.minOf { it.low }
        val eq = (pdHigh + pdLow) / 2.0
        val zoneLabel = when {
            currentPrice > eq + (pdHigh - pdLow) * 0.05 -> "Premium"
            currentPrice < eq - (pdHigh - pdLow) * 0.05 -> "Discount"
            else -> "Equilibrium"
        }
        val premiumDiscount = PremiumDiscountZone(
            rangeHigh = pdHigh,
            equilibrium = eq,
            rangeLow = pdLow,
            startIndex = pdWindowStart,
            currentZoneLabel = zoneLabel
        )

        // 8. Technical Indicators
        val closes = candles.map { it.close }
        val ema20 = computeEma(closes, 20)
        val ema50 = computeEma(closes, 50)
        val sma200 = computeSma(closes, 200)
        val bollinger = computeBollinger(closes, 20, 2.0)
        val rsi14 = computeRsi(closes, 14)
        val latestRsi = rsi14.lastOrNull()

        // 9. Determine overall Trend Bias & Market Structure Summary
        val lastBreak = recentBreaks.lastOrNull()
        val e20 = ema20.lastOrNull()
        val finalTrend = when {
            lastBreak != null -> lastBreak.bias
            e20 != null && currentPrice > e20 -> StructureBias.BULLISH
            e20 != null && currentPrice < e20 -> StructureBias.BEARISH
            else -> StructureBias.NEUTRAL
        }

        val summary = buildString {
            when (finalTrend) {
                StructureBias.BULLISH -> append("Bullish structure")
                StructureBias.BEARISH -> append("Bearish structure")
                StructureBias.NEUTRAL -> append("Ranging structure")
            }
            lastBreak?.let {
                append(" (${it.type} @ ${"%.4f".format(it.price).trimEnd('0').trimEnd('.')})")
            }
            append(" • Price in $zoneLabel zone")
        }

        // 10. Potential Entry / SL / TP Trade Setup derived from real levels
        val range = max(1e-6, pdHigh - pdLow)
        val tradeSetup = buildTradeSetup(
            bias = if (finalTrend == StructureBias.NEUTRAL) StructureBias.BULLISH else finalTrend,
            currentPrice = currentPrice,
            range = range,
            pd = premiumDiscount,
            bullFvgs = activeBullFvgs,
            bearFvgs = activeBearFvgs,
            orderBlocks = orderBlocks,
            bsl = bsl,
            ssl = ssl,
            lastIndex = lastIndex
        )

        return SmcAnalysis(
            trendBias = finalTrend,
            marketStructureSummary = summary,
            structureBreaks = recentBreaks,
            bullishFvgs = activeBullFvgs,
            bearishFvgs = activeBearFvgs,
            buysideLiquidity = bsl,
            sellsideLiquidity = ssl,
            orderBlocks = orderBlocks.distinctBy { it.startIndex }.takeLast(4),
            supportResistance = srLevels,
            premiumDiscount = premiumDiscount,
            tradeSetup = tradeSetup,
            ema20 = ema20,
            ema50 = ema50,
            sma200 = sma200,
            bollinger = bollinger,
            rsi14 = rsi14,
            latestRsi = latestRsi
        )
    }

    private fun buildTradeSetup(
        bias: StructureBias,
        currentPrice: Double,
        range: Double,
        pd: PremiumDiscountZone,
        bullFvgs: List<FairValueGap>,
        bearFvgs: List<FairValueGap>,
        orderBlocks: List<OrderBlock>,
        bsl: List<LiquidityLevel>,
        ssl: List<LiquidityLevel>,
        lastIndex: Int
    ): TradeSetup {
        return if (bias == StructureBias.BULLISH) {
            val bullOb = orderBlocks.lastOrNull { it.isBullish && it.topPrice <= currentPrice * 1.005 }
            val bullFvg = bullFvgs.lastOrNull { it.topPrice <= currentPrice * 1.005 }
            val entry = bullFvg?.let { (it.topPrice + it.bottomPrice) / 2.0 }
                ?: bullOb?.topPrice
                ?: (currentPrice - range * 0.08).coerceAtLeast(pd.rangeLow + range * 0.12)
            val sl = (bullOb?.bottomPrice ?: ssl.firstOrNull()?.price ?: (entry - range * 0.16)) - range * 0.03
            val safeSl = min(sl, entry - range * 0.06)
            val tp1 = bsl.firstOrNull()?.price?.takeIf { it > entry } ?: (entry + (entry - safeSl) * 1.8)
            val tp2 = max(pd.rangeHigh, tp1 + (entry - safeSl) * 0.8)
            val risk = max(1e-6, entry - safeSl)
            val reward = max(1e-6, tp1 - entry)
            TradeSetup(
                bias = StructureBias.BULLISH,
                entryPrice = entry,
                stopLoss = safeSl,
                takeProfit1 = tp1,
                takeProfit2 = tp2,
                riskRewardRatio = (reward / risk).coerceIn(1.0, 8.0),
                startIndex = max(0, lastIndex - 18),
                rationale = if (bullFvg != null) "Discount Bullish FVG + OB confluence targeting BSL" else "Bullish BOS pullback toward Discount equilibrium"
            )
        } else {
            val bearOb = orderBlocks.lastOrNull { !it.isBullish && it.bottomPrice >= currentPrice * 0.995 }
            val bearFvg = bearFvgs.lastOrNull { it.bottomPrice >= currentPrice * 0.995 }
            val entry = bearFvg?.let { (it.topPrice + it.bottomPrice) / 2.0 }
                ?: bearOb?.bottomPrice
                ?: (currentPrice + range * 0.08).coerceAtMost(pd.rangeHigh - range * 0.12)
            val sl = (bearOb?.topPrice ?: bsl.firstOrNull()?.price ?: (entry + range * 0.16)) + range * 0.03
            val safeSl = max(sl, entry + range * 0.06)
            val tp1 = ssl.firstOrNull()?.price?.takeIf { it < entry } ?: (entry - (safeSl - entry) * 1.8)
            val tp2 = min(pd.rangeLow, tp1 - (safeSl - entry) * 0.8)
            val risk = max(1e-6, safeSl - entry)
            val reward = max(1e-6, entry - tp1)
            TradeSetup(
                bias = StructureBias.BEARISH,
                entryPrice = entry,
                stopLoss = safeSl,
                takeProfit1 = tp1,
                takeProfit2 = tp2,
                riskRewardRatio = (reward / risk).coerceIn(1.0, 8.0),
                startIndex = max(0, lastIndex - 18),
                rationale = if (bearFvg != null) "Premium Bearish FVG + OB confluence targeting SSL" else "Bearish structure pullback toward Premium equilibrium"
            )
        }
    }

    private fun clusterLevels(levels: List<Double>, tolerance: Double): List<Pair<Double, Int>> {
        if (levels.isEmpty()) return emptyList()
        val sorted = levels.sorted()
        val clusters = mutableListOf<MutableList<Double>>()
        for (lvl in sorted) {
            val match = clusters.lastOrNull { abs(it.average() - lvl) <= tolerance }
            if (match != null) match.add(lvl) else clusters.add(mutableListOf(lvl))
        }
        return clusters.map { it.average() to it.size }.sortedByDescending { it.second }
    }

    private fun computeEma(values: List<Double>, period: Int): List<Double?> {
        if (values.size < period) return List(values.size) { null }
        val result = MutableList<Double?>(values.size) { null }
        val k = 2.0 / (period + 1)
        var ema = values.take(period).average()
        result[period - 1] = ema
        for (i in period until values.size) {
            ema = values[i] * k + ema * (1.0 - k)
            result[i] = ema
        }
        return result
    }

    private fun computeSma(values: List<Double>, period: Int): List<Double?> {
        if (values.size < period) return List(values.size) { null }
        val result = MutableList<Double?>(values.size) { null }
        var sum = values.take(period).sum()
        result[period - 1] = sum / period
        for (i in period until values.size) {
            sum += values[i] - values[i - period]
            result[i] = sum / period
        }
        return result
    }

    private fun computeBollinger(values: List<Double>, period: Int, mult: Double): List<BollingerPoint?> {
        if (values.size < period) return List(values.size) { null }
        val result = MutableList<BollingerPoint?>(values.size) { null }
        for (i in period - 1 until values.size) {
            val window = values.subList(i - period + 1, i + 1)
            val mean = window.average()
            val variance = window.sumOf { (it - mean) * (it - mean) } / period
            val std = sqrt(variance)
            result[i] = BollingerPoint(
                upper = mean + mult * std,
                middle = mean,
                lower = mean - mult * std
            )
        }
        return result
    }

    private fun computeRsi(values: List<Double>, period: Int): List<Double?> {
        if (values.size <= period) return List(values.size) { null }
        val result = MutableList<Double?>(values.size) { null }
        var avgGain = 0.0
        var avgLoss = 0.0
        for (i in 1..period) {
            val diff = values[i] - values[i - 1]
            if (diff >= 0) avgGain += diff else avgLoss -= diff
        }
        avgGain /= period
        avgLoss /= period
        result[period] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
        for (i in period + 1 until values.size) {
            val diff = values[i] - values[i - 1]
            val gain = if (diff > 0) diff else 0.0
            val loss = if (diff < 0) -diff else 0.0
            avgGain = (avgGain * (period - 1) + gain) / period
            avgLoss = (avgLoss * (period - 1) + loss) / period
            result[i] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
        }
        return result
    }
}
