package com.atel.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.*
import com.atel.MainActivity
import com.atel.data.AselDatabase
import com.atel.data.Reminder
import com.atel.data.ReminderHistory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.*
import java.util.concurrent.TimeUnit

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val reminderId = inputData.getLong("reminder_id", -1)
            if (reminderId == -1L) return@withContext Result.failure()

            val db = AselDatabase.getInstance(applicationContext)
            val reminders = db.reminderDao().getActiveReminders()
            val reminder = reminders.firstOrNull { it.id == reminderId } ?: return@withContext Result.success()

            // Convert Calendar.DAY_OF_WEEK (Sun=1, Mon=2..Sat=7) to ISO (Mon=1..Sun=7)
            val calDay = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
            val isoDay = if (calDay == Calendar.SUNDAY) 7 else calDay - 1

            if (reminder.days.contains(isoDay.toString())) {
                showNotification(reminder)
                db.reminderDao().updateReminder(reminder.copy(lastTriggered = System.currentTimeMillis()))
            }

            // Reschedule for tomorrow
            schedule(applicationContext, reminder, forceNextDay = true)
            Result.success()
        } catch (e: Exception) {
            Result.failure()
        }
    }

    private fun showNotification(reminder: Reminder) {
        val notificationManager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        // V2 FIX: Geçmişe "pending" olarak kaydet, kullanıcı "Verildi" deyince tamamlanacak
        val db = AselDatabase.getInstance(applicationContext)
        val historyId = CoroutineScope(Dispatchers.IO + SupervisorJob()).launch {
            db.reminderHistoryDao().insertHistory(
                ReminderHistory(
                    reminderId = reminder.id,
                    reminderTitle = reminder.title,
                    reminderType = reminder.type,
                    scheduledTime = System.currentTimeMillis(),
                    completedTime = 0, // Henüz verilmedi
                    status = "pending",
                    notes = ""
                )
            )
        }

        // Ses URI'sini belirle
        val (soundUri, soundKey) = when {
            reminder.randomSound -> {
                // Rastgele ses seç - HER SEFERINDE FARKLI
                val sounds = listOf(
                    "notif_baby_papa", "notif_patrick", "notif_horror", "notif_meow",
                    "notif_kante", "notif_caresiz", "notif_yarab", "notif_ne_diyo", "notif_sweet"
                )
                val randomSound = sounds.random()
                val uri = android.net.Uri.parse("android.resource://${applicationContext.packageName}/raw/$randomSound")
                // Her seferinde farklı channel için timestamp ekle
                uri to "random_${System.currentTimeMillis()}"
            }
            reminder.notificationSound != "default" -> {
                // Seçilen custom ses
                val uri = android.net.Uri.parse("android.resource://${applicationContext.packageName}/raw/${reminder.notificationSound}")
                uri to reminder.notificationSound
            }
            else -> {
                // Telefon varsayılan bildirim sesi
                android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION) to "default"
            }
        }

        // Her bildirim için benzersiz channel - rastgele ses için timestamp'li
        val channelId = "reminder_${reminder.id}_${soundKey}"
        
        // Random sound için eski random channel'ları temizle (100'den fazla olmasın)
        if (reminder.randomSound) {
            val oldChannels = notificationManager.notificationChannels
                .filter { it.id.startsWith("reminder_${reminder.id}_random_") }
                .sortedByDescending { it.id.substringAfterLast("_").toLongOrNull() ?: 0 }
            
            // İlk 5 hariç tümünü sil
            oldChannels.drop(5).forEach { 
                notificationManager.deleteNotificationChannel(it.id) 
            }
        }
        
        val channel = NotificationChannel(
            channelId,
            "Hatırlatma: ${reminder.title}",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "İlaç, vitamin ve bakım hatırlatmaları"
            enableVibration(true)
            setShowBadge(true)
            setSound(soundUri, android.media.AudioAttributes.Builder()
                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                .build()
            )
        }
        notificationManager.createNotificationChannel(channel)

        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_reminders", true)
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            reminder.id.toInt(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        
        // V2 FIX: Verildi ve Atla butonları
        val doneIntent = Intent(applicationContext, ReminderActionReceiver::class.java).apply {
            action = "DONE"
            putExtra("reminder_id", reminder.id)
        }
        val donePending = PendingIntent.getBroadcast(
            applicationContext,
            (reminder.id * 2).toInt(),
            doneIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        
        val skipIntent = Intent(applicationContext, ReminderActionReceiver::class.java).apply {
            action = "SKIP"
            putExtra("reminder_id", reminder.id)
        }
        val skipPending = PendingIntent.getBroadcast(
            applicationContext,
            (reminder.id * 2 + 1).toInt(),
            skipIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("${reminder.icon} ${reminder.title}")
            .setContentText(
                when {
                    reminder.description.isNotEmpty() -> reminder.description
                    reminder.notes.isNotEmpty() -> reminder.notes
                    else -> "Hatırlatma zamanı!"
                }
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setSound(soundUri)
            .setDefaults(NotificationCompat.DEFAULT_VIBRATE or NotificationCompat.DEFAULT_LIGHTS)
            .addAction(android.R.drawable.ic_menu_delete, "Atla", skipPending)
            .addAction(android.R.drawable.ic_menu_save, "Verildi", donePending)
            .build()

        notificationManager.notify(1000 + reminder.id.toInt(), notification)
    }

    companion object {
        fun schedule(context: Context, reminder: Reminder, forceNextDay: Boolean = false) {
            if (!reminder.enabled) return

            val parts = reminder.time.split(":")
            val hour = parts.getOrNull(0)?.toIntOrNull() ?: reminder.hour
            val minute = parts.getOrNull(1)?.toIntOrNull() ?: reminder.minute

            val now = Calendar.getInstance()
            val target = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (forceNextDay || !after(now)) {
                    add(Calendar.DAY_OF_MONTH, 1)
                }
            }

            val delay = (target.timeInMillis - now.timeInMillis).coerceAtLeast(1000L)

            val workRequest = OneTimeWorkRequestBuilder<ReminderWorker>()
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .setInputData(workDataOf("reminder_id" to reminder.id))
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                "reminder_${reminder.id}",
                ExistingWorkPolicy.REPLACE,
                workRequest
            )
        }

        fun cancel(context: Context, reminderId: Long) {
            WorkManager.getInstance(context).cancelUniqueWork("reminder_$reminderId")
        }
    }
}
