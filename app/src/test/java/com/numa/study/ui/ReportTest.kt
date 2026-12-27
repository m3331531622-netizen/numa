package com.numa.study.ui

import com.numa.study.data.UsageIntervalEntity
import java.time.ZoneOffset
import org.junit.Assert.*
import org.junit.Test

class ReportTest {
    @Test fun splitMidnightAndCountOverlapOnce() {
        val rows = listOf(
            UsageIntervalEntity("a","p","p",86300000,86460000,0),
            UsageIntervalEntity("b","q","q",86410000,86440000,0),
        )
        val summary = report(rows,0,86500000,ZoneOffset.UTC)
        assertEquals(160000L, summary.duration)
        assertEquals(2, summary.days)
        assertEquals(23, summary.peak)
        assertEquals(1, summary.brief)
        assertEquals(null, report(emptyList(),0,1,ZoneOffset.UTC).peak)
    }
}
