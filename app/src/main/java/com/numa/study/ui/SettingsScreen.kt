package com.numa.study.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import com.google.zxing.BarcodeFormat
import com.journeyapps.barcodescanner.*
import com.numa.study.ui.theme.*

@Composable
internal fun SettingsScreen(modifier: Modifier) {
    val sync = LanSync.get(LocalContext.current)
    val enabled by sync.enabled.collectAsState()
    val paired by sync.paired.collectAsState()
    val code by sync.qr.collectAsState()
    val status by sync.message.collectAsState()
    val last by sync.last.collectAsState()
    var scanned by remember { mutableStateOf<String?>(null) }
    var forget by remember { mutableStateOf(false) }
    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        scanned = result.contents
    }
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 800.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text("设置", style = MaterialTheme.typography.headlineLarge, color = NumaInk)
            Surface(shape = RoundedCornerShape(26.dp), color = NumaSurface) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("局域网加密同步", style = MaterialTheme.typography.titleMedium)
                        Info("两台设备连接同一 Wi-Fi 并打开 numa 时，同步使用时间、笔记、复习记录、分类和已结束的活动。删除操作也会同步。短暂离开后仍会尝试同步。清掉后台后请重新打开两端，无需重新扫码。")
                        Spacer(Modifier.weight(1f))
                        Switch(checked = enabled, onCheckedChange = sync::enable,
                            colors = SwitchDefaults.colors(checkedTrackColor = NumaRed))
                    }
                    if (enabled) {
                        Text(status, color = NumaInk)
                        if (!paired) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = sync::invite, colors = ButtonDefaults.buttonColors(containerColor = NumaRed)) {
                                    Text("显示配对码")
                                }
                                OutlinedButton(onClick = {
                                    scanner.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                        .setPrompt("扫描另一台设备上的numa配对码").setBeepEnabled(false))
                                }) { Text("扫码配对") }
                            }
                            code?.let { value ->
                                val bitmap = remember(value) {
                                    BarcodeEncoder().encodeBitmap(value, BarcodeFormat.QR_CODE, 640, 640)
                                }
                                Image(bitmap.asImageBitmap(), "设备配对二维码", Modifier.size(248.dp).align(Alignment.CenterHorizontally))
                                Text("两分钟内用自己的另一台设备扫描。请勿分享此码。", color = NumaMuted)
                            }
                        } else {
                            if (last > 0) Text("上次同步  ${dateTime(last)}")
                            if (sync.isConnector) OutlinedButton(onClick = sync::trigger) { Text("立即同步") }
                        }
                    }
                    if (paired) TextButton(onClick = { forget = true }) { Text("解除配对", color = NumaRed) }
                }
            }
            Surface(shape = RoundedCornerShape(26.dp), color = NumaSurface) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("本地备份与合并", style = MaterialTheme.typography.titleMedium)
                        Info("备份含笔记、复习记录和使用明细，请妥善保管。合并时同一笔记保留最近的修改。")
                    }
                    TransferButtons()
                }
            }
            Surface(shape = RoundedCornerShape(26.dp), color = NumaSurface) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("数据分析与提醒", style = MaterialTheme.typography.titleMedium)
                        Info("关闭后仍可手动查看。应用内提醒会在到点或下次打开时弹出。系统可能推迟通知。没有所选日期时按月末发送。")
                    }
                    TimeRange.entries.filter { it != TimeRange.All }.forEach {
                        HorizontalDivider(color = NumaMuted.copy(alpha = 0.12f))
                        DeliveryOptions(it)
                    }
                }
            }
            Text("numa 0.5.2", color = NumaMuted)
        }
    }
    scanned?.let { value ->
        AlertDialog(onDismissRequest = { scanned = null }, title = { Text("与这台设备共享记录？") },
            text = { Text("请确认刚才扫描的是自己设备上显示的配对码。配对后两端会合并私人记录，并同步删除操作。") },
            confirmButton = { TextButton(onClick = { scanned = null; sync.scan(value) }) { Text("配对并同步") } },
            dismissButton = { TextButton(onClick = { scanned = null }) { Text("取消") } })
    }
    if (forget) AlertDialog(onDismissRequest = { forget = false }, title = { Text("解除配对并关闭同步？") },
        text = { Text("已同步的本地记录会保留。") },
        confirmButton = { TextButton(onClick = { sync.forget(); forget = false }) { Text("解除") } },
        dismissButton = { TextButton(onClick = { forget = false }) { Text("取消") } })
}
