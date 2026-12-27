package com.numa.study.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName="practice", indices=[Index("noteId")], foreignKeys=[
    ForeignKey(entity=NoteEntity::class, parentColumns=["id"], childColumns=["noteId"], onDelete=ForeignKey.CASCADE)
])
data class Practice(@PrimaryKey val id:String, val noteId:String, val drawnAt:Long, val reviewedAt:Long?=null)

@Dao
interface PracticeDao {
    @Query("SELECT * FROM practice")
    fun observe(): Flow<List<Practice>>
    @Insert(onConflict=OnConflictStrategy.IGNORE)
    suspend fun add(row:Practice)
    @Query("UPDATE practice SET reviewedAt=:time WHERE id=:id AND reviewedAt IS NULL")
    suspend fun review(id:String,time:Long)
}
