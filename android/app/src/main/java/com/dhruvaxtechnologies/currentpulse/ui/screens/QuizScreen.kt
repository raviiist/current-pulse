package com.dhruvaxtechnologies.currentpulse.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.dhruvaxtechnologies.currentpulse.CurrentPulseApp
import com.dhruvaxtechnologies.currentpulse.QuizSpec
import com.dhruvaxtechnologies.currentpulse.data.Question
import com.dhruvaxtechnologies.currentpulse.data.TestResult
import com.dhruvaxtechnologies.currentpulse.ui.Page
import com.dhruvaxtechnologies.currentpulse.ui.ProgressRing
import com.dhruvaxtechnologies.currentpulse.ui.ReportDialog
import com.dhruvaxtechnologies.currentpulse.ui.theme.Bad
import com.dhruvaxtechnologies.currentpulse.ui.theme.BadSoft
import com.dhruvaxtechnologies.currentpulse.ui.theme.Ok
import com.dhruvaxtechnologies.currentpulse.ui.theme.OkSoft
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * One quiz runner for everything.
 *  - practice mode (daily, mistakes, category, quick): answer → instantly see right/wrong + explanation
 *  - exam mode (timedMinutes > 0: weekly / monthly tests): answer all, move freely, submit, then review
 */
@Composable
fun QuizScreen(app: CurrentPulseApp, nav: NavController) {
    val spec = remember { app.quiz }
    if (spec == null || spec.questions.isEmpty()) {
        LaunchedEffect(Unit) { nav.popBackStack() }
        return
    }
    val s by app.prefs.settings.collectAsStateWithLifecycle()
    var lang by remember { mutableStateOf(if (s.lang == "hi") "hi" else "en") }
    val exam = spec.timedMinutes > 0
    val qs = spec.questions
    val chosen = remember { mutableStateListOf<Int?>().apply { repeat(qs.size) { add(null) } } }
    var index by remember { mutableIntStateOf(0) }
    var finished by remember { mutableStateOf(false) }
    var secondsLeft by remember { mutableIntStateOf(spec.timedMinutes * 60) }
    var confirmExit by remember { mutableStateOf(false) }
    val startedAt = remember { System.currentTimeMillis() }

    fun finish() {
        if (finished) return
        if (exam) qs.forEachIndexed { i, q -> chosen[i]?.let { app.progress.recordAnswer(q, it == q.answer) } }
        val score = qs.indices.count { chosen[it] == qs[it].answer }
        val answered = chosen.count { it != null }
        if (spec.sessionDate != null) app.progress.completeSession(spec.sessionDate, score, qs.size)
        if (spec.kind in listOf("weekly", "monthly", "category", "mistakes", "quick") && answered > 0) {
            app.progress.addTest(TestResult(spec.kind, spec.title, score, qs.size, System.currentTimeMillis(),
                                            ((System.currentTimeMillis() - startedAt) / 1000).toInt()))
        }
        finished = true
    }

    if (exam && !finished) LaunchedEffect(Unit) {
        while (secondsLeft > 0 && !finished) { delay(1000); secondsLeft-- }
        if (!finished) finish()
    }
    BackHandler(enabled = !finished && chosen.any { it != null }) { confirmExit = true }

    Page(
        title = if (finished) "Result" else spec.title,
        nav = nav,
        actions = {
            if (qs.any { it.hi != null }) Row(Modifier.padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(lang == "en", { lang = "en" }, { Text("EN") })
                FilterChip(lang == "hi", { lang = "hi" }, { Text("हि") })
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            if (finished) Result(app, nav, spec, chosen.toList(), lang)
            else QuestionPage(app, qs[index], index, qs.size, chosen[index], exam, lang, secondsLeft,
                answeredCount = chosen.count { it != null },
                onReadNews = { openItems(app, nav, "News", null, listOf(it), 0) },
                onChoose = { opt ->
                    if (exam) chosen[index] = opt
                    else if (chosen[index] == null) {
                        chosen[index] = opt
                        app.progress.recordAnswer(qs[index], opt == qs[index].answer)
                    }
                },
                onPrev = { if (index > 0) index-- },
                onNext = { if (index < qs.lastIndex) index++ else finish() },
                onSubmit = { finish() })
        }
    }

    if (confirmExit) AlertDialog(
        onDismissRequest = { confirmExit = false },
        title = { Text("Leave the quiz?") },
        text = { Text(if (exam) "Your answers so far will be submitted." else "Answers you gave are saved.") },
        confirmButton = { TextButton({ confirmExit = false; if (exam) finish() else nav.popBackStack() }) { Text(if (exam) "Submit" else "Leave") } },
        dismissButton = { TextButton({ confirmExit = false }) { Text("Stay") } },
    )
}

@Composable
private fun QuestionPage(app: CurrentPulseApp, q: Question, index: Int, total: Int, chosen: Int?, exam: Boolean, lang: String,
                         secondsLeft: Int, answeredCount: Int, onReadNews: (com.dhruvaxtechnologies.currentpulse.data.Item) -> Unit,
                         onChoose: (Int) -> Unit, onPrev: () -> Unit,
                         onNext: () -> Unit, onSubmit: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var report by remember(q.id) { mutableStateOf(false) }
    val b = q.block(lang)
    val revealed = !exam && chosen != null
    Column(Modifier.fillMaxSize()) {
        LinearProgressIndicator(progress = { (index + 1) / total.toFloat() }, modifier = Modifier.fillMaxWidth())
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Question ${index + 1} of $total", style = MaterialTheme.typography.labelLarge,
                     color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                if (exam) {
                    Icon(Icons.Outlined.Timer, null, Modifier.size(16.dp),
                         tint = if (secondsLeft < 60) Bad else MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(4.dp))
                    Text("%d:%02d".format(secondsLeft / 60, secondsLeft % 60), style = MaterialTheme.typography.labelLarge,
                         color = if (secondsLeft < 60) Bad else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton({ report = true }) { Icon(Icons.Outlined.Flag, "Report", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Spacer(Modifier.height(8.dp))
            Text(b.q, style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(18.dp))
            b.options.forEachIndexed { i, opt ->
                val isAns = i == q.answer
                val bg = when {
                    revealed && isAns -> OkSoft
                    revealed && i == chosen -> BadSoft
                    exam && i == chosen -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.surface
                }
                val border = when {
                    revealed && isAns -> Ok
                    revealed && i == chosen -> Bad
                    exam && i == chosen -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.outlineVariant
                }
                Surface(shape = RoundedCornerShape(14.dp), color = bg, border = BorderStroke(1.5.dp, border),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(14.dp))
                            .clickable(enabled = exam || chosen == null) { onChoose(i) }) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(28.dp).clip(CircleShape).background(border.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                            Text("ABCD"[i].toString(), style = MaterialTheme.typography.labelLarge,
                                 color = if (revealed && (isAns || i == chosen)) border else MaterialTheme.colorScheme.onSurface)
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(opt, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f),
                             color = if (revealed && (isAns || i == chosen)) Color(0xFF151B26) else MaterialTheme.colorScheme.onSurface)
                        if (revealed && isAns) Icon(Icons.Outlined.CheckCircle, null, tint = Ok)
                        if (revealed && i == chosen && !isAns) Icon(Icons.Outlined.Cancel, null, tint = Bad)
                    }
                }
            }
            if (revealed) {
                Spacer(Modifier.height(6.dp))
                Text(if (chosen == q.answer) "Correct! 🎉" else "Not quite — the answer is ${"ABCD"[q.answer]}.",
                     style = MaterialTheme.typography.titleMedium, color = if (chosen == q.answer) Ok else Bad)
                if (b.explain.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(b.explain, style = MaterialTheme.typography.bodyMedium)
                }
                val item = app.repo.library.value.itemById[q.item]
                if (item != null) {
                    Spacer(Modifier.height(8.dp))
                    Text("From: ${item.block(lang).title}", style = MaterialTheme.typography.labelSmall,
                         color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton({ onReadNews(item) }) { Text("Read this news") }
                }
            }
        }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (exam) {
                OutlinedButton(onPrev, enabled = index > 0, modifier = Modifier.weight(1f)) { Text("Previous") }
                if (index < total - 1) Button(onNext, Modifier.weight(1f)) { Text("Next") }
                else Button(onSubmit, Modifier.weight(1f)) { Text("Submit ($answeredCount/$total)") }
            } else {
                Button(onNext, enabled = chosen != null, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text(if (index < total - 1) "Next question" else "See result")
                }
            }
        }
    }
    if (report) ReportDialog(b.q, { report = false }) { reason, note ->
        report = false
        scope.launch {
            app.reporter.report("USER_REPORT", "QUESTION ${q.id} [$lang] — $reason${if (note.isNotBlank()) ": $note" else ""}\n${b.q}",
                                "warning", ref = q.id)
        }
        Toast.makeText(ctx, "Thank you! We'll check it.", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun Result(app: CurrentPulseApp, nav: NavController, spec: QuizSpec, chosen: List<Int?>, lang: String) {
    val qs = spec.questions
    val score = qs.indices.count { chosen[it] == qs[it].answer }
    val pct = if (qs.isEmpty()) 0 else score * 100 / qs.size
    val wrong = qs.filterIndexed { i, q -> chosen[i] != null && chosen[i] != q.answer }
    val ctx = LocalContext.current
    if (spec.sessionDate != null) LaunchedEffect(Unit) {
        ctx.findActivity()?.let { com.dhruvaxtechnologies.currentpulse.ui.Review.maybeAsk(it, app) }
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        item {
            Column(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                ProgressRing(pct / 100f, size = 120.dp, stroke = 12.dp, color = if (pct >= 60) Ok else MaterialTheme.colorScheme.secondary,
                             track = MaterialTheme.colorScheme.surfaceVariant) {
                    Text("$score/${qs.size}", style = MaterialTheme.typography.headlineSmall)
                }
                Spacer(Modifier.height(12.dp))
                Text(when { pct >= 90 -> "Outstanding!"; pct >= 70 -> "Great work!"; pct >= 50 -> "Good effort"; else -> "Keep going — revision helps" },
                     style = MaterialTheme.typography.titleLarge)
                if (wrong.isNotEmpty()) Text("${wrong.size} question${if (wrong.size > 1) "s" else ""} added to your Mistakes deck for revision.",
                     style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (wrong.isNotEmpty()) OutlinedButton({
                        app.quiz = QuizSpec("mistakes", "Retry mistakes", wrong)
                        nav.navigate("quiz") { popUpTo("quiz") { inclusive = true } }
                    }) { Text("Retry wrong ones") }
                    Button({ nav.popBackStack() }) { Text("Done") }
                }
            }
        }
        item { Text("Review", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(vertical = 8.dp)) }
        itemsIndexed(qs) { i, q ->
            val b = q.block(lang)
            val c = chosen[i]
            val right = c == q.answer
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(if (right) Icons.Outlined.CheckCircle else Icons.Outlined.Cancel, null, tint = if (right) Ok else Bad,
                             modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("${i + 1}. ${b.q}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Answer: ${b.options.getOrNull(q.answer) ?: ""}", style = MaterialTheme.typography.bodyMedium, color = Ok)
                    if (!right) Text(if (c == null) "Not answered" else "Your answer: ${b.options.getOrNull(c) ?: ""}",
                                     style = MaterialTheme.typography.bodyMedium, color = Bad)
                    if (b.explain.isNotBlank()) Text(b.explain, style = MaterialTheme.typography.bodySmall,
                                                     color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val item = app.repo.library.value.itemById[q.item]
                    if (item != null) TextButton({ openItems(app, nav, "News", null, listOf(item), 0) }) { Text("Read the news") }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}
