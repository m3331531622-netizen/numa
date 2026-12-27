package com.numa.study.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface UsageIntervalDao {
    @Query("SELECT * FROM usage_intervals ORDER BY startMillis DESC")
    fun observeAll(): Flow<List<UsageIntervalEntity>>

    @Query(
        "SELECT * FROM usage_intervals " +
            "WHERE packageName = :packageName AND endMillis > :startMillis AND startMillis < :endMillis " +
            "ORDER BY startMillis ASC",
    )
    suspend fun overlapping(
        packageName: String,
        startMillis: Long,
        endMillis: Long,
    ): List<UsageIntervalEntity>

    @Query(
        "DELETE FROM usage_intervals " +
            "WHERE deviceId = :deviceId AND startMillis >= :windowStartMillis",
    )
    suspend fun deleteRecent(deviceId: String, windowStartMillis: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rows: List<UsageIntervalEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun importNew(value: List<UsageIntervalEntity>)
}
