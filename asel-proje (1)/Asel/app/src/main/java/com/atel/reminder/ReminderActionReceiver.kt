package com.atel.reminder

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.atel.data.AselDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * V2 FIX: İlaç hatırlatıcı bildirimlerindeki "Verildi" ve "Atla" butonlarını işler.
 */
class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getLongExtra("reminder_id", -1)
        if (reminderId == -1L) return

        val action = intent.action
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        
        // Bildirimi kapat
        notificationManager.cancel(1000 + reminderId.toInt())

        val db = AselDatabase.getInstance(context)
        CoroutineScope(Dispatchers.IO + SupervisorJob()).launch {
            val histories = db.reminderHistoryDao().getAllHistory()
            val pending = histories
                .filter { it.reminderId == reminderId && it.status == "pending" }
                .maxByOrNull { it.scheduledTime }
            
            if (pending != null) {
                val newStatus = when (action) {
                    "DONE" -> "completed"
                    "SKIP" -> "skipped"
                    else -> "pending"
                }
                
                db.reminderHistoryDao().updateHistory(
                    pending.copy(
                        completedTime = System.currentTimeMillis(),
                        status = newStatus
                    )
                )
            }
        }
    }
}
