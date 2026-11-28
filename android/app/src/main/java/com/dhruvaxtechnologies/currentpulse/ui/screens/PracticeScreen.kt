package com.dhruvaxtechnologies.currentpulse.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.Quiz
import com.dhruvaxtechnologies.currentpulse.ui.HeaderColors
import com.dhruvaxtechnologies.currentpulse.ui.TabPage
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.dhruvaxtechnologies.currentpulse.CurrentPulseApp
import com.dhruvaxtechnologies.currentpulse.QuizSpec
import com.dhruvaxtechnologies.currentpulse.data.Catalog
import com.dhruvaxtechnologies.currentpulse.data.Planner
import com.dhruvaxtechnologies.currentpulse.ui.LockedCard
import com.dhruvaxtechnologies.currentpulse.ui.Page
import com.dhruvaxtechnologies.currentpulse.ui.SectionTitle
import com.dhruvaxtechnologies.currentpulse.ui.SoftCard
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PracticeScreen(app: CurrentPulseApp, nav: NavController) {
    val lib by app.repo.library.collectAsStateWithLifecycle()
    val progress by app.progress.data.collectAsStateWithLifecycle()
    val s by app.prefs.settings.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val full = app.fullAccess()
    val lang = if (s.lang == "hi") "hi" else "en"

    fun start(spec: QuizSpec?) {
        if (!full) { nav.navigate("unlock"); return }
        if (spec == null || spec.questions.isEmpty()) {
            Toast.makeText(ctx, "Not enough questions yet — come back after a few more days of news.", Toast.LENGTH_LONG).show()
            return
        }
        app.quiz = spec
        nav.navigate("quiz")
    }

    TabPage("Practice", "Quizzes, tests and smart revision", Icons.Outlined.Quiz, HeaderColors.practice) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            if (!full) {
                LockedCard("Practice, tests and revision unlock with the full version (one-time purchase).") { nav.navigate("unlock") }
                Spacer(Modifier.height(8.dp))
            }
            val due = app.progress.dueMistakes(lib)
            val allMist = progress.mistakes.size
            BigTile(Icons.Outlined.Replay, "Mistakes deck",
                if (allMist == 0) "No mistakes to revise. Wrong answers land here and come back after 1, 3, 7 and 21 days."
                else "${due.size} due today · $allMist in the deck", Color(0xFFC62828)) {
                val list = if (due.isNotEmpty()) due else app.progress.allMistakes(lib).take(15)
                start(QuizSpec("mistakes", if (due.isNotEmpty()) "Mistakes due today" else "Mistakes (early revision)", list.take(20)))
            }
            BigTile(Icons.Outlined.Bolt, "Quick 10", "10 questions from the last 30 days — fresh ones first.", Color(0xFFF59E0B)) {
                start(QuizSpec("quick", "Quick 10", Planner.quickMix(lib, progress, 10)))
            }

            BigTile(Icons.Outlined.TableChart, "Revision tables",
                "Schemes, appointments, awards, reports & indices, sports… one line each with key facts, month-wise.",
                Color(0xFF0E7466)) { if (full) nav.navigate("tables") else nav.navigate("unlock") }

            SectionTitle("Tests")
            val today = LocalDate.now()
            val thisWeek = Planner.weeklyTest(lib, today)
            val lastWeek = Planner.weeklyTest(lib, today.minusWeeks(1))
            BigTile(Icons.Outlined.DateRange, "Weekly test",
                thisWeek?.let { "This week · ${it.questions.size} questions · ${it.minutes} min (timed)" }
                    ?: "Available after a few days of this week's news.", MaterialTheme.colorScheme.primary) {
                start(thisWeek?.let { QuizSpec(it.kind, it.title, it.questions, it.minutes) })
            }
            if (lastWeek != null) BigTile(Icons.Outlined.DateRange, "Last week's test",
                "${lastWeek.questions.size} questions · ${lastWeek.minutes} min", MaterialTheme.colorScheme.primary) {
                start(QuizSpec(lastWeek.kind, lastWeek.title, lastWeek.questions, lastWeek.minutes))
            }
            val months = Planner.months(lib).take(6)
            if (months.isNotEmpty()) {
                SectionTitle("Monthly tests")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    months.forEach { ym ->
                        AssistChip(onClick = {
                            val t = Planner.monthlyTest(lib, ym)
                            start(t?.let { QuizSpec(it.kind, it.title, it.questions, it.minutes) })
                        }, label = { Text(monthName(ym)) }, leadingIcon = { Icon(Icons.Outlined.EventNote, null, Modifier.size(18.dp)) })
                    }
                }
            }

            SectionTitle("Practice by subject")
            val stats = app.progress.stats(lib)
            val counts = lib.allQuestions.groupingBy { lib.itemById[it.item]?.category ?: "" }.eachCount()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Catalog.categories.filter { (counts[it.id] ?: 0) > 0 }.forEach { c ->
                    val stat = stats.byCategory[c.id]
                    AssistChip(onClick = {
                        start(QuizSpec("category", Catalog.catName(c.id, lang), Planner.categoryPractice(lib, progress, c.id)))
                    }, label = {
                        Text("${Catalog.catName(c.id, lang)} · ${counts[c.id]}" +
                             (stat?.let { if (it.second > 0) " · ${it.first * 100 / it.second}%" else "" } ?: ""))
                    }, leadingIcon = { Box(Modifier.size(10.dp).clip(CircleShape).background(Color(c.color))) })
                }
            }
            if (counts.isEmpty()) Text("Questions appear here as daily digests arrive.", style = MaterialTheme.typography.bodyMedium,
                                       color = MaterialTheme.colorScheme.onSurfaceVariant)

            SectionTitle("Saved")
            BigTile(Icons.Outlined.Bookmarks, "Bookmarks", "${progress.bookmarks.size} saved news with your notes",
                    MaterialTheme.colorScheme.tertiary) { if (full) nav.navigate("bookmarks") else nav.navigate("unlock") }

            if (progress.tests.isNotEmpty()) {
                SectionTitle("Recent results")
                progress.tests.takeLast(6).reversed().forEach { t ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Text(t.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text("${t.score}/${t.total}", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

fun monthName(ym: YearMonth) = ym.month.name.lowercase().replaceFirstChar { it.uppercase() }.take(3) + " " + ym.year

@Composable
private fun BigTile(icon: ImageVector, title: String, text: String, color: Color, onClick: () -> Unit) {
    SoftCard(Modifier.fillMaxWidth().padding(vertical = 5.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(color.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = color)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
