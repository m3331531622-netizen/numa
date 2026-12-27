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
        val closed = mutableListOf<RawInterval>()
        val active = mutableMapOf<ActivityKey, ActiveActivity>()
        val home = homeActivities()

        val events = usageStatsManager.queryEvents(queryStart, now) ?: return emptyList()
        val event = UsageEvents.Event()
        var interactive = true
        var locked = false
        while (events.hasNextEvent()) {
            events.getNextEvent(event)

            when (event.eventType) {
                UsageEvents.Event.SCREEN_INTERACTIVE -> interactive = true
                UsageEvents.Event.KEYGUARD_HIDDEN -> locked = false
                UsageEvents.Event.KEYGUARD_SHOWN -> {
                    locked = true
                    closeAll(active, event.timeStamp, closed)
                }
                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.DEVICE_SHUTDOWN,
                -> {
                    interactive = false
                    closeAll(active, event.timeStamp, closed)
                }

                UsageEvents.Event.ACTIVITY_RESUMED,
                -> {
                    if (ActivityKey(event.packageName.orEmpty(), event.className.orEmpty()) in home.activities) {
                        closeAll(active, event.timeStamp, closed)
                    }
                    if (interactive && !locked && !ignored(event, home)) {
                        val key = ActivityKey(event.packageName, event.className.orEmpty())
                        active.putIfAbsent(key, ActiveActivity(event.packageName, event.timeStamp))
                    }
                }

                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED,
                -> {
                    val key = ActivityKey(event.packageName, event.className.orEmpty())
                    active.remove(key)?.let { session ->
                        closed += RawInterval(session.packageName, session.startMillis, event.timeStamp)
                    }
                    if (
                        event.eventType == UsageEvents.Event.ACTIVITY_PAUSED &&
                        event.className.isNullOrEmpty()
                    ) {
                        closePackage(active, event.packageName, event.timeStamp, closed)
                    }
                }
            }
        }

        // The currently visible app has no end event yet. Store its partial interval;
        // a later scan replaces this rolling window with the final end time.
        closeAll(active, now, closed)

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
                mergePackageIntervals(packageIntervals).map { interval ->
                    UsageIntervalEntity(
                        deviceId = deviceId,
                        packageName = packageName,
                        appLabel = applicationLabel(packageName),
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
            packageName == "com.xiaomi.market" ||
            packageName == "com.miui.securitycenter" ||
            activityKey in home.activities ||
            (className.isBlank() && packageName in home.packages)
    }

    private fun closeAll(
        active: MutableMap<ActivityKey, ActiveActivity>,
        endMillis: Long,
        closed: MutableList<RawInterval>,
    ) {
        active.values.forEach { session ->
            if (endMillis > session.startMillis) {
                closed += RawInterval(session.packageName, session.startMillis, endMillis)
            }
        }
        active.clear()
    }

    private fun closePackage(
        active: MutableMap<ActivityKey, ActiveActivity>,
        packageName: String,
        endMillis: Long,
        closed: MutableList<RawInterval>,
    ) {
        val keys = active.keys.filter { it.packageName == packageName }
        keys.forEach { key ->
            active.remove(key)?.let { session ->
                if (endMillis > session.startMillis) {
                    closed += RawInterval(packageName, session.startMillis, endMillis)
                }
            }
        }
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

    private data class ActivityKey(
        val packageName: String,
        val className: String,
    )

    private data class ActiveActivity(
        val packageName: String,
        val startMillis: Long,
    )

    private data class RawInterval(
        val packageName: String,
        val startMillis: Long,
        val endMillis: Long,
    )

    private data class HomeActivities(
        val packages: Set<String>,
        val activities: Set<ActivityKey>,
    )

    private companion object {
        const val MIN_VISIBLE_MILLIS = 500L
        const val MAX_TRANSITION_GAP_MILLIS = 50L
    }
}
