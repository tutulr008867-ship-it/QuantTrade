package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "watchlist_items")
data class WatchlistItemEntity(
    @PrimaryKey val symbol: String,
    val sortOrder: Int,
    val addedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "price_alerts")
data class PriceAlertEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val symbol: String,
    val timeframeLabel: String,
    val alertType: String, // "PRICE" or "INDICATOR"
    val condition: String, // "ABOVE", "BELOW", "CROSSES", "BOS", "CHOCH", "BULL_FVG", "BEAR_FVG", "RSI_OB", "RSI_OS", "EMA_CROSS"
    val bias: String, // "BULLISH" or "BEARISH"
    val targetPrice: Double,
    val note: String,
    val isEnabled: Boolean = true,
    val isTriggered: Boolean = false,
    val triggeredAtMillis: Long? = null,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "chart_drawings")
data class SavedDrawingEntity(
    @PrimaryKey val id: String,
    val symbol: String,
    val timeframeLabel: String,
    val toolName: String,
    val startIndex: Int,
    val startPrice: Double,
    val endIndex: Int,
    val endPrice: Double,
    val createdAtMillis: Long = System.currentTimeMillis()
)
