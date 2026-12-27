package com.numa.study.ui

fun formatDuration(minutes: Int): String {
    val hours = minutes / 60
    val remainder = minutes % 60
    return when {
        hours == 0 -> "${remainder} 分钟"
        remainder == 0 -> "${hours} 小时"
        else -> "${hours} 小时 ${remainder} 分"
    }
}
