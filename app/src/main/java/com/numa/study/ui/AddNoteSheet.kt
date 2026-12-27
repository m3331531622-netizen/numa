package com.numa.study.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.numa.study.ui.theme.NumaInk
import com.numa.study.ui.theme.NumaLine
import com.numa.study.ui.theme.NumaMuted
import com.numa.study.ui.theme.NumaRed
import com.numa.study.ui.theme.NumaRedSoft
import com.numa.study.ui.theme.NumaSurface

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddNoteSheet(
    categories: List<String>,
    onDismiss: () -> Unit,
    onSave: (title: String, content: String, subject: String) -> Unit,
) {
    var title by rememberSaveable { mutableStateOf("") }
    var content by rememberSaveable { mutableStateOf("") }
    var subject by rememberSaveable { mutableStateOf(categories.firstOrNull() ?: "未分类") }
    var customSubject by rememberSaveable { mutableStateOf("") }
    var creatingCategory by rememberSaveable { mutableStateOf(false) }
    val categoryChoices = (listOf("未分类") + categories.filter { it != "未分类" }).distinct()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = NumaSurface,
        shape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp),
        dragHandle = { Spacer(Modifier.padding(top = 12.dp)) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 28.dp),
        ) {
            Text(
                text = "记下刚学会的内容",
                color = NumaInk,
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                text = "先给它一个标题，再写下真正理解了的部分。",
                color = NumaMuted,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 6.dp, bottom = 18.dp),
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("标题") },
                placeholder = { Text("例如：为什么验证误差会突然变大") },
                shape = RoundedCornerShape(22.dp),
                colors = noteFieldColors(),
            )

            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .height(136.dp),
                label = { Text("详细介绍") },
                placeholder = { Text("写下问题的背景、你的理解，以及仍然不确定的地方。") },
                shape = RoundedCornerShape(22.dp),
                colors = noteFieldColors(),
            )

            Text(
                text = "分类",
                color = NumaInk,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(top = 18.dp, bottom = 9.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            ) {
                categoryChoices.forEach { label ->
                    SubjectPill(
                        label = label,
                        selected = !creatingCategory && subject == label,
                        onClick = {
                            creatingCategory = false
                            subject = label
                        },
                    )
                    Spacer(Modifier.padding(horizontal = 4.dp))
                }
                SubjectPill(
                    label = "＋ 自定义",
                    selected = creatingCategory,
                    onClick = { creatingCategory = true },
                )
            }

            if (creatingCategory) {
                OutlinedTextField(
                    value = customSubject,
                    onValueChange = { customSubject = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    singleLine = true,
                    label = { Text("新分类名称") },
                    placeholder = { Text("例如：操作系统、机器学习、科学哲学") },
                    shape = RoundedCornerShape(20.dp),
                    colors = noteFieldColors(),
                )
            }

            val finalSubject = if (creatingCategory) customSubject.trim() else subject
            Button(
                onClick = { onSave(title, content, finalSubject) },
                enabled = title.isNotBlank() && content.isNotBlank() && finalSubject.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 22.dp)
                    .height(56.dp),
                shape = RoundedCornerShape(22.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = NumaRed,
                    contentColor = Color.White,
                ),
            ) {
                Text(
                    text = "保存这条学习记录",
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun noteFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = NumaRed,
    unfocusedBorderColor = NumaLine,
    cursorColor = NumaRed,
    focusedLabelColor = NumaRed,
)

@Composable
private fun SubjectPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    androidx.compose.material3.Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = if (selected) NumaRedSoft else Color(0xFFF4F1EE),
    ) {
        Text(
            text = label,
            color = if (selected) NumaRed else NumaMuted,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
        )
    }
}
