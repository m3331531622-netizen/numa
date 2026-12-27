package com.numa.study.domain

data class UsageInterval(
    val appKey: String,
    val deviceId: String,
    val startMinute: Int,
    val endMinute: Int,
)

/**
 * Each device's contribution to an application. Split-screen and multi-device
 * intervals may overlap, so these totals are intentionally additive.
 */
fun deviceTotals(intervals: List<UsageInterval>, appKey: String): Map<String, Int> =
    intervals
        .asSequence()
        .filter { it.appKey == appKey }
        .groupBy { it.deviceId }
        .mapValues { (_, values) -> values.sumOf { it.duration() } }

/**
 * Elapsed time covered by at least one interval. Simultaneous use is counted once.
 */
fun mergedOccupiedMinutes(intervals: List<UsageInterval>): Int {
    if (intervals.isEmpty()) return 0

    val sorted = intervals.sortedBy { it.startMinute }
    var occupied = 0
    var currentStart = sorted.first().startMinute
    var currentEnd = sorted.first().endMinute

    for (interval in sorted.drop(1)) {
        if (interval.startMinute <= currentEnd) {
            currentEnd = maxOf(currentEnd, interval.endMinute)
        } else {
            occupied += (currentEnd - currentStart).coerceAtLeast(0)
            currentStart = interval.startMinute
            currentEnd = interval.endMinute
        }
    }

    return occupied + (currentEnd - currentStart).coerceAtLeast(0)
}

private fun UsageInterval.duration(): Int =
    (endMinute - startMinute).coerceAtLeast(0)

