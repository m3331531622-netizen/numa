package com.numa.study.ui

import android.app.*
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.numa.study.data.*
import com.numa.study.ui.theme.*
import java.time.*
import kotlinx.coroutines.*

@Composable
internal fun PeriodChooser(range: TimeRange, day: LocalDate, today: LocalDate, earliest: LocalDate,
                           choose: (LocalDate) -> Unit) {
    val ctx = LocalContext.current
    var picker by remember(range) { mutableStateOf(false) }
    val current = range.start(today)
    val selected = range.start(day)
    val minimum = range.start(minOf(earliest, today.minusYears(1)))
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            TextButton(onClick={choose(range.shift(day,-1))},enabled=selected>minimum) { Text("上一${range.unit}") }
            TextButton(modifier=Modifier.weight(1f),onClick={
                if (range==TimeRange.Today) {
                    DatePickerDialog(ctx,{_,y,m,d->choose(LocalDate.of(y,m+1,d))},day.year,day.monthValue-1,day.dayOfMonth)
                        .apply { datePicker.maxDate=System.currentTimeMillis() }.show()
                } else picker=true
            }) { Text(range.title(day)) }
            TextButton(onClick={choose(range.shift(day,1))},enabled=selected<current) { Text("下一${range.unit}") }
        }
        if (current != selected) TextButton(onClick={choose(today)}) { Text("回到${range.label}") }
    }
    if (picker) AlertDialog(onDismissRequest={picker=false},title={Text(when(range) { TimeRange.Week -> "选择周次"; TimeRange.Month -> "选择月份"; else -> "选择年份" })},
        text={
            val choices=remember(range,current,minimum) {
                generateSequence(current){range.shift(it,-1)}.takeWhile { it>=minimum }.toList()
            }
            LazyColumn(Modifier.heightIn(max=380.dp)) {
                items(choices) { d ->
                    TextButton(onClick={choose(d);picker=false},modifier=Modifier.fillMaxWidth()) {
                        Text(range.title(d),color=if (d==selected) NumaRed else NumaInk)
                    }
                }
            }
        },confirmButton={TextButton(onClick={picker=false}) { Text("取消") }})
}

@Composable
private fun NumberChoice(title:String, value:Int, count:Int, labels:(Int)->String, set:(Int)->Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick={open=true}) { Text("$title  ${labels(value)}") }
        DropdownMenu(expanded=open,onDismissRequest={open=false},modifier=Modifier.heightIn(max=270.dp)) {
            for (i in 1..count) DropdownMenuItem(text={Text(labels(i))},onClick={set(i);open=false})
        }
    }
}

@Composable
internal fun DeliveryOptions(range:TimeRange) {
    val ctx=LocalContext.current
    var s by remember(range) { mutableStateOf(ctx.schedule(range)) }
    var denied by remember(range) { mutableStateOf(false) }
    fun update(next:Schedule) {
        s=next
        ctx.saveSchedule(range,next)
    }
    val request=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied=!granted
        update(s.copy(notify=granted))
    }
    Column {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text("自动生成${range.unit}报",Modifier.weight(1f))
            Info("关闭时仍可手动查看。仅应用内模式在到点或下次打开时弹出。系统可能推迟通知。月份没有所选日期时按月末发送。")
            Switch(checked=s.enabled,onCheckedChange={ update(s.copy(enabled=it)) })
        }
        if (s.enabled) {
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                FilterChip(!s.notify,{update(s.copy(notify=false))},label={Text("仅应用内")})
                FilterChip(s.notify,{
                    if (Build.VERSION.SDK_INT>=33) request.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    else update(s.copy(notify=true))
                },label={Text("系统通知")})
            }
            if (denied) Text("通知权限未开启，将在应用内显示。")
            if (range==TimeRange.Week) NumberChoice("每周",s.weekday,7,{ "周"+"一二三四五六日"[it-1] }) { update(s.copy(weekday=it)) }
            if (range==TimeRange.Year) NumberChoice("月份",s.month,12,{"${it}月"}){ update(s.copy(month=it)) }
            if (range==TimeRange.Month || range==TimeRange.Year)
                NumberChoice("日期",s.monthDay,31,{if(it==31) "月末" else "${it}日"}){ update(s.copy(monthDay=it)) }
            TextButton(onClick={TimePickerDialog(ctx,{_,h,m->update(s.copy(hour=h,minute=m))},s.hour,s.minute,true).show()}) {
                Text("提醒时间  %02d:%02d".format(s.hour,s.minute))
            }
        }
    }
}

@Composable
internal fun ReportDialog(range:TimeRange, day:LocalDate, usage:List<UsageIntervalEntity>,
                          notes:List<NoteEntity>, activities:List<ActivityRecordEntity>, close:()->Unit) {
    val (start,end)=rangeBounds(range,day)
    val result by produceState<Report?>(null,usage,notes,activities,start,end) {
        value=withContext(Dispatchers.Default) { report(usage,start,end,ZoneId.systemDefault(),notes,activities) }
    }
    AlertDialog(onDismissRequest=close,title={Row(verticalAlignment=Alignment.CenterVertically) {
        Text("数据分析",Modifier.weight(1f))
        Info("跨设备和分屏重叠时段只计算一次。日均按有屏幕记录的天数计算。未采集的日期不当作零使用。")
    }},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Text(range.title(day),color=NumaRed)
            result?.lines(range)?.forEach { Text(it,style=MaterialTheme.typography.bodyLarge) }
            if (range!=TimeRange.All) {
                HorizontalDivider()
                DeliveryOptions(range)
            }
        }
    },confirmButton={TextButton(onClick=close){Text("完成")}})
}

@Composable
internal fun PendingReports(usage:List<UsageIntervalEntity>,notes:List<NoteEntity>,activities:List<ActivityRecordEntity>) {
    val ctx=LocalContext.current
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var show by remember { mutableStateOf<Pair<TimeRange,LocalDate>?>(null) }
    LaunchedEffect(lifecycle,show) {
        if (show==null) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while(isActive) {
                show=ReportInbox.open.value ?: ctx.pendingReport()
                if (show!=null) { ReportInbox.open.value=null; break }
                delay(1500)
            }
        }
    }
    show?.let { ReportDialog(it.first,it.second,usage,notes,activities){show=null} }
}

internal object ReportInbox {
    val open= mutableStateOf<Pair<TimeRange,LocalDate>?>(null)
    fun consume(intent:android.content.Intent?) {
        val name=intent?.getStringExtra("report") ?: return
        open.value=runCatching { TimeRange.valueOf(name) to LocalDate.parse(intent.getStringExtra("date"))
            .also { require(it.year in 1970..LocalDate.now().year && it<=LocalDate.now()) } }.getOrNull()
        intent.removeExtra("report")
    }
}
