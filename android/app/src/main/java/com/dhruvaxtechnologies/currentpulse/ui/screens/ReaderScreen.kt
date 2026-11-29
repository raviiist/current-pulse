package com.dhruvaxtechnologies.currentpulse.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.dhruvaxtechnologies.currentpulse.CurrentPulseApp
import com.dhruvaxtechnologies.currentpulse.QuizSpec
import com.dhruvaxtechnologies.currentpulse.data.Item
import com.dhruvaxtechnologies.currentpulse.data.Planner
import com.dhruvaxtechnologies.currentpulse.ui.CategoryChip
import com.dhruvaxtechnologies.currentpulse.ui.LockedCard
import com.dhruvaxtechnologies.currentpulse.ui.NewsImage
import com.dhruvaxtechnologies.currentpulse.ui.Page
import com.dhruvaxtechnologies.currentpulse.ui.ReportDialog
import com.dhruvaxtechnologies.currentpulse.ui.niceDate
import com.dhruvaxtechnologies.currentpulse.ui.openUrl
import com.dhruvaxtechnologies.currentpulse.ui.shareItem
import com.dhruvaxtechnologies.currentpulse.ui.theme.Saffron
import kotlinx.coroutines.launch

@Composable
fun ReaderScreen(app: CurrentPulseApp, nav: NavController) {
    val spec = remember { app.reader }
    if (spec == null || spec.items.isEmpty()) {
        LaunchedEffect(Unit) { nav.popBackStack() }
        return
    }
    val s by app.prefs.settings.collectAsStateWithLifecycle()
    val pager = rememberPagerState(initialPage = spec.start.coerceIn(0, spec.items.lastIndex)) { spec.items.size + if (spec.session) 1 else 0 }
    val scope = rememberCoroutineScope()
    var lang by remember { mutableStateOf(if (s.lang == "hi") "hi" else "en") }
    val lib = app.repo.library.value

    LaunchedEffect(pager.currentPage) {
        app.speaker.stop()
        spec.items.getOrNull(pager.currentPage)?.let { item ->
            val date = spec.date ?: lib.dayOfItem[item.id]
            if (date != null) app.progress.markRead(date, item.id)
        }
    }

    val hasHindi = spec.items.any { it.hi != null }
    Page(
        title = if (pager.currentPage < spec.items.size) "${spec.title} · ${pager.currentPage + 1}/${spec.items.size}" else spec.title,
        nav = nav,
        actions = {
            if (hasHindi) Row(Modifier.padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(lang == "en", { lang = "en" }, { Text("EN") })
                FilterChip(lang == "hi", { lang = "hi" }, { Text("हि") })
            }
        },
        bottomBar = {
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                TextButton({ scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }, enabled = pager.currentPage > 0) { Text("Back") }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center) {
                    repeat(pager.pageCount.coerceAtMost(16)) { i ->
                        Box(Modifier.padding(3.dp).size(if (i == pager.currentPage) 9.dp else 6.dp).clip(CircleShape)
                            .background(if (i == pager.currentPage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant))
                    }
                }
                if (pager.currentPage < pager.pageCount - 1)
                    TextButton({ scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }) { Text("Next") }
                else if (!spec.session) TextButton({ nav.popBackStack() }) { Text("Done") }
                else Spacer(Modifier.width(64.dp))
            }
        },
    ) { pad ->
        HorizontalPager(pager, Modifier.fillMaxSize().padding(pad), beyondViewportPageCount = 1) { page ->
            if (page < spec.items.size) ItemCard(app, spec.items[page], lang, spec.date ?: lib.dayOfItem[spec.items[page].id])
            else SessionEnd(app, nav, spec.date ?: "", spec.items)
        }
    }
}

