package com.dhruvaxtechnologies.currentpulse.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class Settings(
    val onboarded: Boolean = false,
    val disclaimerAccepted: Boolean = false,
    /** "en", "hi" or "both" (both = Hindi/English switch on every card, starting in English). */
    val lang: String = "en",
    val exams: Set<String> = emptySet(),
    val newsGoal: Int = 5,
    val quizGoal: Int = 5,
    val reminderHour: Int = 8,
    val reminderMinute: Int = 0,
    val remindersOn: Boolean = true,
    val weeklyTestReminder: Boolean = true,
    val theme: String = "system",          // system | light | dark
    val textScale: Float = 1.0f,
    val wifiOnly: Boolean = false,
    val autoListen: Boolean = false,
    /** always | wifi | off */
    val images: String = "always",
    val examName: String = "",
    /** epoch day of the exam, 0 = not set */
    val examDay: Long = 0,
)

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("cp", Context.MODE_PRIVATE)
    private val _s = MutableStateFlow(load())
    val settings: StateFlow<Settings> = _s

    private fun load() = Settings(
        onboarded = sp.getBoolean("onboarded", false),
        disclaimerAccepted = sp.getBoolean("disclaimer", false),
        lang = sp.getString("lang", "en") ?: "en",
        exams = sp.getStringSet("exams", emptySet())?.toSet() ?: emptySet(),
        newsGoal = sp.getInt("newsGoal", 5),
        quizGoal = sp.getInt("quizGoal", 5),
        reminderHour = sp.getInt("remH", 8),
        reminderMinute = sp.getInt("remM", 0),
        remindersOn = sp.getBoolean("remOn", true),
        weeklyTestReminder = sp.getBoolean("weeklyRem", true),
        theme = sp.getString("theme", "system") ?: "system",
        textScale = sp.getFloat("textScale", 1.0f),
        wifiOnly = sp.getBoolean("wifiOnly", false),
        autoListen = sp.getBoolean("autoListen", false),
        images = sp.getString("images", "always") ?: "always",
        examName = sp.getString("examName", "") ?: "",
        examDay = sp.getLong("examDay", 0),
    )

    fun update(f: (Settings) -> Settings) {
        val n = f(_s.value)
        sp.edit()
            .putBoolean("onboarded", n.onboarded).putBoolean("disclaimer", n.disclaimerAccepted)
            .putString("lang", n.lang).putStringSet("exams", n.exams)
            .putInt("newsGoal", n.newsGoal).putInt("quizGoal", n.quizGoal)
            .putInt("remH", n.reminderHour).putInt("remM", n.reminderMinute)
            .putBoolean("remOn", n.remindersOn).putBoolean("weeklyRem", n.weeklyTestReminder)
            .putString("theme", n.theme).putFloat("textScale", n.textScale)
            .putBoolean("wifiOnly", n.wifiOnly).putBoolean("autoListen", n.autoListen)
            .putString("images", n.images).putString("examName", n.examName).putLong("examDay", n.examDay)
            .apply()
        _s.value = n
    }

    // ---- sync bookkeeping ----
    var lastSyncOk: Long
        get() = sp.getLong("lastSyncOk", 0)
        set(v) = sp.edit().putLong("lastSyncOk", v).apply()
    var syncFailStreak: Int
        get() = sp.getInt("syncFail", 0)
        set(v) = sp.edit().putInt("syncFail", v).apply()
    var lastSyncError: String?
        get() = sp.getString("syncErr", null)
        set(v) = sp.edit().putString("syncErr", v).apply()
    var minVersionCode: Int
        get() = sp.getInt("minVer", 1)
        set(v) = sp.edit().putInt("minVer", v).apply()
    var noticeEn: String?
        get() = sp.getString("noticeEn", null)
        set(v) = sp.edit().putString("noticeEn", v).apply()
    var noticeHi: String?
        get() = sp.getString("noticeHi", null)
        set(v) = sp.edit().putString("noticeHi", v).apply()

    /** "Remind me later": epoch millis until which today's prompt is snoozed. */
    var snoozeUntil: Long
        get() = sp.getLong("snooze", 0)
        set(v) = sp.edit().putLong("snooze", v).apply()
    var lastReminderDay: String?
        get() = sp.getString("lastRemDay", null)
        set(v) = sp.edit().putString("lastRemDay", v).apply()
    var lastWeeklyNotice: String?
        get() = sp.getString("lastWeekly", null)
        set(v) = sp.edit().putString("lastWeekly", v).apply()
    var lastBackupAt: Long
        get() = sp.getLong("lastBackup", 0)
        set(v) = sp.edit().putLong("lastBackup", v).apply()

    // ---- report rate limits ----
    fun lastReportAt(code: String) = sp.getLong("rep_$code", 0)
    fun markReported(code: String, at: Long) = sp.edit().putLong("rep_$code", at).apply()
    var reportsToday: Pair<String, Int>
        get() = (sp.getString("repDay", "") ?: "") to sp.getInt("repCount", 0)
        set(v) = sp.edit().putString("repDay", v.first).putInt("repCount", v.second).apply()
}
