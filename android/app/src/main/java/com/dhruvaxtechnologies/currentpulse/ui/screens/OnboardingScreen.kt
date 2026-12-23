package com.dhruvaxtechnologies.currentpulse.ui.screens

import android.Manifest
import android.app.TimePickerDialog
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dhruvaxtechnologies.currentpulse.CurrentPulseApp
import com.dhruvaxtechnologies.currentpulse.data.Catalog
import com.dhruvaxtechnologies.currentpulse.sync.Scheduler
import com.dhruvaxtechnologies.currentpulse.ui.SoftCard
import com.dhruvaxtechnologies.currentpulse.ui.Texts
import com.dhruvaxtechnologies.currentpulse.ui.theme.Navy
import com.dhruvaxtechnologies.currentpulse.ui.theme.Saffron
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(app: CurrentPulseApp) {
    val ctx = LocalContext.current
    var step by rememberSaveable { mutableIntStateOf(0) }
    var accepted by rememberSaveable { mutableStateOf(false) }
    var showFull by rememberSaveable { mutableStateOf(false) }
    var lang by rememberSaveable { mutableStateOf("en") }
    var exams by remember { mutableStateOf(setOf<String>()) }
    var newsGoal by rememberSaveable { mutableIntStateOf(5) }
    var quizGoal by rememberSaveable { mutableIntStateOf(5) }
    var hour by rememberSaveable { mutableIntStateOf(8) }
    var minute by rememberSaveable { mutableIntStateOf(0) }
    var reminders by rememberSaveable { mutableStateOf(true) }
    val steps = 5

    fun finish() {
        app.prefs.update {
            it.copy(onboarded = true, disclaimerAccepted = true, lang = lang, exams = exams, newsGoal = newsGoal,
                    quizGoal = quizGoal, reminderHour = hour, reminderMinute = minute, remindersOn = reminders)
        }
        if (reminders) Scheduler.scheduleReminder(app, hour, minute)
        app.onAppOpened()
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { finish() }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()) {
        LinearProgressIndicator(progress = { (step + 1) / steps.toFloat() }, modifier = Modifier.fillMaxWidth())
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp)) {
            when (step) {
                0 -> {
                    Text("Current Pulse", style = MaterialTheme.typography.labelLarge, color = Saffron)
                    Text("Daily current affairs in 5 minutes", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(16.dp))
                    listOf(
                        "📰  Only exam-relevant news, from official sources (All India Radio, RBI, UN…)",
                        "✍️  Short bullet notes + why it matters for your exam",
                        "❓  Daily quiz, mistakes revision, weekly & monthly tests",
                        "🗓️  Busy day? Skip — it waits for you in Catch up",
                        "📴  Works offline after the night's download",
                    ).forEach { Text(it, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 6.dp)) }
                    Spacer(Modifier.height(12.dp))
                    SoftCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Column {
                            Text("Not a government app. " + Texts.DISCLAIMER_SHORT, style = MaterialTheme.typography.bodyMedium)
                            Text(if (showFull) "Hide details" else "Read full disclaimer", style = MaterialTheme.typography.labelLarge,
                                 color = MaterialTheme.colorScheme.primary,
                                 modifier = Modifier.padding(top = 6.dp).clickable { showFull = !showFull })
                            if (showFull) Text(Texts.DISCLAIMER_FULL, style = MaterialTheme.typography.bodySmall,
                                               modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                    Row(Modifier.fillMaxWidth().clickable { accepted = !accepted }.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(accepted, { accepted = it })
                        Text("I understand and will check the official source", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                1 -> {
                    Title("Language of the news")
                    listOf("en" to "English", "hi" to "हिंदी (Hindi)", "both" to "Both — switch any time (EN / हि)").forEach { (k, v) ->
                        Row(Modifier.fillMaxWidth().clickable { lang = k }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(lang == k, { lang = k }); Text(v, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    Hint("Hindi is written by AI from the official release; if something reads oddly, switch to English and report it.")
                }
                2 -> {
                    Title("Which exams are you preparing for?")
                    Hint("We put news most relevant to your exams first. Pick any (or none).")
                    Spacer(Modifier.height(10.dp))
                    Catalog.exams.forEach { e ->
                        Row(Modifier.fillMaxWidth().clickable { exams = if (e.id in exams) exams - e.id else exams + e.id }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(e.id in exams, { exams = if (it) exams + e.id else exams - e.id })
                            Text(e.name, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                3 -> {
                    Title("Your daily goal")
                    Text("News per day", style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 10, 15).forEach { n -> FilterChip(newsGoal == n, { newsGoal = n }, { Text("$n news") }) }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("Quiz questions per day", style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 10, 15).forEach { n -> FilterChip(quizGoal == n, { quizGoal = n }, { Text("$n questions") }) }
                    }
                    Hint("About ${(newsGoal * 50 + quizGoal * 25) / 60 + 1} minutes a day. You can change this any time in Settings.")
                }
                else -> {
                    Title("Daily reminder")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Remind me every day", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Switch(reminders, { reminders = it })
                    }
                    if (reminders) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton({
                            TimePickerDialog(ctx, { _, h, m -> hour = h; minute = m }, hour, minute, false).show()
                        }) { Text("At " + LocalTime.of(hour, minute).format(DateTimeFormatter.ofPattern("h:mm a"))) }
                        Hint("Only if today's Pulse isn't done yet. From the notification you can start, snooze 1 h or skip the day.")
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            if (step > 0) TextButton({ step-- }) { Text("Back") } else Spacer(Modifier)
            Button(onClick = {
                if (step < steps - 1) step++
                else {
                    if (reminders && Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else finish()
                }
            }, enabled = step != 0 || accepted) { Text(if (step < steps - 1) "Next" else "Start learning") }
        }
    }
}

@Composable
private fun Title(t: String) {
    Text(t, style = MaterialTheme.typography.headlineSmall)
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun Hint(t: String) {
    Spacer(Modifier.height(8.dp))
    Text(t, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
