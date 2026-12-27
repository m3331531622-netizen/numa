package com.numa.study.data

import androidx.room.Entity

/**
 * A real visible activity interval reconstructed from Android UsageEvents.
 * Intervals from different apps may overlap in split-screen mode.
 */
@Entity(
    tableName = "usage_intervals",
    primaryKeys = ["deviceId", "packageName", "startMillis", "endMillis"],
)
data class UsageIntervalEntity(
    val deviceId: String,
    val packageName: String,
    val appLabel: String,
    val startMillis: Long,
    val endMillis: Long,
    val collectedAtEpochMillis: Long,
)

