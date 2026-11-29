package com.dhruvaxtechnologies.currentpulse.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters
import kotlin.random.Random

/** Picks what the user sees: today's session, tests and practice sets. Pure functions. */
object Planner {

    /** The day's session: the top [goal] items, preferring the user's exams, keeping server order. */
    fun sessionItems(pack: DayPack, s: Settings): List<Item> {
        val sorted = pack.items.sortedBy { it.rank }
        if (s.exams.isEmpty()) return sorted.take(s.newsGoal)
        val mine = sorted.filter { it.exams.isEmpty() || it.exams.any { e -> e in s.exams } }
        val rest = sorted.filter { it !in mine }
        return (mine + rest).take(s.newsGoal).sortedBy { it.rank }
    }

    fun sessionQuestions(pack: DayPack, items: List<Item>, goal: Int, lib: Library? = null,
                         answered: Set<String> = emptySet()): List<Question> {
        val ids = items.map { it.id }.toSet()
        val first = pack.questions.filter { it.item in ids }
        // One question per item first, then the second ones, then other items of the day.
        val byItem = first.groupBy { it.item }
        val ordered = mutableListOf<Question>()
        var round = 0
        while (ordered.size < first.size) {
            items.forEach { it2 -> byItem[it2.id]?.getOrNull(round)?.let { ordered += it } }
            round++
            if (round > 5) break
        }
        val extra = pack.questions.filter { it.item !in ids }
        val day = (ordered + extra).take(goal)
        if (day.size >= goal || lib == null) return day
        // Quiet news day: top up with not-yet-answered questions from the previous 7 days (revision).
        val older = lib.days.filter { it.date < pack.date }.take(7).flatMap { it.questions }
            .filter { it.id !in answered && it !in day }
        return day + older.take(goal - day.size)
    }

    /** Days the user still has to do (skipped or unfinished) among the last [window] packs, newest first. */
    fun catchUp(lib: Library, progress: ProgressData, window: Int = 14): List<DayPack> =
        lib.days.drop(1).take(window).filter { progress.days[it.date]?.sessionDone != true }

    // ---------------------------------------------------------------- tests
    data class TestSpec(val kind: String, val title: String, val questions: List<Question>, val minutes: Int)

    fun weekStart(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /** Weekly test: up to 20 questions from Monday–Sunday of the given week (stable per week). */
    fun weeklyTest(lib: Library, anyDayOfWeek: LocalDate): TestSpec? {
        val from = weekStart(anyDayOfWeek)
        val to = from.plusDays(6)
        val qs = lib.days.filter { !it.localDate.isBefore(from) && !it.localDate.isAfter(to) }.flatMap { it.questions }
        if (qs.size < 5) return null
        val pick = qs.shuffled(Random(from.toEpochDay())).take(20)
        val mon = { d: LocalDate -> d.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() } }
        val title = if (from.month == to.month) "Week ${from.dayOfMonth}–${to.dayOfMonth} ${mon(to)}"
                    else "Week ${from.dayOfMonth} ${mon(from)}–${to.dayOfMonth} ${mon(to)}"
        return TestSpec("weekly", title, pick, minutes = pick.size)
    }

    fun monthlyTest(lib: Library, ym: YearMonth): TestSpec? {
        val qs = lib.days.filter { YearMonth.from(it.localDate) == ym }.flatMap { it.questions }
        if (qs.size < 10) return null
        val pick = qs.shuffled(Random(ym.year * 100L + ym.monthValue)).take(50)
        val title = "${ym.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${ym.year} test"
        return TestSpec("monthly", title, pick, minutes = (pick.size * 0.8).toInt().coerceAtLeast(5))
    }

    fun months(lib: Library): List<YearMonth> = lib.days.map { YearMonth.from(it.localDate) }.distinct()

    /** Category practice: unanswered first, then the ones answered wrong, then the rest. */
    fun categoryPractice(lib: Library, progress: ProgressData, cat: String, n: Int = 15): List<Question> {
        val qs = lib.allQuestions.filter { lib.itemById[it.item]?.category == cat }
        val (fresh, seen) = qs.partition { it.id !in progress.answers }
        val weak = seen.filter { progress.answers[it.id]?.lastRight == false }
        val ok = seen - weak.toSet()
        return (fresh.shuffled() + weak.shuffled() + ok.shuffled()).take(n)
    }

    /** Quick mixed practice from the last 30 days. */
    fun quickMix(lib: Library, progress: ProgressData, n: Int = 10): List<Question> {
        val recent = lib.days.take(30).flatMap { it.questions }
        val fresh = recent.filter { it.id !in progress.answers }
        return (fresh.shuffled() + (recent - fresh.toSet()).shuffled()).take(n)
    }

    /** Offline search across everything downloaded (both languages). */
    fun search(lib: Library, query: String, cat: String?): List<Pair<String, Item>> {
        val q = query.trim().lowercase()
        return lib.days.flatMap { d -> d.items.map { d.date to it } }.filter { (_, it) ->
            (cat == null || it.category == cat) && (q.isEmpty() || listOfNotNull(
                it.en.title, it.en.bullets.joinToString(" "), it.tags.joinToString(" "),
                it.hi?.title, it.hi?.bullets?.joinToString(" "), it.en.facts.joinToString(" ") { f -> f.k + " " + f.v }
            ).any { t -> t.lowercase().contains(q) })
        }
    }
}