@Composable
fun ItemCard(app: CurrentPulseApp, item: Item, lang: String, date: String?) {
    val ctx = LocalContext.current
    val progress by app.progress.data.collectAsStateWithLifecycle()
    val speaking by app.speaker.speaking.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf(false) }
    val b = item.block(lang)
    val bookmarked = item.id in progress.bookmarks

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 8.dp)) {
        NewsImage(app, item, Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(20.dp)), iconSize = 72.dp, showCredit = true)
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            CategoryChip(item.category, lang)
            Spacer(Modifier.width(8.dp))
            Text(niceDate(item.source.published ?: date), style = MaterialTheme.typography.labelSmall,
                 color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(10.dp))
        Text(b.title, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(14.dp))
        b.bullets.forEach { line ->
            Row(Modifier.padding(bottom = 10.dp)) {
                Box(Modifier.padding(top = 9.dp).size(6.dp).clip(CircleShape).background(Saffron))
                Spacer(Modifier.width(12.dp))
                Text(line, style = MaterialTheme.typography.bodyLarge)
            }
        }
        if (b.angle.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            InfoBox(Icons.Outlined.TrackChanges, if (lang == "hi") "परीक्षा की दृष्टि से" else "Exam angle", b.angle,
                    MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
        }
        if (b.facts.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    Text(if (lang == "hi") "मुख्य तथ्य" else "Key facts", style = MaterialTheme.typography.labelLarge,
                         color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    b.facts.forEach { f ->
                        Row(Modifier.padding(vertical = 4.dp)) {
                            Text(f.k, Modifier.weight(0.42f), style = MaterialTheme.typography.bodyMedium,
                                 color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(f.v, Modifier.weight(0.58f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        if (b.context.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Timeline(if (lang == "hi") "पृष्ठभूमि: यहाँ तक कैसे पहुँचे" else "Background: how we got here", b.context,
                     if (lang == "hi") "सामान्य ज्ञान से, रिलीज़ से नहीं — परीक्षा से पहले जाँच लें" else "From general knowledge, not the release — verify before your exam")
        } else if (!b.background.isNullOrBlank()) {
            Spacer(Modifier.height(12.dp))
            InfoBox(Icons.Outlined.Lightbulb, if (lang == "hi") "सामान्य ज्ञान (पृष्ठभूमि)" else "General knowledge (background)",
                    b.background, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
        }

        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
            val speakingThis = speaking == item.id
            Action(if (speakingThis) Icons.Outlined.StopCircle else Icons.AutoMirrored.Outlined.VolumeUp, if (speakingThis) "Stop" else "Listen") {
                if (speakingThis) app.speaker.stop()
                else {
                    app.speaker.speak(item.id, (listOf(b.title) + b.bullets + listOf(b.angle)).joinToString(". "), lang)
                    app.speaker.lastError?.let { Toast.makeText(ctx, it, Toast.LENGTH_LONG).show() }
                }
            }
            Action(if (bookmarked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder, if (bookmarked) "Saved" else "Save") {
                app.progress.toggleBookmark(item, date ?: "")
            }
            Action(Icons.Outlined.Share, "Share") { ctx.shareItem(item, lang, date) }
            Action(Icons.Outlined.Flag, "Report") { report = true }
        }

        Spacer(Modifier.height(12.dp))
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, onClick = {
            if (item.source.url.isNotBlank()) ctx.openUrl(item.source.url)
        }) {
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Official source", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(item.source.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    item.source.license?.let {
                        Text("Text summarised from Wikipedia, licensed $it", style = MaterialTheme.typography.labelSmall,
                             color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Icon(Icons.AutoMirrored.Outlined.OpenInNew, "Open source", tint = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Top) {
            Icon(Icons.Outlined.Info, null, Modifier.size(14.dp).padding(top = 2.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(6.dp))
            Text("AI-written summary of the official release. Check the source before relying on it.",
                 style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(24.dp))
    }

    if (report) ReportDialog(b.title, { report = false }) { reason, note ->
        report = false
        scope.launch {
            app.reporter.report("USER_REPORT", "ITEM ${item.id} [$lang] — $reason${if (note.isNotBlank()) ": $note" else ""}\n${b.title}",
                                "warning", ref = item.id)
        }
        Toast.makeText(ctx, "Thank you! We'll check it.", Toast.LENGTH_SHORT).show()
    }
}

/** "How we got here": events in time order, drawn as a small vertical timeline. */
@Composable
private fun Timeline(title: String, steps: List<String>, note: String) {
    val fg = MaterialTheme.colorScheme.onSecondaryContainer
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.secondaryContainer).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.History, null, tint = fg, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(title, style = MaterialTheme.typography.labelLarge, color = fg)
        }
        Spacer(Modifier.height(8.dp))
        steps.forEachIndexed { i, step ->
            Row(Modifier.height(IntrinsicSize.Min)) {
                Column(Modifier.width(22.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.padding(top = 5.dp).size(10.dp).clip(CircleShape)
                        .background(if (i == steps.lastIndex) MaterialTheme.colorScheme.primary else Saffron))
                    if (i < steps.lastIndex) Box(Modifier.width(2.dp).weight(1f).background(fg.copy(alpha = 0.25f)))
                }
                Text(step, style = MaterialTheme.typography.bodyMedium, color = fg, modifier = Modifier.padding(start = 8.dp, bottom = 10.dp))
            }
        }
        Text(note, style = MaterialTheme.typography.labelSmall, color = fg.copy(alpha = 0.7f))
    }
}

@Composable
private fun InfoBox(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, text: String,
                    bg: androidx.compose.ui.graphics.Color, fg: androidx.compose.ui.graphics.Color) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(bg).padding(14.dp)) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, style = MaterialTheme.typography.labelLarge, color = fg)
            Spacer(Modifier.height(2.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = fg)
        }
    }
}

@Composable
private fun Action(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick) { Icon(icon, label, tint = MaterialTheme.colorScheme.primary) }
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Last page of the daily session: quiz (full version) or finish. */
@Composable
private fun SessionEnd(app: CurrentPulseApp, nav: NavController, date: String, items: List<Item>) {
    val s = app.prefs.settings.value
    val pack = app.repo.library.value.day(date)
    val full = app.fullAccess()
    val qs = if (pack != null) Planner.sessionQuestions(pack, items, s.quizGoal, app.repo.library.value, app.progress.data.value.answers.keys) else emptyList()
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center,
           horizontalAlignment = Alignment.CenterHorizontally) {
        Text("🎯", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text("You've read ${items.size} news", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(6.dp))
        if (full && qs.isNotEmpty()) {
            Text("Now lock it in with ${qs.size} quick questions.", style = MaterialTheme.typography.bodyLarge,
                 color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(20.dp))
            Button({
                app.quiz = QuizSpec("daily", "Quiz · ${niceDate(date)}", qs, sessionDate = date)
                nav.navigate("quiz") { popUpTo("reader") { inclusive = true } }
            }, Modifier.fillMaxWidth().height(50.dp)) { Text("Start the quiz") }
            TextButton({ app.progress.completeSession(date, 0, 0); nav.popBackStack() }) { Text("Skip the quiz today") }
        } else {
            if (!full) {
                Spacer(Modifier.height(12.dp))
                LockedCard("Daily quizzes, mistakes revision and tests are in the full version.") { nav.navigate("unlock") }
            }
            Spacer(Modifier.height(20.dp))
            OutlinedButton({ app.progress.completeSession(date, 0, 0); nav.popBackStack() }, Modifier.fillMaxWidth().height(50.dp)) {
                Text("Finish for today")
            }
        }
    }
}
