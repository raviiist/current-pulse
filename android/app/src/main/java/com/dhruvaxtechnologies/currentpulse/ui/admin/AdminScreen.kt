package com.dhruvaxtechnologies.currentpulse.ui.admin

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.dhruvaxtechnologies.currentpulse.CurrentPulseApp
import com.dhruvaxtechnologies.currentpulse.admin.ErrorDoc
import com.dhruvaxtechnologies.currentpulse.admin.HealthDoc
import com.dhruvaxtechnologies.currentpulse.admin.ReviewDoc
import com.dhruvaxtechnologies.currentpulse.ui.CategoryChip
import com.dhruvaxtechnologies.currentpulse.ui.EmptyState
import com.dhruvaxtechnologies.currentpulse.ui.Page
import com.dhruvaxtechnologies.currentpulse.ui.Pill
import com.dhruvaxtechnologies.currentpulse.ui.SoftCard
import com.dhruvaxtechnologies.currentpulse.ui.niceDate
import com.dhruvaxtechnologies.currentpulse.ui.openUrl
import com.dhruvaxtechnologies.currentpulse.ui.screens.SOURCES
import com.dhruvaxtechnologies.currentpulse.ui.theme.Bad
import com.dhruvaxtechnologies.currentpulse.ui.theme.Ok
import com.dhruvaxtechnologies.currentpulse.ui.theme.Warn
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

