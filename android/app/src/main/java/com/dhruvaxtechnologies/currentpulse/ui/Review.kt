package com.dhruvaxtechnologies.currentpulse.ui

import android.app.Activity
import android.content.Context
import com.dhruvaxtechnologies.currentpulse.CurrentPulseApp
import com.google.android.play.core.review.ReviewManagerFactory
import kotlinx.coroutines.tasks.await

/**
 * Asks once (Google decides whether the card actually shows) for a Play rating, at a happy moment:
 * after finishing a day's session with at least 5 days done and a 3-day streak.
 */
object Review {
    suspend fun maybeAsk(activity: Activity, app: CurrentPulseApp) {
        val sp = activity.getSharedPreferences("cp_review", Context.MODE_PRIVATE)
        if (sp.getBoolean("asked", false)) return
        val st = app.progress.stats(app.repo.library.value)
        if (st.daysDone < 5 || app.progress.streak(app.repo.library.value) < 3) return
        runCatching {
            val m = ReviewManagerFactory.create(activity)
            val info = m.requestReviewFlow().await()
            m.launchReviewFlow(activity, info).await()
            sp.edit().putBoolean("asked", true).apply()
        }
    }
}
