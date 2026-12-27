package com.numa.study.data

import androidx.room.*

@Entity(tableName = "removed", primaryKeys = ["kind", "id"])
data class Removed(val kind: String, val id: String)

@Dao
interface RemovedDao {
    @Query("SELECT * FROM removed")
    suspend fun all(): List<Removed>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun add(row: Removed)

    @Query("DELETE FROM notes WHERE id IN (SELECT id FROM removed WHERE kind='note')")
    suspend fun pruneNotes()

    @Query("DELETE FROM activity_records WHERE id IN (SELECT id FROM removed WHERE kind='activity')")
    suspend fun pruneActivities()
}
