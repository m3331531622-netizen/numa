package com.numa.study.ui

import com.numa.study.data.*
import java.time.*
import org.junit.Assert.*
import org.junit.Test

class ReportTest {
    @Test fun midnightAndOverlap() {
        val rows = listOf(
            UsageIntervalEntity("a","p","p",86300000,86460000,0),
            UsageIntervalEntity("b","q","q",86410000,86440000,0),
        )
        val summary = report(rows,0,86500000,ZoneOffset.UTC)
        assertEquals(160000L, summary.duration)
        assertEquals(2, summary.days)
        assertEquals(100000L, summary.longest?.value)
        assertEquals(LocalDate.ofEpochDay(0),summary.longest?.key)
        assertNull(report(emptyList(),0,1,ZoneOffset.UTC).longest)
    }

    @Test fun bounds() {
        fun days(range:TimeRange, date:String):Long {
            val (a,b)=rangeBounds(range,LocalDate.parse(date),LocalDate.parse("2026-12-27"),ZoneOffset.UTC)
            return (b-a)/86400000
        }
        assertEquals(366L,days(TimeRange.Year,"2024-02-05"))
        assertEquals(365L,days(TimeRange.Year,"2025-02-05"))
        assertEquals(29L,days(TimeRange.Month,"2024-02-28"))
        assertEquals(7L,days(TimeRange.Week,"2025-01-01"))
        assertEquals(LocalDate.parse("2024-12-30"),TimeRange.Week.start(LocalDate.parse("2025-01-01")))
        assertEquals(1L,days(TimeRange.Today,"2026-12-21"))
    }

    @Test fun scheduling() {
        val now=ZonedDateTime.parse("2024-02-01T22:00Z")
        assertEquals(29,Schedule().next(TimeRange.Month,now).dayOfMonth)
        assertEquals(29,Schedule(month=2,monthDay=29).next(TimeRange.Year,now).dayOfMonth)
        assertEquals(28,Schedule(month=2,monthDay=29).next(TimeRange.Year,now.plusYears(1)).dayOfMonth)
        assertEquals(7,Schedule().next(TimeRange.Week,now).dayOfWeek.value)
        assertEquals(2,Schedule().next(TimeRange.Today,now).dayOfMonth)
    }

    @Test fun hidesOnlyBelowOneMinuteAfterSumming() {
        val rows=listOf(UsageIntervalEntity("a","app","A",0,30000,0),
            UsageIntervalEntity("a","app","A",40000,70000,0),
            UsageIntervalEntity("a","other","B",0,59999,0))
        assertEquals(listOf("app"),summarizeIntervals(rows,0,80000).visibleApps().map { it.packageName })
    }

    @Test fun delayedStopDoesNotTruncateNewVisit() {
        val key=ActivityKey("demo","Page")
        val timeline=ForegroundTimeline()
        timeline.resume(key,0)
        timeline.pause(key,4000)
        timeline.resume(key,4200)
        timeline.stop(key,4500)
        timeline.pause(key,96000)
        assertEquals(96000L,timeline.finish(100000).last().endMillis)
    }

    @Test fun resumeBeforeUnlockCountsFromUnlockOnly() {
        val key=ActivityKey("demo","Page")
        val timeline=ForegroundTimeline()
        timeline.keyguard(true,0)
        timeline.resume(key,1000)
        timeline.keyguard(false,3000)
        timeline.screen(false,97000)
        assertEquals(listOf(RawInterval("demo",3000,97000)),timeline.finish(100000))
    }
}
