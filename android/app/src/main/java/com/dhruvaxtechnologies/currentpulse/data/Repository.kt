package com.dhruvaxtechnologies.currentpulse.data

import android.content.Context
import com.dhruvaxtechnologies.currentpulse.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.TimeUnit

sealed class SyncResult {
    data class Ok(val newDays: Int, val latest: String?) : SyncResult()
    data class Failed(val reason: String) : SyncResult()
}

/** Everything downloaded, ready for the screens. Days are newest first. */
data class Library(val days: List<DayPack> = emptyList()) {
    val itemById: Map<String, Item> by lazy { days.flatMap { it.items }.associateBy { it.id } }
    val dayOfItem: Map<String, String> by lazy { days.flatMap { d -> d.items.map { it.id to d.date } }.toMap() }
    val questionById: Map<String, Question> by lazy { days.flatMap { it.questions }.associateBy { it.id } }
    val questionsByItem: Map<String, List<Question>> by lazy { days.flatMap { it.questions }.groupBy { it.item } }
    fun day(date: String) = days.firstOrNull { it.date == date }
    val latest: DayPack? get() = days.firstOrNull()
    val allQuestions: List<Question> by lazy { days.flatMap { it.questions } }
}

class Repository(private val context: Context, private val prefs: Prefs) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
    private val dir = File(context.filesDir, "feed/days").apply { mkdirs() }
    private val versionsFile = File(context.filesDir, "feed/versions.json")
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS).readTimeout(40, TimeUnit.SECONDS).build()
    private val mutex = Mutex()
    private val strMap = MapSerializer(String.serializer(), String.serializer())
    private val base = BuildConfig.FEED_BASE_URL.trimEnd('/') + "/feed/v1"

    private val _lib = MutableStateFlow(Library())
    val library: StateFlow<Library> = _lib
    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded

    suspend fun loadLocal() = withContext(Dispatchers.IO) {
        val packs = dir.listFiles { f -> f.name.endsWith(".json") }.orEmpty().mapNotNull { f ->
            runCatching { json.decodeFromString(DayPack.serializer(), f.readText()) }.getOrNull()
        }.sortedByDescending { it.date }
        _lib.value = Library(packs)
        _loaded.value = true
    }

    private fun get(url: String): String {
        val req = Request.Builder().url(url).header("Cache-Control", "no-cache").build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code} for ${url.substringAfterLast("/")}")
            return r.body?.string() ?: throw IOException("empty response")
        }
    }

    private fun readVersions(): MutableMap<String, String> = runCatching {
        json.decodeFromString(strMap, versionsFile.readText()).toMutableMap()
    }.getOrElse { mutableMapOf() }

    /** Downloads meta + index and only the days that are new or changed. Safe to call any time. */
    suspend fun refresh(): SyncResult = mutex.withLock {
        withContext(Dispatchers.IO) {
            _syncing.value = true
            try {
                val cb = "?t=${System.currentTimeMillis() / 600_000}"   // bypass stale CDN copies (10-min buckets)
                val meta = json.decodeFromString(Meta.serializer(), get("$base/meta.json$cb"))
                prefs.minVersionCode = meta.min_version_code
                prefs.noticeEn = meta.notice?.en
                prefs.noticeHi = meta.notice?.hi
                val index = json.decodeFromString(FeedIndex.serializer(), get("$base/index.json$cb"))
                val versions = readVersions()
                val keep = index.days.take(400)
                var fresh = 0
                for (d in keep) {
                    val f = File(dir, "${d.date}.json")
                    if (f.exists() && versions[d.date] == d.v) continue
                    val body = get("$base/days/${d.date}.json?v=${d.v}")
                    json.decodeFromString(DayPack.serializer(), body)       // validate before saving
                    val tmp = File(dir, "${d.date}.tmp")
                    tmp.writeText(body)
                    if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
                    versions[d.date] = d.v
                    fresh++
                }
                // Days the admin removed from the feed disappear here too (never wipe on an empty index).
                if (keep.isNotEmpty()) {
                    val wanted = keep.map { it.date }.toSet()
                    dir.listFiles().orEmpty().forEach { f ->
                        val date = f.name.removeSuffix(".json")
                        if (f.name.endsWith(".json") && date !in wanted) { f.delete(); versions.remove(date) }
                    }
                }
                versionsFile.writeText(json.encodeToString(strMap, versions))
                loadLocal()
                prefs.lastSyncOk = System.currentTimeMillis()
                prefs.syncFailStreak = 0
                prefs.lastSyncError = null
                SyncResult.Ok(fresh, index.latest)
            } catch (e: Exception) {
                prefs.syncFailStreak = prefs.syncFailStreak + 1
                prefs.lastSyncError = "${e.javaClass.simpleName}: ${e.message}".take(300)
                SyncResult.Failed(prefs.lastSyncError ?: "error")
            } finally {
                _syncing.value = false
            }
        }
    }

    /** Is the latest pack older than expected (server or publish problem)? */
    fun feedLooksOld(now: LocalDate = LocalDate.now()): Boolean {
        val latest = _lib.value.latest?.localDate ?: return false
        return latest.isBefore(now.minusDays(2))
    }
}
