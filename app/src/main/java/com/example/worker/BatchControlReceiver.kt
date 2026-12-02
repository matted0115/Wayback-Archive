package com.example.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.WaybackBatchApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Internal-only (exported=false) receiver handling Pause and Cancel actions directly
 * from the active foreground batch notification without needing to open the app.
 */
class BatchControlReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != ACTION_PAUSE_BATCH && action != ACTION_CANCEL_BATCH) return

        val app = context.applicationContext as? WaybackBatchApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_PAUSE_BATCH -> {
                        app.container.settingsStore.setPaused(true)
                    }
                    ACTION_CANCEL_BATCH -> {
                        app.container.settingsStore.setPaused(false)
                        app.container.batchWorkCoordinator.cancel()
                        app.container.archiveRepository.resetInFlightToQueued()
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_PAUSE_BATCH = "com.example.action.PAUSE_BATCH"
        const val ACTION_CANCEL_BATCH = "com.example.action.CANCEL_BATCH"
    }
}
