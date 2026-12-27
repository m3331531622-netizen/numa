package com.numa.study.ui

import com.numa.study.data.UsageIntervalEntity

// A refresh or a second import can extend an existing interval.
internal fun normalizeIntervals(rows: List<UsageIntervalEntity>): List<UsageIntervalEntity> =
    rows.filter { it.endMillis > it.startMillis }
        .groupBy { it.deviceId to it.packageName }
        .values.flatMap { intervals ->
            val merged = mutableListOf<UsageIntervalEntity>()
            for (row in intervals.sortedBy { it.startMillis }) {
                val last = merged.lastOrNull()
                if (last != null && row.startMillis <= last.endMillis) {
                    merged[merged.lastIndex] = last.copy(endMillis = maxOf(last.endMillis, row.endMillis))
                } else merged.add(row)
            }
            merged
        }.sortedByDescending { it.startMillis }

internal fun screenMillis(rows: List<UsageIntervalEntity>, start: Long, end: Long): Long {
    var cursor = start
    var elapsed = 0L
    for (row in rows.sortedBy { it.startMillis }) {
        if (row.startMillis >= end) break
        val until = minOf(end, row.endMillis)
        elapsed += (until - maxOf(cursor, row.startMillis)).coerceAtLeast(0L)
        cursor = maxOf(cursor, until)
    }
    return elapsed
}

// The original and preview signing keys yield different Android IDs.
// Only a locally verified migration supplies this private marker.
internal fun migratedRows(context: android.content.Context, rows: List<UsageIntervalEntity>): List<UsageIntervalEntity> {
    val marker = java.io.File(context.filesDir, "legacy-device")
    if (!marker.isFile) return rows
    val legacy = marker.readText().trim()
    val current = com.numa.study.data.UsageStatsCollector(context).deviceId
    return reconcileLocalHistory(rows, legacy, current)
}

internal fun reconcileLocalHistory(
    rows: List<UsageIntervalEntity>, legacy: String, current: String,
): List<UsageIntervalEntity> {
    if (legacy == current || legacy.isBlank()) return rows
    val start = rows.asSequence().filter { it.deviceId == current }.minOfOrNull { it.startMillis }
        ?: return rows
    return rows.mapNotNull {
        when {
            it.deviceId != legacy -> it
            it.startMillis >= start -> null
            else -> it.copy(deviceId = current, endMillis = minOf(it.endMillis, start))
        }
    }
}
