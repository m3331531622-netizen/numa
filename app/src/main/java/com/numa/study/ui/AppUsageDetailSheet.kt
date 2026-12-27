package com.numa.study.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.numa.study.data.ActivityRecordEntity
import com.numa.study.data.UsageIntervalEntity
import com.numa.study.ui.theme.NumaInk
import com.numa.study.ui.theme.NumaMuted
import com.numa.study.ui.theme.NumaRed
import com.numa.study.ui.theme.NumaRedSoft
import com.numa.study.ui.theme.NumaSurface
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppUsageDetailSheet(
    packageName: String,
    appLabel: String,
    sessions: List<UsageIntervalEntity>,
    openingCount: Int = sessions.size,
    periodLabel: String = "今天",
    averageOverDays: Int? = null,
    annotations: List<ActivityRecordEntity>,
    onDismiss: () -> Unit,
    onSaveAnnotation: (
        packageName: String,
        appLabel: String,
        startMillis: Long,
        endMillis: Long,
        description: String,
        purpose: String,
    ) -> Unit,
    onDeleteAnnotation: (String) -> Unit,
) {
    var mode by remember { mutableStateOf("details") }
    var selectedSession by remember { mutableIntStateOf(0) }
    val session = sessions.getOrNull(selectedSession)
    val total = sessions.sumOf { it.endMillis - it.startMillis }
    val groups = remember(sessions) { groupNearbySessions(sessions) }
    val sessionIndices = remember(sessions) { sessions.withIndex().associate { it.value to it.index } }
    val opens = openingCount
    val metrics = if (averageOverDays == null) {
        "估计打开 $opens 次"
    } else {
        val periodDays = averageOverDays.coerceAtLeast(1)
        val dailyOpens = String.format(java.util.Locale.getDefault(), "%.1f", opens.toDouble() / periodDays)
        "有记录日均 ${formatMillis(total / periodDays)} · 日均打开约 $dailyOpens 次"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = NumaSurface,
        shape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 30.dp),
        ) {
            Text(appLabel, style = MaterialTheme.typography.headlineMedium)
            Text(
                "前台合计 ${formatMillis(total)} · ${groups.size} 个区间\n$metrics",
                color = NumaMuted,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Choice("使用情况", mode == "details") { mode = "details" }
                Choice("记录用途", mode == "annotate") { mode = "annotate" }
            }

            if (mode == "details") {
                Text(
                    "${periodLabel}实际使用区间",
                    color = NumaInk,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 20.dp, bottom = 8.dp),
                )
                groups.forEach { group ->
                    val item = group.first()
                    val index = sessionIndices.getValue(item)
                    Surface(
                        onClick = {
                            selectedSession = index
                            mode = "annotate"
                        },
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFFF3F0ED),
                        modifier = Modifier.padding(bottom = 8.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 15.dp, vertical = 13.dp),
                        ) {
                            Text(
                                "${dateTime(item.startMillis)} — ${dateTime(group.last().endMillis)}",
                                color = NumaInk,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                formatMillis(group.sumOf { it.endMillis - it.startMillis }),
                                color = NumaRed,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
                val matched = annotations.filter { annotation ->
                    annotation.endMillis != null &&
                        sessions.any {
                            annotation.startMillis < it.endMillis && annotation.endMillis > it.startMillis
                        }
                }
                if (matched.isNotEmpty()) {
                    Text(
                        "已经记录的用途",
                        color = NumaInk,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
                    )
                    matched.forEach { annotation ->
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = NumaRedSoft,
                            modifier = Modifier.padding(bottom = 8.dp),
                        ) {
                            Column(Modifier.padding(14.dp)) {
                                Row {
                                    Text(
                                        "${annotation.purpose} · ${annotation.description}",
                                        color = NumaInk,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Surface(
                                        onClick = { onDeleteAnnotation(annotation.id) },
                                        shape = RoundedCornerShape(50),
                                        color = Color.White.copy(alpha = 0.72f),
                                    ) {
                                        Text(
                                            "删除",
                                            color = NumaMuted,
                                            style = MaterialTheme.typography.labelMedium,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                        )
                                    }
                                }
                                Text(
                                    "${dateTime(annotation.startMillis)} — ${time(annotation.endMillis ?: annotation.startMillis)}",
                                    color = NumaMuted,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(top = 5.dp),
                                )
                            }
                        }
                    }
                }
                Surface(
                    onClick = {
                        selectedSession = 0
                        mode = "annotate"
                    },
                    shape = RoundedCornerShape(22.dp),
                    color = NumaInk,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                ) {
                    Text(
                        "＋ 为其中一段使用记录：我刚才在干什么",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 15.dp),
                    )
                }
            } else if (session != null) {
                Text(
                    "先选真实区间，再拖动进度条。选区不可能超过该应用的实际前台时间。",
                    color = NumaMuted,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 18.dp),
                )
                Row(
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    sessions.forEachIndexed { index, item ->
                        Choice(
                            label = "${index + 1} · ${dateTime(item.startMillis)}",
                            selected = selectedSession == index,
                        ) { selectedSession = index }
                    }
                }
                SessionAnnotationEditor(
                    session = session,
                    onSave = { start, end, description, purpose ->
                        onSaveAnnotation(
                            packageName,
                            appLabel,
                            start,
                            end,
                            description,
                            purpose,
                        )
                        onDismiss()
                    },
                )
            }
        }
    }
}

