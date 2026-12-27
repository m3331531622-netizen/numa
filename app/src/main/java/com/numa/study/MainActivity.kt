package com.numa.study

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.numa.study.data.UsageSyncWorker
import com.numa.study.ui.NumaApp
import com.numa.study.ui.NumaViewModel
import com.numa.study.ui.theme.NumaTheme

class MainActivity : ComponentActivity() {
    override fun onStart() {
        super.onStart()
        com.numa.study.ui.LanSync.get(this).start()
    }

    override fun onStop() {
        com.numa.study.ui.LanSync.get(this).leave()
        super.onStop()
    }
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        com.numa.study.ui.ReportInbox.consume(intent)
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.numa.study.ui.ReportInbox.consume(intent)
        UsageSyncWorker.schedule(applicationContext)
        enableEdgeToEdge()
        setContent {
            NumaTheme {
                val viewModel: NumaViewModel = viewModel()
                NumaApp(viewModel)
            }
        }
    }
}
