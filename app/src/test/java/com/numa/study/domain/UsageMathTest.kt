package com.numa.study.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class UsageMathTest {
    @Test
    fun `same app contributions stay separate by device and add up`() {
        val intervals = listOf(
            UsageInterval("bilibili", "phone", 0, 42),
            UsageInterval("bilibili", "tablet", 20, 55),
            UsageInterval("baicizhan", "phone", 60, 80),
        )

        assertEquals(
            mapOf("phone" to 42, "tablet" to 35),
            deviceTotals(intervals, "bilibili"),
        )
    }

    @Test
    fun `merged time counts simultaneous app and device intervals once`() {
        val intervals = listOf(
            UsageInterval("bilibili", "phone", 0, 30),
            UsageInterval("baicizhan", "tablet", 20, 50),
            UsageInterval("bilibili", "tablet", 45, 65),
        )

        assertEquals(65, mergedOccupiedMinutes(intervals))
    }

    @Test
    fun `touching intervals do not create a gap`() {
        val intervals = listOf(
            UsageInterval("reading", "tablet", 100, 120),
            UsageInterval("other", "phone", 120, 130),
        )

        assertEquals(30, mergedOccupiedMinutes(intervals))
    }

    @Test
    fun `nothing recorded has no occupied time`() {
        assertEquals(0, mergedOccupiedMinutes(emptyList()))
    }
}
