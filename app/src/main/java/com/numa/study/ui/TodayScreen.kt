package com.numa.study.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.numa.study.data.NoteEntity
import com.numa.study.data.ActivityRecordEntity
import com.numa.study.data.UsageIntervalEntity
import com.numa.study.ui.theme.NumaInk
import com.numa.study.ui.theme.NumaLine
import com.numa.study.ui.theme.NumaMuted
import com.numa.study.ui.theme.NumaRed
import com.numa.study.ui.theme.NumaRedDeep
import com.numa.study.ui.theme.NumaRedSoft
import com.numa.study.ui.theme.NumaSurface
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TodayScreen(
    notes: List<NoteEntity>,
    usage: List<UsageIntervalEntity>,
    usageAccessGranted: Boolean,
    isRefreshingUsage: Boolean,
    activities: List<ActivityRecordEntity>,
    wide: Boolean,
    onAddNote: () -> Unit,
    onRefreshUsage: () -> Unit,
    onOpenUsageSettings: () -> Unit,
    onAnnotateUsage: (String, String, Long, Long, String, String) -> Unit,
    onDeleteActivity: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val zone = ZoneId.systemDefault()
    val todayStart = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
    val dailyScreen = screenMillis(usage, todayStart, System.currentTimeMillis())
    val usageSummary = summarizeIntervals(usage, todayStart, System.currentTimeMillis())
    var selectedPackage by remember { mutableStateOf<String?>(null) }
    if (wide) {
        Row(
            modifier = modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Center,
        ) {
            LazyColumn(
                modifier = Modifier
                    .weight(1.55f)
                    .fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 34.dp,
                    top = 28.dp,
                    bottom = 36.dp,
                    end = 18.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                item { TodayHeader() }
                item {
                    UsageArea(
                        usage = usageSummary, totalMillis = dailyScreen,
                        granted = usageAccessGranted,
                        refreshing = isRefreshingUsage,
                        onRefresh = onRefreshUsage,
                        onOpenSettings = onOpenUsageSettings,
                        onAppClick = { selectedPackage = it.packageName },
                    )
                }
            }
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 18.dp,
                    top = 28.dp,
                    bottom = 36.dp,
                    end = 34.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                item { MemoryPrompt(onAddNote) }
                item { NotesSection(notes) }
            }
        }
    } else {
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 20.dp,
                top = 22.dp,
                bottom = 34.dp,
                end = 20.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            item { TodayHeader() }
            item {
                UsageArea(
                    usage = usageSummary, totalMillis = dailyScreen,
                    granted = usageAccessGranted,
                    refreshing = isRefreshingUsage,
                    onRefresh = onRefreshUsage,
                    onOpenSettings = onOpenUsageSettings,
                    onAppClick = { selectedPackage = it.packageName },
                )
            }
            item { MemoryPrompt(onAddNote) }
            item { NotesSection(notes) }
        }
    }

    val detail = selectedPackage?.let { packageName ->
        usageSummary.firstOrNull { it.packageName == packageName }
    }
    if (detail != null) {
        val sessions = usage
            .filter {
                it.packageName == detail.packageName &&
                    it.endMillis > todayStart &&
                    it.startMillis < System.currentTimeMillis()
            }
            .map {
                it.copy(
                    startMillis = maxOf(it.startMillis, todayStart),
                    endMillis = minOf(it.endMillis, System.currentTimeMillis()),
                )
            }
            .sortedBy { it.startMillis }
        AppUsageDetailSheet(
            packageName = detail.packageName,
            appLabel = detail.appLabel,
            sessions = sessions,
            openingCount = usage.count { it.packageName == detail.packageName && it.startMillis >= todayStart && it.startMillis < System.currentTimeMillis() },
            annotations = activities.filter { it.packageName == detail.packageName },
            onDismiss = { selectedPackage = null },
            onSaveAnnotation = onAnnotateUsage,
            onDeleteAnnotation = onDeleteActivity,
        )
    }
}

@Composable
private fun TodayHeader() {
    val dateText = LocalDate.now().format(
        DateTimeFormatter.ofPattern("M 月 d 日 · EEEE", Locale.SIMPLIFIED_CHINESE),
    )
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = "驽马",
            color = NumaInk,
            style = MaterialTheme.typography.headlineLarge,
        )
        Text(
            text = dateText,
            color = NumaMuted,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun UsageArea(
    totalMillis: Long,
    usage: List<AppUsageSummary>,
    granted: Boolean,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onAppClick: (AppUsageSummary) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (!granted) {
            UsagePermissionCard(
                refreshing = refreshing,
                onOpenSettings = onOpenSettings,
            )
        } else {
            UsageHero(totalMillis = totalMillis, usage = usage, refreshing = refreshing, onRefresh = onRefresh)
            if (usage.isNotEmpty()) {
                UsageSection(usage, onAppClick)
            }
        }
    }
}

@Composable
private fun UsagePermissionCard(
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
                text = "还没有读取本机使用情况",
                color = NumaInk,
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = "开启系统的“使用情况访问”后，驽马会读取应用进入前台的时长。不会读取屏幕内容、文字或键盘输入，也不会把后台播放音频算作使用时间。",
                color = NumaMuted,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 9.dp),
            )
            Button(
                onClick = onOpenSettings,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp),
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NumaRed),
                enabled = !refreshing,
            ) {
                Text("去系统授权使用情况访问")
            }
        }
    }
}

