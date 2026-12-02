package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.Candle
import com.example.domain.model.CandleStyle
import com.example.domain.model.ChartDrawing
import com.example.domain.model.ChartSettings
import com.example.domain.model.DrawingTool
import com.example.domain.model.IndicatorConfig
import com.example.domain.model.Instrument
import com.example.domain.model.PriceFormatter
import com.example.domain.model.SmcConfig
import com.example.domain.model.Timeframe
import com.example.domain.smc.SmcAnalysis
import com.example.domain.smc.StructureBias
import com.example.ui.theme.JetBrainsMonoFont
import com.example.ui.theme.LocalTradingColors
import com.example.ui.viewmodel.PendingDrawingAnchor
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun CandlestickChartCanvas(
    candles: List<Candle>,
    instrument: Instrument,
    timeframe: Timeframe,
    smc: SmcAnalysis?,
    smcConfig: SmcConfig,
    indicatorConfig: IndicatorConfig,
    chartSettings: ChartSettings,
    drawings: List<ChartDrawing>,
    activeDrawingTool: DrawingTool,
    pendingAnchor: PendingDrawingAnchor?,
    countdownText: String,
    onPointTapped: (candleIndex: Int, price: Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val tc = LocalTradingColors.current
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current

    // Pan & Zoom state (visible candle count + scroll offset from right edge)
    var visibleCount by remember(instrument.symbol, timeframe) { mutableFloatStateOf(48f) }
    var rightOffsetCandles by remember(instrument.symbol, timeframe) { mutableFloatStateOf(3f) }
    var verticalScale by remember(instrument.symbol, timeframe) { mutableFloatStateOf(1f) }
    var verticalPanFraction by remember(instrument.symbol, timeframe) { mutableFloatStateOf(0f) }

    // Crosshair scrub state
    var crosshairOffset by remember { mutableStateOf<Offset?>(null) }

    val displayCandles = remember(candles, chartSettings.candleStyle) {
        if (chartSettings.candleStyle == CandleStyle.HEIKIN_ASHI && candles.isNotEmpty()) {
            computeHeikinAshi(candles)
        } else {
            candles
        }
    }

    val total = displayCandles.size
    val clampedVisible = visibleCount.coerceIn(14f, max(20f, total.toFloat()))
    val maxOffset = max(0f, total - clampedVisible + 6f)
    val clampedRightOffset = rightOffsetCandles.coerceIn(-4f, maxOffset)

    val endIdx = (total - 1 - clampedRightOffset.roundToInt()).coerceIn(0, max(0, total - 1))
    val startIdx = (endIdx - clampedVisible.roundToInt() + 1).coerceIn(0, endIdx)

    val visibleSlice = if (displayCandles.isNotEmpty()) {
        displayCandles.subList(startIdx, min(total, endIdx + 1))
    } else emptyList()

    val rawMinPrice = visibleSlice.minOfOrNull { it.low } ?: instrument.referencePrice * 0.99
    val rawMaxPrice = visibleSlice.maxOfOrNull { it.high } ?: instrument.referencePrice * 1.01
    val rawSpan = max(instrument.pipSize * 4, rawMaxPrice - rawMinPrice)
    val paddingPrice = rawSpan * 0.14
    val baseMin = rawMinPrice - paddingPrice
    val baseMax = rawMaxPrice + paddingPrice
    val baseSpan = baseMax - baseMin
    val centerPrice = (baseMin + baseMax) / 2.0 +
        (if (chartSettings.autoFitPriceScale) 0.0 else verticalPanFraction * baseSpan)
    val scaledHalfSpan = (baseSpan / 2.0) / (if (chartSettings.autoFitPriceScale) 1f else verticalScale)
    val minPrice = centerPrice - scaledHalfSpan
    val maxPrice = centerPrice + scaledHalfSpan
    val priceSpan = max(instrument.pipSize, maxPrice - minPrice)

    // Determine inspected candle for OHLC HUD
    val rightAxisWidthPx = with(density) { 68.dp.toPx() }
    val bottomAxisHeightPx = with(density) { 24.dp.toPx() }

    Box(modifier = modifier.background(tc.bgDeep)) {
        var layoutSize by remember { mutableStateOf(IntSize.Zero) }

        fun computeDims(widthPx: Float, heightPx: Float): Triple<Float, Float, Float> {
            val cWidth = max(1f, widthPx - rightAxisWidthPx)
            val rHeight = if (indicatorConfig.rsiPane) max(0f, heightPx * 0.20f) else 0f
            val mHeight = max(1f, heightPx - bottomAxisHeightPx - rHeight)
            return Triple(cWidth, rHeight, mHeight)
        }

        fun indexToX(idx: Int, cWidth: Float, slotWidth: Float): Float {
            val relFromEnd = (total - 1) - clampedRightOffset - idx
            return cWidth - (relFromEnd + 0.5f) * slotWidth
        }

        fun xToIndex(x: Float, cWidth: Float, slotWidth: Float): Int {
            if (total <= 0 || slotWidth <= 0f) return 0
            val relFromEnd = ((cWidth - x) / slotWidth) - 0.5f
            return ((total - 1) - clampedRightOffset - relFromEnd).roundToInt().coerceIn(0, max(0, total - 1))
        }

        fun priceToY(price: Double, mHeight: Float): Float {
            val norm = ((price - minPrice) / priceSpan).toFloat()
            return mHeight * (1f - norm)
        }

        fun yToPrice(y: Float, mHeight: Float): Double {
            val safeH = max(1f, mHeight)
            val norm = 1.0 - (y / safeH).coerceIn(0f, 1f)
            return minPrice + norm * priceSpan
        }

        val inspectedCandle: Candle? = crosshairOffset?.let { pos ->
            if (displayCandles.isEmpty() || layoutSize.width <= 0 || layoutSize.height <= 0) {
                displayCandles.lastOrNull()
            } else {
                val (cW, _, _) = computeDims(layoutSize.width.toFloat(), layoutSize.height.toFloat())
                val slotW = cW / max(1f, clampedVisible)
                displayCandles[xToIndex(pos.x, cW, slotW)]
            }
        } ?: displayCandles.lastOrNull()

        val latestTool by rememberUpdatedState(activeDrawingTool)
        val latestDisplayCandles by rememberUpdatedState(displayCandles)
        val latestTotal by rememberUpdatedState(total)
        val latestClampedVisible by rememberUpdatedState(clampedVisible)
        val latestClampedRightOffset by rememberUpdatedState(clampedRightOffset)
        val latestMinPrice by rememberUpdatedState(minPrice)
        val latestPriceSpan by rememberUpdatedState(priceSpan)
        val latestAutoFit by rememberUpdatedState(chartSettings.autoFitPriceScale)
        val latestOnPointTapped by rememberUpdatedState(onPointTapped)

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { layoutSize = it }
                .pointerInput(crosshairOffset != null) {
                    if (crosshairOffset != null) {
                        detectDragGestures(
                            onDrag = { change, _ ->
                                change.consume()
                                crosshairOffset = change.position
                            }
                        )
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { tap ->
                            val candlesNow = latestDisplayCandles
                            val countNow = latestTotal
                            if (latestTool != DrawingTool.NONE && candlesNow.isNotEmpty() && countNow > 0) {
                                val (cW, _, mH) = computeDims(size.width.toFloat(), size.height.toFloat())
                                val slotW = cW / max(1f, latestClampedVisible)
                                val relFromEnd = ((cW - tap.x) / max(1f, slotW)) - 0.5f
                                val idx = ((countNow - 1) - latestClampedRightOffset - relFromEnd)
                                    .roundToInt()
                                    .coerceIn(0, max(0, countNow - 1))
                                val norm = 1.0 - (tap.y / max(1f, mH)).coerceIn(0f, 1f)
                                val price = latestMinPrice + norm * latestPriceSpan
                                latestOnPointTapped(idx, price)
                            } else {
                                crosshairOffset = if (crosshairOffset == null) tap else null
                            }
                        },
                        onDoubleTap = {
                            visibleCount = 48f
                            rightOffsetCandles = 3f
                            verticalScale = 1f
                            verticalPanFraction = 0f
                            crosshairOffset = null
                        },
                        onLongPress = { pos ->
                            crosshairOffset = pos
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val countNow = latestTotal
                        val (cW, _, mH) = computeDims(size.width.toFloat(), size.height.toFloat())
                        val slotW = cW / max(1f, visibleCount.coerceIn(14f, max(20f, countNow.toFloat())))
                        if (abs(zoom - 1f) > 0.005f) {
                            visibleCount = (visibleCount / zoom).coerceIn(14f, max(24f, countNow.toFloat()))
                        }
                        if (slotW > 0f) {
                            rightOffsetCandles = (rightOffsetCandles + pan.x / slotW)
                                .coerceIn(-4f, max(0f, countNow - 10f))
                        }
                        if (!latestAutoFit && mH > 0f) {
                            verticalPanFraction += pan.y / mH
                        }
                    }
                }
        ) {
            if (displayCandles.isEmpty()) return@Canvas
            val (chartWidth, rsiHeight, mainHeight) = computeDims(size.width, size.height)
            if (size.width <= rightAxisWidthPx + 48.dp.toPx() || mainHeight <= 48.dp.toPx()) {
                return@Canvas
            }
            val candleSlotWidth = chartWidth / max(1f, clampedVisible)
            fun indexToX(idx: Int): Float = indexToX(idx, chartWidth, candleSlotWidth)
            fun xToIndex(x: Float): Int = xToIndex(x, chartWidth, candleSlotWidth)
            fun priceToY(price: Double): Float = priceToY(price, mainHeight)
            fun yToPrice(y: Float): Double = yToPrice(y, mainHeight)

            val labelStyle = TextStyle(
                fontFamily = JetBrainsMonoFont,
                fontSize = 10.sp,
                color = tc.textSecondary
            )

            // 1. Horizontal & Vertical Gridlines + Right Price Scale Labels
            val gridSteps = 6
            for (g in 0..gridSteps) {
                val frac = g.toFloat() / gridSteps
                val y = mainHeight * frac
                val priceAtLine = maxPrice - frac * priceSpan
                if (chartSettings.showGridlines) {
                    drawLine(
                        color = tc.border.copy(alpha = 0.35f),
                        start = Offset(0f, y),
                        end = Offset(chartWidth, y),
                        strokeWidth = 1f
                    )
                }
                if (g in 1 until gridSteps) {
                    val priceLabel = PriceFormatter.formatCompactPrice(priceAtLine, instrument.decimals)
                    drawText(
                        textMeasurer = textMeasurer,
                        text = priceLabel,
                        topLeft = Offset(chartWidth + 6.dp.toPx(), y - 7.dp.toPx()),
                        style = labelStyle
                    )
                }
            }

            // Right axis divider
            drawLine(
                color = tc.border,
                start = Offset(chartWidth, 0f),
                end = Offset(chartWidth, size.height - bottomAxisHeightPx),
                strokeWidth = 1.dp.toPx()
            )
            // Bottom time axis divider
            drawLine(
                color = tc.border,
                start = Offset(0f, size.height - bottomAxisHeightPx),
                end = Offset(size.width, size.height - bottomAxisHeightPx),
                strokeWidth = 1.dp.toPx()
            )

            // 2. Smart Money Concepts: Premium & Discount Zones (background layer)
            if (smc != null && smcConfig.showPremiumDiscount && smc.premiumDiscount != null) {
                val pd = smc.premiumDiscount
                val yHigh = priceToY(pd.rangeHigh).coerceIn(0f, mainHeight)
                val yEq = priceToY(pd.equilibrium).coerceIn(0f, mainHeight)
                val yLow = priceToY(pd.rangeLow).coerceIn(0f, mainHeight)
                val startX = indexToX(pd.startIndex).coerceIn(0f, chartWidth)

                if (yEq > yHigh) {
                    drawRect(
                        color = tc.bearRed.copy(alpha = 0.06f),
                        topLeft = Offset(startX, yHigh),
                        size = Size(chartWidth - startX, yEq - yHigh)
                    )
                }
                if (yLow > yEq) {
                    drawRect(
                        color = tc.bullGreen.copy(alpha = 0.06f),
                        topLeft = Offset(startX, yEq),
                        size = Size(chartWidth - startX, yLow - yEq)
                    )
                }
                drawLine(
                    color = tc.textMuted.copy(alpha = 0.6f),
                    start = Offset(startX, yEq),
                    end = Offset(chartWidth, yEq),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                )
                drawPillTag(
                    textMeasurer = textMeasurer,
                    text = "EQ 50%",
                    x = chartWidth - 52.dp.toPx(),
                    y = yEq - 9.dp.toPx(),
                    bgColor = tc.cardElevated,
                    textColor = tc.textSecondary
                )
                drawPillTag(
                    textMeasurer = textMeasurer,
                    text = "PREMIUM",
                    x = startX + 6.dp.toPx(),
                    y = yHigh + 4.dp.toPx(),
                    bgColor = tc.bearRed.copy(alpha = 0.22f),
                    textColor = tc.bearRed
                )
                drawPillTag(
                    textMeasurer = textMeasurer,
                    text = "DISCOUNT",
                    x = startX + 6.dp.toPx(),
                    y = (yLow - 18.dp.toPx()).coerceAtLeast(yEq + 4.dp.toPx()),
                    bgColor = tc.bullGreen.copy(alpha = 0.22f),
                    textColor = tc.bullGreen
                )
            }

            // 3. Fair Value Gaps (Bullish & Bearish FVG)
            if (smc != null && smcConfig.showFvg) {
                if (smcConfig.showBullishFvg) {
                    smc.bullishFvgs.forEach { fvg ->
                        val topY = priceToY(fvg.topPrice).coerceIn(0f, mainHeight)
                        val botY = priceToY(fvg.bottomPrice).coerceIn(0f, mainHeight)
                        val x1 = indexToX(fvg.startIndex).coerceIn(0f, chartWidth)
                        if (botY > topY) {
                            drawRect(
                                color = tc.turquoise.copy(alpha = 0.16f),
                                topLeft = Offset(x1, topY),
                                size = Size(chartWidth - x1, max(2f, botY - topY))
                            )
                            drawLine(
                                color = tc.turquoise.copy(alpha = 0.55f),
                                start = Offset(x1, topY),
                                end = Offset(chartWidth, topY),
                                strokeWidth = 1f
                            )
                            drawPillTag(
                                textMeasurer,
                                "Bull FVG",
                                x = max(x1 + 4.dp.toPx(), chartWidth - 62.dp.toPx()),
                                y = topY + 2.dp.toPx(),
                                bgColor = tc.turquoise.copy(alpha = 0.25f),
                                textColor = tc.turquoise
                            )
                        }
                    }
                }
                if (smcConfig.showBearishFvg) {
                    smc.bearishFvgs.forEach { fvg ->
                        val topY = priceToY(fvg.topPrice).coerceIn(0f, mainHeight)
                        val botY = priceToY(fvg.bottomPrice).coerceIn(0f, mainHeight)
                        val x1 = indexToX(fvg.startIndex).coerceIn(0f, chartWidth)
                        if (botY > topY) {
                            drawRect(
                                color = tc.bearRed.copy(alpha = 0.15f),
                                topLeft = Offset(x1, topY),
                                size = Size(chartWidth - x1, max(2f, botY - topY))
                            )
                            drawLine(
                                color = tc.bearRed.copy(alpha = 0.55f),
                                start = Offset(x1, botY),
                                end = Offset(chartWidth, botY),
                                strokeWidth = 1f
                            )
                            drawPillTag(
                                textMeasurer,
                                "Bear FVG",
                                x = max(x1 + 4.dp.toPx(), chartWidth - 64.dp.toPx()),
                                y = topY + 2.dp.toPx(),
                                bgColor = tc.bearRed.copy(alpha = 0.25f),
                                textColor = tc.bearRed
                            )
                        }
                    }
                }
            }

            // 4. Order Blocks
            if (smc != null && smcConfig.showOrderBlocks) {
                smc.orderBlocks.forEach { ob ->
                    val topY = priceToY(ob.topPrice).coerceIn(0f, mainHeight)
                    val botY = priceToY(ob.bottomPrice).coerceIn(0f, mainHeight)
                    val x1 = indexToX(ob.startIndex).coerceIn(0f, chartWidth)
                    val color = if (ob.isBullish) tc.bullGreen else tc.bearRed
                    if (botY > topY) {
                        drawRect(
                            color = color.copy(alpha = 0.14f),
                            topLeft = Offset(x1, topY),
                            size = Size(chartWidth - x1, max(3f, botY - topY))
                        )
                        drawRect(
                            color = color.copy(alpha = 0.45f),
                            topLeft = Offset(x1, topY),
                            size = Size(chartWidth - x1, max(3f, botY - topY)),
                            style = Stroke(width = 1f)
                        )
                        drawPillTag(
                            textMeasurer,
                            ob.label,
                            x = x1 + 4.dp.toPx(),
                            y = topY + 2.dp.toPx(),
                            bgColor = color.copy(alpha = 0.28f),
                            textColor = color
                        )
                    }
                }
            }

            // 5. Volume Histogram (bottom of main pane)
            if (indicatorConfig.volumeHistogram) {
                val maxVol = visibleSlice.maxOfOrNull { it.volume }?.takeIf { it > 0.0 } ?: 1.0
                val volMaxHeight = mainHeight * 0.16f
                for (i in startIdx..endIdx) {
                    val c = displayCandles[i]
                    val x = indexToX(i)
                    val h = ((c.volume / maxVol).toFloat() * volMaxHeight).coerceAtLeast(2f)
                    val barColor = if (c.isBullish) tc.bullGreen.copy(alpha = 0.22f) else tc.bearRed.copy(alpha = 0.22f)
                    val barW = max(2f, candleSlotWidth * 0.62f)
                    drawRect(
                        color = barColor,
                        topLeft = Offset(x - barW / 2f, mainHeight - h),
                        size = Size(barW, h)
                    )
                }
            }

            // 6. Technical Indicators (EMA 20, EMA 50, SMA 200, Bollinger Bands)
            if (smc != null) {
                if (indicatorConfig.bollingerBands) {
                    drawSeriesLine(smc.bollinger.map { it?.upper }, startIdx, endIdx, tc.blue.copy(alpha = 0.65f), ::indexToX, ::priceToY)
                    drawSeriesLine(smc.bollinger.map { it?.lower }, startIdx, endIdx, tc.blue.copy(alpha = 0.65f), ::indexToX, ::priceToY)
                }
                if (indicatorConfig.ema20) {
                    drawSeriesLine(smc.ema20, startIdx, endIdx, tc.cyan, ::indexToX, ::priceToY)
                }
                if (indicatorConfig.ema50) {
                    drawSeriesLine(smc.ema50, startIdx, endIdx, tc.amber, ::indexToX, ::priceToY)
                }
                if (indicatorConfig.sma200) {
                    drawSeriesLine(smc.sma200, startIdx, endIdx, tc.violet, ::indexToX, ::priceToY)
                }
            }

            // 7. Candlesticks (Green Bullish / Red Bearish)
            val bodyWidth = max(2f, candleSlotWidth * 0.64f)
            val wickWidth = max(1.2f, bodyWidth * 0.16f)
            for (i in startIdx..endIdx) {
                val c = displayCandles[i]
                val cx = indexToX(i)
                val color = if (c.isBullish) tc.bullGreen else tc.bearRed
                val yHigh = priceToY(c.high)
                val yLow = priceToY(c.low)
                val yOpen = priceToY(c.open)
                val yClose = priceToY(c.close)
                val topBody = min(yOpen, yClose)
                val botBody = max(yOpen, yClose)
                val bodyHeight = max(1.5f, botBody - topBody)

                // Wick
                drawLine(
                    color = color,
                    start = Offset(cx, yHigh),
                    end = Offset(cx, yLow),
                    strokeWidth = wickWidth
                )

                // Body
                if (chartSettings.candleStyle == CandleStyle.HOLLOW && c.isBullish) {
                    drawRect(
                        color = tc.bgDeep,
                        topLeft = Offset(cx - bodyWidth / 2f, topBody),
                        size = Size(bodyWidth, bodyHeight)
                    )
                    drawRect(
                        color = color,
                        topLeft = Offset(cx - bodyWidth / 2f, topBody),
                        size = Size(bodyWidth, bodyHeight),
                        style = Stroke(width = 1.4.dp.toPx())
                    )
                } else {
                    drawRect(
                        color = color,
                        topLeft = Offset(cx - bodyWidth / 2f, topBody),
                        size = Size(bodyWidth, bodyHeight)
                    )
                }
            }

            // 8. Support & Resistance Levels
            if (smc != null && smcConfig.showSupportResistance) {
                smc.supportResistance.forEach { sr ->
                    val y = priceToY(sr.price)
                    if (y in 8f..(mainHeight - 8f)) {
                        val color = if (sr.isResistance) tc.bearRed.copy(alpha = 0.7f) else tc.blue.copy(alpha = 0.75f)
                        drawLine(
                            color = color,
                            start = Offset(0f, y),
                            end = Offset(chartWidth, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                        )
                        drawPillTag(
                            textMeasurer,
                            if (sr.isResistance) "RES" else "SUP",
                            x = 6.dp.toPx(),
                            y = y - 16.dp.toPx(),
                            bgColor = color.copy(alpha = 0.25f),
                            textColor = color
                        )
                    }
                }
            }

            // 9. Buyside & Sellside Liquidity
            if (smc != null) {
                if (smcConfig.showBuysideLiquidity) {
                    smc.buysideLiquidity.forEach { liq ->
                        val y = priceToY(liq.price)
                        val x1 = indexToX(liq.index).coerceIn(0f, chartWidth)
                        if (y in 6f..(mainHeight - 6f)) {
                            drawLine(
                                color = tc.cyan,
                                start = Offset(x1, y),
                                end = Offset(chartWidth, y),
                                strokeWidth = 1.2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))
                            )
                            drawPillTag(
                                textMeasurer,
                                liq.label,
                                x = chartWidth - 36.dp.toPx(),
                                y = y - 16.dp.toPx(),
                                bgColor = tc.cyan.copy(alpha = 0.22f),
                                textColor = tc.cyan
                            )
                        }
                    }
                }
                if (smcConfig.showSellsideLiquidity) {
                    smc.sellsideLiquidity.forEach { liq ->
                        val y = priceToY(liq.price)
                        val x1 = indexToX(liq.index).coerceIn(0f, chartWidth)
                        if (y in 6f..(mainHeight - 6f)) {
                            drawLine(
                                color = tc.amber,
                                start = Offset(x1, y),
                                end = Offset(chartWidth, y),
                                strokeWidth = 1.2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))
                            )
                            drawPillTag(
                                textMeasurer,
                                liq.label,
                                x = chartWidth - 36.dp.toPx(),
                                y = y + 3.dp.toPx(),
                                bgColor = tc.amber.copy(alpha = 0.22f),
                                textColor = tc.amber
                            )
                        }
                    }
                }
            }

            // 10. BOS & CHoCH Horizontal Structure Breaks
            if (smc != null) {
                smc.structureBreaks.forEach { sb ->
                    val shouldShow = (sb.type == "BOS" && smcConfig.showBos) ||
                        (sb.type == "CHoCH" && smcConfig.showChoch)
                    if (shouldShow) {
                        val y = priceToY(sb.price)
                        if (y in 8f..(mainHeight - 8f)) {
                            val x1 = indexToX(sb.startIndex).coerceIn(0f, chartWidth)
                            val x2 = indexToX(sb.breakIndex).coerceIn(0f, chartWidth)
                            val lineColor = when {
                                sb.type == "CHoCH" -> tc.amber
                                sb.bias == StructureBias.BULLISH -> tc.bullGreen
                                else -> tc.bearRed
                            }
                            drawLine(
                                color = lineColor,
                                start = Offset(x1, y),
                                end = Offset(x2, y),
                                strokeWidth = 1.5.dp.toPx()
                            )
                            val midX = ((x1 + x2) / 2f - 18.dp.toPx()).coerceIn(4f, max(4f, chartWidth - 46.dp.toPx()))
                            drawPillTag(
                                textMeasurer,
                                sb.type,
                                x = midX,
                                y = if (sb.bias == StructureBias.BULLISH) y - 16.dp.toPx() else y + 3.dp.toPx(),
                                bgColor = lineColor.copy(alpha = 0.26f),
                                textColor = lineColor
                            )
                        }
                    }
                }
            }

            // 11. Entry, Stop Loss, and Take Profit Trade Setup
            if (smc != null && smcConfig.showTradeSetup && smc.tradeSetup != null) {
                val setup = smc.tradeSetup
                val xStart = indexToX(setup.startIndex).coerceIn(0f, chartWidth * 0.7f)
                val yEntry = priceToY(setup.entryPrice).coerceIn(0f, mainHeight)
                val ySl = priceToY(setup.stopLoss).coerceIn(0f, mainHeight)
                val yTp1 = priceToY(setup.takeProfit1).coerceIn(0f, mainHeight)

                // Shaded Reward & Risk Boxes
                drawRect(
                    color = tc.bullGreen.copy(alpha = 0.10f),
                    topLeft = Offset(xStart, min(yEntry, yTp1)),
                    size = Size(chartWidth - xStart, abs(yEntry - yTp1))
                )
                drawRect(
                    color = tc.bearRed.copy(alpha = 0.10f),
                    topLeft = Offset(xStart, min(yEntry, ySl)),
                    size = Size(chartWidth - xStart, abs(ySl - yEntry))
                )

                // Lines & Labels
                drawLine(tc.cyan, Offset(xStart, yEntry), Offset(chartWidth, yEntry), strokeWidth = 1.5.dp.toPx())
                drawLine(tc.bearRed, Offset(xStart, ySl), Offset(chartWidth, ySl), strokeWidth = 1.5.dp.toPx())
                drawLine(tc.bullGreen, Offset(xStart, yTp1), Offset(chartWidth, yTp1), strokeWidth = 1.5.dp.toPx())

                drawPillTag(textMeasurer, "ENTRY", xStart + 4.dp.toPx(), yEntry - 8.dp.toPx(), tc.cyan.copy(alpha = 0.9f), tc.bgDeep)
                drawPillTag(textMeasurer, "SL", xStart + 4.dp.toPx(), ySl - 8.dp.toPx(), tc.bearRed.copy(alpha = 0.9f), Color.White)
                drawPillTag(
                    textMeasurer,
                    "TP1 • 1:${"%.1f".format(setup.riskRewardRatio)}",
                    xStart + 4.dp.toPx(),
                    yTp1 - 8.dp.toPx(),
                    tc.bullGreen.copy(alpha = 0.92f),
                    tc.bgDeep
                )
            }

            // 12. User Custom Drawings
            drawings.forEach { d ->
                val x1 = indexToX(d.startIndex)
                val y1 = priceToY(d.startPrice)
                val x2 = indexToX(d.endIndex)
                val y2 = priceToY(d.endPrice)
                when (d.tool) {
                    DrawingTool.TRENDLINE -> {
                        drawLine(tc.cyan, Offset(x1, y1), Offset(x2, y2), strokeWidth = 2.dp.toPx())
                        drawCircle(tc.cyan, radius = 3.5.dp.toPx(), center = Offset(x1, y1))
                        drawCircle(tc.cyan, radius = 3.5.dp.toPx(), center = Offset(x2, y2))
                    }
                    DrawingTool.HORIZONTAL_LINE -> {
                        drawLine(tc.cyan, Offset(0f, y1), Offset(chartWidth, y1), strokeWidth = 1.5.dp.toPx())
                        drawPillTag(
                            textMeasurer,
                            PriceFormatter.formatCompactPrice(d.startPrice, instrument.decimals),
                            x = chartWidth + 4.dp.toPx(),
                            y = y1 - 8.dp.toPx(),
                            bgColor = tc.blue,
                            textColor = Color.White
                        )
                    }
                    DrawingTool.RECTANGLE -> {
                        val left = min(x1, x2)
                        val top = min(y1, y2)
                        drawRect(
                            color = tc.cyan.copy(alpha = 0.14f),
                            topLeft = Offset(left, top),
                            size = Size(abs(x2 - x1).coerceAtLeast(10f), abs(y2 - y1).coerceAtLeast(10f))
                        )
                        drawRect(
                            color = tc.cyan,
                            topLeft = Offset(left, top),
                            size = Size(abs(x2 - x1).coerceAtLeast(10f), abs(y2 - y1).coerceAtLeast(10f)),
                            style = Stroke(width = 1.2.dp.toPx())
                        )
                    }
                    DrawingTool.FIBONACCI -> {
                        val fibLevels = listOf(0.0, 0.382, 0.5, 0.618, 0.786, 1.0)
                        val left = min(x1, x2)
                        val right = max(x1, x2).coerceAtLeast(left + 60.dp.toPx())
                        fibLevels.forEach { lvl ->
                            val price = d.startPrice + (d.endPrice - d.startPrice) * lvl
                            val y = priceToY(price)
                            drawLine(tc.amber.copy(alpha = 0.75f), Offset(left, y), Offset(right, y), strokeWidth = 1.dp.toPx())
                            drawPillTag(textMeasurer, "%.3f".format(lvl), left + 4.dp.toPx(), y - 8.dp.toPx(), tc.cardElevated, tc.amber)
                        }
                    }
                    DrawingTool.LONG_POSITION, DrawingTool.SHORT_POSITION -> {
                        val isLong = d.tool == DrawingTool.LONG_POSITION
                        val left = min(x1, x2)
                        val w = abs(x2 - x1).coerceAtLeast(50.dp.toPx())
                        val top = min(y1, y2)
                        val h = abs(y2 - y1).coerceAtLeast(24.dp.toPx())
                        val col = if (isLong) tc.bullGreen else tc.bearRed
                        drawRect(col.copy(alpha = 0.18f), Offset(left, top), Size(w, h))
                        drawLine(col, Offset(left, y1), Offset(left + w, y1), strokeWidth = 1.5.dp.toPx())
                        drawPillTag(textMeasurer, if (isLong) "LONG" else "SHORT", left + 4.dp.toPx(), y1 - 8.dp.toPx(), col, tc.bgDeep)
                    }
                    DrawingTool.NONE -> Unit
                }
            }

            // Pending first tap anchor indicator
            pendingAnchor?.let { anchor ->
                val ax = indexToX(anchor.index)
                val ay = priceToY(anchor.price)
                drawCircle(tc.cyan, radius = 5.dp.toPx(), center = Offset(ax, ay))
                drawCircle(tc.cyan.copy(alpha = 0.3f), radius = 10.dp.toPx(), center = Offset(ax, ay))
            }

            // 13. Current Live Price Line + Right-Axis Badge + Countdown
            val lastCandle = displayCandles.last()
            val curPriceY = priceToY(lastCandle.close).coerceIn(10f, max(10f, mainHeight - 10f))
            val priceBadgeColor = if (lastCandle.isBullish) tc.bullGreen else tc.bearRed
            drawLine(
                color = priceBadgeColor.copy(alpha = 0.85f),
                start = Offset(0f, curPriceY),
                end = Offset(chartWidth, curPriceY),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            )
            val badgeH = if (chartSettings.showCountdown) 28.dp.toPx() else 18.dp.toPx()
            drawRoundRect(
                color = priceBadgeColor,
                topLeft = Offset(chartWidth + 2.dp.toPx(), curPriceY - badgeH / 2f),
                size = Size(rightAxisWidthPx - 4.dp.toPx(), badgeH),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )
            drawText(
                textMeasurer = textMeasurer,
                text = PriceFormatter.formatCompactPrice(lastCandle.close, instrument.decimals),
                topLeft = Offset(chartWidth + 6.dp.toPx(), curPriceY - badgeH / 2f + 2.dp.toPx()),
                style = TextStyle(
                    fontFamily = JetBrainsMonoFont,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = tc.bgDeep
                )
            )
            if (chartSettings.showCountdown) {
                drawText(
                    textMeasurer = textMeasurer,
                    text = countdownText,
                    topLeft = Offset(chartWidth + 6.dp.toPx(), curPriceY - badgeH / 2f + 14.dp.toPx()),
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFont,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium,
                        color = tc.bgDeep.copy(alpha = 0.85f)
                    )
                )
            }

            // 14. Optional RSI(14) Sub-Pane
            if (indicatorConfig.rsiPane && smc != null && rsiHeight > 0f) {
                val rsiTop = mainHeight + 4.dp.toPx()
                val rsiBottom = size.height - bottomAxisHeightPx - 4.dp.toPx()
                val rH = max(1f, rsiBottom - rsiTop)
                drawLine(tc.border, Offset(0f, mainHeight), Offset(chartWidth, mainHeight), strokeWidth = 1.dp.toPx())
                val y70 = rsiTop + rH * 0.3f
                val y30 = rsiTop + rH * 0.7f
                drawLine(tc.bearRed.copy(alpha = 0.4f), Offset(0f, y70), Offset(chartWidth, y70), strokeWidth = 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                drawLine(tc.bullGreen.copy(alpha = 0.4f), Offset(0f, y30), Offset(chartWidth, y30), strokeWidth = 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))

                val rsiPath = Path()
                var started = false
                for (i in startIdx..endIdx) {
                    val v = smc.rsi14.getOrNull(i) ?: continue
                    val x = indexToX(i)
                    val y = rsiTop + rH * (1f - (v.toFloat() / 100f).coerceIn(0f, 1f))
                    if (!started) {
                        rsiPath.moveTo(x, y)
                        started = true
                    } else {
                        rsiPath.lineTo(x, y)
                    }
                }
                if (started) {
                    drawPath(rsiPath, color = tc.violet, style = Stroke(width = 1.5.dp.toPx()))
                }
                smc.latestRsi?.let { latest ->
                    drawPillTag(
                        textMeasurer,
                        "RSI ${"%.1f".format(latest)}",
                        x = 6.dp.toPx(),
                        y = rsiTop + 2.dp.toPx(),
                        bgColor = tc.cardElevated,
                        textColor = tc.violet
                    )
                }
            }

            // 15. Bottom Time Scale Labels
            val timeY = size.height - bottomAxisHeightPx + 5.dp.toPx()
            val labelEvery = max(1, (endIdx - startIdx) / 4)
            var idx = startIdx
            while (idx <= endIdx) {
                val x = indexToX(idx)
                if (x in 10f..max(10f, chartWidth - 36.dp.toPx())) {
                    val tStr = PriceFormatter.formatTimestamp(displayCandles[idx].timestampSec, timeframe)
                    drawText(
                        textMeasurer = textMeasurer,
                        text = tStr,
                        topLeft = Offset(x - 16.dp.toPx(), timeY),
                        style = labelStyle
                    )
                }
                idx += labelEvery
            }

            // 16. Interactive Crosshair
            crosshairOffset?.let { pos ->
                val snapIdx = xToIndex(pos.x)
                val snapX = indexToX(snapIdx).coerceIn(0f, chartWidth)
                val snapY = pos.y.coerceIn(0f, mainHeight)
                drawLine(
                    color = tc.cyan.copy(alpha = 0.65f),
                    start = Offset(snapX, 0f),
                    end = Offset(snapX, size.height - bottomAxisHeightPx),
                    strokeWidth = 1f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                )
                drawLine(
                    color = tc.cyan.copy(alpha = 0.65f),
                    start = Offset(0f, snapY),
                    end = Offset(chartWidth, snapY),
                    strokeWidth = 1f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                )
                val crossPrice = yToPrice(snapY)
                drawPillTag(
                    textMeasurer,
                    PriceFormatter.formatCompactPrice(crossPrice, instrument.decimals),
                    x = chartWidth + 2.dp.toPx(),
                    y = snapY - 8.dp.toPx(),
                    bgColor = tc.cyan,
                    textColor = tc.bgDeep
                )
            }
        }

        // Top-left OHLC HUD Overlay
        if (chartSettings.showOhlcHud && inspectedCandle != null) {
            val dec = instrument.decimals
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(tc.surface.copy(alpha = 0.80f))
                    .border(1.dp, tc.border.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val cColor = if (inspectedCandle.isBullish) tc.bullGreen else tc.bearRed
                Text("O ", style = MaterialTheme.typography.labelSmall, color = tc.textMuted)
                Text(PriceFormatter.formatCompactPrice(inspectedCandle.open, dec), style = MaterialTheme.typography.labelSmall, color = cColor)
                Spacer(Modifier.width(6.dp))
                Text("H ", style = MaterialTheme.typography.labelSmall, color = tc.textMuted)
                Text(PriceFormatter.formatCompactPrice(inspectedCandle.high, dec), style = MaterialTheme.typography.labelSmall, color = cColor)
                Spacer(Modifier.width(6.dp))
                Text("L ", style = MaterialTheme.typography.labelSmall, color = tc.textMuted)
                Text(PriceFormatter.formatCompactPrice(inspectedCandle.low, dec), style = MaterialTheme.typography.labelSmall, color = cColor)
                Spacer(Modifier.width(6.dp))
                Text("C ", style = MaterialTheme.typography.labelSmall, color = tc.textMuted)
                Text(PriceFormatter.formatCompactPrice(inspectedCandle.close, dec), style = MaterialTheme.typography.labelSmall, color = cColor)
            }
        }

        // Drawing instruction hint when placing points
        if (activeDrawingTool != DrawingTool.NONE) {
            val hintText = when {
                activeDrawingTool == DrawingTool.HORIZONTAL_LINE -> "Tap chart to place ${activeDrawingTool.label}"
                pendingAnchor == null -> "Tap chart for 1st point (${activeDrawingTool.label})"
                else -> "Tap chart for 2nd point (${activeDrawingTool.label})"
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 10.dp, bottom = 32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(tc.cyan.copy(alpha = 0.18f))
                    .border(1.dp, tc.cyan.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(hintText, style = MaterialTheme.typography.labelMedium, color = tc.cyan)
            }
        }
    }
}

