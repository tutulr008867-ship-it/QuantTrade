package com.example.domain.model

enum class InstrumentCategory(val label: String) {
    ALL("All"),
    METALS("Metals"),
    FOREX("Forex"),
    CRYPTO("Crypto"),
    INDICES("Indices")
}

data class Instrument(
    val symbol: String,
    val name: String,
    val category: InstrumentCategory,
    val yahooSymbol: String,
    val decimals: Int,
    val pipSize: Double,
    val referencePrice: Double,
    val swissquotePair: String? = null,
    val cashYahooSymbol: String? = null
)

object InstrumentCatalog {
    val coreInstruments: List<Instrument> = listOf(
        Instrument("XAUUSD", "Gold / US Dollar", InstrumentCategory.METALS, "GC=F", 2, 0.10, 2648.50, swissquotePair = "XAU/USD"),
        Instrument("EURUSD", "Euro / US Dollar", InstrumentCategory.FOREX, "EURUSD=X", 5, 0.0001, 1.05420, swissquotePair = "EUR/USD"),
        Instrument("GBPUSD", "British Pound / US Dollar", InstrumentCategory.FOREX, "GBPUSD=X", 5, 0.0001, 1.26840, swissquotePair = "GBP/USD"),
        Instrument("USDJPY", "US Dollar / Japanese Yen", InstrumentCategory.FOREX, "USDJPY=X", 3, 0.01, 151.420, swissquotePair = "USD/JPY"),
        Instrument("BTCUSD", "Bitcoin / US Dollar", InstrumentCategory.CRYPTO, "BTC-USD", 2, 1.0, 96420.00),
        Instrument("NAS100", "Nasdaq 100 Index", InstrumentCategory.INDICES, "NQ=F", 2, 0.25, 21145.50, cashYahooSymbol = "^NDX"),
        Instrument("US30", "Dow Jones 30 Index", InstrumentCategory.INDICES, "YM=F", 2, 1.0, 44780.00, cashYahooSymbol = "^DJI")
    )

    val extraInstruments: List<Instrument> = listOf(
        Instrument("ETHUSD", "Ethereum / US Dollar", InstrumentCategory.CRYPTO, "ETH-USD", 2, 0.10, 3620.40),
        Instrument("SPX500", "S&P 500 Index", InstrumentCategory.INDICES, "ES=F", 2, 0.25, 6042.25, cashYahooSymbol = "^GSPC"),
        Instrument("AUDUSD", "Australian Dollar / USD", InstrumentCategory.FOREX, "AUDUSD=X", 5, 0.0001, 0.64810, swissquotePair = "AUD/USD"),
        Instrument("USDCHF", "US Dollar / Swiss Franc", InstrumentCategory.FOREX, "USDCHF=X", 5, 0.0001, 0.88450, swissquotePair = "USD/CHF"),
        Instrument("SOLUSD", "Solana / US Dollar", InstrumentCategory.CRYPTO, "SOL-USD", 2, 0.01, 228.60)
    )

    val allInstruments: List<Instrument> = coreInstruments + extraInstruments

    fun find(symbol: String): Instrument =
        allInstruments.firstOrNull { it.symbol.equals(symbol, ignoreCase = true) }
            ?: coreInstruments.first()
}

enum class Timeframe(
    val label: String,
    val yahooInterval: String,
    val yahooRange: String,
    val seconds: Long
) {
    M1("1m", "1m", "1d", 60L),
    M5("5m", "5m", "5d", 300L),
    M15("15m", "15m", "5d", 900L),
    M30("30m", "30m", "1mo", 1800L),
    H1("1H", "60m", "1mo", 3600L),
    H4("4H", "60m", "3mo", 14400L),
    D1("1D", "1d", "1y", 86400L),
    W1("1W", "1wk", "5y", 604800L)
}

data class Candle(
    val timestampSec: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double = 0.0
) {
    val isBullish: Boolean get() = close >= open
}

data class MarketQuote(
    val symbol: String,
    val price: Double,
    val change: Double,
    val changePercent: Double,
    val high24h: Double,
    val low24h: Double,
    val isLive: Boolean,
    val sourceLabel: String,
    val sparkline: List<Double> = emptyList(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class MarketChartData(
    val instrument: Instrument,
    val timeframe: Timeframe,
    val candles: List<Candle>,
    val currentPrice: Double,
    val previousClose: Double,
    val change: Double,
    val changePercent: Double,
    val isLive: Boolean,
    val sourceLabel: String,
    val lastUpdatedMillis: Long = System.currentTimeMillis()
)

data class SmcConfig(
    val showBos: Boolean = true,
    val showChoch: Boolean = true,
    val showFvg: Boolean = true,
    val showBullishFvg: Boolean = true,
    val showBearishFvg: Boolean = true,
    val showBuysideLiquidity: Boolean = true,
    val showSellsideLiquidity: Boolean = true,
    val showOrderBlocks: Boolean = true,
    val showSupportResistance: Boolean = true,
    val showPremiumDiscount: Boolean = true,
    val showTradeSetup: Boolean = true
)

data class IndicatorConfig(
    val ema20: Boolean = true,
    val ema50: Boolean = false,
    val sma200: Boolean = false,
    val bollingerBands: Boolean = false,
    val rsiPane: Boolean = false,
    val volumeHistogram: Boolean = true
)

enum class CandleStyle(val label: String) {
    SOLID("Candles"),
    HOLLOW("Hollow"),
    HEIKIN_ASHI("Heikin-Ashi")
}

data class ChartSettings(
    val candleStyle: CandleStyle = CandleStyle.SOLID,
    val showGridlines: Boolean = true,
    val showCountdown: Boolean = true,
    val autoFitPriceScale: Boolean = true,
    val showOhlcHud: Boolean = true
)

enum class DrawingTool(val label: String) {
    NONE("Cursor"),
    TRENDLINE("Trendline"),
    HORIZONTAL_LINE("H-Line"),
    FIBONACCI("Fib 0-1"),
    RECTANGLE("Zone Box"),
    LONG_POSITION("Long Setup"),
    SHORT_POSITION("Short Setup")
}

data class ChartDrawing(
    val id: String,
    val symbol: String,
    val timeframe: Timeframe,
    val tool: DrawingTool,
    val startIndex: Int,
    val startPrice: Double,
    val endIndex: Int,
    val endPrice: Double
)

enum class ThemeVariant(val label: String) {
    OBSIDIAN_NAVY("Obsidian Navy"),
    MIDNIGHT_OLED("Midnight OLED"),
    SLATE_TERMINAL("Slate Terminal")
}

enum class QuantModelOption(
    val id: String,
    val displayName: String,
    val subtitle: String
) {
    QUANT_PRO("gemini-4-argon", "Quant Pro", "Deep SMC & multi-level structure"),
    QUANT_FLASH("gemini-3.8-flash", "Quant Flash", "Fast technical & price action"),
    QUANT_LITE("gemini-3.5-flash-lite", "Quant Lite", "Rapid quick-scan commentary")
}
