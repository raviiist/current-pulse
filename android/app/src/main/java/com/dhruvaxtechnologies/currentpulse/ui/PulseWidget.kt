package com.dhruvaxtechnologies.currentpulse.ui

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.dhruvaxtechnologies.currentpulse.CurrentPulseApp
import com.dhruvaxtechnologies.currentpulse.R
import com.dhruvaxtechnologies.currentpulse.data.Planner
import com.dhruvaxtechnologies.currentpulse.sync.Notifier

/** Home-screen widget: top headline of the latest day, goal status and streak. Tap → Today. */
class PulseWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = render(context, manager, ids)

    companion object {
        fun updateAll(context: Context) {
            val m = AppWidgetManager.getInstance(context)
            val ids = m.getAppWidgetIds(ComponentName(context, PulseWidget::class.java))
            if (ids.isNotEmpty()) render(context, m, ids)
        }

        private fun render(context: Context, m: AppWidgetManager, ids: IntArray) {
            val app = context.applicationContext as CurrentPulseApp
            val lib = app.repo.library.value
            val s = app.prefs.settings.value
            val lang = if (s.lang == "hi") "hi" else "en"
            val v = RemoteViews(context.packageName, R.layout.widget_pulse)
            val latest = lib.latest
            if (latest != null) {
                val items = Planner.sessionItems(latest, s)
                val dp = app.progress.day(latest.date)
                val top = items.firstOrNull()
                v.setTextViewText(R.id.w_label, "Current Pulse · ${relativeDay(latest.date)}")
                v.setTextViewText(R.id.w_title, top?.block(lang)?.title ?: "Open the app")
                val read = items.count { it.id in dp.read }
                v.setTextViewText(R.id.w_status, when {
                    dp.sessionDone -> "✓ Done for the day" + if (dp.quizTotal > 0) " · quiz ${dp.quizScore}/${dp.quizTotal}" else ""
                    dp.skipped -> "Skipped · waiting in Catch up"
                    read > 0 -> "$read of ${items.size} read · tap to continue"
                    else -> "${items.size} news ready · tap to start"
                })
                val streak = app.progress.streak(lib)
                v.setTextViewText(R.id.w_streak, if (streak > 0) "🔥 $streak" else "")
            }
            val open = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(Notifier.EXTRA_OPEN, "today")
            }
            v.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, 77, open,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            m.updateAppWidget(ids, v)
        }
    }
}
