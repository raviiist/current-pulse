package com.dhruvaxtechnologies.currentpulse.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.dhruvaxtechnologies.currentpulse.CurrentPulseApp
import com.dhruvaxtechnologies.currentpulse.data.Planner
import com.dhruvaxtechnologies.currentpulse.data.SyncResult
import kotlinx.coroutines.flow.first
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/**
 * Timing (phone local time, India):
 *   ~23:11 server builds the day's digest → published by ~00:00
 *   every ~12 h the phone downloads silently (and whenever the app is opened)
 *   at the user's reminder time: one notification, only if the latest Pulse isn't done/skipped
 *   Sunday at the same time: weekly test notification
 */
object Scheduler {
    const val SYNC = "feed-sync"
    private const val REMIND = "daily-reminder"

    fun scheduleSync(context: Context, wifiOnly: Boolean, policy: ExistingPeriodicWorkPolicy = ExistingPeriodicWorkPolicy.UPDATE) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()
        val req = PeriodicWorkRequestBuilder<SyncWorker>(12, TimeUnit.HOURS, 3, TimeUnit.HOURS)
            .setConstraints(constraints)
            .addTag(SYNC)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(SYNC, policy, req)
    }

    suspend fun syncState(context: Context): WorkInfo.State? = runCatching {
        WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(SYNC).first().firstOrNull()?.state
    }.getOrNull()

    private fun delayUntil(time: LocalTime, from: LocalDateTime = LocalDateTime.now()): Duration {
        var target = from.toLocalDate().atTime(time)
        if (!target.isAfter(from.plusSeconds(30))) target = target.plusDays(1)
        return Duration.between(from, target)
    }

    /** (Re)plans the next daily reminder at the user's time. Call after settings change and after each reminder. */
    fun scheduleReminder(context: Context, hour: Int, minute: Int, policy: ExistingWorkPolicy = ExistingWorkPolicy.REPLACE) {
        val req = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delayUntil(LocalTime.of(hour, minute)))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(REMIND, policy, req)
    }

    fun cancelReminder(context: Context) = WorkManager.getInstance(context).cancelUniqueWork(REMIND)

    /** "Remind me later": one extra reminder after [minutes]; the daily one stays planned. */
    fun snooze(context: Context, minutes: Long) {
        val app = context.applicationContext as CurrentPulseApp
        app.prefs.snoozeUntil = System.currentTimeMillis() + minutes * 60_000
        val req = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(Duration.ofMinutes(minutes))
            .setInputData(workDataOf("snooze" to true))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("snooze-reminder", ExistingWorkPolicy.REPLACE, req)
    }
}

class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as CurrentPulseApp
        if (app.repo.library.value.days.isEmpty()) app.repo.loadLocal()
        return when (val r = app.repo.refresh()) {
            is SyncResult.Ok -> {
                if (app.repo.feedLooksOld()) {
                    app.reporter.report("APP_FEED_OLD", "Feed downloaded fine but newest day is " +
                        "${app.repo.library.value.latest?.date} (server/publish problem?)", "warning", minGapHours = 24)
                }
                Result.success()
            }
            is SyncResult.Failed -> {
                if (app.prefs.syncFailStreak >= 4) {
                    app.reporter.report("APP_SYNC_FAILED", "Background download failed ${app.prefs.syncFailStreak} times in a row: ${r.reason}",
                        "warning", minGapHours = 48)
                }
                if (runAttemptCount < 2) Result.retry() else Result.success()
            }
        }
    }
}

class ReminderWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as CurrentPulseApp
        val s = app.prefs.settings.value
        val isSnooze = inputData.getBoolean("snooze", false)
        try {
            remind(app, s, isSnooze)
        } finally {
            // Plan tomorrow's reminder last: replacing this unique work while it runs would cancel it.
            if (!isSnooze && s.remindersOn) Scheduler.scheduleReminder(applicationContext, s.reminderHour, s.reminderMinute)
        }
        return Result.success()
    }

    private suspend fun remind(app: CurrentPulseApp, s: com.dhruvaxtechnologies.currentpulse.data.Settings, isSnooze: Boolean) {
        if (!s.onboarded || !s.remindersOn) return
        if (app.repo.library.value.days.isEmpty()) app.repo.loadLocal()
        // Try a quick refresh so the reminder talks about the newest day.
        if (System.currentTimeMillis() - app.prefs.lastSyncOk > 6 * 3_600_000L) app.repo.refresh()
        val lib = app.repo.library.value
        val latest = lib.latest ?: return
        val today = LocalDate.now().toString()
        val dp = app.progress.day(latest.date)
        val snoozed = !isSnooze && System.currentTimeMillis() < app.prefs.snoozeUntil
        val alreadyToday = !isSnooze && app.prefs.lastReminderDay == today
        if (!dp.sessionDone && !dp.skipped && !snoozed && !alreadyToday) {
            val items = Planner.sessionItems(latest, s).size
            val qs = if (app.fullAccess()) Planner.sessionQuestions(latest, Planner.sessionItems(latest, s), s.quizGoal, lib, app.progress.data.value.answers.keys).size else 0
            val mins = (items * 50 + qs * 25) / 60 + 1
            val text = "$items news" + (if (qs > 0) " + $qs questions" else "") + " · about $mins min. Tap to start."
            val ok = Notifier.daily(applicationContext, "Today's Pulse is ready", text)
            if (!ok) app.reporter.report("APP_NOTIF_BLOCKED", "Daily reminder could not be shown (notifications off)", "info", minGapHours = 24 * 14)
            app.prefs.lastReminderDay = today
        }
        // Sunday: weekly test (once per week)
        val now = LocalDate.now()
        if (!isSnooze && s.weeklyTestReminder && now.dayOfWeek == DayOfWeek.SUNDAY && app.fullAccess()) {
            val wk = Planner.weekStart(now).toString()
            val done = app.progress.data.value.tests.any { it.kind == "weekly" && it.title.isNotEmpty() &&
                java.time.Instant.ofEpochMilli(it.at).atZone(java.time.ZoneId.systemDefault()).toLocalDate() >= Planner.weekStart(now) }
            val spec = Planner.weeklyTest(lib, now)
            if (spec != null && !done && app.prefs.lastWeeklyNotice != wk) {
                Notifier.weekly(applicationContext, "${spec.questions.size} questions from this week's news · ${spec.minutes} min")
                app.prefs.lastWeeklyNotice = wk
            }
        }
    }
}
