package com.numa.study.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    @Query("UPDATE notes SET title=:title,content=:content,subject=:subject,modified=:time WHERE id=:id AND modified < :time")
    suspend fun edit(id:String,title:String,content:String,subject:String,time:Long)
    @Query("SELECT EXISTS(SELECT 1 FROM notes WHERE id = :id)")
    suspend fun exists(id: String): Boolean
    @Query("SELECT * FROM notes ORDER BY createdAtEpochMillis DESC")
    fun observeAll(): Flow<List<NoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(note: NoteEntity)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun delete(id: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun importNew(value: NoteEntity)
}