private fun DrawScope.drawSeriesLine(
    series: List<Double?>,
    startIdx: Int,
    endIdx: Int,
    color: Color,
    indexToX: (Int) -> Float,
    priceToY: (Double) -> Float
) {
    val path = Path()
    var started = false
    for (i in startIdx..endIdx) {
        val v = series.getOrNull(i) ?: continue
        val x = indexToX(i)
        val y = priceToY(v)
        if (!started) {
            path.moveTo(x, y)
            started = true
        } else {
            path.lineTo(x, y)
        }
    }
    if (started) {
        drawPath(path = path, color = color, style = Stroke(width = 1.4.dp.toPx()))
    }
}

private fun DrawScope.drawPillTag(
    textMeasurer: TextMeasurer,
    text: String,
    x: Float,
    y: Float,
    bgColor: Color,
    textColor: Color
) {
    val style = TextStyle(
        fontFamily = JetBrainsMonoFont,
        fontSize = 9.sp,
        fontWeight = FontWeight.SemiBold,
        color = textColor
    )
    val measured = textMeasurer.measure(text, style = style)
    val padX = 4.dp.toPx()
    val padY = 2.dp.toPx()
    val w = measured.size.width + padX * 2
    val h = measured.size.height + padY * 2
    drawRoundRect(
        color = bgColor,
        topLeft = Offset(x, y),
        size = Size(w, h),
        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
    )
    drawText(
        textLayoutResult = measured,
        topLeft = Offset(x + padX, y + padY)
    )
}

private fun computeHeikinAshi(candles: List<Candle>): List<Candle> {
    if (candles.isEmpty()) return emptyList()
    val result = ArrayList<Candle>(candles.size)
    var prevOpen = (candles[0].open + candles[0].close) / 2.0
    var prevClose = (candles[0].open + candles[0].high + candles[0].low + candles[0].close) / 4.0
    result.add(candles[0].copy(open = prevOpen, close = prevClose))
    for (i in 1 until candles.size) {
        val c = candles[i]
        val haClose = (c.open + c.high + c.low + c.close) / 4.0
        val haOpen = (prevOpen + prevClose) / 2.0
        val haHigh = maxOf(c.high, haOpen, haClose)
        val haLow = minOf(c.low, haOpen, haClose)
        result.add(c.copy(open = haOpen, high = haHigh, low = haLow, close = haClose))
        prevOpen = haOpen
        prevClose = haClose
    }
    return result
}