/**
 * Developer-only. Review: items held back by a check (approve → live at next publish, ~1 h).
 * Live: hide a wrong item/question. Problems: server errors + phone reports + users' mistake reports.
 * Health: did tonight's job and the publish run; switches.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminScreen(app: CurrentPulseApp, nav: NavController) {
    if (!app.admin.isAdmin()) {
        Page("Admin", nav) { pad -> Box(Modifier.padding(pad)) { EmptyState("Not signed in", "Settings › Developer sign-in.") } }
        return
    }
    var tab by remember { mutableIntStateOf(0) }
    var reload by remember { mutableIntStateOf(0) }
    val tabs = listOf("Review", "Live", "Problems", "Health")
    Page("Admin", nav, actions = { IconButton({ reload++ }) { Icon(Icons.Outlined.Refresh, "Reload") } }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            PrimaryTabRow(selectedTabIndex = tab) {
                tabs.forEachIndexed { i, t -> Tab(tab == i, { tab = i }, text = { Text(t) }) }
            }
            when (tab) {
                0 -> ReviewTab(app, reload)
                1 -> LiveTab(app, reload)
                2 -> ProblemsTab(app, reload)
                else -> HealthTab(app, reload)
            }
        }
    }
}

@Composable
private fun <T> Loader(key: Int, load: suspend () -> T, content: @Composable (T, () -> Unit) -> Unit) {
    var data by remember { mutableStateOf<T?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var n by remember { mutableIntStateOf(0) }
    LaunchedEffect(key, n) {
        err = null
        runCatching { load() }.onSuccess { data = it }.onFailure { err = it.message ?: it.javaClass.simpleName }
    }
    when {
        err != null -> EmptyState("Could not load", err ?: "")
        data == null -> Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        else -> content(data as T) { n++ }
    }
}

@Composable
private fun ReviewTab(app: CurrentPulseApp, key: Int) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    Loader(key, { app.admin.pendingReview() }) { list: List<ReviewDoc>, again ->
        if (list.isEmpty()) { EmptyState("Nothing to review", "Items that fail a check wait here. Nothing waits on you: if you do nothing, they simply stay unpublished."); return@Loader }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            items(list, key = { it.id }) { r ->
                SoftCard(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CategoryChip(r.category, "en")
                            Spacer(Modifier.padding(4.dp))
                            Text(niceDate(r.day), style = MaterialTheme.typography.labelSmall)
                        }
                        Text(r.title, style = MaterialTheme.typography.titleMedium)
                        r.bullets.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                        Spacer(Modifier.height(6.dp))
                        r.problems.forEach { Text("⚠ $it", style = MaterialTheme.typography.bodySmall, color = Warn) }
                        if (r.questions.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text("Questions (verified):", style = MaterialTheme.typography.labelLarge)
                            r.questions.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                        }
                        TextButton({ ctx.openUrl(r.url) }) { Text("Open source: ${r.source}") }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button({ scope.launch {
                                runCatching { app.admin.decide(r.id, true) }.onSuccess {
                                    Toast.makeText(ctx, "Approved — live within about an hour", Toast.LENGTH_SHORT).show(); again()
                                }.onFailure { Toast.makeText(ctx, it.message, Toast.LENGTH_LONG).show() }
                            } }) { Text("Approve") }
                            OutlinedButton({ scope.launch {
                                runCatching { app.admin.decide(r.id, false) }.onSuccess { again() }
                                    .onFailure { Toast.makeText(ctx, it.message, Toast.LENGTH_LONG).show() }
                            } }) { Text("Reject") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveTab(app: CurrentPulseApp, key: Int) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val lib = app.repo.library.value
    Loader(key, { app.admin.hidden() }) { hidden: List<Triple<String, String, String>>, again ->
        val hiddenIds = hidden.map { it.first }.toSet()
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            if (hidden.isNotEmpty()) {
                item { Text("Hidden (${hidden.size})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(vertical = 8.dp)) }
                items(hidden, key = { "h" + it.first }) { (id, day, what) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("$day · $what", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        TextButton({ scope.launch { runCatching { app.admin.unhide(id) }; again() } }) { Text("Unhide") }
                    }
                }
            }
            lib.days.take(3).forEach { d ->
                item { Text(niceDate(d.date), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)) }
                items(d.items, key = { "i" + it.id }) { it ->
                    SoftCard(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Column {
                            Text(it.en.title, style = MaterialTheme.typography.titleMedium)
                            Text(it.source.name, style = MaterialTheme.typography.labelSmall)
                            Row {
                                if (it.id in hiddenIds) Pill("hidden at next publish", Bad)
                                else TextButton({ scope.launch {
                                    runCatching { app.admin.hide(it.id, d.date, it.en.title) }
                                        .onSuccess { Toast.makeText(ctx, "Hidden from the next publish (~1 h)", Toast.LENGTH_SHORT).show(); again() }
                                        .onFailure { e -> Toast.makeText(ctx, e.message, Toast.LENGTH_LONG).show() }
                                } }) { Text("Hide item") }
                                TextButton({ ctx.openUrl(it.source.url) }) { Text("Source") }
                            }
                            (lib.questionsByItem[it.id] ?: emptyList()).forEach { q ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Q: ${q.en.q} → ${q.en.options.getOrNull(q.answer)}", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                    if (q.id !in hiddenIds) TextButton({ scope.launch {
                                        runCatching { app.admin.hide(q.id, d.date, "Q: " + q.en.q) }.onSuccess { again() }
                                    } }) { Text("Hide") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProblemsTab(app: CurrentPulseApp, key: Int) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    Loader(key, { app.admin.openErrors() }) { list: List<ErrorDoc>, again ->
        if (list.isEmpty()) { EmptyState("All clear ✓", "No open problems from the server or phones."); return@Loader }
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            items(list, key = { it.collection + it.id }) { e ->
                val color = when (e.severity) { "critical" -> Bad; "error" -> Bad; "warning" -> Warn; else -> MaterialTheme.colorScheme.onSurfaceVariant }
                SoftCard(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Pill(e.severity, color)
                            Spacer(Modifier.padding(4.dp))
                            Text(e.code, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            if (e.count > 1) Text("×${e.count}", style = MaterialTheme.typography.labelSmall)
                        }
                        Text(e.message, style = MaterialTheme.typography.bodySmall, maxLines = 8)
                        e.hint?.let { Text("What to do: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
                        Text(listOfNotNull(e.at.take(16).replace("T", " "), e.ref, e.device).joinToString(" · "),
                             style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row {
                            e.runUrl?.let { u -> TextButton({ ctx.openUrl(u) }) { Text("Open run log") } }
                            TextButton({ scope.launch { runCatching { app.admin.resolve(e) }; again() } }) { Text("Mark solved") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HealthTab(app: CurrentPulseApp, key: Int) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    Loader(key, { app.admin.health() }) { h: HealthDoc, again ->
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            item { StatusCard("Nightly digest (~23:11 IST)", h.nightly, 30) }
            item { StatusCard("Publish (hourly)", h.publish, 4) }
            item {
                val stats = h.nightly["stats"] as? Map<*, *>
                SoftCard(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Column {
                        Text("Last night", style = MaterialTheme.typography.titleMedium)
                        if (stats == null) Text("No run yet.")
                        else listOf("collected", "new", "noise", "picked", "written", "published_items", "published_questions",
                                    "held_for_review", "dropped", "questions_dropped", "duplicates", "ai_calls", "sources_failed").forEach { k ->
                            Row { Text(k.replace('_', ' '), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                  Text(stats[k]?.toString() ?: "–", style = MaterialTheme.typography.bodySmall) }
                        }
                        (h.nightly["notes"] as? List<*>)?.takeIf { it.isNotEmpty() }?.let { notes ->
                            Spacer(Modifier.height(6.dp))
                            Text("Notes", style = MaterialTheme.typography.labelLarge)
                            notes.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
            }
            item {
                SoftCard(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Column {
                        Text("Publishing rules", style = MaterialTheme.typography.titleMedium)
                        val auto = h.settings["auto_publish"] as? Boolean ?: true
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Auto-publish items that pass every check", style = MaterialTheme.typography.bodyMedium)
                                Text("Off = everything waits in Review", style = MaterialTheme.typography.labelSmall)
                            }
                            Switch(auto, { v -> scope.launch { runCatching { app.admin.setSetting("auto_publish", v) }; again() } })
                        }
                        val per = (h.settings["items_per_day"] as? Number)?.toInt() ?: 16
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Items per night: $per", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            TextButton({ scope.launch { runCatching { app.admin.setSetting("items_per_day", (per - 2).coerceAtLeast(6)) }; again() } }) { Text("−") }
                            TextButton({ scope.launch { runCatching { app.admin.setSetting("items_per_day", (per + 2).coerceAtMost(24)) }; again() } }) { Text("+") }
                        }
                        var notice by remember { mutableStateOf(h.settings["notice_en"] as? String ?: "") }
                        OutlinedTextField(notice, { notice = it.take(300) }, Modifier.fillMaxWidth(),
                                          label = { Text("Notice to all users (empty = none)") })
                        TextButton({ scope.launch {
                            runCatching { app.admin.setSetting("notice_en", notice.ifBlank { null }) }
                                .onSuccess { Toast.makeText(ctx, "Saved — shows after the next publish", Toast.LENGTH_SHORT).show() }
                        } }) { Text("Save notice") }
                    }
                }
            }
            item {
                SoftCard(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Column {
                        Text("Sources (edit server/config/sources.yaml on GitHub)", style = MaterialTheme.typography.titleMedium)
                        SOURCES.forEach { (n, u) -> TextButton({ ctx.openUrl(u) }) { Text(n) } }
                        TextButton({ ctx.openUrl("https://github.com/raviiist/current-pulse/actions") }) { Text("GitHub Actions (run logs)") }
                    }
                }
            }
            item { Text("Phone: ${app.reporter.pending()} report(s) waiting to send · last download ${
                if (app.prefs.lastSyncOk > 0) Duration.between(Instant.ofEpochMilli(app.prefs.lastSyncOk), Instant.now()).toMinutes().toString() + " min ago" else "never"}",
                style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(vertical = 12.dp)) }
        }
    }
}

@Composable
private fun StatusCard(title: String, m: Map<String, Any?>, redAfterHours: Long) {
    val last = (m["last_success"] as? String)?.let { runCatching { Instant.parse(it.replace("+00:00", "Z")) }.getOrNull() }
    val hours = last?.let { Duration.between(it, Instant.now()).toHours() }
    val ok = hours != null && hours < redAfterHours && (m["state"] == null || m["state"] == "ok")
    SoftCard(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Pill(if (ok) "OK" else "CHECK", if (ok) Ok else Bad)
            }
            Text("Last success: " + (hours?.let { "$it h ago" } ?: "never") + " · state: ${m["state"] ?: "–"}",
                 style = MaterialTheme.typography.bodySmall)
            listOf("day", "items", "questions", "latest", "days").forEach { k ->
                m[k]?.let { Text("$k: $it", style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}