@Composable
private fun UsageHero(
    totalMillis: Long,
    usage: List<AppUsageSummary>,
    refreshing: Boolean,
    onRefresh: () -> Unit,
) {

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(32.dp))
            .background(Brush.linearGradient(listOf(NumaRed, NumaRedDeep)))
            .padding(horizontal = 24.dp, vertical = 24.dp),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(130.dp)
                .background(Color.White.copy(alpha = 0.06f), CircleShape),
        )
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "今天的时间",
                    color = Color.White.copy(alpha = 0.82f),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    onClick = onRefresh,
                    enabled = !refreshing,
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.16f),
                ) {
                    Text(
                        text = if (refreshing) "正在读取…" else "刷新",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                    )
                }
            }
            Text(
                text = formatMillis(totalMillis),
                color = Color.White,
                style = MaterialTheme.typography.displayLarge,
                modifier = Modifier.padding(top = 18.dp),
            )
            Text(
                text = "由应用界面进入、暂停和退出事件统计",
                color = Color.White.copy(alpha = 0.80f),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                text = if (usage.isEmpty()) {
                    "今天还没有记录到前台应用，稍后可以刷新。"
                } else {
                    "今天记录到 ${usage.size} 个真正显示过界面的应用；后台服务不计时。"
                },
                color = Color.White.copy(alpha = 0.72f),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(top = 18.dp),
            )
        }
    }
}

@Composable
private fun UsageSection(
    usage: List<AppUsageSummary>,
    onAppClick: (AppUsageSummary) -> Unit,
) {
    Column {
        SectionTitle(
            title = "今天用了什么",
            caption = "真实读取 · 按应用列出",
        )
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = NumaSurface,
            shadowElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
        ) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
                usage.forEachIndexed { index, item ->
                    UsageRow(item, onClick = { onAppClick(item) })
                    if (index != usage.lastIndex) {
                        androidx.compose.material3.HorizontalDivider(
                            color = NumaLine,
                            modifier = Modifier.padding(start = 54.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UsageRow(
    item: AppUsageSummary,
    onClick: () -> Unit,
) {
    val colors = listOf(
        Color(0xFFFCE3E2),
        Color(0xFFFFECDC),
        Color(0xFFE3F0E8),
        Color(0xFFE9E6F4),
        Color(0xFFF0ECE8),
    )
    val initial = item.appLabel.firstOrNull()?.toString() ?: "应"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(colors[(item.packageName.hashCode() and Int.MAX_VALUE) % colors.size], RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(initial, color = NumaInk, fontWeight = FontWeight.Bold)
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
        ) {
            Text(
                text = item.appLabel,
                color = NumaInk,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "本机 · ${item.packageName}",
                color = NumaMuted,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = formatMillis(item.foregroundMillis),
            color = NumaInk,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun MemoryPrompt(onAddNote: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = NumaSurface,
        shadowElevation = 2.dp,
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(
                text = "怕忘，就先记下",
                color = NumaInk,
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = "写清标题和来龙去脉。分类随时可以新建，不必先把知识塞进固定盒子。",
                color = NumaMuted,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 6.dp, bottom = 18.dp),
            )
            Button(
                onClick = onAddNote,
                shape = RoundedCornerShape(20.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NumaRed),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "＋  记下一件刚学会的事",
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun NotesSection(notes: List<NoteEntity>) {
    Column {
        SectionTitle(
            title = "今日所学",
            caption = if (notes.isEmpty()) "还没有记录" else "共 ${notes.size} 条",
        )
        if (notes.isEmpty()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                shape = RoundedCornerShape(28.dp),
                color = NumaSurface,
                shadowElevation = 2.dp,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "今天的第一点收获，会在这里形成一条完整记录。",
                        color = NumaMuted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                notes.forEach { note -> NoteCard(note) }
            }
        }
    }
}

@Composable
private fun NoteCard(note: NoteEntity) {
    val time = Instant.ofEpochMilli(note.createdAtEpochMillis)
        .atZone(ZoneId.systemDefault())
        .toLocalTime()
        .format(DateTimeFormatter.ofPattern("HH:mm"))
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        color = NumaSurface,
        shadowElevation = 2.dp,
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = NumaRedSoft,
                ) {
                    Text(
                        text = note.subject,
                        color = NumaRed,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(time, color = NumaMuted, style = MaterialTheme.typography.labelMedium)
            }
            Text(
                text = note.title.ifBlank { "一条学习记录" },
                color = NumaInk,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 13.dp),
            )
            Text(
                text = note.content,
                color = NumaMuted,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = 7.dp),
            )
        }
    }
}

@Composable
internal fun SectionTitle(
    title: String,
    caption: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(
            text = title,
            color = NumaInk,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = caption,
            color = NumaMuted,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

fun formatMillis(millis: Long): String {
    if (millis in 1..999) return "不足 1 秒"
    if (millis in 1000..59_999) return "${millis / 1000} 秒"
    val minutes = (millis / 60_000L).coerceAtLeast(0).toInt()
    return formatDuration(minutes)
}
