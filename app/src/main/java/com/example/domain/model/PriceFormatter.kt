package com.example.domain.model

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object PriceFormatter {
    fun formatPrice(price: Double, decimals: Int): String {
        val pattern = if (decimals <= 0) "#,##0" else "#,##0.${"0".repeat(decimals)}"
        val symbols = DecimalFormatSymbols(Locale.US)
        return DecimalFormat(pattern, symbols).format(price)
    }

    fun formatCompactPrice(price: Double, decimals: Int): String {
        val pattern = if (decimals <= 0) "0" else "0.${"0".repeat(decimals)}"
        val symbols = DecimalFormatSymbols(Locale.US)
        return DecimalFormat(pattern, symbols).format(price)
    }

    fun formatSignedChange(change: Double, decimals: Int): String {
        val sign = if (change >= 0) "+" else "-"
        return "$sign${formatPrice(abs(change), decimals)}"
    }

    fun formatPercent(percent: Double): String {
        val sign = if (percent >= 0) "+" else "-"
        val formatted = String.format(Locale.US, "%.2f", abs(percent))
        return "$sign$formatted%"
    }

    fun formatTimestamp(timestampSec: Long, timeframe: Timeframe): String {
        val date = Date(timestampSec * 1000L)
        val pattern = when (timeframe) {
            Timeframe.M1, Timeframe.M5, Timeframe.M15, Timeframe.M30 -> "HH:mm"
            Timeframe.H1, Timeframe.H4 -> "MMM d HH:mm"
            Timeframe.D1, Timeframe.W1 -> "MMM d"
        }
        return SimpleDateFormat(pattern, Locale.US).format(date)
    }
}