@Composable
private fun SessionAnnotationEditor(
    session: UsageIntervalEntity,
    onSave: (Long, Long, String, String) -> Unit,
) {
    val duration = (session.endMillis - session.startMillis).coerceAtLeast(1)
    var range by remember(session.startMillis, session.endMillis) {
        mutableStateOf(0f..duration.toFloat())
    }
    var description by remember(session.startMillis) { mutableStateOf("") }
    var purpose by remember(session.startMillis) { mutableStateOf("学习") }
    val selectedStart = session.startMillis + range.start.toLong()
    val selectedEnd = session.startMillis + range.endInclusive.toLong()

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFFF3F0ED),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                "${dateTime(selectedStart)} — ${time(selectedEnd)}",
                color = NumaInk,
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                "已选真实使用 ${formatMillis(selectedEnd - selectedStart)} / 本段共 ${formatMillis(duration)}",
                color = NumaRed,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = 3.dp),
            )
            RangeSlider(
                value = range,
                onValueChange = { value ->
                    val start = value.start.coerceIn(0f, duration.toFloat())
                    range = start..value.endInclusive.coerceIn(start, duration.toFloat())
                },
                valueRange = 0f..duration.toFloat(),
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }

    OutlinedTextField(
        value = description,
        onValueChange = { description = it },
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .height(96.dp),
        label = { Text("刚才在干什么") },
        placeholder = { Text("例如：刷视频；在浏览器看机器学习课程") },
        shape = RoundedCornerShape(20.dp),
    )
    Text(
        "用途标签",
        color = NumaInk,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(top = 12.dp, bottom = 7.dp),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("学习", "娱乐", "工作", "社交").forEach { label ->
            Choice(label, purpose == label) { purpose = label }
        }
    }
    OutlinedTextField(
        value = purpose,
        onValueChange = { purpose = it },
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        singleLine = true,
        label = { Text("自定义用途") },
        shape = RoundedCornerShape(20.dp),
    )
    Button(
        onClick = {
            onSave(selectedStart, selectedEnd, description, purpose)
        },
        enabled = description.trim().isNotEmpty() &&
            purpose.trim().isNotEmpty() &&
            range.endInclusive > range.start,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 8.dp)
            .height(54.dp),
        shape = RoundedCornerShape(20.dp),
        colors = ButtonDefaults.buttonColors(containerColor = NumaRed),
    ) {
        Text("保存到这段真实使用区间")
    }
}

@Composable
private fun Choice(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(17.dp),
        color = if (selected) NumaRedSoft else Color(0xFFF0ECE8),
    ) {
        Text(
            label,
            color = if (selected) NumaRed else NumaInk,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
        )
    }
}

private fun time(millis: Long): String =
    Instant.ofEpochMilli(millis)
        .atZone(ZoneId.systemDefault())
        .toLocalTime()
        .format(DateTimeFormatter.ofPattern("HH:mm:ss"))

internal fun dateTime(millis: Long): String =
    Instant.ofEpochMilli(millis)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm:ss"))

internal fun groupNearbySessions(sessions: List<UsageIntervalEntity>): List<List<UsageIntervalEntity>> =
    sessions.groupBy { it.deviceId }.values.flatMap { deviceSessions ->
        val groups = mutableListOf<MutableList<UsageIntervalEntity>>()
        for (session in deviceSessions.sortedBy { it.startMillis }) {
            val previous = groups.lastOrNull()
            if (previous != null && session.startMillis - previous.last().endMillis <= 5 * 60_000L) {
                previous.add(session)
            } else {
                groups.add(mutableListOf(session))
            }
        }
        groups
    }.sortedBy { it.first().startMillis }
