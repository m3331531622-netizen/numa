package com.numa.study.data

internal data class ActivityKey(val packageName: String, val className: String)
internal data class RawInterval(val packageName: String, val startMillis: Long, val endMillis: Long)

/** UsageEvents exposes class names, but different instances may reuse a class. */
internal class ForegroundTimeline {
    private val active = mutableMapOf<ActivityKey,Long>()
    private val paused = mutableMapOf<ActivityKey,Long>()
    private val waiting = mutableSetOf<ActivityKey>()
    private val intervals = mutableListOf<RawInterval>()
    private var interactive = true
    private var locked = false

    fun resume(key: ActivityKey, time: Long) {
        if (interactive && !locked) active.putIfAbsent(key,time)
        else waiting.add(key)
    }

    fun pause(key: ActivityKey, time: Long) {
        if (key.className.isEmpty()) {
            (active.keys + waiting).filter { it.packageName == key.packageName }.forEach { close(it,time) }
        } else close(key,time)
        paused[key] = time
    }

    fun stop(key: ActivityKey, time: Long) {
        // A delayed stop for the previous instance can arrive just after a new resume.
        val previous = paused.remove(key)
        val resumed = active[key]
        if (previous != null && resumed != null && previous <= resumed && time - previous in 0..10000L) return
        close(key,time)
    }

    private fun close(key: ActivityKey, time: Long) {
        waiting.remove(key)
        val start = active.remove(key) ?: return
        if (time > start) intervals.add(RawInterval(key.packageName,start,time))
    }

    fun reset(time: Long) {
        active.keys.toList().forEach { close(it,time) }
        waiting.clear()
        paused.clear()
    }

    fun screen(on: Boolean, time: Long) {
        interactive = on
        if (!on) reset(time) else restore(time)
    }

    fun keyguard(shown: Boolean, time: Long) {
        locked = shown
        if (shown) reset(time) else restore(time)
    }

    private fun restore(time: Long) {
        if (!interactive || locked) return
        waiting.forEach { active[it] = time }
        waiting.clear()
    }

    fun finish(time: Long): List<RawInterval> {
        reset(time)
        return intervals
    }
}
