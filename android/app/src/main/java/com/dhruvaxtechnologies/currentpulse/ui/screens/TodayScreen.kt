package com.dhruvaxtechnologies.currentpulse.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Today
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.dhruvaxtechnologies.currentpulse.ui.CategoryArt
import com.dhruvaxtechnologies.currentpulse.ui.HeaderColors
import com.dhruvaxtechnologies.currentpulse.ui.NewsImage
import com.dhruvaxtechnologies.currentpulse.ui.PulseMotif
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.dhruvaxtechnologies.currentpulse.BuildConfig
import com.dhruvaxtechnologies.currentpulse.CurrentPulseApp
import com.dhruvaxtechnologies.currentpulse.QuizSpec
import com.dhruvaxtechnologies.currentpulse.ReaderSpec
import com.dhruvaxtechnologies.currentpulse.data.DayPack
import com.dhruvaxtechnologies.currentpulse.data.Item
import com.dhruvaxtechnologies.currentpulse.data.Planner
import com.dhruvaxtechnologies.currentpulse.sync.Scheduler
import com.dhruvaxtechnologies.currentpulse.ui.CategoryChip
import com.dhruvaxtechnologies.currentpulse.ui.EmptyState
import com.dhruvaxtechnologies.currentpulse.ui.LockedCard
import com.dhruvaxtechnologies.currentpulse.ui.ProgressRing
import com.dhruvaxtechnologies.currentpulse.ui.SectionTitle
import com.dhruvaxtechnologies.currentpulse.ui.SoftCard
import com.dhruvaxtechnologies.currentpulse.ui.StatusBarOnDark
import com.dhruvaxtechnologies.currentpulse.ui.Texts
import com.dhruvaxtechnologies.currentpulse.ui.niceDate
import com.dhruvaxtechnologies.currentpulse.ui.openUrl
import com.dhruvaxtechnologies.currentpulse.ui.relativeDay
import com.dhruvaxtechnologies.currentpulse.ui.pulseName
import com.dhruvaxtechnologies.currentpulse.ui.shortDate
import com.dhruvaxtechnologies.currentpulse.ui.theme.Navy
import com.dhruvaxtechnologies.currentpulse.ui.theme.NavyDeep
import com.dhruvaxtechnologies.currentpulse.ui.theme.Saffron
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Starts the day's session: reader first, quiz after (see ReaderScreen). */
fun startSession(app: CurrentPulseApp, nav: NavController, pack: DayPack) {
    val s = app.prefs.settings.value
    val items = Planner.sessionItems(pack, s)
    app.progress.unskip(pack.date)
    val latest = app.repo.library.value.latest?.date == pack.date
    app.reader = ReaderSpec("${pulseName(pack.date, latest)} Pulse", pack.date, items, 0, session = true)
    nav.navigate("reader")
}

