package com.numa.study.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.room.withTransaction
import com.numa.study.data.*
import com.numa.study.ui.theme.*
import kotlinx.coroutines.launch
import java.util.UUID

internal enum class CardFilter(val label: String) {
    ANY("不限次数"), NEW("从未抽过"), WAITING("抽过未复习"), ONCE("复习一次"), MORE("复习多次"), DRAWN_ONCE("只抽过一次");

    fun accepts(history: List<Practice>): Boolean {
        val reviewed = history.count { it.reviewedAt != null }
        return when (this) {
            ANY -> true
            NEW -> history.isEmpty()
            WAITING -> history.isNotEmpty() && reviewed == 0
            ONCE -> reviewed == 1
            MORE -> reviewed > 1
            DRAWN_ONCE -> history.size == 1
        }
    }
}

@Composable
internal fun StudyCards(notes: List<NoteEntity>) {
    val db = AppDatabase.getInstance(LocalContext.current.applicationContext)
    val dao = db.practiceDao()
    val events by remember(dao) { dao.observe() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val histories = remember(events) { events.groupBy { it.noteId } }
    var subject by rememberSaveable { mutableStateOf<String?>(null) }
    var filter by rememberSaveable { mutableStateOf(CardFilter.ANY) }
    var current by rememberSaveable { mutableStateOf<String?>(null) }
    var reveal by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val candidates = notes.filter {
        (subject == null || it.subject == subject) && filter.accepts(histories[it.id].orEmpty())
    }
    val event = events.find { it.id == current }
    val card = notes.find { it.id == event?.noteId }
    fun draw() {
        val next = candidates.filter { it.id != card?.id }.ifEmpty { candidates }.randomOrNull() ?: return
        val row = Practice(UUID.randomUUID().toString(), next.id, System.currentTimeMillis())
        busy = true
        scope.launch {
            try {
                db.withTransaction {
                    if (db.noteDao().exists(next.id)) dao.add(row)
                }
                reveal = false
                current = row.id
            } finally { busy = false }
        }
    }
    Surface(shape = RoundedCornerShape(26.dp), color = NumaSurface) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("抽卡复习", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                Info("先看标题回想，再翻看内容。每抽一次记一条记录，只有点「已复习」才增加复习次数。")
            }
            Box {
                OutlinedButton(onClick = { expanded = true }) { Text(subject ?: "全部分类混抽") }
                DropdownMenu(expanded, { expanded = false }) {
                    (listOf<String?>(null) + notes.map { it.subject }.distinct()).forEach { name ->
                        DropdownMenuItem(text = { Text(name ?: "全部分类混抽") }, onClick = {
                            subject = name
                            current = null
                            expanded = false
                        })
                    }
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CardFilter.entries.forEach { option ->
                    FilterChip(filter == option, { filter = option; current = null }, label = { Text(option.label) })
                }
            }
            if (card != null && event != null) {
                val history = histories[card.id].orEmpty()
                Text(card.title, style = MaterialTheme.typography.headlineSmall)
                Text("${card.subject} · 抽过 ${history.size} 次 · 复习 ${history.count { it.reviewedAt != null }} 次", color = NumaMuted)
                if (reveal) {
                    Text(card.content)
                    if (event.reviewedAt == null) {
                        TextButton(onClick = { scope.launch { dao.review(event.id, System.currentTimeMillis()) } }) { Text("已复习") }
                    } else Text("本次复习已记录", color = NumaRed)
                } else OutlinedButton(onClick = { reveal = true }) { Text("查看内容") }
            }
            Button(onClick = ::draw, enabled = !busy && candidates.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = NumaRed)) {
                Text(when {
                    notes.isEmpty() -> "先添加笔记"
                    candidates.isEmpty() -> "暂无符合条件的笔记"
                    card == null -> "抽一张 · ${candidates.size} 条可选"
                    else -> "再抽一张"
                })
            }
        }
    }
}
