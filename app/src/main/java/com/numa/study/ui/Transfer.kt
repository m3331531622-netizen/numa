package com.numa.study.ui

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.room.withTransaction
import com.numa.study.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

@Composable
fun TransferButtons() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    fun transfer(uri: Uri?, export: Boolean) {
        if (uri == null || busy) return
        busy = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val db = AppDatabase.getInstance(context.applicationContext)
                    if (export) exportData(context, uri, db) else mergeData(context, uri, db)
                }
                Toast.makeText(context, if (export) "已导出" else "合并完成，保留本机已有记录", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Toast.makeText(context, "操作失败，请检查文件与存储空间", Toast.LENGTH_LONG).show()
            } finally {
                busy = false
            }
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { transfer(it, true) }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { transfer(it, false) }
    Row {
        TextButton(enabled = !busy, onClick = { save.launch("numa-${System.currentTimeMillis()}.json") }) { Text("导出记录") }
        TextButton(enabled = !busy, onClick = { load.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) { Text("合并其他设备记录") }
    }
}

private suspend fun exportData(context: Context, uri: Uri, db: AppDatabase) {
    val root = snapshot(context, db)
    checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use { it.write(root.toString()) }
}

internal suspend fun snapshot(context: Context, db: AppDatabase, sync: Boolean = false,
    device: String = UsageStatsCollector(context).deviceId,
): JSONObject =
    db.withTransaction {
        val notes = JSONArray()
        val categories = JSONArray()
        val activities = JSONArray()
        val usage = JSONArray()
        db.noteDao().observeAll().first().forEach {
            notes.put(JSONArray(listOf(it.id, it.title, it.content, it.subject, it.createdAtEpochMillis, it.modified)))
        }
        db.categoryDao().observeAll().first().forEach {
            categories.put(JSONArray(listOf(it.id, it.name, it.colorArgb, it.createdAtEpochMillis)))
        }
        db.activityRecordDao().observeAll().first().filter { it.endMillis != null }.forEach {
            activities.put(JSONArray(listOf(it.id, it.packageName, it.appLabel, it.description, it.purpose, it.startMillis, it.endMillis, it.createdAtEpochMillis)))
        }
        normalizeIntervals(migratedRows(context, db.usageIntervalDao().observeAll().first())).forEach {
            if (!sync || it.deviceId == device) usage.put(JSONArray(listOf(it.deviceId, it.packageName, it.appLabel, it.startMillis, it.endMillis, it.collectedAtEpochMillis)))
        }
        JSONObject().put("format", "numa-1").put("notes",notes).put("categories",categories)
            .put("practice", JSONArray(db.practiceDao().observe().first().map { JSONArray(listOf(it.id, it.noteId, it.drawnAt, it.reviewedAt)) }))
            .put("activities",activities).put("usage",usage)
            .apply {
                if (sync) {
                    put("device", device)
                    put("removed", JSONArray(db.removedDao().all().map { JSONArray(listOf(it.kind, it.id)) }))
                }
            }
    }
private suspend fun mergeData(context: Context, uri: Uri, db: AppDatabase) {
    val root = checkNotNull(context.contentResolver.openInputStream(uri)).bufferedReader().use {
        val buffer = CharArray(8192)
        val text = StringBuilder()
        while (true) {
            val count = it.read(buffer)
            if (count < 0) break
            require(text.length + count <= 32_000_000)
            text.append(buffer, 0, count)
        }
        JSONObject(text.toString())
    }
    mergeSnapshot(root, db)
}

internal suspend fun mergeSnapshot(root: JSONObject, db: AppDatabase, localId: String? = null) {
    val source = if (localId != null) root.getString("device") else null
    if (source != null) require(source.isNotBlank() && source != localId && source != "unknown-device")
    require(root.getString("format") == "numa-1")
    fun rows(name: String): Sequence<JSONArray> {
        val array = root.getJSONArray(name)
        return (0 until array.length()).asSequence().map { array.getJSONArray(it) }
    }
    db.withTransaction {
        rows("categories").forEach {
            db.categoryDao().insert(CategoryEntity(it.getString(0), it.getString(1), it.getInt(2), it.getLong(3)))
        }
        rows("notes").forEach {
            db.noteDao().importNew(NoteEntity(it.getString(0), it.getString(1), it.getString(2), it.getString(3), it.getLong(4)))
            db.noteDao().edit(it.getString(0),it.getString(1),it.getString(2),it.getString(3),it.optLong(5,0L))
        }
        if (root.has("practice")) rows("practice").forEach {
            val id = it.getString(0)
            val note = it.getString(1)
            if (db.noteDao().exists(note)) {
                db.practiceDao().add(com.numa.study.data.Practice(id,note,it.getLong(2)))
                if (!it.isNull(3)) db.practiceDao().review(id,it.getLong(3))
            }
        }
        rows("activities").forEach {
            require(it.getLong(5) in 0..it.getLong(6))
            db.activityRecordDao().importNew(ActivityRecordEntity(it.getString(0), if (it.isNull(1)) null else it.getString(1),
                it.getString(2),it.getString(3),it.getString(4),it.getLong(5),it.getLong(6),it.getLong(7)))
        }
        if (source != null) {
            val removed = db.removedDao()
            rows("removed").forEach {
                val kind = it.getString(0)
                require(kind == "note" || kind == "activity")
                removed.add(Removed(kind, it.getString(1)))
            }
            removed.pruneNotes()
            removed.pruneActivities()
            // The peer owns only its own usage rows. Retain older history on partial exports.
            rows("usage").forEach { require(it.getString(0) == source) }
            rows("usage").minOfOrNull { it.getLong(3) }?.let { db.usageIntervalDao().deleteRecent(source, it) }
        }
        rows("usage").chunked(500).forEach { batch ->
            db.usageIntervalDao().importNew(batch.map {
                require(it.getLong(3) >= 0 && it.getLong(4) > it.getLong(3) && it.getLong(4) <= System.currentTimeMillis() + 86400000)
                UsageIntervalEntity(it.getString(0),it.getString(1),it.getString(2),it.getLong(3),it.getLong(4),it.getLong(5))
            })
        }
    }
}
