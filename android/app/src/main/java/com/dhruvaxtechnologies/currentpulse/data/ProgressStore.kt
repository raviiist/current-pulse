package com.dhruvaxtechnologies.currentpulse.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** The user's own progress — kept only on this phone (backup/restore file available in Settings). */
class ProgressStore(context: Context) {
    private val file = File(context.filesDir, "progress.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false; coerceInputValues = true }
    private val _p = MutableStateFlow(load())
    val data: StateFlow<ProgressData> = _p

    private fun load(): ProgressData = runCatching {
        json.decodeFromString(ProgressData.serializer(), file.readText())
    }.getOrElse {
        // keep a damaged file for support, start fresh
        if (file.exists()) file.copyTo(File(file.parentFile, "progress-damaged.json"), overwrite = true)
        ProgressData()
    }

    @Synchronized
    private fun save(p: ProgressData) {
        _p.value = p
        val tmp = File(file.parentFile, "progress.tmp")
        tmp.writeText(json.encodeToString(ProgressData.serializer(), p))
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
    }

    @Synchronized
    fun edit(f: (ProgressData) -> ProgressData) = save(f(_p.value))

    // ---------------------------------------------------------------- days
    fun day(date: String): DayProgress = _p.value.days[date] ?: DayProgress()

    fun markRead(date: String, itemId: String) = edit { p ->
        val d = p.days[date] ?: DayProgress()
        if (itemId in d.read) p else p.copy(days = p.days + (date to d.copy(read = d.read + itemId)))
    }

    fun skip(date: String) = edit { p ->
        val d = p.days[date] ?: DayProgress()
        p.copy(days = p.days + (date to d.copy(skipped = true)))
    }

    fun unskip(date: String) = edit { p ->
        val d = p.days[date] ?: DayProgress()
        p.copy(days = p.days + (date to d.copy(skipped = false)))
    }

    fun completeSession(date: String, score: Int, total: Int) = edit { p ->
        val d = p.days[date] ?: DayProgress()
        val nd = d.copy(sessionDone = true, skipped = false, quizScore = maxOf(score, d.quizScore), quizTotal = total,
                        doneAt = if (d.doneAt > 0) d.doneAt else System.currentTimeMillis())
        val np = p.copy(days = p.days + (date to nd))
        np.copy(bestStreak = maxOf(np.bestStreak, streakOf(np, null)))
    }

    // ---------------------------------------------------------------- answers & mistakes deck
    private val boxes = longArrayOf(1, 3, 7, 21)

    fun recordAnswer(q: Question, right: Boolean, today: LocalDate = LocalDate.now()) = edit { p ->
        val a = p.answers[q.id] ?: AnswerStat()
        val na = if (right) a.copy(right = a.right + 1, last = System.currentTimeMillis(), lastRight = true)
                 else a.copy(wrong = a.wrong + 1, last = System.currentTimeMillis(), lastRight = false)
        val card = p.mistakes[q.id]
        val epoch = today.toEpochDay()
        val mistakes = when {
            !right -> p.mistakes + (q.id to MistakeCard(q.id, 0, epoch + 1, card?.added ?: System.currentTimeMillis()))
            card == null -> p.mistakes
            card.box + 1 >= boxes.size -> p.mistakes - q.id         // learned: leaves the deck
            else -> p.mistakes + (q.id to card.copy(box = card.box + 1, dueEpochDay = epoch + boxes[card.box + 1]))
        }
        p.copy(answers = p.answers + (q.id to na), mistakes = mistakes)
    }

    fun dueMistakes(lib: Library, today: LocalDate = LocalDate.now()): List<Question> =
        _p.value.mistakes.values.filter { it.dueEpochDay <= today.toEpochDay() }
            .sortedBy { it.dueEpochDay }.mapNotNull { lib.questionById[it.qid] }

    fun allMistakes(lib: Library): List<Question> =
        _p.value.mistakes.values.sortedBy { it.dueEpochDay }.mapNotNull { lib.questionById[it.qid] }

    // ---------------------------------------------------------------- bookmarks
    fun toggleBookmark(item: Item, date: String) = edit { p ->
        if (item.id in p.bookmarks) p.copy(bookmarks = p.bookmarks - item.id)
        else p.copy(bookmarks = p.bookmarks + (item.id to Bookmark(item.id, date, System.currentTimeMillis())))
    }

    fun setNote(itemId: String, note: String) = edit { p ->
        val b = p.bookmarks[itemId] ?: return@edit p
        p.copy(bookmarks = p.bookmarks + (itemId to b.copy(note = note.take(500))))
    }

    fun addTest(r: TestResult) = edit { p -> p.copy(tests = (p.tests + r).takeLast(200)) }

    // ---------------------------------------------------------------- streaks & stats
    /**
     * Streak = consecutive published days (newest first) whose session is done. Days with no pack
     * (server quiet) don't break it; today's pack not yet done doesn't break it either.
     */
    fun streak(lib: Library?): Int = streakOf(_p.value, lib)

    private fun streakOf(p: ProgressData, lib: Library?): Int {
        val dates = lib?.days?.map { it.date } ?: p.days.keys.sortedDescending()
        var n = 0
        for ((i, d) in dates.withIndex()) {
            val dp = p.days[d]
            if (dp?.sessionDone == true) n++
            else if (i == 0) continue      // the newest day may still be in progress
            else break
        }
        return n
    }

    data class Stats(val daysDone: Int, val itemsRead: Int, val answered: Int, val right: Int,
                     val byCategory: Map<String, Pair<Int, Int>>, val testsTaken: Int)

    fun stats(lib: Library): Stats {
        val p = _p.value
        var answered = 0
        var right = 0
        val byCat = mutableMapOf<String, Pair<Int, Int>>()
        for ((qid, a) in p.answers) {
            val tot = a.right + a.wrong
            answered += tot
            right += a.right
            val q = lib.questionById[qid] ?: continue
            val cat = lib.itemById[q.item]?.category ?: continue
            val cur = byCat[cat] ?: (0 to 0)
            byCat[cat] = (cur.first + a.right) to (cur.second + tot)
        }
        return Stats(p.days.values.count { it.sessionDone }, p.days.values.sumOf { it.read.size }, answered, right,
                     byCat, p.tests.size)
    }

    data class Badge(val id: String, val title: String, val desc: String, val earned: Boolean)

    fun badges(lib: Library): List<Badge> {
        val s = stats(lib)
        val p = _p.value
        val best = maxOf(p.bestStreak, streak(lib))
        val catMaster = s.byCategory.any { (_, v) -> v.second >= 30 && v.first * 100 / v.second >= 80 }
        return listOf(
            Badge("first", "First Pulse", "Finish your first daily session", s.daysDone >= 1),
            Badge("s7", "7-day streak", "Finish 7 days in a row", best >= 7),
            Badge("s30", "30-day streak", "Finish 30 days in a row", best >= 30),
            Badge("q100", "100 questions", "Answer 100 questions", s.answered >= 100),
            Badge("q500", "500 questions", "Answer 500 questions", s.answered >= 500),
            Badge("week90", "Weekly topper", "Score 90% or more in a weekly test",
                  p.tests.any { it.kind == "weekly" && it.total >= 10 && it.score * 100 / it.total >= 90 }),
            Badge("month", "Month master", "Complete a monthly test", p.tests.any { it.kind == "monthly" }),
            Badge("cat", "Subject expert", "80%+ in a subject (30+ questions)", catMaster),
            Badge("clean", "Clean slate", "Clear your mistakes deck after 20+ mistakes",
                  p.mistakes.isEmpty() && p.answers.values.count { it.wrong > 0 } >= 20),
        )
    }

    // ---------------------------------------------------------------- backup
    fun exportJson(): String = json.encodeToString(ProgressData.serializer(), _p.value)

    fun importJson(text: String): Result<Unit> = runCatching {
        val incoming = json.decodeFromString(ProgressData.serializer(), text)
        edit { cur ->
            // merge: never lose anything already on this phone
            cur.copy(
                days = incoming.days + cur.days.mapValues { (k, v) ->
                    val o = incoming.days[k] ?: return@mapValues v
                    v.copy(read = v.read + o.read, sessionDone = v.sessionDone || o.sessionDone,
                           quizScore = maxOf(v.quizScore, o.quizScore), quizTotal = maxOf(v.quizTotal, o.quizTotal))
                },
                answers = incoming.answers + cur.answers,
                mistakes = incoming.mistakes + cur.mistakes,
                bookmarks = incoming.bookmarks + cur.bookmarks,
                tests = (incoming.tests + cur.tests).distinctBy { it.at }.sortedBy { it.at }.takeLast(200),
                bestStreak = maxOf(cur.bestStreak, incoming.bestStreak),
            )
        }
    }

    companion object {
        fun daysBetween(a: LocalDate, b: LocalDate) = ChronoUnit.DAYS.between(a, b)
    }
}