fun openItems(app: CurrentPulseApp, nav: NavController, title: String, date: String?, items: List<Item>, start: Int) {
    app.reader = ReaderSpec(title, date, items, start)
    nav.navigate("reader")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(app: CurrentPulseApp, nav: NavController) {
    val lib by app.repo.library.collectAsStateWithLifecycle()
    val loaded by app.repo.loaded.collectAsStateWithLifecycle()
    val syncing by app.repo.syncing.collectAsStateWithLifecycle()
    val progress by app.progress.data.collectAsStateWithLifecycle()
    val s by app.prefs.settings.collectAsStateWithLifecycle()
    val unlocked by app.billing.unlocked.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val full = app.fullAccess()
    val latest = lib.latest
    val lang = if (s.lang == "hi") "hi" else "en"

    PullToRefreshBox(isRefreshing = syncing, onRefresh = { scope.launch { app.repo.refresh() } }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            item { Header(app, nav, latest, progress.days[latest?.date]?.sessionDone == true) }

            // Banners --------------------------------------------------------------
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    if (BuildConfig.VERSION_CODE < app.prefs.minVersionCode) Banner(Icons.Outlined.SystemUpdate,
                        "A newer version of the app is needed for the latest content. Please update from Play Store.") {
                        ctx.openUrl(BuildConfig.PLAY_URL.ifBlank { "https://play.google.com/store" })
                    }
                    val notice = if (lang == "hi") app.prefs.noticeHi ?: app.prefs.noticeEn else app.prefs.noticeEn
                    if (!notice.isNullOrBlank()) Banner(Icons.Outlined.NotificationsActive, notice) {}
                    if (latest != null && app.prefs.syncFailStreak >= 3) Banner(Icons.Outlined.CloudOff,
                        "Couldn't download new content (no internet?). Showing what's saved on your phone. Pull down to retry.") {
                        scope.launch { app.repo.refresh() }
                    }
                }
            }

            if (latest == null) {
                item {
                    if (!loaded || syncing) Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(Modifier.height(12.dp))
                            Text("Getting today's Pulse…", style = MaterialTheme.typography.bodyMedium)
                        }
                    } else Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        EmptyState("Nothing downloaded yet",
                            "Connect to the internet and pull down to refresh. New digests are published every night.")
                        Button({ scope.launch { app.repo.refresh() } }) { Text("Try again") }
                    }
                }
                return@LazyColumn
            }

            item { SessionCard(app, nav, latest) }

            val session = Planner.sessionItems(latest, s)
            item { SectionTitle("Headlines · news of ${shortDate(latest.date)}", Modifier.padding(horizontal = 16.dp)) }
            items(session, key = { "s" + it.id }) { it ->
                HeadlineRow(it, lang, read = it.id in (progress.days[latest.date]?.read ?: emptySet()), app = app) {
                    openItems(app, nav, "Today's Pulse", latest.date, session, session.indexOf(it))
                }
            }
            val more = latest.items.sortedBy { it.rank }.filter { it !in session }
            if (more.isNotEmpty()) {
                item { SectionTitle("More news of ${shortDate(latest.date)} (${more.size})", Modifier.padding(horizontal = 16.dp)) }
                items(more, key = { "m" + it.id }) { it ->
                    HeadlineRow(it, lang, read = it.id in (progress.days[latest.date]?.read ?: emptySet()), app = app) {
                        openItems(app, nav, "More news", latest.date, more, more.indexOf(it))
                    }
                }
            }

            val catch = Planner.catchUp(lib, progress)
            if (catch.isNotEmpty()) {
                item { SectionTitle("Catch up", Modifier.padding(horizontal = 16.dp)) }
                if (!full) item {
                    Box(Modifier.padding(horizontal = 16.dp)) {
                        LockedCard("Catch up on missed days, quizzes and revision with the full version.") { nav.navigate("unlock") }
                    }
                } else items(catch.take(7), key = { "c" + it.date }) { d ->
                    val dp = progress.days[d.date]
                    SoftCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), onClick = { startSession(app, nav, d) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(niceDate(d.date), style = MaterialTheme.typography.titleMedium)
                                Text((if (dp?.skipped == true) "Skipped · " else if ((dp?.read?.size ?: 0) > 0) "Started · " else "") +
                                     "${d.items.size} news · ${d.questions.size} questions",
                                     style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton({ startSession(app, nav, d) }) { Text("Start") }
                        }
                    }
                }
            }

            item {
                Column(Modifier.padding(16.dp)) {
                    Text(Texts.DISCLAIMER_SHORT, style = MaterialTheme.typography.labelSmall,
                         color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f))
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
        // Keeps the status bar readable when the list scrolls under it.
        Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(NavyDeep))
    }
}

@Composable
private fun Header(app: CurrentPulseApp, nav: NavController, latest: DayPack?, doneToday: Boolean) {
    val streak = app.progress.streak(app.repo.library.value)
    val s by app.prefs.settings.collectAsStateWithLifecycle()
    val hour = LocalTime.now().hour
    val hello = when (hour) { in 4..11 -> "Good morning"; in 12..16 -> "Good afternoon"; else -> "Good evening" }
    Box(Modifier.fillMaxWidth().background(Brush.linearGradient(HeaderColors.today))) {
        PulseMotif(Modifier.matchParentSize())
        Column(Modifier.statusBarsPadding().padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 26.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(buildAnnotatedString {
                        withStyle(SpanStyle(color = Color.White)) { append("Current ") }
                        withStyle(SpanStyle(color = Saffron)) { append("Pulse") }
                    }, style = MaterialTheme.typography.displaySmall)
                    Text("$hello! Your daily current affairs", style = MaterialTheme.typography.bodyMedium,
                         color = Color.White.copy(alpha = 0.85f))
                }
                if (app.admin.isAdmin()) IconButton({ nav.navigate("admin") }) {
                    Icon(Icons.Outlined.AdminPanelSettings, "Admin", tint = Color.White)
                }
                IconButton({ nav.navigate("settings") }) { Icon(Icons.Outlined.Settings, "Settings", tint = Color.White) }
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeaderChip(Icons.Outlined.LocalFireDepartment, if (streak > 0) "$streak-day streak" else "Start a streak",
                           if (streak > 0) Saffron else Color.White.copy(alpha = 0.7f))
                val days = if (s.examDay > 0) s.examDay - java.time.LocalDate.now().toEpochDay() else -1
                if (days >= 0) HeaderChip(Icons.Outlined.Flag,
                    "${s.examName.ifBlank { "Exam" }}: " + if (days == 0L) "today!" else "$days days", Color(0xFF8FE3B0))
                else if (latest != null) HeaderChip(Icons.Outlined.Today, niceDate(latest.date), Color.White.copy(alpha = 0.85f))
            }
        }
    }
}

