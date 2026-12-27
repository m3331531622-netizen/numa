package com.numa.study.data

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import java.time.LocalDate
import java.time.ZoneId

/**
 * Builds foreground intervals from lifecycle events. It deliberately does not use
 * UsageStats.totalTimeInForeground: on Android that value can include foreground
 * services that have no visible Activity (updaters, media services and similar work).
 */
class UsageStatsCollector(private val context: Context) {
    private val usageStatsManager =
        context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
    private val packageManager = context.packageManager

    val deviceId: String
        get() = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ANDROID_ID,
        ) ?: "unknown-device"

    fun collectRecent(days: Int): List<UsageIntervalEntity> {
        if (!UsageAccess.isGranted(context)) return emptyList()
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val today = LocalDate.now(zone)
        val windowStart = today
            .minusDays((days - 1).coerceAtLeast(0).toLong())
            .atStartOfDay(zone)
            .toInstant()
            .toEpochMilli()
        // A session may have begun before midnight. Read one extra day and clip it.
        val queryStart = (windowStart - 24 * 60 * 60 * 1000L).coerceAtLeast(0)
        val timeline = ForegroundTimeline()
        val home = homeActivities()
        val events = usageStatsManager.queryEvents(queryStart, now) ?: return emptyList()
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val key = ActivityKey(event.packageName.orEmpty(), event.className.orEmpty())
            val time = event.timeStamp
            when (event.eventType) {
                UsageEvents.Event.SCREEN_INTERACTIVE -> timeline.screen(true, time)
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> timeline.screen(false, time)
                UsageEvents.Event.KEYGUARD_SHOWN -> timeline.keyguard(true, time)
                UsageEvents.Event.KEYGUARD_HIDDEN -> timeline.keyguard(false, time)
                UsageEvents.Event.DEVICE_SHUTDOWN, UsageEvents.Event.DEVICE_STARTUP -> timeline.reset(time)
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    if (key in home.activities || key.className.isEmpty() && key.packageName in home.packages) {
                        timeline.reset(time)
                    } else if (!ignored(event, home)) {
                        timeline.resume(key,time)
                    }
                }
                UsageEvents.Event.ACTIVITY_PAUSED -> timeline.pause(key,time)
                UsageEvents.Event.ACTIVITY_STOPPED -> timeline.stop(key,time)
            }
        }
        val closed = timeline.finish(now)
        val clipped = closed.mapNotNull { interval ->
            val start = maxOf(interval.startMillis, windowStart)
            val end = minOf(interval.endMillis, now)
            if (end - start < MIN_VISIBLE_MILLIS) null else interval.copy(
                startMillis = start,
                endMillis = end,
            )
        }

        val collectedAt = System.currentTimeMillis()
        return clipped
            .groupBy { it.packageName }
            .flatMap { (packageName, packageIntervals) ->
                val resolvedLabel = applicationLabel(packageName)
                mergePackageIntervals(packageIntervals).map { interval ->
                    UsageIntervalEntity(
                        deviceId = deviceId,
                        packageName = packageName,
                        appLabel = resolvedLabel,
                        startMillis = interval.startMillis,
                        endMillis = interval.endMillis,
                        collectedAtEpochMillis = collectedAt,
                    )
                }
            }
            .sortedByDescending { it.startMillis }
    }

    private fun ignored(
        event: UsageEvents.Event,
        home: HomeActivities,
    ): Boolean {
        val packageName = event.packageName
        val className = event.className.orEmpty()
        val activityKey = ActivityKey(packageName.orEmpty(), className)
        return packageName.isNullOrBlank() ||
            packageName == context.packageName ||
            packageName == "com.numa.study" ||
            packageName == "com.android.systemui" ||
            packageName == "com.miui.securitycenter" ||
            activityKey in home.activities ||
            (className.isBlank() && packageName in home.packages)
    }

    private fun mergePackageIntervals(intervals: List<RawInterval>): List<RawInterval> {
        if (intervals.isEmpty()) return emptyList()
        val sorted = intervals.sortedBy { it.startMillis }
        val merged = mutableListOf<RawInterval>()
        var current = sorted.first()

        for (next in sorted.drop(1)) {
            if (next.startMillis <= current.endMillis + MAX_TRANSITION_GAP_MILLIS) {
                current = current.copy(
                    endMillis = maxOf(current.endMillis, next.endMillis),
                )
            } else {
                merged += current
                current = next
            }
        }
        merged += current
        return merged
    }

    private fun applicationLabel(packageName: String): String = try {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        val resolved = launchIntent
            ?.let { packageManager.resolveActivity(it, 0) }
            ?.activityInfo
            ?.loadLabel(packageManager)
            ?.toString()
        resolved?.takeUnless { it.isBlank() || it == packageName }
            ?: packageManager
                .getApplicationLabel(packageManager.getApplicationInfo(packageName, 0))
                .toString()
                .takeUnless { it == packageName }
            ?: packageName
    } catch (_: PackageManager.NameNotFoundException) {
        packageName
    }

    private fun homeActivities(): HomeActivities {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = packageManager
            .queryIntentActivities(homeIntent, PackageManager.MATCH_ALL)
        val packages = resolved.map { it.activityInfo.packageName }.toSet()
        val activities = resolved.map {
            ActivityKey(it.activityInfo.packageName, it.activityInfo.name)
        }.toSet()
        return HomeActivities(packages, activities)
    }

    private data class HomeActivities(
        val packages: Set<String>,
        val activities: Set<ActivityKey>,
    )

    private companion object {
        const val MIN_VISIBLE_MILLIS = 500L
        const val MAX_TRANSITION_GAP_MILLIS = 50L
    }
}
