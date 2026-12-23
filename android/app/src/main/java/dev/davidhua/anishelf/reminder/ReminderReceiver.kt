package dev.davidhua.anishelf.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val entryId = intent.getLongExtra(ReminderScheduler.EXTRA_ENTRY_ID, -1L)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (entryId > 0) {
                    ReminderNotifier.notifyAiringSoon(context, entryId)
                } else {
                    ReminderNotifier.checkAndNotify(context)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
