package com.dhruvaxtechnologies.currentpulse.sync

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.dhruvaxtechnologies.currentpulse.CurrentPulseApp
import com.dhruvaxtechnologies.currentpulse.R
import com.dhruvaxtechnologies.currentpulse.ui.MainActivity
import kotlinx.coroutines.launch

object Notifier {
    const val CH_DAILY = "daily"
    const val CH_WEEKLY = "weekly"
    const val ID_DAILY = 1001
    const val ID_WEEKLY = 1002
    const val EXTRA_OPEN = "open"         // "today" | "weekly"
    const val ACTION_SNOOZE = "com.dhruvaxtechnologies.currentpulse.SNOOZE"
    const val ACTION_SKIP = "com.dhruvaxtechnologies.currentpulse.SKIP"

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_DAILY, "Daily reminder",
            NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Once a day, at your time, only if today's Pulse is not done" })
        nm.createNotificationChannel(NotificationChannel(CH_WEEKLY, "Weekly test",
            NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Sunday: your weekly test is ready" })
    }

    fun allowed(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED) && NotificationManagerCompat.from(context).areNotificationsEnabled()

    private fun openIntent(context: Context, open: String, req: Int): PendingIntent {
        val i = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN, open)
        }
        return PendingIntent.getActivity(context, req, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun action(context: Context, action: String, req: Int): PendingIntent =
        PendingIntent.getBroadcast(context, req, Intent(context, ActionReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    @Suppress("MissingPermission")
    fun daily(context: Context, title: String, text: String): Boolean {
        if (!allowed(context)) return false
        val n = NotificationCompat.Builder(context, CH_DAILY)
            .setSmallIcon(R.drawable.ic_stat_pulse)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openIntent(context, "today", 1))
            .addAction(0, "Start", openIntent(context, "today", 2))
            .addAction(0, "Later (1 h)", action(context, ACTION_SNOOZE, 3))
            .addAction(0, "Busy – skip today", action(context, ACTION_SKIP, 4))
            .setAutoCancel(true)
            .setColor(0xFF1B3A6B.toInt())
            .build()
        NotificationManagerCompat.from(context).notify(ID_DAILY, n)
        return true
    }

    @Suppress("MissingPermission")
    fun weekly(context: Context, text: String): Boolean {
        if (!allowed(context)) return false
        val n = NotificationCompat.Builder(context, CH_WEEKLY)
            .setSmallIcon(R.drawable.ic_stat_pulse)
            .setContentTitle("Your weekly test is ready")
            .setContentText(text)
            .setContentIntent(openIntent(context, "weekly", 5))
            .setAutoCancel(true)
            .setColor(0xFF1B3A6B.toInt())
            .build()
        NotificationManagerCompat.from(context).notify(ID_WEEKLY, n)
        return true
    }

    fun cancelDaily(context: Context) = NotificationManagerCompat.from(context).cancel(ID_DAILY)
}

/** Handles "Later" and "Skip today" buttons on the daily notification. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as CurrentPulseApp
        Notifier.cancelDaily(context)
        when (intent.action) {
            Notifier.ACTION_SNOOZE -> Scheduler.snooze(context, 60)
            Notifier.ACTION_SKIP -> {
                val pending = goAsync()
                app.scope.launch {
                    try {
                        if (app.repo.library.value.days.isEmpty()) app.repo.loadLocal()
                        app.repo.library.value.latest?.let { app.progress.skip(it.date) }
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }
}
