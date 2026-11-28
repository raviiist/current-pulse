package com.dhruvaxtechnologies.currentpulse.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CalendarMonth
import com.dhruvaxtechnologies.currentpulse.ui.HeaderColors
import com.dhruvaxtechnologies.currentpulse.ui.TabPage
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.dhruvaxtechnologies.currentpulse.CurrentPulseApp
import com.dhruvaxtechnologies.currentpulse.QuizSpec
import com.dhruvaxtechnologies.currentpulse.data.Catalog
import com.dhruvaxtechnologies.currentpulse.data.Planner
import com.dhruvaxtechnologies.currentpulse.ui.CategoryChip
import com.dhruvaxtechnologies.currentpulse.ui.EmptyState
import com.dhruvaxtechnologies.currentpulse.ui.LockedCard
import com.dhruvaxtechnologies.currentpulse.ui.Page
import com.dhruvaxtechnologies.currentpulse.ui.SoftCard
import com.dhruvaxtechnologies.currentpulse.ui.niceDate
import com.dhruvaxtechnologies.currentpulse.ui.theme.Ok
import com.dhruvaxtechnologies.currentpulse.ui.theme.Saffron
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun ArchiveScreen(app: CurrentPulseApp, nav: NavController) {
    val lib by app.repo.library.collectAsStateWithLifecycle()
    val progress by app.progress.data.collectAsStateWithLifecycle()
    val s by app.prefs.settings.collectAsStateWithLifecycle()
    val full = app.fullAccess()
    val lang = if (s.lang == "hi") "hi" else "en"
    var query by rememberSaveable { mutableStateOf("") }
    var cat by rememberSaveable { mutableStateOf<String?>(null) }
    var month by remember { mutableStateOf(lib.latest?.let { YearMonth.from(it.localDate) } ?: YearMonth.now()) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openOutputStream(uri)?.use { MonthlyPdf.write(it, lib, month, lang) } ?: error("cannot open file")
                }.isSuccess
            }
            Toast.makeText(ctx, if (ok) "Monthly notes saved as PDF" else "Could not save the PDF", Toast.LENGTH_SHORT).show()
        }
    }

    TabPage("Archive", "Every day's news, search and monthly notes", Icons.Outlined.CalendarMonth, HeaderColors.archive) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad)) {
            item {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    placeholder = { Text("Search news: RBI, scheme, award…") }, singleLine = true,
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    trailingIcon = { if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Outlined.Close, "Clear") } })
            }
            item {
                LazyRow(Modifier.padding(vertical = 8.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { FilterChip(cat == null, { cat = null }, { Text("All") }) }
                    items(Catalog.categories) { c -> FilterChip(cat == c.id, { cat = if (cat == c.id) null else c.id }, { Text(Catalog.catName(c.id, lang)) }) }
                }
            }
            if (!full) item {
                Box(Modifier.padding(16.dp)) {
                    LockedCard("The full archive, search and monthly PDF notes unlock with the full version. Today's news stays free.") {
                        nav.navigate("unlock")
                    }
                }
            }
            if (lib.days.isEmpty()) {
                item { EmptyState("No days yet", "Daily digests you download appear here.") }
                return@LazyColumn
            }
            if (query.isNotBlank() || cat != null) {
                val res = Planner.search(lib, query, cat)
                item {
                    Text("${res.size} result${if (res.size == 1) "" else "s"}", Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                         style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val shown = if (full) res.take(300) else res.filter { it.first == lib.latest?.date }
                items(shown, key = { it.second.id }) { (date, item) ->
                    HeadlineRow(item, lang, read = item.id in (progress.days[date]?.read ?: emptySet()), date = date, app = app) {
                        openItems(app, nav, "Search", null, shown.map { it.second }, shown.indexOfFirst { it.second.id == item.id })
                    }
                }
                return@LazyColumn
            }
            item {
                Calendar(month, lib.days.associate { it.date to it }, progress.days, onMonth = { month = it }) { date ->
                    if (full || date == lib.latest?.date) nav.navigate("day/$date") else nav.navigate("unlock")
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({
                        if (!full) nav.navigate("unlock")
                        else pdfLauncher.launch("CurrentPulse-${month}.pdf")
                    }, Modifier.weight(1f)) {
                        Icon(Icons.Outlined.PictureAsPdf, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Month notes PDF")
                    }
                    OutlinedButton({
                        val t = Planner.monthlyTest(lib, month)
                        if (!full) nav.navigate("unlock")
                        else if (t == null) Toast.makeText(ctx, "Not enough questions in this month yet", Toast.LENGTH_SHORT).show()
                        else { app.quiz = QuizSpec(t.kind, t.title, t.questions, t.minutes); nav.navigate("quiz") }
                    }, Modifier.weight(1f)) { Text("Month test") }
                }
            }
            val inMonth = lib.days.filter { YearMonth.from(it.localDate) == month }
            items(inMonth, key = { it.date }) { d ->
                val dp = progress.days[d.date]
                SoftCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), onClick = {
                    if (full || d.date == lib.latest?.date) nav.navigate("day/${d.date}") else nav.navigate("unlock")
                }) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(niceDate(d.date), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Text(when { dp?.sessionDone == true -> "Done ✓"; dp?.skipped == true -> "Skipped"; (dp?.read?.size ?: 0) > 0 -> "Started"; else -> "" },
                                 style = MaterialTheme.typography.labelLarge, color = if (dp?.sessionDone == true) Ok else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(d.items.sortedBy { it.rank }.take(2).joinToString(" · ") { it.block(lang).title },
                             style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun Calendar(month: YearMonth, packs: Map<String, com.dhruvaxtechnologies.currentpulse.data.DayPack>,
                     prog: Map<String, com.dhruvaxtechnologies.currentpulse.data.DayProgress>,
                     onMonth: (YearMonth) -> Unit, onDay: (String) -> Unit) {
    SoftCard(Modifier.fillMaxWidth().padding(16.dp)) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton({ onMonth(month.minusMonths(1)) }) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Previous month") }
                Text(month.month.name.lowercase().replaceFirstChar { it.uppercase() } + " " + month.year,
                     Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                IconButton({ onMonth(month.plusMonths(1)) }, enabled = month < YearMonth.now()) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Next month")
                }
            }
            Row { listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall,
                     color = MaterialTheme.colorScheme.onSurfaceVariant)
            } }
            val first = month.atDay(1)
            val offset = first.dayOfWeek.value - 1
            val cells = offset + month.lengthOfMonth()
            val today = LocalDate.now()
            for (row in 0 until (cells + 6) / 7) {
                Row {
                    for (col in 0 until 7) {
                        val dayNum = row * 7 + col - offset + 1
                        Box(Modifier.weight(1f).height(44.dp).padding(3.dp), contentAlignment = Alignment.Center) {
                            if (dayNum in 1..month.lengthOfMonth()) {
                                val date = month.atDay(dayNum)
                                val key = date.toString()
                                val has = key in packs
                                val p = prog[key]
                                val bg = when {
                                    p?.sessionDone == true -> Ok
                                    has && (p?.read?.isNotEmpty() == true) -> Saffron
                                    else -> Color.Transparent
                                }
                                Box(Modifier.size(38.dp).clip(CircleShape).background(bg.copy(alpha = if (bg == Color.Transparent) 0f else 0.22f))
                                    .then(if (date == today) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
                                    .clickable(enabled = has) { onDay(key) }, contentAlignment = Alignment.Center) {
                                    Text("$dayNum", style = MaterialTheme.typography.bodyMedium,
                                         color = if (has) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Legend(Ok, "Done"); Legend(Saffron, "Started"); Legend(MaterialTheme.colorScheme.outline, "No digest")
            }
        }
    }
}

@Composable
private fun Legend(c: Color, t: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(10.dp).clip(CircleShape).background(c.copy(alpha = 0.5f)))
    Spacer(Modifier.width(4.dp))
    Text(t, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun DayScreen(app: CurrentPulseApp, nav: NavController, date: String) {
    val lib by app.repo.library.collectAsStateWithLifecycle()
    val progress by app.progress.data.collectAsStateWithLifecycle()
    val s by app.prefs.settings.collectAsStateWithLifecycle()
    val lang = if (s.lang == "hi") "hi" else "en"
    val pack = lib.day(date)
    Page(niceDate(date), nav) { pad ->
        if (pack == null) { EmptyState("Not available", "This day is no longer in the feed."); return@Page }
        val items = pack.items.sortedBy { it.rank }
        LazyColumn(Modifier.fillMaxSize().padding(pad)) {
            item {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ startSession(app, nav, pack) }, Modifier.weight(1f)) {
                        Text(if (progress.days[date]?.sessionDone == true) "Do again" else "Start this day")
                    }
                    if (app.fullAccess() && pack.questions.isNotEmpty()) OutlinedButton({
                        app.quiz = QuizSpec("daily", "Quiz · ${niceDate(date)}", pack.questions.take(15))
                        nav.navigate("quiz")
                    }, Modifier.weight(1f)) { Text("All ${pack.questions.size.coerceAtMost(15)} questions") }
                }
            }
            items(items, key = { it.id }) { it ->
                HeadlineRow(it, lang, read = it.id in (progress.days[date]?.read ?: emptySet()), app = app) {
                    openItems(app, nav, niceDate(date), date, items, items.indexOf(it))
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
fun BookmarksScreen(app: CurrentPulseApp, nav: NavController) {
    val lib by app.repo.library.collectAsStateWithLifecycle()
    val progress by app.progress.data.collectAsStateWithLifecycle()
    val s by app.prefs.settings.collectAsStateWithLifecycle()
    val lang = if (s.lang == "hi") "hi" else "en"
    var editing by remember { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf("") }
    val marks = progress.bookmarks.values.sortedByDescending { it.at }
    val items = marks.mapNotNull { b -> lib.itemById[b.itemId]?.let { b to it } }
    Page("Bookmarks", nav) { pad ->
        if (items.isEmpty()) { Box(Modifier.padding(pad)) { EmptyState("No bookmarks yet", "Tap Save on any news to keep it here with your own notes.") }; return@Page }
        LazyColumn(Modifier.fillMaxSize().padding(pad)) {
            items(items, key = { it.first.itemId }) { (b, item) ->
                SoftCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), onClick = {
                    openItems(app, nav, "Bookmarks", null, items.map { it.second }, items.indexOfFirst { it.first.itemId == b.itemId })
                }) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CategoryChip(item.category, lang)
                            Spacer(Modifier.width(8.dp))
                            Text(niceDate(b.date), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                 modifier = Modifier.weight(1f))
                            IconButton({ app.progress.toggleBookmark(item, b.date) }) { Icon(Icons.Outlined.Delete, "Remove") }
                        }
                        Text(item.block(lang).title, style = MaterialTheme.typography.titleMedium)
                        if (editing == b.itemId) {
                            OutlinedTextField(text, { text = it.take(500) }, Modifier.fillMaxWidth(), label = { Text("My note") }, minLines = 2)
                            Row { TextButton({ app.progress.setNote(b.itemId, text); editing = null }) { Text("Save note") }
                                  TextButton({ editing = null }) { Text("Cancel") } }
                        } else {
                            if (b.note.isNotBlank()) Text("📝 ${b.note}", style = MaterialTheme.typography.bodyMedium)
                            TextButton({ editing = b.itemId; text = b.note }) {
                                Icon(Icons.Outlined.Bookmark, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp))
                                Text(if (b.note.isBlank()) "Add note" else "Edit note")
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}
