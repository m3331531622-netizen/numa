package com.numa.study.ui

import com.numa.study.data.UsageIntervalEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class IntervalStatsTest {
    private fun row(start: Long, end: Long, device: String = "phone") =
        UsageIntervalEntity(device, "example", "Example", start, end, end)

    @Test fun fiveMinuteBoundaryDoesNotBillGaps() {
        val rows = listOf(row(0, 60000), row(360000, 420000), row(720001, 780001))
        assertEquals(2, groupNearbySessions(rows).size)
        assertEquals(180000L, screenMillis(rows, 0, 800000))
    }

    @Test fun repeatedImportsAndExtendedSessions() {
        val rows = listOf(row(0, 30), row(0, 30), row(0, 60), row(40, 100, "tablet"))
        val result = normalizeIntervals(rows)
        assertEquals(2, result.size)
        assertEquals(2, groupNearbySessions(result).size)
        assertEquals(100L, screenMillis(result, 0, 100))
        assertEquals(120L, result.sumOf { it.endMillis - it.startMillis })
    }

    @Test fun clipsAcrossPeriodBoundaries() {
        assertEquals(20L, screenMillis(listOf(row(10, 90)), 30, 50))
        assertEquals(0L, screenMillis(listOf(row(10, 30)), 30, 50))
    }

    @Test fun migrationKeepsEarlierHistoryAndOtherDevices() {
        val rows = listOf(row(1, 100, "legacy"), row(30, 80, "tablet"), row(40, 70, "phone"))
        val result = reconcileLocalHistory(rows, "legacy", "tablet")
        assertEquals(79L, screenMillis(result.filter { it.deviceId == "tablet" }, 0, 100))
        assertEquals(1, result.count { it.deviceId == "phone" })
        assertEquals(rows, reconcileLocalHistory(rows, "legacy", "missing"))
    }

    @Test fun legendKeepsEveryMillisecondWithoutReusingColors() {
        val apps = (1..7).map { AppUsageSummary("pkg$it", "App $it", 100L - it) }
        assertEquals(apps.take(5), usageSegments(apps.take(5), 5))
        val entries = usageSegments(apps, 5)
        assertEquals(5, entries.size)
        assertEquals(apps.take(4), entries.take(4))
        assertEquals("其他应用（3 个）", entries.last().appLabel)
        assertEquals(apps.sumOf { it.foregroundMillis }, entries.sumOf { it.foregroundMillis })
    }
}
