package com.numa.study.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.numa.study.data.UsageIntervalEntity
import com.numa.study.data.ActivityRecordEntity
import com.numa.study.ui.theme.NumaInk
import com.numa.study.ui.theme.NumaMuted
import com.numa.study.ui.theme.NumaRed
import com.numa.study.ui.theme.NumaSurface
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.delay

private enum class TimeRange(val label: String) {
    Today("今天"),
    Week("本周"),
    Month("本月"),
    Year("今年"),
    All("全部"),
}

@Composable
fun TimeScreen(
    notes: List<com.numa.study.data.NoteEntity>,
    usage: List<UsageIntervalEntity>,
    activities: List<ActivityRecordEntity>,
    usageAccessGranted: Boolean,
    isRefreshingUsage: Boolean,
    wide: Boolean,
    onRefreshUsage: () -> Unit,
    onOpenUsageSettings: () -> Unit,
    onAnnotateUsage: (String, String, Long, Long, String, String) -> Unit,
    onDeleteActivity: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var rangeName by rememberSaveable { mutableStateOf(TimeRange.Today.name) }
    var historyDay by rememberSaveable { mutableStateOf<String?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val day = historyDay?.let { LocalDate.parse(it) } ?: LocalDate.now()
    val range = TimeRange.valueOf(rangeName)
    val label = historyDay ?: range.label
    val (startBound, endBound) = rangeBounds(range, day)
    val screenTotal = remember(usage, startBound, endBound) { screenMillis(usage, startBound, endBound) }
    val selectedUsage = summarizeIntervals(usage, startBound, endBound)
    val rangeDays = coverageDays(range, usage)
    val savedDays = matchingDays(usage, range, day)
    val rangeActivities = activitiesForRange(activities, range, day)
    var selectedPackage by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 1080.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = if (wide) 34.dp else 20.dp,
                top = if (wide) 28.dp else 22.dp,
                end = if (wide) 34.dp else 20.dp,
                bottom = 36.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            item {
                Column {
                    Text(
                        text = "时间",
                        color = NumaInk,
                        style = MaterialTheme.typography.headlineLarge,
                    )
                    Text(
                        text = "看清时间去了哪里，不急着给它打分。",
                        color = NumaMuted,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            item {
                RangePicker(
                    selected = range,
                    onSelect = { historyDay = null; rangeName = it.name },
                )
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.TextButton(onClick = {
                        val picker = android.app.DatePickerDialog(context, { _, year, month, date ->
                            historyDay = LocalDate.of(year, month + 1, date).toString()
                            rangeName = TimeRange.Today.name
                        }, day.year, day.monthValue - 1, day.dayOfMonth)
                        picker.datePicker.maxDate = System.currentTimeMillis()
                        picker.show()
                    }) { Text(historyDay ?: "查看指定日期") }
                    if (historyDay != null) {
                        androidx.compose.material3.TextButton(onClick = { historyDay = null }) { Text("回到今天") }
                    }
                }
            }
            item { InsightsCard(usage, activities, notes) }
            if (!usageAccessGranted && usage.isEmpty()) {
                item {
                    PermissionCard(
                        refreshing = isRefreshingUsage,
                        onOpenSettings = onOpenUsageSettings,
                    )
                }
            } else {
                item {
                    RangeOverview(
                        period = label,
                        usage = selectedUsage,
                        screenTotal = screenTotal,
                        expectedDays = rangeDays,
                        savedDays = savedDays,
                        refreshing = isRefreshingUsage,
                        onRefresh = onRefreshUsage,
                    )
                }
                if (selectedUsage.isNotEmpty()) {
                    item { DistributionCard(selectedUsage) }
                    item {
                        AppBreakdownCard(
                            selectedUsage,
                            rangeActivities,
                            onAppClick = { selectedPackage = it.packageName },
                        )
                    }
                }
            }
            if (rangeActivities.isNotEmpty()) {
                item {
                    ActivityRecordsCard(
                        activities = rangeActivities,
                        usage = usage,
                        onDelete = onDeleteActivity,
                    )
                }
            }
            item { MetricExplanation() }
        }
    }

    val detail = selectedPackage?.let { packageName ->
        selectedUsage.firstOrNull { it.packageName == packageName }
    }
    if (detail != null) {
        val (rangeStart, rangeEnd) = rangeBounds(range, day)
        val sessions = usage
            .filter {
                it.packageName == detail.packageName &&
                    it.endMillis > rangeStart &&
                    it.startMillis < rangeEnd
            }
            .map {
                it.copy(
                    startMillis = maxOf(it.startMillis, rangeStart),
                    endMillis = minOf(it.endMillis, rangeEnd),
                )
            }
            .sortedBy { it.startMillis }
        AppUsageDetailSheet(
            packageName = detail.packageName,
            appLabel = detail.appLabel,
            sessions = sessions,
            openingCount = usage.count { it.packageName == detail.packageName &&
                it.startMillis >= rangeStart && it.startMillis < rangeEnd },
            periodLabel = label,
            averageOverDays = if (range == TimeRange.Today) null else savedDays,
            annotations = activities.filter { it.packageName == detail.packageName },
            onDismiss = { selectedPackage = null },
            onSaveAnnotation = onAnnotateUsage,
            onDeleteAnnotation = onDeleteActivity,
        )
    }
}

@Composable
private fun RangePicker(
    selected: TimeRange,
    onSelect: (TimeRange) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFFEDE9E5),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            TimeRange.entries.forEach { range ->
                val active = range == selected
                Surface(
                    onClick = { onSelect(range) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(19.dp),
                    color = if (active) NumaSurface else Color.Transparent,
                    shadowElevation = if (active) 2.dp else 0.dp,
                ) {
                    Text(
                        text = range.label,
                        color = if (active) NumaRed else NumaMuted,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        modifier = Modifier.padding(vertical = 10.dp),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionCard(
    refreshing: Boolean,
    onOpenSettings: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(30.dp),
        color = NumaSurface,
        shadowElevation = 2.dp,
    ) {
        Column(Modifier.padding(22.dp)) {
            Text(
                text = "需要系统授权",
                color = NumaInk,
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = "授权以后才能读取本机各应用的真实前台时长。驽马只读取时长和应用名称。",
                color = NumaMuted,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 8.dp, bottom = 18.dp),
            )
            Button(
                onClick = onOpenSettings,
                enabled = !refreshing,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NumaRed),
            ) {
                Text("去开启使用情况访问")
            }
        }
    }
}

@Composable
private fun RangeOverview(
    period: String,
    usage: List<AppUsageSummary>,
    screenTotal: Long,
    expectedDays: Int,
    savedDays: Int,
    refreshing: Boolean,
    onRefresh: () -> Unit,
) {
    val total = usage.sumOf { it.foregroundMillis }
    Surface(
        shape = RoundedCornerShape(32.dp),
        color = NumaSurface,
        shadowElevation = 2.dp,
    ) {
        Column(Modifier.padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "${period}屏幕时间（重叠时段只计一次）",
                        color = NumaMuted,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        text = formatMillis(screenTotal),
                        color = NumaInk,
                        style = MaterialTheme.typography.headlineLarge,
                        modifier = Modifier.padding(top = 5.dp),
                    )
                }
                Surface(
                    onClick = onRefresh,
                    enabled = !refreshing,
                    shape = RoundedCornerShape(50),
                    color = Color(0xFFF0ECE8),
                ) {
                    Text(
                        text = if (refreshing) "读取中…" else "刷新",
                        color = NumaRed,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    )
                }
            }
            Text("各应用时长合计 ${formatMillis(total)}", color = NumaMuted)
            if (expectedDays > 1 && savedDays > 0) {
                Text(
                    text = "有记录日均 ${formatMillis(screenTotal / savedDays)}",
                    color = NumaMuted,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text(
                text = "统计口径 $expectedDays 天 · 有实际应用记录 $savedDays 天 · 尚无数据 ${(expectedDays - savedDays).coerceAtLeast(0)} 天",
                color = NumaMuted,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 6.dp),
            )
            Text(
                text = "“尚无数据”不等于零使用。系统通常只保留最近几天事件，缺失的日期不会用假数字补齐。",
                color = NumaMuted,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun DistributionCard(usage: List<AppUsageSummary>) {
    val palette = listOf(
        NumaRed,
        Color(0xFFEF8A67),
        Color(0xFF7A9C87),
        Color(0xFF9A87B7),
        Color(0xFFC8BDB4),
    )
    val total = usage.sumOf { it.foregroundMillis }.coerceAtLeast(1)
    val segments = usageSegments(usage, palette.size)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = NumaSurface,
        shadowElevation = 2.dp,
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(
                text = "时间分布",
                color = NumaInk,
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = "按各应用前台时长合计计算占比，图例顺序与色条从左到右一致",
                color = NumaMuted,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(top = 3.dp, bottom = 18.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(13.dp)
                    .clip(RoundedCornerShape(50)),
            ) {
                segments.forEachIndexed { index, item ->
                    Box(
                        modifier = Modifier
                            .weight(item.foregroundMillis.toFloat() / total)
                            .fillMaxSize()
                            .background(palette[index]),
                    )
                }
            }
            segments.forEachIndexed { index, item ->
                val share = item.foregroundMillis * 100.0 / total
                val percent = if (share < 0.1) "<0.1%" else "%.1f%%".format(share)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(Modifier.size(14.dp).background(palette[index], RoundedCornerShape(4.dp)))
                    Text(
                        text = item.appLabel,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NumaInk,
                    )
                    Text(formatMillis(item.foregroundMillis), color = NumaMuted,
                        style = MaterialTheme.typography.bodyMedium)
                    Text(percent, color = NumaInk, fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun AppBreakdownCard(
    usage: List<AppUsageSummary>,
    activities: List<ActivityRecordEntity>,
    onAppClick: (AppUsageSummary) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = NumaSurface,
        shadowElevation = 2.dp,
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(
                text = "应用明细",
                color = NumaInk,
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = "点击应用查看使用区间和用途记录",
                color = NumaMuted,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(top = 3.dp, bottom = 8.dp),
            )
            usage.forEachIndexed { index, item ->
                val annotations = activities.filter {
                    it.packageName == item.packageName && it.endMillis != null
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onAppClick(item) }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = item.appLabel,
                            color = NumaInk,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (annotations.isNotEmpty()) {
                            Text(
                                text = annotations.joinToString(" · ") { "${it.purpose}：${it.description}" },
                                color = NumaMuted,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                    Text(
                        text = formatMillis(item.foregroundMillis),
                        color = if (index == 0) NumaRed else NumaInk,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

@Composable
private fun ActivityControlCard(
    active: ActivityRecordEntity?,
    onStart: () -> Unit,
    onStop: (String) -> Unit,
) {
    if (active == null) {
        Surface(
            shape = RoundedCornerShape(27.dp),
            color = Color(0xFFF0ECE8),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "记录这段使用在做什么",
                        color = NumaInk,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "独立于知识笔记，结束时自动与目标应用的真实区间相交。",
                        color = NumaMuted,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                Button(
                    onClick = onStart,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NumaRed),
                ) {
                    Text("开始")
                }
            }
        }
    } else {
        var now by remember(active.id) { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(active.id) {
            while (true) {
                now = System.currentTimeMillis()
                delay(1_000)
            }
        }
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFFFFE8E6),
        ) {
            Column(Modifier.padding(19.dp)) {
                Text(
                    text = "${active.purpose} · ${active.appLabel}",
                    color = NumaRed,
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    text = active.description,
                    color = NumaInk,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = 5.dp),
                )
                Text(
                    text = "已持续 ${formatElapsed((now - active.startMillis).coerceAtLeast(0))}",
                    color = NumaMuted,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 5.dp),
                )
                Button(
                    onClick = { onStop(active.id) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NumaRed),
                ) {
                    Text("我已经做完，结束并保存")
                }
            }
        }
    }
}

@Composable
private fun ActivityRecordsCard(
    activities: List<ActivityRecordEntity>,
    usage: List<UsageIntervalEntity>,
    onDelete: (String) -> Unit,
) {
    var pendingDelete by remember { mutableStateOf<ActivityRecordEntity?>(null) }
    val completed = activities.filter { it.endMillis != null }
    if (completed.isEmpty()) return
    Column {
        SectionTitle("活动记录", "独立于知识笔记")
        Column(
            modifier = Modifier.padding(top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            completed.forEach { record ->
                val end = record.endMillis ?: return@forEach
                val linkedMillis = screenMillis(
                    usage.filter { it.packageName == record.packageName }, record.startMillis, end,
                )
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = NumaSurface,
                    shadowElevation = 1.dp,
                ) {
                    Column(Modifier.padding(17.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${record.purpose} · ${record.appLabel}",
                                color = NumaRed,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.weight(1f),
                            )
                            Surface(
                                onClick = { pendingDelete = record },
                                shape = RoundedCornerShape(50),
                                color = Color(0xFFF0ECE8),
                            ) {
                                Text(
                                    "删除",
                                    color = NumaMuted,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                        Text(
                            record.description,
                            color = NumaInk,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(top = 7.dp),
                        )
                        Text(
                            "${dateTime(record.startMillis)} · 活动时段 ${formatMillis(end - record.startMillis)} · 其中目标应用真实前台 ${formatMillis(linkedMillis)}",
                            color = NumaMuted,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }
        }
    }

    val deleting = pendingDelete
    if (deleting != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除这条活动记录？") },
            text = { Text("只删除你对“${deleting.description}”的用途记录，不改动系统使用时间。") },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        onDelete(deleting.id)
                        pendingDelete = null
                    },
                ) { Text("删除", color = NumaRed) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { pendingDelete = null }) {
                    Text("取消")
                }
            },
        )
    }
}

private fun formatElapsed(millis: Long): String {
    val totalSeconds = millis / 1_000
    val hours = totalSeconds / 3_600
    val minutes = totalSeconds % 3_600 / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d 小时 %02d 分 %02d 秒".format(hours, minutes, seconds)
    } else {
        "%d 分 %02d 秒".format(minutes, seconds)
    }
}

private fun matchingDays(
    rows: List<UsageIntervalEntity>,
    range: TimeRange,
    day: LocalDate,
): Int {
    val (start, end) = rangeBounds(range, day)
    return rows
        .asSequence()
        .filter { it.endMillis > start && it.startMillis < end }
        .flatMap { interval ->
            val zone = ZoneId.systemDefault()
            val first = maxOf(interval.startMillis, start).let { java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
            val last = minOf(interval.endMillis - 1, end - 1).let { java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
            generateSequence(first) { date -> if (date < last) date.plusDays(1) else null }
        }
        .distinct()
        .count()
        .toInt()
}

private fun rangeBounds(
    range: TimeRange,
    day: LocalDate,
): Pair<Long, Long> {
    val zone = ZoneId.systemDefault()
    val today = day
    val firstDay = when (range) {
        TimeRange.Today -> today
        TimeRange.Week -> today.with(java.time.DayOfWeek.MONDAY)
        TimeRange.Month -> today.withDayOfMonth(1)
        TimeRange.Year -> today.withDayOfYear(1)
        TimeRange.All -> LocalDate.ofEpochDay(0)
    }
    val end = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    return firstDay.atStartOfDay(zone).toInstant().toEpochMilli() to end
}

private fun coverageDays(
    range: TimeRange,
    usage: List<UsageIntervalEntity>,
): Int = when (range) {
    TimeRange.Today -> 1
    TimeRange.Week -> LocalDate.now().dayOfWeek.value
    TimeRange.Month -> LocalDate.now().dayOfMonth
    TimeRange.Year -> LocalDate.now().dayOfYear
    TimeRange.All -> {
        val zone = ZoneId.systemDefault()
        val first = usage.minOfOrNull { it.startMillis }
        if (first == null) {
            0
        } else {
            val firstDate = java.time.Instant.ofEpochMilli(first).atZone(zone).toLocalDate()
            (java.time.temporal.ChronoUnit.DAYS.between(firstDate, LocalDate.now(zone)) + 1)
                .coerceAtLeast(1)
                .toInt()
        }
    }
}

private fun activitiesForRange(
    activities: List<ActivityRecordEntity>,
    range: TimeRange,
    day: LocalDate,
): List<ActivityRecordEntity> {
    val (start, end) = rangeBounds(range, day)
    val now = System.currentTimeMillis()
    return activities.filter {
        val activityEnd = it.endMillis ?: now
        activityEnd > start && it.startMillis < end
    }
}

@Composable
private fun MetricExplanation() {
    Row(
        modifier = Modifier.padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "i",
            color = NumaRed,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .background(Color(0xFFFFE8E6), RoundedCornerShape(50))
                .padding(horizontal = 11.dp, vertical = 7.dp),
        )
        Text(
            text = "按系统前台事件估算。日均按有记录的日期计算。跨设备或分屏同时使用时，屏幕时间只计一次，应用合计分别累加。打开次数按前台区间估算。",
            color = NumaMuted,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
    }
}
