package com.numa.study.ui

import com.numa.study.data.UsageIntervalEntity

data class AppUsageSummary(
    val packageName: String,
    val appLabel: String,
    val foregroundMillis: Long,
)

fun summarizeIntervals(
    intervals: List<UsageIntervalEntity>,
    startMillis: Long,
    endMillis: Long,
): List<AppUsageSummary> =
    intervals
        .asSequence()
        .filter { it.endMillis > startMillis && it.startMillis < endMillis }
        .groupBy { it.packageName }
        .map { (packageName, packageIntervals) ->
            val visibleMillis = packageIntervals.sumOf { interval ->
                maxOf(0L, minOf(interval.endMillis, endMillis) - maxOf(interval.startMillis, startMillis))
            }
            AppUsageSummary(
                packageName = packageName,
                appLabel = packageIntervals
                    .maxByOrNull { it.collectedAtEpochMillis }
                    ?.appLabel
                    ?: packageName,
                foregroundMillis = visibleMillis,
            )
        }
        .filter { it.foregroundMillis > 0 }
        .sortedByDescending { it.foregroundMillis }

internal fun usageSegments(usage: List<AppUsageSummary>, limit: Int): List<AppUsageSummary> {
    require(limit >= 2)
    if (usage.size <= limit) return usage
    val others = usage.drop(limit - 1)
    return usage.take(limit - 1) + AppUsageSummary(
        packageName = "",
        appLabel = "其他应用（${others.size} 个）",
        foregroundMillis = others.sumOf { it.foregroundMillis },
    )
}

internal fun List<AppUsageSummary>.visibleApps() = filter { it.foregroundMillis >= 60_000L }
