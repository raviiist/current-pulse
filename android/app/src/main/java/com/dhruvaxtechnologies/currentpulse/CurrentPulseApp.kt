package com.dhruvaxtechnologies.currentpulse

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import okio.Path.Companion.toOkioPath
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.WorkInfo
import com.dhruvaxtechnologies.currentpulse.admin.AdminRepo
import com.dhruvaxtechnologies.currentpulse.data.Billing
import com.dhruvaxtechnologies.currentpulse.data.Item
import com.dhruvaxtechnologies.currentpulse.data.Prefs
import com.dhruvaxtechnologies.currentpulse.data.ProgressStore
import com.dhruvaxtechnologies.currentpulse.data.Question
import com.dhruvaxtechnologies.currentpulse.data.Repository
import com.dhruvaxtechnologies.currentpulse.data.SyncResult
import com.dhruvaxtechnologies.currentpulse.report.FirebaseBridge
import com.dhruvaxtechnologies.currentpulse.report.Reporter
import com.dhruvaxtechnologies.currentpulse.sync.Notifier
import com.dhruvaxtechnologies.currentpulse.sync.Scheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch

/** What the reader / quiz screens should show next (set just before navigating). */
data class ReaderSpec(val title: String, val date: String?, val items: List<Item>, val start: Int = 0,
                      val session: Boolean = false)

data class QuizSpec(val kind: String, val title: String, val questions: List<Question>, val timedMinutes: Int = 0,
                    val sessionDate: String? = null)

class CurrentPulseApp : Application(), SingletonImageLoader.Factory {
    lateinit var prefs: Prefs
    lateinit var repo: Repository
    lateinit var progress: ProgressStore
    lateinit var reporter: Reporter
    lateinit var admin: AdminRepo
    lateinit var billing: Billing
    lateinit var speaker: Speaker
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile var reader: ReaderSpec? = null
    @Volatile var quiz: QuizSpec? = null

    /** News photos are loaded from the source when shown; kept only in a small phone cache (max 60 MB). */
    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components {
            // Wikimedia asks apps to identify themselves; a generic HTTP client name can be refused.
            add(OkHttpNetworkFetcherFactory(callFactory = {
                okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
                    chain.proceed(chain.request().newBuilder()
                        .header("User-Agent", "CurrentPulse/${BuildConfig.VERSION_NAME} (Android; ${BuildConfig.SUPPORT_EMAIL})").build())
                }.build()
            }))
        }
        .diskCache { DiskCache.Builder().directory(context.cacheDir.resolve("images").toOkioPath()).maxSizeBytes(60L * 1024 * 1024).build() }
        .crossfade(true)
        .build()

    /** Trial running, app bought, or the developer signed in. Today's news is always free. */
    fun fullAccess(): Boolean = BuildConfig.OWNER || billing.unlocked.value || billing.trialActive || admin.isAdmin()

    @OptIn(FlowPreview::class)
    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        reporter = Reporter(this, prefs)
        reporter.installCrashHandler()
        repo = Repository(this, prefs)
        progress = ProgressStore(this)
        admin = AdminRepo(this)
        billing = Billing(this, scope)
        billing.start()
        speaker = Speaker(this)
        FirebaseBridge.init(this)
        Notifier.createChannels(this)
        val s = prefs.settings.value
        Scheduler.scheduleSync(this, s.wifiOnly, ExistingPeriodicWorkPolicy.KEEP)
        scope.launch {
            repo.loadLocal()
            reporter.sendPendingCrash()
            reporter.flush()
        }
        // Keep the home-screen widget in step with new content and progress.
        scope.launch {
            combine(repo.library, progress.data, prefs.settings) { _, _, _ -> }.debounce(800).collect {
                runCatching { com.dhruvaxtechnologies.currentpulse.ui.PulseWidget.updateAll(this@CurrentPulseApp) }
            }
        }
    }

    /**
     * Called whenever the app comes to the screen: refreshes if needed and catches the
     * "should have happened but didn't" cases on the phone (reported to Admin › Reports).
     */
    fun onAppOpened() = scope.launch {
        if (!repo.loaded.value) repo.loadLocal()
        val s = prefs.settings.value
        val now = System.currentTimeMillis()
        if (now - prefs.lastSyncOk > 3 * 3_600_000L || repo.library.value.days.isEmpty()) {
            val r = repo.refresh()
            if (r is SyncResult.Failed && prefs.syncFailStreak >= 6) {
                reporter.report("APP_SYNC_FAILED", "Feed download failing (${prefs.syncFailStreak}×): ${r.reason}", "warning", minGapHours = 48)
            }
        }
        if (!s.onboarded) return@launch
        val state = Scheduler.syncState(this@CurrentPulseApp)
        if (state == null || state == WorkInfo.State.CANCELLED || state == WorkInfo.State.FAILED) {
            Scheduler.scheduleSync(this@CurrentPulseApp, s.wifiOnly)
            reporter.report("APP_WORK_MISSING", "Background download job was '$state'; re-scheduled.", "info", minGapHours = 72)
        }
        if (s.remindersOn) Scheduler.scheduleReminder(this@CurrentPulseApp, s.reminderHour, s.reminderMinute,
            androidx.work.ExistingWorkPolicy.KEEP)
        val ok = prefs.lastSyncOk
        if (ok > 0 && now - ok > 72 * 3_600_000L) {
            reporter.report("APP_SYNC_STALE", "No successful download for ${(now - ok) / 3_600_000L} h " +
                "(fail streak ${prefs.syncFailStreak}, last error: ${prefs.lastSyncError}).", "warning", minGapHours = 72)
        }
        reporter.flush()
    }
}
