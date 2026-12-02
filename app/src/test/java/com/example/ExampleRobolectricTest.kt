package com.example

import android.content.Context
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.MarketDataService
import com.example.domain.model.ChartSettings
import com.example.domain.model.DrawingTool
import com.example.domain.model.IndicatorConfig
import com.example.domain.model.InstrumentCatalog
import com.example.domain.model.SmcConfig
import com.example.domain.model.Timeframe
import com.example.domain.smc.SmcAnalyzer
import com.example.ui.screens.CandlestickChartCanvas
import com.example.ui.theme.QuantTradeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("QuantTrade", appName)
  }

  @Test
  fun `candlestick canvas renders safely at zero tiny and full sizes`() {
    val instrument = InstrumentCatalog.coreInstruments.first()
    val chartData = MarketDataService().generateDemoChartData(instrument, Timeframe.M15)
    val smc = SmcAnalyzer.analyze(chartData.candles)

    composeTestRule.setContent {
      QuantTradeTheme {
        CandlestickChartCanvas(
          candles = chartData.candles,
          instrument = instrument,
          timeframe = Timeframe.M15,
          smc = smc,
          smcConfig = SmcConfig(showTradeSetup = true),
          indicatorConfig = IndicatorConfig(
            ema20 = true,
            ema50 = true,
            sma200 = true,
            bollingerBands = true,
            rsiPane = true,
            volumeHistogram = true
          ),
          chartSettings = ChartSettings(),
          drawings = emptyList(),
          activeDrawingTool = DrawingTool.NONE,
          pendingAnchor = null,
          countdownText = "04:12",
          onPointTapped = { _, _ -> },
          modifier = Modifier.size(0.dp)
        )
        CandlestickChartCanvas(
          candles = chartData.candles,
          instrument = instrument,
          timeframe = Timeframe.M15,
          smc = smc,
          smcConfig = SmcConfig(showTradeSetup = true),
          indicatorConfig = IndicatorConfig(rsiPane = true),
          chartSettings = ChartSettings(),
          drawings = emptyList(),
          activeDrawingTool = DrawingTool.NONE,
          pendingAnchor = null,
          countdownText = "04:12",
          onPointTapped = { _, _ -> },
          modifier = Modifier.size(20.dp)
        )
        CandlestickChartCanvas(
          candles = chartData.candles,
          instrument = instrument,
          timeframe = Timeframe.M15,
          smc = smc,
          smcConfig = SmcConfig(showTradeSetup = true),
          indicatorConfig = IndicatorConfig(
            ema20 = true,
            ema50 = true,
            sma200 = true,
            bollingerBands = true,
            rsiPane = true,
            volumeHistogram = true
          ),
          chartSettings = ChartSettings(),
          drawings = emptyList(),
          activeDrawingTool = DrawingTool.NONE,
          pendingAnchor = null,
          countdownText = "04:12",
          onPointTapped = { _, _ -> },
          modifier = Modifier.size(400.dp, 600.dp)
        )
      }
    }
    composeTestRule.waitForIdle()
  }
}
