package com.numa.study.ui

import android.app.*
import android.content.Context
import android.content.Intent
import androidx.work.*
import com.numa.study.MainActivity
import com.numa.study.data.*
import java.time.*
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

internal fun Context.reports() = getSharedPreferences("report_delivery",Context.MODE_PRIVATE)
internal fun Context.schedule(r: TimeRange): Schedule = with(reports()) {
    Schedule(getBoolean("$r.on",false),getBoolean("$r.notify",false),getInt("$r.h",20),
        getInt("$r.min",0),getInt("$r.week",7),getInt("$r.day",31),getInt("$r.month",12))
}

internal fun Context.saveSchedule(r: TimeRange, s: Schedule) {
    reports().edit().putBoolean("$r.on",s.enabled).putBoolean("$r.notify",s.notify)
        .putInt("$r.h",s.hour).putInt("$r.min",s.minute).putInt("$r.week",s.weekday)
        .putInt("$r.day",s.monthDay).putInt("$r.month",s.month).remove("$r.pending").apply()
    getSystemService(NotificationManager::class.java).cancel(300+r.ordinal)
    enqueueReport(r,s)
}

private fun Context.enqueueReport(r: TimeRange, s: Schedule, recurring: Boolean = false) {
    val wm = WorkManager.getInstance(this)
    val name = "summary-$r"
    val due = if (s.enabled) s.next(r,ZonedDateTime.now()).toInstant().toEpochMilli() else 0L
    reports().edit().putLong("$r.due",due).apply()
    if (!s.enabled || !s.notify) {
        wm.cancelUniqueWork(name)
        return
    }
    val work = OneTimeWorkRequestBuilder<ReportWorker>()
        .setInputData(workDataOf("range" to r.name, "due" to due))
        .setInitialDelay((due-System.currentTimeMillis()).coerceAtLeast(0),TimeUnit.MILLISECONDS).build()
    val policy = if (recurring) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE
    wm.enqueueUniqueWork(name, policy, work)
}

internal fun Context.pendingReport(): Pair<TimeRange,LocalDate>? {
    val now = System.currentTimeMillis()
    for (r in TimeRange.entries.filter { it != TimeRange.All }) {
        val s = schedule(r)
        if (!s.enabled) continue
        val prefs = reports()
        val due = prefs.getLong("$r.due",0)
        val pending = prefs.getLong("$r.pending",0)
        val stamp = when {
            pending > 0 -> pending
            !s.notify && due in 1..now -> due
            else -> continue
        }
        prefs.edit().remove("$r.pending").apply()
        if (!s.notify) enqueueReport(r,s)
        return r to Instant.ofEpochMilli(stamp).atZone(ZoneId.systemDefault()).toLocalDate()
    }
    return null
}

class ReportWorker(context: Context, params: WorkerParameters): CoroutineWorker(context,params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val ctx = applicationContext
        val range = TimeRange.valueOf(inputData.getString("range") ?: return@withContext Result.failure())
        val due = inputData.getLong("due",0)
        val prefs = ctx.reports()
        val schedule = ctx.schedule(range)
        if (!schedule.enabled || !schedule.notify || prefs.getLong("$range.due",0)!=due) return@withContext Result.success()
        val manager = ctx.getSystemService(NotificationManager::class.java)
        val channel = "numa-reports"
        manager.createNotificationChannel(NotificationChannel(channel,"数据分析",NotificationManager.IMPORTANCE_DEFAULT))
        val date = Instant.ofEpochMilli(due).atZone(ZoneId.systemDefault()).toLocalDate()
        val (start,end) = rangeBounds(range,date)
        val db = AppDatabase.getInstance(ctx)
        try {
            runCatching { UsageRepository(ctx,db).refreshRecent() }
            val rows = normalizeIntervals(migratedRows(ctx,db.usageIntervalDao().observeAll().first()))
            val report = report(rows,start,end,ZoneId.systemDefault(),db.noteDao().observeAll().first(),db.activityRecordDao().observeAll().first())
            val text = report.lines(range).joinToString("\n")
            val id = 300 + range.ordinal
            val intent = Intent(ctx,MainActivity::class.java).apply {
                putExtra("report",range.name)
                putExtra("date",date.toString())
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val tap = PendingIntent.getActivity(ctx,id,intent,PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            ensureActive()
            if (prefs.getLong("$range.due",0)!=due) return@withContext Result.success()
            if (manager.areNotificationsEnabled() && manager.getNotificationChannel(channel).importance != NotificationManager.IMPORTANCE_NONE) {
                manager.notify(id,Notification.Builder(ctx,channel)
                    .setSmallIcon(android.R.drawable.ic_menu_recent_history)
                    .setContentTitle("驽马 · ${range.title(date)}")
                    .setContentText(report.lines(range).first()).setStyle(Notification.BigTextStyle().bigText(text))
                    .setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true).setContentIntent(tap).build())
            } else prefs.edit().putLong("$range.pending",due).apply()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (prefs.getLong("$range.due",0)==due) prefs.edit().putLong("$range.pending",due).apply()
        }
        if (prefs.getLong("$range.due",0)==due) ctx.enqueueReport(range,schedule, recurring = true)
        Result.success()
    }
}