@Composable
private fun HeaderChip(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, tint: Color) {
    Row(Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.14f)).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun SessionCard(app: CurrentPulseApp, nav: NavController, pack: DayPack) {
    val progress by app.progress.data.collectAsStateWithLifecycle()
    val s by app.prefs.settings.collectAsStateWithLifecycle()
    val dp = progress.days[pack.date]
    val items = Planner.sessionItems(pack, s)
    val full = app.fullAccess()
    val qs = if (full) Planner.sessionQuestions(pack, items, s.quizGoal, app.repo.library.value, app.progress.data.value.answers.keys) else emptyList()
    val read = items.count { it.id in (dp?.read ?: emptySet()) }
    val mins = (items.size * 50 + qs.size * 25) / 60 + 1
    val name = pulseName(pack.date, app.repo.library.value.latest?.date == pack.date)
    var menu by remember { mutableStateOf(false) }
    var snoozeText by remember { mutableStateOf(snoozeLabel(app.prefs.snoozeUntil)) }

    Box(Modifier.padding(16.dp)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surface).padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProgressRing(if (items.isEmpty()) 0f else if (dp?.sessionDone == true) 1f else read / items.size.toFloat(),
                             color = if (dp?.sessionDone == true) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                             track = MaterialTheme.colorScheme.surfaceVariant) {
                    if (dp?.sessionDone == true) Icon(Icons.Outlined.CheckCircle, null, tint = MaterialTheme.colorScheme.tertiary)
                    else Text("$read/${items.size}", style = MaterialTheme.typography.labelLarge)
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    when {
                        dp?.sessionDone == true -> {
                            Text("$name Pulse: done!", style = MaterialTheme.typography.titleLarge)
                            Text(if (dp.quizTotal > 0) "Quiz score ${dp.quizScore}/${dp.quizTotal}. See you tomorrow." else "See you tomorrow.",
                                 style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        dp?.skipped == true -> {
                            Text("$name Pulse skipped", style = MaterialTheme.typography.titleLarge)
                            Text("No problem — it waits in Catch up. Have a few minutes now?",
                                 style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        else -> {
                            Text(if (read > 0) "Continue $name Pulse" else "Ready for ${name.replaceFirstChar { it.lowercase() }} Pulse?",
                                 style = MaterialTheme.typography.titleLarge)
                            Text("${items.size} news" + (if (qs.isNotEmpty()) " · ${qs.size} questions" else "") + " · about $mins min",
                                 style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            if (dp?.sessionDone == true) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ startSession(app, nav, pack) }, Modifier.weight(1f)) { Text("Read again") }
                    if (full && qs.isNotEmpty()) OutlinedButton({
                        app.quiz = QuizSpec("daily", "$name quiz", qs, sessionDate = pack.date)
                        nav.navigate("quiz")
                    }, Modifier.weight(1f)) { Text("Retake quiz") }
                }
            } else {
                Button({ startSession(app, nav, pack) }, Modifier.fillMaxWidth().height(50.dp),
                       colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)) {
                    Text(if (read > 0) "Continue" else "Start", fontWeight = FontWeight.SemiBold)
                }
                if (dp?.skipped != true) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Box {
                        TextButton({ menu = true }) { Text("Remind me later") }
                        DropdownMenu(menu, { menu = false }) {
                            listOf(60L to "In 1 hour", 180L to "In 3 hours").forEach { (m, label) ->
                                DropdownMenuItem({ Text(label) }, {
                                    Scheduler.snooze(app, m); menu = false; snoozeText = snoozeLabel(app.prefs.snoozeUntil)
                                })
                            }
                            val toEvening = java.time.Duration.between(LocalDateTime.now(),
                                LocalDateTime.now().toLocalDate().atTime(19, 0)).toMinutes()
                            if (toEvening > 30) DropdownMenuItem({ Text("This evening (7 PM)") }, {
                                Scheduler.snooze(app, toEvening); menu = false; snoozeText = snoozeLabel(app.prefs.snoozeUntil)
                            })
                        }
                    }
                    TextButton({ app.progress.skip(pack.date) }) { Text("Busy today – skip") }
                }
                if (snoozeText != null && dp?.skipped != true) Text(snoozeText!!, style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun snoozeLabel(until: Long): String? {
    if (until <= System.currentTimeMillis()) return null
    val t = java.time.Instant.ofEpochMilli(until).atZone(java.time.ZoneId.systemDefault()).toLocalTime()
    return "I'll remind you at ${t.format(DateTimeFormatter.ofPattern("h:mm a"))}"
}

@Composable
fun HeadlineRow(item: Item, lang: String, read: Boolean, date: String? = null, app: CurrentPulseApp? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        val thumb = Modifier.size(72.dp).clip(RoundedCornerShape(14.dp))
        if (app != null) NewsImage(app, item, thumb, iconSize = 30.dp) else CategoryArt(item.category, thumb, 30.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryChip(item.category, lang)
                if (date != null) {
                    Spacer(Modifier.width(8.dp))
                    Text(relativeDay(date), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!read) {
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.size(8.dp).clip(CircleShape).background(Saffron))
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(item.block(lang).title, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis,
                 color = if (read) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun Banner(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, onClick: () -> Unit) {
    SoftCard(Modifier.fillMaxWidth().padding(top = 12.dp), color = MaterialTheme.colorScheme.secondaryContainer, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
            Spacer(Modifier.width(12.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}
