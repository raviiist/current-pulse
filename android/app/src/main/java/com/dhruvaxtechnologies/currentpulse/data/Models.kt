package com.dhruvaxtechnologies.currentpulse.data

import kotlinx.serialization.Serializable
import java.time.LocalDate

// ---------------------------------------------------------------- feed (from the server)

@Serializable
data class Meta(
    val schema: Int = 1,
    val latest: String? = null,
    val min_version_code: Int = 1,
    val notice: Notice? = null,
    val generated_at: String? = null,
)

@Serializable
data class Notice(val en: String? = null, val hi: String? = null)

@Serializable
data class FeedIndex(val schema: Int = 1, val latest: String? = null, val days: List<DayEntry> = emptyList())

@Serializable
data class DayEntry(val date: String, val items: Int = 0, val questions: Int = 0, val v: String = "",
                    val cats: List<String> = emptyList())

@Serializable
data class DayPack(
    val schema: Int = 1,
    val date: String,
    val items: List<Item> = emptyList(),
    val questions: List<Question> = emptyList(),
    val generated_at: String? = null,
) {
    val localDate: LocalDate get() = LocalDate.parse(date)
}

@Serializable
data class Item(
    val id: String,
    val category: String = "polity",
    val exams: List<String> = emptyList(),
    val importance: Double = 0.5,
    val rank: Int = 99,
    val tags: List<String> = emptyList(),
    val source: Source = Source(),
    val en: Block,
    val hi: Block? = null,
    val image: ImageRef? = null,
) {
    fun block(lang: String): Block = if (lang == "hi" && hi != null) hi else en
}

/** A photo linked from the official source (PIB) or Wikimedia Commons — loaded on the phone, never stored on our server. */
@Serializable
data class ImageRef(val url: String = "", val credit: String = "", val page: String? = null)

@Serializable
data class Source(val name: String = "", val url: String = "", val published: String? = null,
                  val license: String? = null)

@Serializable
data class Block(
    val title: String = "",
    val bullets: List<String> = emptyList(),
    val angle: String = "",
    val facts: List<Fact> = emptyList(),
    val background: String? = null,       // older digests: one general-knowledge line
    val context: List<String> = emptyList(), // "How we got here": 2–4 bullets in time order
)

@Serializable
data class Fact(val k: String = "", val v: String = "")

@Serializable
data class Question(
    val id: String,
    val item: String,
    val answer: Int,
    val difficulty: String = "medium",
    val en: QBlock,
    val hi: QBlock? = null,
) {
    fun block(lang: String): QBlock = if (lang == "hi" && hi != null) hi else en
}

@Serializable
data class QBlock(val q: String = "", val options: List<String> = emptyList(), val explain: String = "")

// ---------------------------------------------------------------- categories & exams

object Catalog {
    data class Cat(val id: String, val en: String, val hi: String, val color: Long)

    val categories = listOf(
        Cat("polity", "Polity & Governance", "राजव्यवस्था और शासन", 0xFF3F51B5),
        Cat("economy", "Economy & Banking", "अर्थव्यवस्था और बैंकिंग", 0xFF00897B),
        Cat("international", "International", "अंतरराष्ट्रीय संबंध", 0xFF1E88E5),
        Cat("science_tech", "Science, Tech & Space", "विज्ञान, तकनीक और अंतरिक्ष", 0xFF8E24AA),
        Cat("environment", "Environment", "पर्यावरण", 0xFF43A047),
        Cat("defence", "Defence & Security", "रक्षा और सुरक्षा", 0xFF5D4037),
        Cat("schemes", "Government Schemes", "सरकारी योजनाएँ", 0xFFF4511E),
        Cat("social", "Health, Education & Society", "स्वास्थ्य, शिक्षा और समाज", 0xFFD81B60),
        Cat("reports", "Reports & Indices", "रिपोर्ट और सूचकांक", 0xFF6D4C41),
        Cat("appointments", "Appointments & Persons", "नियुक्तियाँ और व्यक्ति", 0xFF546E7A),
        Cat("awards", "Awards & Honours", "पुरस्कार और सम्मान", 0xFFFFA000),
        Cat("sports", "Sports", "खेल", 0xFF00ACC1),
        Cat("states", "States in News", "राज्य समाचार", 0xFF7CB342),
        Cat("culture", "Art, Culture & Days", "कला, संस्कृति और दिवस", 0xFFC0CA33),
    )
    private val byId = categories.associateBy { it.id }
    fun cat(id: String): Cat = byId[id] ?: categories.first()
    fun catName(id: String, lang: String) = cat(id).let { if (lang == "hi") it.hi else it.en }

    data class Exam(val id: String, val name: String)

    val exams = listOf(
        Exam("upsc", "UPSC (Civil Services)"),
        Exam("state_psc", "State PSC (KPSC, MPSC, BPSC…)"),
        Exam("ssc", "SSC (CGL, CHSL, MTS…)"),
        Exam("banking", "Banking & Insurance"),
        Exam("railways", "Railways (RRB)"),
        Exam("defence", "Defence (NDA, CDS, AFCAT)"),
    )
}

// ---------------------------------------------------------------- user progress (stored on the phone)

@Serializable
data class DayProgress(
    val read: Set<String> = emptySet(),        // item ids viewed
    val sessionDone: Boolean = false,          // today's goal (read + quiz) finished
    val skipped: Boolean = false,
    val quizScore: Int = -1,
    val quizTotal: Int = 0,
    val doneAt: Long = 0,
)

@Serializable
data class AnswerStat(val right: Int = 0, val wrong: Int = 0, val last: Long = 0, val lastRight: Boolean = false)

/** Spaced repetition card for a question the user got wrong. box 0..3 → due after 1, 3, 7, 21 days. */
@Serializable
data class MistakeCard(val qid: String, val box: Int = 0, val dueEpochDay: Long, val added: Long)

@Serializable
data class Bookmark(val itemId: String, val date: String, val at: Long, val note: String = "")

@Serializable
data class TestResult(val kind: String, val title: String, val score: Int, val total: Int, val at: Long,
                      val seconds: Int = 0)

@Serializable
data class ProgressData(
    val version: Int = 1,
    val days: Map<String, DayProgress> = emptyMap(),
    val answers: Map<String, AnswerStat> = emptyMap(),
    val mistakes: Map<String, MistakeCard> = emptyMap(),
    val bookmarks: Map<String, Bookmark> = emptyMap(),
    val tests: List<TestResult> = emptyList(),
    val bestStreak: Int = 0,
)
