package com.numa.study.ui

import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.core.graphics.drawable.toBitmap
import com.numa.study.ui.theme.*
import kotlinx.coroutines.*

@Composable
internal fun Info(message: String, color: Color = NumaMuted) {
    val source = remember { MutableInteractionSource() }
    val hover by source.collectIsHoveredAsState()
    var open by remember { mutableStateOf(false) }
    Box(contentAlignment = Alignment.Center) {
        IconButton(onClick = { open = true }, modifier = Modifier.size(44.dp).semantics { contentDescription = "查看说明" }.hoverable(source)) {
            Box(Modifier.size(20.dp).border(1.dp,color,CircleShape), contentAlignment = Alignment.Center) {
                Text("i",color=color,fontSize=13.sp,lineHeight=15.sp)
            }
        }
        if (hover && !open) Popup(alignment = Alignment.BottomCenter) {
            Surface(Modifier.widthIn(max=290.dp), shape=MaterialTheme.shapes.medium, shadowElevation=5.dp) {
                Text(message,Modifier.padding(14.dp),style=MaterialTheme.typography.bodySmall)
            }
        }
        if (open) AlertDialog(onDismissRequest={ open=false }, text={ Text(message) },
            confirmButton={ TextButton(onClick={ open=false }) { Text("知道了") } })
    }
}

private val aliases = mutableStateMapOf<String,String>()
private fun Context.names() = getSharedPreferences("app_aliases", Context.MODE_PRIVATE)

@Composable
internal fun appName(pkg: String, label: String): String {
    val ctx = LocalContext.current
    if (pkg.isBlank()) return label
    val fallback = if (label.isBlank() || label == pkg || label.matches(Regex("([a-zA-Z0-9_]+\\.){2,}[a-zA-Z0-9_]+")))
        pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() } else label
    val name by produceState(fallback, pkg, label) {
        value = withContext(Dispatchers.IO) {
            val pm = ctx.packageManager
            runCatching {
                val app = pm.getApplicationInfo(pkg, 0)
                pm.getApplicationLabel(app).toString().takeUnless { it == pkg || it.isBlank() }
            }.getOrNull() ?: fallback
        }
    }
    val custom = aliases[pkg] ?: remember(pkg) { ctx.names().getString(pkg, "")!! }
    return custom.ifBlank { name }
}

@Composable
internal fun AppIcon(pkg: String, label: String, small: Boolean = false) {
    val ctx = LocalContext.current
    val icon by produceState<android.graphics.Bitmap?>(null,pkg) {
        value = withContext(Dispatchers.IO) {
            runCatching { val pm = ctx.packageManager
                val icon = pm.getLaunchIntentForPackage(pkg)?.let { pm.resolveActivity(it,0)?.loadIcon(pm) }
                    ?: pm.getApplicationIcon(pkg)
                icon.toBitmap(96,96) }.getOrNull()
        }
    }
    Box(Modifier.size(if (small) 24.dp else 38.dp), contentAlignment=Alignment.Center) {
        val image = icon
        if (image != null) Image(image.asImageBitmap(),null,Modifier.fillMaxSize())
        else Box(Modifier.fillMaxSize().background(NumaRedSoft,CircleShape),contentAlignment=Alignment.Center) {
            Text(label.take(1),color=NumaRed)
        }
    }
}

@Composable
internal fun AppHeading(pkg: String, label: String) {
    val ctx = LocalContext.current
    val name = appName(pkg,label)
    var edit by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    Row(verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        AppIcon(pkg,name)
        Text(name,Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
        TextButton(onClick={ draft=name; edit=true }) { Text("改名") }
    }
    fun save(value: String) {
        ctx.names().edit().putString(pkg,value).apply()
        aliases[pkg]=value
        edit=false
    }
    if (edit) AlertDialog(onDismissRequest={edit=false},title={Text("应用显示名称")},
        text={ Column {
            OutlinedTextField(draft,{ draft=it.take(48) },singleLine=true)
            TextButton(onClick={save("")}) { Text("恢复默认名称") }
        } },
        confirmButton={ TextButton(onClick={save(draft.trim())},enabled=draft.isNotBlank()){Text("保存")} },
        dismissButton={ TextButton(onClick={edit=false}){Text("取消")} })
}

@Composable
internal fun HiddenAppsNote() {
    Text("已隐藏累计使用不足 1 分钟的应用。",color=NumaMuted,style=MaterialTheme.typography.bodySmall)
}
