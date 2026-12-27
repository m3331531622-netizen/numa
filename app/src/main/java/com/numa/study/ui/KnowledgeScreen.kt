package com.numa.study.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.numa.study.data.CategoryEntity
import com.numa.study.data.NoteEntity
import com.numa.study.ui.theme.NumaInk
import com.numa.study.ui.theme.NumaMuted
import com.numa.study.ui.theme.NumaRed
import com.numa.study.ui.theme.NumaRedSoft
import com.numa.study.ui.theme.NumaSurface

@Composable
fun KnowledgeScreen(
    notes: List<NoteEntity>,
    categories: List<CategoryEntity>,
    wide: Boolean,
    onAddNote: () -> Unit,
    onDeleteNote: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showLibrary by rememberSaveable { mutableStateOf(false) }

    if (showLibrary) {
        KnowledgeLibrary(
            notes = notes,
            categories = categories,
            wide = wide,
            onBack = { showLibrary = false },
            onDeleteNote = onDeleteNote,
            modifier = modifier,
        )
    } else {
        KnowledgeHome(
            notes = notes,
            wide = wide,
            onAddNote = onAddNote,
            onOpenLibrary = { showLibrary = true },
            modifier = modifier,
        )
    }
}

@Composable
private fun KnowledgeHome(
    notes: List<NoteEntity>,
    wide: Boolean,
    onAddNote: () -> Unit,
    onOpenLibrary: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item {
                Column {
                    Text(
                        text = "知识",
                        color = NumaInk,
                        style = MaterialTheme.typography.headlineLarge,
                    )
                    Text(
                        text = "重要的时候记下，需要的时候再找到。",
                        color = NumaMuted,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            item {
                Surface(
                    shape = RoundedCornerShape(30.dp),
                    color = NumaSurface,
                    shadowElevation = 2.dp,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                    ) {
                        Text(
                            text = "到期复习",
                            color = NumaInk,
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = "当前还没有制作知识卡片。知识卡片功能接入以后，这里只显示真正到期的内容，不再填充演示题。",
                            color = NumaMuted,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 9.dp),
                        )
                    }
                }
            }
            item {
                Surface(
                    onClick = onAddNote,
                    shape = RoundedCornerShape(27.dp),
                    color = Color(0xFFF0ECE8),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 19.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "记录刚学会的内容",
                                color = NumaInk,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "标题、详细说明和自定义分类",
                                color = NumaMuted,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                        Text("记一笔", color = NumaRed, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            item {
                Surface(
                    onClick = onOpenLibrary,
                    shape = RoundedCornerShape(30.dp),
                    color = NumaSurface,
                    shadowElevation = 2.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "知识库",
                                color = NumaInk,
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(
                                text = if (notes.isEmpty()) "还没有学习记录" else "${notes.size} 条学习记录，按分类整理",
                                color = NumaMuted,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(top = 5.dp),
                            )
                        }
                        Text(
                            text = "进入 ›",
                            color = NumaRed,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KnowledgeLibrary(
    notes: List<NoteEntity>,
    categories: List<CategoryEntity>,
    wide: Boolean,
    onBack: () -> Unit,
    onDeleteNote: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedCategory by rememberSaveable { mutableStateOf("全部") }
    var pendingDelete by androidx.compose.runtime.remember {
        mutableStateOf<NoteEntity?>(null)
    }
    val visibleNotes = if (selectedCategory == "全部") {
        notes
    } else {
        notes.filter { it.subject == selectedCategory }
    }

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
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        onClick = onBack,
                        shape = RoundedCornerShape(50),
                        color = Color(0xFFEAE6E2),
                    ) {
                        Text(
                            text = "‹ 返回",
                            color = NumaInk,
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        )
                    }
                    Text(
                        text = "知识库",
                        color = NumaInk,
                        style = MaterialTheme.typography.headlineLarge,
                        modifier = Modifier.padding(start = 14.dp),
                    )
                }
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val choices = listOf("全部", "未分类") + categories.map { it.name }
                    choices.distinct().forEach { category ->
                        Surface(
                            onClick = { selectedCategory = category },
                            shape = RoundedCornerShape(50),
                            color = if (selectedCategory == category) NumaInk else NumaRedSoft,
                        ) {
                            Text(
                                text = category,
                                color = if (selectedCategory == category) Color.White else NumaRed,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
            if (visibleNotes.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = NumaSurface,
                        shadowElevation = 1.dp,
                    ) {
                        Text(
                            text = if (notes.isEmpty()) "这里会保存你写下的标题和详细说明。" else "这个分类里还没有记录。",
                            color = NumaMuted,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 34.dp, horizontal = 20.dp),
                        )
                    }
                }
            } else {
                visibleNotes.forEach { note ->
                    item(key = note.id) {
                        LibraryNoteCard(
                            note = note,
                            onDelete = { pendingDelete = note },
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
            title = { Text("删除这条学习记录？") },
            text = { Text("将永久删除“${deleting.title.ifBlank { "一条学习记录" }}”及其详细说明，不能撤销。") },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        onDeleteNote(deleting.id)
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

@Composable
private fun LibraryNoteCard(
    note: NoteEntity,
    onDelete: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(27.dp),
        color = NumaSurface,
        shadowElevation = 1.dp,
    ) {
        Column(Modifier.padding(19.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = NumaRedSoft,
                ) {
                    Text(
                        text = note.subject,
                        color = NumaRed,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                Surface(
                    onClick = onDelete,
                    shape = RoundedCornerShape(50),
                    color = Color(0xFFF0ECE8),
                ) {
                    Text(
                        text = "删除",
                        color = NumaMuted,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
            Text(
                text = note.title.ifBlank { "一条学习记录" },
                color = NumaInk,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 13.dp),
            )
            Text(
                text = java.time.Instant.ofEpochMilli(note.createdAtEpochMillis)
                    .atZone(java.time.ZoneId.systemDefault())
                    .format(java.time.format.DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm")),
                color = NumaMuted,
                style = MaterialTheme.typography.bodySmall,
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
