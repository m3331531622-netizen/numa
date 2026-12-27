package com.numa.study.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.numa.study.data.AppDatabase
import com.numa.study.data.ActivityRecordEntity
import com.numa.study.data.CategoryEntity
import com.numa.study.data.NoteEntity
import com.numa.study.data.UsageAccess
import com.numa.study.data.UsageIntervalEntity
import com.numa.study.data.UsageRepository
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class NumaViewModel(application: Application) : AndroidViewModel(application) {
    private val database = AppDatabase.getInstance(application)
    private val noteDao = database.noteDao()
    private val categoryDao = database.categoryDao()
    private val usageDao = database.usageIntervalDao()
    private val activityDao = database.activityRecordDao()
    private val usageRepository = UsageRepository(application, database)

    val notes: StateFlow<List<NoteEntity>> = noteDao.observeAll()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val categories: StateFlow<List<CategoryEntity>> = categoryDao.observeAll()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val usageIntervals: StateFlow<List<UsageIntervalEntity>> = usageDao.observeAll()
        .map { rows -> withContext(Dispatchers.Default) { normalizeIntervals(migratedRows(application, rows)) } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val activityRecords: StateFlow<List<ActivityRecordEntity>> = activityDao.observeAll()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val usageAccessGranted = MutableStateFlow(UsageAccess.isGranted(application))
    val isRefreshingUsage = MutableStateFlow(false)

    fun addNote(
        title: String,
        content: String,
        subject: String,
        original: NoteEntity? = null,
    ) {
        val cleanTitle = title.trim()
        val cleanContent = content.trim()
        val cleanSubject = subject.trim().ifEmpty { "未分类" }
        if (cleanTitle.isEmpty() || cleanContent.isEmpty()) return

        viewModelScope.launch {
            val now = System.currentTimeMillis()
            database.withTransaction {
                if (cleanSubject != "未分类") {
                    categoryDao.insert(
                        CategoryEntity(
                            id = UUID.randomUUID().toString(),
                            name = cleanSubject,
                            colorArgb = categoryColor(cleanSubject),
                            createdAtEpochMillis = now,
                        ),
                    )
                }
                if (original != null) {
                    noteDao.edit(original.id, cleanTitle, cleanContent, cleanSubject, maxOf(now, original.modified + 1))
                } else noteDao.insert(
                    NoteEntity(
                        id = UUID.randomUUID().toString(),
                        title = cleanTitle,
                        content = cleanContent,
                        subject = cleanSubject,
                        createdAtEpochMillis = now,
                    ),
                )
            }
        }
    }

    fun deleteNote(id: String) {
        viewModelScope.launch {
            database.withTransaction {
                database.removedDao().add(com.numa.study.data.Removed("note", id))
                noteDao.delete(id)
            }
        }
    }

    fun annotateUsage(
        packageName: String,
        appLabel: String,
        startMillis: Long,
        endMillis: Long,
        description: String,
        purpose: String,
    ) {
        val cleanDescription = description.trim()
        val cleanPurpose = purpose.trim().ifEmpty { "未分类" }
        if (cleanDescription.isEmpty() || endMillis <= startMillis) return
        viewModelScope.launch {
            val realIntervals = usageDao.overlapping(packageName, startMillis, endMillis)
            val realMillis = screenMillis(realIntervals, startMillis, endMillis)
            // The selection must be wholly backed by real foreground time.
            if (realMillis < endMillis - startMillis) return@launch
            val now = System.currentTimeMillis()
            activityDao.insert(
                ActivityRecordEntity(
                    id = UUID.randomUUID().toString(),
                    packageName = packageName,
                    appLabel = appLabel,
                    description = cleanDescription,
                    purpose = cleanPurpose,
                    startMillis = startMillis,
                    endMillis = endMillis,
                    createdAtEpochMillis = now,
                ),
            )
        }
    }

    fun deleteActivity(id: String) {
        viewModelScope.launch {
            database.withTransaction {
                database.removedDao().add(com.numa.study.data.Removed("activity", id))
                activityDao.delete(id)
            }
        }
    }

    fun refreshUsage() {
        if (isRefreshingUsage.value) return
        viewModelScope.launch {
            isRefreshingUsage.value = true
            try {
                val granted = usageRepository.hasAccess()
                usageAccessGranted.value = granted
                if (granted) {
                    withContext(Dispatchers.IO) { usageRepository.refreshRecent() }
                }
            } catch (_: SecurityException) {
                usageAccessGranted.value = false
            } finally {
                isRefreshingUsage.value = false
            }
        }
    }

    private fun categoryColor(name: String): Int {
        val palette = intArrayOf(
            0xFFD9252A.toInt(),
            0xFFDF704C.toInt(),
            0xFF4F8065.toInt(),
            0xFF7866A3.toInt(),
            0xFF9B7B54.toInt(),
        )
        return palette[(name.hashCode() and Int.MAX_VALUE) % palette.size]
    }
}
