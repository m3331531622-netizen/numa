package com.numa.study.ui

import com.numa.study.data.*
import java.time.*
import java.time.temporal.ChronoUnit

internal enum class TimeRange(val label: String, val unit: String) {
    Today("今天","日"), Week("本周","周"), Month("本月","月"), Year("今年","年"), All("全部","全部");

    fun start(d: LocalDate): LocalDate = when (this) {
        Today -> d
        Week -> d.with(DayOfWeek.MONDAY)
        Month -> d.withDayOfMonth(1)
        Year -> d.withDayOfYear(1)
        All -> LocalDate.ofEpochDay(0)
    }

    fun shift(d: LocalDate, offset: Long) = when (this) {
        Today -> d.plusDays(offset)
        Week -> start(d).plusWeeks(offset)
        Month -> start(d).plusMonths(offset)
        Year -> start(d).plusYears(offset)
        All -> d
    }

    fun title(d: LocalDate): String = when (this) {
        Today -> d.toString()
        Week -> "${start(d)} 至 ${start(d).plusDays(6)}"
        Month -> "${d.year}年${d.monthValue}月"
        Year -> "${d.year}年"
        All -> "全部记录"
    }
}

internal fun LocalDate.millis(zone: ZoneId) = atStartOfDay(zone).toInstant().toEpochMilli()

internal fun rangeBounds(range: TimeRange, day: LocalDate, today: LocalDate = LocalDate.now(),
                         zone: ZoneId = ZoneId.systemDefault()): Pair<Long, Long> {
    val end = if (range == TimeRange.All) today.plusDays(1)
        else minOf(range.shift(day,1), today.plusDays(1))
    return range.start(day).millis(zone) to end.millis(zone)
}

internal data class Report(
    val duration: Long, val days: Int, val longest: Map.Entry<LocalDate, Long>?,
    val notes: Int,
)

internal fun report(rows: List<UsageIntervalEntity>, start: Long, end: Long, zone: ZoneId,
                    notes: List<NoteEntity> = emptyList()): Report {
    val totals = sortedMapOf<LocalDate,Long>()
    var cursor = start
    for (row in rows.sortedBy { it.startMillis }) {
        if (row.startMillis >= end) break
        if (row.endMillis <= cursor || row.endMillis <= row.startMillis) continue
        cursor = maxOf(cursor, row.startMillis)
        val until = minOf(row.endMillis, end)
        while (cursor < until) {
            val date = Instant.ofEpochMilli(cursor).atZone(zone).toLocalDate()
            val next = minOf(until, date.plusDays(1).millis(zone))
            totals[date] = (totals[date] ?: 0L) + (next - cursor)
            cursor = next
        }
    }
    val created = notes.filter { it.createdAtEpochMillis in start until end }
    return Report(totals.values.sum(), totals.size, totals.maxByOrNull { it.value }, created.size)
}

internal fun Report.lines(range: TimeRange) = buildList {
    add("屏幕时间  ${if (days == 0) "暂无记录" else formatMillis(duration)}")
    if (range != TimeRange.Today && days > 0) {
        add("日均屏幕时间  ${formatMillis(duration / days)}")
        longest?.let { add("使用最多  ${it.key} · ${formatMillis(it.value)}") }
    }
    add("新增笔记  ${notes} 条")
}

internal data class Schedule(
    val enabled: Boolean = false, val notify: Boolean = false, val hour: Int = 20,
    val minute: Int = 0, val weekday: Int = 7, val monthDay: Int = 31, val month: Int = 12,
)

internal fun Schedule.next(range: TimeRange, now: ZonedDateTime): ZonedDateTime {
    var anchor = range.start(now.toLocalDate())
    require(range != TimeRange.All)
    while (true) {
        val date = when (range) {
            TimeRange.Week -> anchor.plusDays(weekday - 1L)
            TimeRange.Month, TimeRange.Year -> {
                val first = if (range == TimeRange.Year) anchor.withMonth(month) else anchor
                first.withDayOfMonth(minOf(monthDay, first.lengthOfMonth()))
            }
            else -> anchor
        }
        val candidate = date.atTime(hour,minute).atZone(now.zone)
        if (candidate > now) return candidate
        anchor = range.shift(anchor,1)
    }
}
