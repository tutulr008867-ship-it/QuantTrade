package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.domain.model.ThemeVariant

data class TradingColors(
    val bgDeep: Color,
    val surface: Color,
    val card: Color,
    val cardElevated: Color,
    val border: Color,
    val cyan: Color,
    val turquoise: Color,
    val blue: Color,
    val bullGreen: Color,
    val bearRed: Color,
    val amber: Color,
    val violet: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color
)

val LocalTradingColors = staticCompositionLocalOf {
    TradingColors(
        bgDeep = NavyBgObsidian,
        surface = NavySurfaceObsidian,
        card = NavyCardObsidian,
        cardElevated = NavyCardElevated,
        border = NavyBorder,
        cyan = CyanAccent,
        turquoise = TurquoiseAccent,
        blue = ElectricBlue,
        bullGreen = BullGreen,
        bearRed = BearRed,
        amber = AmberGold,
        violet = VioletZone,
        textPrimary = TextPrimary,
        textSecondary = TextSecondary,
        textMuted = TextMuted
    )
}

private val QuantShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp)
)

@Composable
fun QuantTradeTheme(
    variant: ThemeVariant = ThemeVariant.OBSIDIAN_NAVY,
    content: @Composable () -> Unit
) {
    val tradingColors = when (variant) {
        ThemeVariant.OBSIDIAN_NAVY -> TradingColors(
            bgDeep = NavyBgObsidian,
            surface = NavySurfaceObsidian,
            card = NavyCardObsidian,
            cardElevated = NavyCardElevated,
            border = NavyBorder,
            cyan = CyanAccent,
            turquoise = TurquoiseAccent,
            blue = ElectricBlue,
            bullGreen = BullGreen,
            bearRed = BearRed,
            amber = AmberGold,
            violet = VioletZone,
            textPrimary = TextPrimary,
            textSecondary = TextSecondary,
            textMuted = TextMuted
        )
        ThemeVariant.MIDNIGHT_OLED -> TradingColors(
            bgDeep = OledBg,
            surface = OledSurface,
            card = OledCard,
            cardElevated = NavyCardObsidian,
            border = Color(0xFF172136),
            cyan = CyanAccent,
            turquoise = TurquoiseAccent,
            blue = ElectricBlue,
            bullGreen = BullGreen,
            bearRed = BearRed,
            amber = AmberGold,
            violet = VioletZone,
            textPrimary = TextPrimary,
            textSecondary = TextSecondary,
            textMuted = TextMuted
        )
        ThemeVariant.SLATE_TERMINAL -> TradingColors(
            bgDeep = SlateBg,
            surface = SlateSurface,
            card = SlateCard,
            cardElevated = Color(0xFF202D47),
            border = Color(0xFF273756),
            cyan = CyanAccent,
            turquoise = TurquoiseAccent,
            blue = ElectricBlue,
            bullGreen = BullGreen,
            bearRed = BearRed,
            amber = AmberGold,
            violet = VioletZone,
            textPrimary = TextPrimary,
            textSecondary = TextSecondary,
            textMuted = TextMuted
        )
    }

    val colorScheme = darkColorScheme(
        primary = tradingColors.cyan,
        onPrimary = tradingColors.bgDeep,
        secondary = tradingColors.turquoise,
        onSecondary = tradingColors.bgDeep,
        tertiary = tradingColors.blue,
        background = tradingColors.bgDeep,
        onBackground = tradingColors.textPrimary,
        surface = tradingColors.surface,
        onSurface = tradingColors.textPrimary,
        surfaceVariant = tradingColors.card,
        onSurfaceVariant = tradingColors.textSecondary,
        outline = tradingColors.border,
        error = tradingColors.bearRed,
        onError = Color.White
    )

    CompositionLocalProvider(LocalTradingColors provides tradingColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = QuantTypography,
            shapes = QuantShapes,
            content = content
        )
    }
}
