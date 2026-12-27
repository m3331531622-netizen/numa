package com.numa.study.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "activity_records")
data class ActivityRecordEntity(
    @PrimaryKey val id: String,
    val packageName: String?,
    val appLabel: String,
    val description: String,
    val purpose: String,
    val startMillis: Long,
    val endMillis: Long?,
    val createdAtEpochMillis: Long,
)

