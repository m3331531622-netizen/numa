package com.numa.study.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.numa.study.ui.theme.NumaInk
import com.numa.study.ui.theme.NumaLine
import com.numa.study.ui.theme.NumaMuted
import com.numa.study.ui.theme.NumaPaper
import com.numa.study.ui.theme.NumaRed
import com.numa.study.ui.theme.NumaRedSoft
import com.numa.study.ui.theme.NumaSurface

enum class NumaDestination(
    val label: String,
    val glyph: String,
) {
    Today("今天", "今"),
    Time("时间", "时"),
    Knowledge("知识", "知"),
    Preferences("设置", "设"),
}

@Composable
fun NumaApp(viewModel: NumaViewModel) {
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val usageIntervals by viewModel.usageIntervals.collectAsStateWithLifecycle()
    val activityRecords by viewModel.activityRecords.collectAsStateWithLifecycle()
    PendingReports(usageIntervals, notes)
    val usageAccessGranted by viewModel.usageAccessGranted.collectAsStateWithLifecycle()
    val isRefreshingUsage by viewModel.isRefreshingUsage.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var destinationName by rememberSaveable { mutableStateOf(NumaDestination.Today.name) }
    val destination = NumaDestination.valueOf(destinationName)
    var editing by remember { mutableStateOf<com.numa.study.data.NoteEntity?>(null) }
    var showAddNote by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshUsage()
    }

    val openUsageSettings = {
        val appSettings = Intent(
            Settings.ACTION_USAGE_ACCESS_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        )
        try {
            context.startActivity(appSettings)
        } catch (_: Exception) {
            context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(NumaPaper),
    ) {
        val wide = maxWidth >= 840.dp
        val expanded = maxWidth >= 1100.dp

        if (wide) {
            Row(Modifier.fillMaxSize()) {
                NumaRail(
                    selected = destination,
                    onSelect = { destinationName = it.name },
                    modifier = Modifier
                        .width(104.dp)
                        .fillMaxHeight()
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                )
                ScreenContent(
                    destination = destination,
                    notes = notes,
                    categories = categories,
                    usage = usageIntervals,
                    allUsage = usageIntervals,
                    usageAccessGranted = usageAccessGranted,
                    isRefreshingUsage = isRefreshingUsage,
                    activities = activityRecords,
                    wide = expanded,
                    onAddNote = { editing = null; showAddNote = true },
                    onRefreshUsage = viewModel::refreshUsage,
                    onOpenUsageSettings = openUsageSettings,
                    onEditNote = { editing = it; showAddNote = true },
                    onDeleteNote = viewModel::deleteNote,
                    onAnnotateUsage = viewModel::annotateUsage,
                    onDeleteActivity = viewModel::deleteActivity,
                    modifier = Modifier
                        .weight(1f)
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                )
            }
        } else {
            Scaffold(
                containerColor = NumaPaper,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    NumaBottomBar(
                        selected = destination,
                        onSelect = { destinationName = it.name },
                    )
                },
            ) { padding ->
                ScreenContent(
                    destination = destination,
                    notes = notes,
                    categories = categories,
                    usage = usageIntervals,
                    allUsage = usageIntervals,
                    usageAccessGranted = usageAccessGranted,
                    isRefreshingUsage = isRefreshingUsage,
                    activities = activityRecords,
                    wide = false,
                    onAddNote = { editing = null; showAddNote = true },
                    onRefreshUsage = viewModel::refreshUsage,
                    onOpenUsageSettings = openUsageSettings,
                    onEditNote = { editing = it; showAddNote = true },
                    onDeleteNote = viewModel::deleteNote,
                    onAnnotateUsage = viewModel::annotateUsage,
                    onDeleteActivity = viewModel::deleteActivity,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .statusBarsPadding(),
                )
            }
        }
    }

    if (showAddNote) {
        AddNoteSheet(
            original = editing,
            categories = categories.map { it.name },
            onDismiss = { showAddNote = false },
            onSave = { title, content, subject ->
                viewModel.addNote(title, content, subject, editing)
                showAddNote = false
            },
        )
    }

}

@Composable
private fun ScreenContent(
    destination: NumaDestination,
    notes: List<com.numa.study.data.NoteEntity>,
    categories: List<com.numa.study.data.CategoryEntity>,
    usage: List<com.numa.study.data.UsageIntervalEntity>,
    allUsage: List<com.numa.study.data.UsageIntervalEntity>,
    usageAccessGranted: Boolean,
    isRefreshingUsage: Boolean,
    activities: List<com.numa.study.data.ActivityRecordEntity>,
    wide: Boolean,
    onAddNote: () -> Unit,
    onRefreshUsage: () -> Unit,
    onOpenUsageSettings: () -> Unit,
    onEditNote: (com.numa.study.data.NoteEntity) -> Unit,
    onDeleteNote: (String) -> Unit,
    onAnnotateUsage: (String, String, Long, Long, String, String) -> Unit,
    onDeleteActivity: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (destination) {
        NumaDestination.Today -> TodayScreen(
            notes = notes,
            usage = usage,
            usageAccessGranted = usageAccessGranted,
            isRefreshingUsage = isRefreshingUsage,
            activities = activities,
            wide = wide,
            onAddNote = onAddNote,
            onRefreshUsage = onRefreshUsage,
            onOpenUsageSettings = onOpenUsageSettings,
            onAnnotateUsage = onAnnotateUsage,
            onDeleteActivity = onDeleteActivity,
            modifier = modifier,
        )

        NumaDestination.Time -> TimeScreen(
            notes = notes,
            usage = allUsage,
            usageAccessGranted = usageAccessGranted,
            isRefreshingUsage = isRefreshingUsage,
            activities = activities,
            wide = wide,
            onRefreshUsage = onRefreshUsage,
            onOpenUsageSettings = onOpenUsageSettings,
            onAnnotateUsage = onAnnotateUsage,
            onDeleteActivity = onDeleteActivity,
            modifier = modifier,
        )

        NumaDestination.Preferences -> SettingsScreen(modifier)
        NumaDestination.Knowledge -> KnowledgeScreen(
            notes = notes,
            categories = categories,
            wide = wide,
            onAddNote = onAddNote,
            onEditNote = onEditNote,
            onDeleteNote = onDeleteNote,
            modifier = modifier,
        )
    }
}

@Composable
private fun NumaBottomBar(
    selected: NumaDestination,
    onSelect: (NumaDestination) -> Unit,
) {
    Surface(
        color = NumaSurface,
        shadowElevation = 14.dp,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NumaDestination.entries.forEach { destination ->
                val active = selected == destination
                Surface(
                    onClick = { onSelect(destination) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(22.dp),
                    color = if (active) NumaRedSoft else Color.Transparent,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 13.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = destination.label,
                            color = if (active) NumaRed else NumaMuted,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NumaRail(
    selected: NumaDestination,
    onSelect: (NumaDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 14.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = NumaRed,
            modifier = Modifier.padding(bottom = 20.dp),
        ) {
            Text(
                text = "n",
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 15.dp, vertical = 12.dp),
            )
        }

        NumaDestination.entries.forEach { destination ->
            val active = selected == destination
            Surface(
                onClick = { onSelect(destination) },
                shape = RoundedCornerShape(22.dp),
                color = if (active) NumaRedSoft else Color.Transparent,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = destination.label,
                        color = if (active) NumaRed else NumaMuted,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}
