package com.numa.study.data

import android.content.Context
import androidx.room.withTransaction
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class UsageRepository(
    private val appContext: Context,
    private val database: AppDatabase,
) {
    private val collector = UsageStatsCollector(appContext.applicationContext)

    fun hasAccess(): Boolean = UsageAccess.isGranted(appContext)

    suspend fun refreshRecent(days: Int = 8): Boolean {
        if (!hasAccess()) return false
        val safeDays = days.coerceAtLeast(1)
        val rows = withContext(Dispatchers.IO) {
            collector.collectRecent(safeDays)
        }
        if (rows.isEmpty() || !hasAccess()) return false
        val deviceId = collector.deviceId
        val windowStart = LocalDate.now()
            .minusDays((safeDays - 1).toLong())
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val dao = database.usageIntervalDao()
        database.withTransaction {
            dao.deleteRecent(deviceId, maxOf(windowStart, rows.minOf { it.startMillis }))
            if (rows.isNotEmpty()) dao.insertAll(rows)
        }
        return true
    }
}
