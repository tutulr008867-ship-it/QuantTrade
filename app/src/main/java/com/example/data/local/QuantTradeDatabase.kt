package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WatchlistDao {
    @Query("SELECT * FROM watchlist_items ORDER BY sortOrder ASC")
    fun observeAll(): Flow<List<WatchlistItemEntity>>

    @Query("SELECT * FROM watchlist_items ORDER BY sortOrder ASC")
    suspend fun getAllOnce(): List<WatchlistItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: WatchlistItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<WatchlistItemEntity>)

    @Query("DELETE FROM watchlist_items WHERE symbol = :symbol")
    suspend fun deleteBySymbol(symbol: String)
}

@Dao
interface AlertDao {
    @Query("SELECT * FROM price_alerts ORDER BY isTriggered ASC, createdAtMillis DESC")
    fun observeAll(): Flow<List<PriceAlertEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(alert: PriceAlertEntity): Long

    @Update
    suspend fun update(alert: PriceAlertEntity)

    @Query("DELETE FROM price_alerts WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface DrawingDao {
    @Query("SELECT * FROM chart_drawings WHERE symbol = :symbol AND timeframeLabel = :timeframeLabel ORDER BY createdAtMillis ASC")
    fun observeForChart(symbol: String, timeframeLabel: String): Flow<List<SavedDrawingEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(drawing: SavedDrawingEntity)

    @Query("DELETE FROM chart_drawings WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM chart_drawings WHERE symbol = :symbol AND timeframeLabel = :timeframeLabel")
    suspend fun deleteAllForChart(symbol: String, timeframeLabel: String)
}

@Database(
    entities = [WatchlistItemEntity::class, PriceAlertEntity::class, SavedDrawingEntity::class],
    version = 1,
    exportSchema = false
)
abstract class QuantTradeDatabase : RoomDatabase() {
    abstract fun watchlistDao(): WatchlistDao
    abstract fun alertDao(): AlertDao
    abstract fun drawingDao(): DrawingDao

    companion object {
        @Volatile
        private var INSTANCE: QuantTradeDatabase? = null

        fun getInstance(context: Context): QuantTradeDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    QuantTradeDatabase::class.java,
                    "quant_trade_db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
