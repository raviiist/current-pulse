package com.dhruvaxtechnologies.currentpulse.ui.screens

import android.app.Activity
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.dhruvaxtechnologies.currentpulse.BuildConfig
import com.dhruvaxtechnologies.currentpulse.CurrentPulseApp
import com.dhruvaxtechnologies.currentpulse.data.Catalog
import com.dhruvaxtechnologies.currentpulse.sync.Notifier
import com.dhruvaxtechnologies.currentpulse.sync.Scheduler
import com.dhruvaxtechnologies.currentpulse.ui.Page
import com.dhruvaxtechnologies.currentpulse.ui.SectionTitle
import com.dhruvaxtechnologies.currentpulse.ui.Texts
import com.dhruvaxtechnologies.currentpulse.ui.openUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

const val PRIVACY_URL = "https://raviiist.github.io/current-pulse/privacy.html"

val SOURCES = listOf(
    "Press Information Bureau (PIB), Government of India" to "https://pib.gov.in",
    "Reserve Bank of India – press releases" to "https://www.rbi.org.in",
    "UN News" to "https://news.un.org",
    "Wikipedia – Current events portal (CC BY-SA 4.0)" to "https://en.wikipedia.org/wiki/Portal:Current_events",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(app: CurrentPulseApp, nav: NavController) {
    val s by app.prefs.settings.collectAsStateWithLifecycle()
    val unlocked by app.billing.unlocked.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var showDisclaimer by remember { mutableStateOf(false) }
    var adminMsg by remember { mutableStateOf<String?>(null) }
    var isAdmin by remember { mutableStateOf(app.admin.isAdmin()) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(app.progress.exportJson().toByteArray()) } }.isSuccess
            }
            if (ok) app.prefs.lastBackupAt = System.currentTimeMillis()
            Toast.makeText(ctx, if (ok) "Backup saved. Keep it in Drive or send it to yourself." else "Could not save the backup", Toast.LENGTH_LONG).show()
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val text = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }.getOrNull() }
            val r = text?.let { app.progress.importJson(it) }
            Toast.makeText(ctx, if (r?.isSuccess == true) "Progress restored and merged" else "This file is not a Current Pulse backup", Toast.LENGTH_LONG).show()
        }
    }

    fun setReminder(on: Boolean, h: Int = s.reminderHour, m: Int = s.reminderMinute) {
        app.prefs.update { it.copy(remindersOn = on, reminderHour = h, reminderMinute = m) }
        if (on) Scheduler.scheduleReminder(app, h, m) else Scheduler.cancelReminder(app)
    }

    Page("Settings", nav) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            // Full version
            Row(Modifier.fillMaxWidth().clickable { nav.navigate("unlock") }.padding(vertical = 12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Full version", style = MaterialTheme.typography.titleMedium)
                    Text(when {
                        unlocked -> "Unlocked — thank you!"
                        app.billing.trialActive -> "Free trial: ${app.billing.trialDaysLeft()} days left"
                        else -> "Trial over · today's news stays free"
                    }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            HorizontalDivider()

            SectionTitle("Content")
            Text("Language", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("en" to "English", "hi" to "हिंदी", "both" to "Both").forEach { (k, v) ->
                    FilterChip(s.lang == k, { app.prefs.update { it.copy(lang = k) } }, { Text(v) })
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("My exams (their news comes first)", style = MaterialTheme.typography.labelLarge)
            Catalog.exams.forEach { e ->
                Row(Modifier.fillMaxWidth().clickable {
                    app.prefs.update { it.copy(exams = if (e.id in it.exams) it.exams - e.id else it.exams + e.id) }
                }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(e.id in s.exams, null)
                    Text(e.name, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("News per day", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 15).forEach { n -> FilterChip(s.newsGoal == n, { app.prefs.update { it.copy(newsGoal = n) } }, { Text("$n") }) }
            }
            Text("Questions per day", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 15).forEach { n -> FilterChip(s.quizGoal == n, { app.prefs.update { it.copy(quizGoal = n) } }, { Text("$n") }) }
            }

            SectionTitle("Reminders")
            ToggleRow("Daily reminder", "Only if the day's Pulse isn't done", s.remindersOn) {
                if (it && !Notifier.allowed(ctx)) {
                    Toast.makeText(ctx, "Allow notifications for Current Pulse in phone settings", Toast.LENGTH_LONG).show()
                    ctx.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName))
                }
                setReminder(it)
            }
            if (s.remindersOn) TextButton({
                TimePickerDialog(ctx, { _, h, m -> setReminder(true, h, m) }, s.reminderHour, s.reminderMinute, false).show()
            }) { Text("Time: " + LocalTime.of(s.reminderHour, s.reminderMinute).format(DateTimeFormatter.ofPattern("h:mm a"))) }
            ToggleRow("Weekly test on Sunday", "A reminder when the week's test is ready", s.weeklyTestReminder) { v ->
                app.prefs.update { it.copy(weeklyTestReminder = v) }
            }

            SectionTitle("Display & data")
            Text("Theme", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("system" to "Phone setting", "light" to "Light", "dark" to "Dark").forEach { (k, v) ->
                    FilterChip(s.theme == k, { app.prefs.update { it.copy(theme = k) } }, { Text(v) })
                }
            }
            Text("Text size: ${(s.textScale * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
            Slider(s.textScale, { v -> app.prefs.update { it.copy(textScale = (v * 20).toInt() / 20f) } }, valueRange = 0.85f..1.4f, steps = 10)
            ToggleRow("Download on Wi-Fi only", "Saves mobile data (each day is about 30–60 KB)", s.wifiOnly) { v ->
                app.prefs.update { it.copy(wifiOnly = v) }
                Scheduler.scheduleSync(app, v)
            }
            Text("Last download: " + if (app.prefs.lastSyncOk > 0) java.time.Instant.ofEpochMilli(app.prefs.lastSyncOk)
                .atZone(java.time.ZoneId.systemDefault()).toLocalDateTime().format(DateTimeFormatter.ofPattern("d MMM, h:mm a")) else "never",
                 style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton({ scope.launch {
                val r = app.repo.refresh()
                Toast.makeText(ctx, if (r is com.dhruvaxtechnologies.currentpulse.data.SyncResult.Ok) "Up to date" else "Download failed: check internet", Toast.LENGTH_SHORT).show()
            } }) { Text("Download now") }

            SectionTitle("Backup")
            Text("Your progress (streaks, answers, mistakes deck, bookmarks) is kept only on this phone. Save a backup file before changing phones.",
                 style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row {
                TextButton({ exportLauncher.launch("CurrentPulse-backup-${LocalDate.now()}.json") }) { Text("Save backup") }
                TextButton({ importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) { Text("Restore") }
            }

            SectionTitle("About")
            TextButton({ showDisclaimer = true }) { Text("Disclaimer & sources") }
            TextButton({ ctx.openUrl(PRIVACY_URL) }) { Text("Privacy policy") }
            if (BuildConfig.SUPPORT_EMAIL.isNotBlank()) TextButton({
                runCatching {
                    ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${BuildConfig.SUPPORT_EMAIL}"))
                        .putExtra(Intent.EXTRA_SUBJECT, "Current Pulse ${BuildConfig.VERSION_NAME} feedback"))
                }
            }) { Text("Contact / feedback") }
            if (BuildConfig.PLAY_URL.isNotBlank()) TextButton({ ctx.openUrl(BuildConfig.PLAY_URL) }) { Text("Rate the app") }
            Text("Current Pulse ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · DhruvaX Technologies",
                 style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            SectionTitle("Developer")
            if (isAdmin) {
                Text("Signed in as ${app.admin.signedInEmail()}", style = MaterialTheme.typography.bodyMedium)
                Row {
                    TextButton({ nav.navigate("admin") }) { Text("Open Admin") }
                    TextButton({ scope.launch { app.admin.signOut(); isAdmin = false } }) { Text("Sign out") }
                }
            } else TextButton({
                scope.launch {
                    val r = app.admin.signIn(ctx.findActivity() ?: ctx)
                    isAdmin = app.admin.isAdmin()
                    adminMsg = r.exceptionOrNull()?.let { "Sign-in failed: ${it.message}" }
                }
            }) { Text("Developer sign-in") }
            adminMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            Spacer(Modifier.height(32.dp))
        }
    }

    if (showDisclaimer) AlertDialog(
        onDismissRequest = { showDisclaimer = false },
        title = { Text("Disclaimer & sources") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(Texts.DISCLAIMER_FULL, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                Text("Sources read every night:", style = MaterialTheme.typography.labelLarge)
                SOURCES.forEach { (name, url) ->
                    // Links open only for the developer (users see names).
                    Text("• $name", style = MaterialTheme.typography.bodyMedium,
                         modifier = if (isAdmin) Modifier.clickable { ctx.openUrl(url) } else Modifier)
                }
                Spacer(Modifier.height(8.dp))
                Text("Each news card has a button to open its own official release.", style = MaterialTheme.typography.labelSmall)
            }
        },
        confirmButton = { TextButton({ showDisclaimer = false }) { Text("OK") } },
    )
}

@Composable
private fun ToggleRow(title: String, sub: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(value, onChange)
    }
}
