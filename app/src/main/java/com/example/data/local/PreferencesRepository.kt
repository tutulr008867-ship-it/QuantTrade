package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.CandleStyle
import com.example.domain.model.ChartSettings
import com.example.domain.model.IndicatorConfig
import com.example.domain.model.QuantModelOption
import com.example.domain.model.SmcConfig
import com.example.domain.model.ThemeVariant
import com.example.domain.model.Timeframe
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "quant_trade_prefs")

data class UserPreferencesState(
    val profileName: String = "Jacob",
    val profileEmail: String = "jacob@quanttrade.desk",
    val subscriptionTier: String = "Quant Pro Terminal",
    val accountCurrency: String = "USD",
    val refreshIntervalSec: Int = 1,
    val hapticsEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val alertSoundEnabled: Boolean = true,
    val themeVariant: ThemeVariant = ThemeVariant.OBSIDIAN_NAVY,
    val defaultTimeframe: Timeframe = Timeframe.M15,
    val defaultModel: QuantModelOption = QuantModelOption.QUANT_PRO,
    val showEducationalDisclaimer: Boolean = true,
    val autoPlotAiSetup: Boolean = true,
    val chartSettings: ChartSettings = ChartSettings(),
    val smcConfig: SmcConfig = SmcConfig(),
    val indicatorConfig: IndicatorConfig = IndicatorConfig()
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val PROFILE_NAME = stringPreferencesKey("profile_name")
        val PROFILE_EMAIL = stringPreferencesKey("profile_email")
        val ACCOUNT_CURRENCY = stringPreferencesKey("account_currency")
        val REFRESH_INTERVAL = intPreferencesKey("refresh_interval")
        val HAPTICS = booleanPreferencesKey("haptics_enabled")
        val NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
        val ALERT_SOUND = booleanPreferencesKey("alert_sound_enabled")
        val THEME_VARIANT = stringPreferencesKey("theme_variant")
        val DEFAULT_TIMEFRAME = stringPreferencesKey("default_timeframe")
        val DEFAULT_MODEL = stringPreferencesKey("default_model")
        val SHOW_DISCLAIMER = booleanPreferencesKey("show_disclaimer")
        val AUTO_PLOT_AI = booleanPreferencesKey("auto_plot_ai")
        val CANDLE_STYLE = stringPreferencesKey("candle_style")
        val SHOW_GRIDLINES = booleanPreferencesKey("show_gridlines")
        val SHOW_COUNTDOWN = booleanPreferencesKey("show_countdown")
        val AUTO_FIT = booleanPreferencesKey("auto_fit_price")
        val SHOW_OHLC_HUD = booleanPreferencesKey("show_ohlc_hud")
        val SMC_BOS = booleanPreferencesKey("smc_bos")
        val SMC_CHOCH = booleanPreferencesKey("smc_choch")
        val SMC_FVG = booleanPreferencesKey("smc_fvg")
        val SMC_BULL_FVG = booleanPreferencesKey("smc_bull_fvg")
        val SMC_BEAR_FVG = booleanPreferencesKey("smc_bear_fvg")
        val SMC_BSL = booleanPreferencesKey("smc_bsl")
        val SMC_SSL = booleanPreferencesKey("smc_ssl")
        val SMC_OB = booleanPreferencesKey("smc_ob")
        val SMC_SR = booleanPreferencesKey("smc_sr")
        val SMC_PD = booleanPreferencesKey("smc_pd")
        val SMC_SETUP = booleanPreferencesKey("smc_setup")
        val IND_EMA20 = booleanPreferencesKey("ind_ema20")
        val IND_EMA50 = booleanPreferencesKey("ind_ema50")
        val IND_SMA200 = booleanPreferencesKey("ind_sma200")
        val IND_BB = booleanPreferencesKey("ind_bb")
        val IND_RSI = booleanPreferencesKey("ind_rsi")
        val IND_VOL = booleanPreferencesKey("ind_vol")
    }

    val preferencesFlow: Flow<UserPreferencesState> = context.dataStore.data.map { prefs ->
        UserPreferencesState(
            profileName = prefs[Keys.PROFILE_NAME] ?: "Jacob",
            profileEmail = prefs[Keys.PROFILE_EMAIL] ?: "jacob@quanttrade.desk",
            accountCurrency = prefs[Keys.ACCOUNT_CURRENCY] ?: "USD",
            refreshIntervalSec = prefs[Keys.REFRESH_INTERVAL] ?: 1,
            hapticsEnabled = prefs[Keys.HAPTICS] ?: true,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS] ?: true,
            alertSoundEnabled = prefs[Keys.ALERT_SOUND] ?: true,
            themeVariant = ThemeVariant.entries.firstOrNull { it.name == prefs[Keys.THEME_VARIANT] }
                ?: ThemeVariant.OBSIDIAN_NAVY,
            defaultTimeframe = Timeframe.entries.firstOrNull { it.name == prefs[Keys.DEFAULT_TIMEFRAME] }
                ?: Timeframe.M15,
            defaultModel = QuantModelOption.entries.firstOrNull { it.name == prefs[Keys.DEFAULT_MODEL] }
                ?: QuantModelOption.QUANT_PRO,
            showEducationalDisclaimer = prefs[Keys.SHOW_DISCLAIMER] ?: true,
            autoPlotAiSetup = prefs[Keys.AUTO_PLOT_AI] ?: true,
            chartSettings = ChartSettings(
                candleStyle = CandleStyle.entries.firstOrNull { it.name == prefs[Keys.CANDLE_STYLE] }
                    ?: CandleStyle.SOLID,
                showGridlines = prefs[Keys.SHOW_GRIDLINES] ?: true,
                showCountdown = prefs[Keys.SHOW_COUNTDOWN] ?: true,
                autoFitPriceScale = prefs[Keys.AUTO_FIT] ?: true,
                showOhlcHud = prefs[Keys.SHOW_OHLC_HUD] ?: true
            ),
            smcConfig = SmcConfig(
                showBos = prefs[Keys.SMC_BOS] ?: true,
                showChoch = prefs[Keys.SMC_CHOCH] ?: true,
                showFvg = prefs[Keys.SMC_FVG] ?: true,
                showBullishFvg = prefs[Keys.SMC_BULL_FVG] ?: true,
                showBearishFvg = prefs[Keys.SMC_BEAR_FVG] ?: true,
                showBuysideLiquidity = prefs[Keys.SMC_BSL] ?: true,
                showSellsideLiquidity = prefs[Keys.SMC_SSL] ?: true,
                showOrderBlocks = prefs[Keys.SMC_OB] ?: true,
                showSupportResistance = prefs[Keys.SMC_SR] ?: true,
                showPremiumDiscount = prefs[Keys.SMC_PD] ?: true,
                showTradeSetup = prefs[Keys.SMC_SETUP] ?: true
            ),
            indicatorConfig = IndicatorConfig(
                ema20 = prefs[Keys.IND_EMA20] ?: true,
                ema50 = prefs[Keys.IND_EMA50] ?: false,
                sma200 = prefs[Keys.IND_SMA200] ?: false,
                bollingerBands = prefs[Keys.IND_BB] ?: false,
                rsiPane = prefs[Keys.IND_RSI] ?: false,
                volumeHistogram = prefs[Keys.IND_VOL] ?: true
            )
        )
    }

    suspend fun updateProfile(name: String, email: String) {
        context.dataStore.edit {
            it[Keys.PROFILE_NAME] = name.trim().ifBlank { "Jacob" }
            it[Keys.PROFILE_EMAIL] = email.trim().ifBlank { "jacob@quanttrade.desk" }
        }
    }

    suspend fun updateGeneral(currency: String, refreshSec: Int, haptics: Boolean) {
        context.dataStore.edit {
            it[Keys.ACCOUNT_CURRENCY] = currency
            it[Keys.REFRESH_INTERVAL] = refreshSec
            it[Keys.HAPTICS] = haptics
        }
    }

    suspend fun updateNotifications(enabled: Boolean, sound: Boolean) {
        context.dataStore.edit {
            it[Keys.NOTIFICATIONS] = enabled
            it[Keys.ALERT_SOUND] = sound
        }
    }

    suspend fun updateTheme(variant: ThemeVariant) {
        context.dataStore.edit { it[Keys.THEME_VARIANT] = variant.name }
    }

    suspend fun updateDefaultTimeframe(timeframe: Timeframe) {
        context.dataStore.edit { it[Keys.DEFAULT_TIMEFRAME] = timeframe.name }
    }

    suspend fun updateAiPrefs(model: QuantModelOption, showDisclaimer: Boolean, autoPlot: Boolean) {
        context.dataStore.edit {
            it[Keys.DEFAULT_MODEL] = model.name
            it[Keys.SHOW_DISCLAIMER] = showDisclaimer
            it[Keys.AUTO_PLOT_AI] = autoPlot
        }
    }

    suspend fun updateChartSettings(settings: ChartSettings) {
        context.dataStore.edit {
            it[Keys.CANDLE_STYLE] = settings.candleStyle.name
            it[Keys.SHOW_GRIDLINES] = settings.showGridlines
            it[Keys.SHOW_COUNTDOWN] = settings.showCountdown
            it[Keys.AUTO_FIT] = settings.autoFitPriceScale
            it[Keys.SHOW_OHLC_HUD] = settings.showOhlcHud
        }
    }

    suspend fun updateSmcConfig(config: SmcConfig) {
        context.dataStore.edit {
            it[Keys.SMC_BOS] = config.showBos
            it[Keys.SMC_CHOCH] = config.showChoch
            it[Keys.SMC_FVG] = config.showFvg
            it[Keys.SMC_BULL_FVG] = config.showBullishFvg
            it[Keys.SMC_BEAR_FVG] = config.showBearishFvg
            it[Keys.SMC_BSL] = config.showBuysideLiquidity
            it[Keys.SMC_SSL] = config.showSellsideLiquidity
            it[Keys.SMC_OB] = config.showOrderBlocks
            it[Keys.SMC_SR] = config.showSupportResistance
            it[Keys.SMC_PD] = config.showPremiumDiscount
            it[Keys.SMC_SETUP] = config.showTradeSetup
        }
    }

    suspend fun updateIndicatorConfig(config: IndicatorConfig) {
        context.dataStore.edit {
            it[Keys.IND_EMA20] = config.ema20
            it[Keys.IND_EMA50] = config.ema50
            it[Keys.IND_SMA200] = config.sma200
            it[Keys.IND_BB] = config.bollingerBands
            it[Keys.IND_RSI] = config.rsiPane
            it[Keys.IND_VOL] = config.volumeHistogram
        }
    }
}
