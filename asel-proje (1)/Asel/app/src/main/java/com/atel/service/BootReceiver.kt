package com.atel.service

import android.app.*
import android.content.*
import com.atel.MainActivity
import com.atel.core.AselSettings
import com.atel.core.Role
import com.atel.core.PrefsKV

/**
 * Android 14+ mikrofon servisinin açılışta arka plandan başlatılmasına izin vermez.
 * Bu yüzden ebeveyn telefonu kendiliğinden döner, bebek telefonu ise dokunmanızı ister.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val s = AselSettings(PrefsKV(context))
        if (!s.autoStart || !s.wantRunning) return
        when (s.role) {
            Role.PARENT -> context.startForegroundService(Intent(context, ParentService::class.java))
            Role.BABY -> askToResume(context)
            Role.NONE -> Unit
        }
    }

    private fun askToResume(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("resume", "Dinlemeye devam", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(c, 10, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        nm.notify(10, Notification.Builder(c, "resume")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Atel şu an dinlemiyor")
            .setContentText("Dinlemeyi yeniden başlatmak için dokunun.")
            .setContentIntent(open).setAutoCancel(true).build())
    }
}
