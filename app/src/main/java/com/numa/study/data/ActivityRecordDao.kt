package com.numa.study.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ActivityRecordDao {
    @Query("SELECT * FROM activity_records ORDER BY startMillis DESC")
    fun observeAll(): Flow<List<ActivityRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: ActivityRecordEntity)

    @Query("UPDATE activity_records SET endMillis = :endMillis WHERE id = :id")
    suspend fun stop(id: String, endMillis: Long)

    @Query("DELETE FROM activity_records WHERE id = :id")
    suspend fun delete(id: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun importNew(value: ActivityRecordEntity)
}
