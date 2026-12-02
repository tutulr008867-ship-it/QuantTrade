package com.example

import com.example.data.remote.LiveTick
import com.example.data.remote.MarketDataService
import com.example.data.remote.MarketRepository
import com.example.domain.model.InstrumentCatalog
import com.example.domain.model.Timeframe
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarketPricingUnitTest {

    @Test
    fun `instruments configure real-time spot and cash market symbols`() {
        val xau = InstrumentCatalog.find("XAUUSD")
        assertEquals("XAU/USD", xau.swissquotePair)

        val eurusd = InstrumentCatalog.find("EURUSD")
        assertEquals("EUR/USD", eurusd.swissquotePair)

        val nas100 = InstrumentCatalog.find("NAS100")
        assertEquals("^NDX", nas100.cashYahooSymbol)
        assertEquals("NQ=F", nas100.yahooSymbol)
    }

    @Test
    fun `applyPriceTickToChart updates last candle close and recalculates change cleanly`() {
        val service = MarketDataService()
        val inst = InstrumentCatalog.find("XAUUSD")
        val demo = service.generateDemoChartData(inst, Timeframe.M15)

        val livePrice = 3285.40
        val updated = service.applyPriceTickToChart(
            current = demo,
            newPrice = livePrice,
            isLive = true,
            sourceLabel = "Swissquote Spot Live"
        )

        assertTrue(updated.isLive)
        assertEquals("Swissquote Spot Live", updated.sourceLabel)
        assertEquals(livePrice, updated.currentPrice, 1e-6)
        assertEquals(livePrice, updated.candles.last().close, 1e-6)
        assertEquals(livePrice - updated.previousClose, updated.change, 1e-6)
    }

    @Test
    fun `recordExternalQuoteTick ignores stale Demo metrics when transitioning to Live`() = runTest {
        val repo = MarketRepository()
        // First ensure demo quote exists via offline tick if needed, or record a live tick directly
        val tick = LiveTick(
            symbol = "BTCUSD",
            price = 98500.0,
            change = 1250.0,
            changePercent = 1.285,
            high24h = 99100.0,
            low24h = 96800.0,
            sourceLabel = "Kraken WS Live"
        )
        val quote = repo.recordExternalQuoteTick(tick)
        assertTrue(quote.isLive)
        assertEquals(98500.0, quote.price, 1e-6)
        assertEquals(1250.0, quote.change, 1e-6)
        assertEquals(1.285, quote.changePercent, 1e-6)
        assertEquals(99100.0, quote.high24h, 1e-6)
        assertEquals(96800.0, quote.low24h, 1e-6)
    }
}
