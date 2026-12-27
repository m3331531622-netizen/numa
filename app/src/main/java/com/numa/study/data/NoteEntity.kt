package com.numa.study.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey val id: String,
    val title: String,
    val content: String,
    val subject: String,
    val createdAtEpochMillis: Long,
    @androidx.room.ColumnInfo(defaultValue="0") val modified: Long = 0,
)

