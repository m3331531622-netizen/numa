package com.numa.study.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.numa.study.data.*
import com.numa.study.ui.theme.*
import java.time.*
import kotlinx.coroutines.*

internal data class Report(val duration: Long, val days: Int, val peak: Int?, val brief: Int, val count: Int)

internal fun report(rows: List<UsageIntervalEntity>, start: Long, end: Long, zone: ZoneId): Report {
    val hours = LongArray(24)
    val dates = mutableSetOf<LocalDate>()
    var cursor = start
    var count = 0
    var brief = 0
    for (row in rows.sortedBy { it.startMillis }) {
        if (row.startMillis >= end) break
        if (row.endMillis <= start || row.endMillis <= row.startMillis) continue
        if (row.startMillis >= start) {
            count++
            if (row.endMillis - row.startMillis < 60000) brief++
        }
        cursor = maxOf(cursor, row.startMillis)
        val until = minOf(row.endMillis, end)
        while (cursor < until) {
            val time = Instant.ofEpochMilli(cursor).atZone(zone)
            dates.add(time.toLocalDate())
            val next = minOf(until, time.truncatedTo(java.time.temporal.ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli())
            hours[time.hour] += next - cursor
            cursor = next
        }
    }
    return Report(hours.sum(), dates.size, hours.indices.maxByOrNull { hours[it] }?.takeIf { hours[it] > 0 }, brief, count)
}

@Composable
internal fun InsightsCard(usage: List<UsageIntervalEntity>, activities: List<ActivityRecordEntity>, notes: List<NoteEntity>) {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val lines by produceState<List<String>>(emptyList(), usage, activities, notes, today) {
        value = withContext(Dispatchers.Default) {
            fun day(offset: Long) = today.minusDays(offset).atStartOfDay(zone).toInstant().toEpochMilli()
            val start = day(6)
            val end = System.currentTimeMillis()
            val current = report(usage, start, end, zone)
            val prior = report(usage, day(13), start, zone)
            buildList {
                add("近 7 天含今天 · 有记录 ${current.days} 天 · 屏幕时间 ${formatMillis(current.duration)}")
                if (prior.days == 7 && current.days == 7) {
                    val delta = current.duration - prior.duration
                    add(if (delta == 0L) "与前 7 天持平" else "较前 7 天" + (if (delta > 0) "增加 " else "减少 ") + formatMillis(kotlin.math.abs(delta)))
                } else add("前 7 天有记录 ${prior.days} 天，覆盖不足时暂不比较")
                current.peak?.let { add("累计使用最多的时段  %02d:00 – %02d:00".format(it, it + 1)) }
                if (current.count > 0) add("短于 1 分钟的前台区间  ${current.brief} / ${current.count}（${current.brief * 100L / current.count}%）")
                add("新增笔记 ${notes.count { it.createdAtEpochMillis in start..end }} 条 · 已结束活动 ${activities.count { it.endMillis?.let { t -> t in start..end } == true }} 条")
            }
        }
    }
    Surface(shape = RoundedCornerShape(24.dp), color = NumaSurface) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("近 7 天回顾", style = MaterialTheme.typography.titleLarge)
            lines.forEach { Text(it, color = NumaInk) }
        }
    }
}
