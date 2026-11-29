package com.dhruvaxtechnologies.currentpulse.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.dhruvaxtechnologies.currentpulse.CurrentPulseApp
import com.dhruvaxtechnologies.currentpulse.ui.Page
import com.dhruvaxtechnologies.currentpulse.ui.theme.Ok

fun Context.findActivity(): Activity? {
    var c = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

@Composable
fun UnlockScreen(app: CurrentPulseApp, nav: NavController) {
    val ctx = LocalContext.current
    val unlocked by app.billing.unlocked.collectAsStateWithLifecycle()
    val price by app.billing.price.collectAsStateWithLifecycle()
    val msg by app.billing.message.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { app.billing.clearMessage(); app.billing.start() }
    val days = app.billing.trialDaysLeft()

    Page("Current Pulse full version", nav) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(20.dp)) {
            if (unlocked || com.dhruvaxtechnologies.currentpulse.BuildConfig.OWNER) {
                Icon(Icons.Outlined.CheckCircle, null, Modifier.size(48.dp), tint = Ok)
                Text("Full version unlocked", style = MaterialTheme.typography.titleLarge)
                Text("Thank you for supporting Current Pulse. Best of luck for your exams!", color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@Column
            }
            Text(if (days > 0) "Your free trial: $days day${if (days == 1) "" else "s"} left" else "Your free trial has ended",
                 style = MaterialTheme.typography.titleLarge)
            Text("Unlock once and keep everything. No subscription, no ads.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(16.dp))
            listOf(
                Icons.Outlined.Quiz to "Daily quiz with explanations after every day's news",
                Icons.Outlined.Replay to "Mistakes deck — wrong answers come back after 1, 3, 7 and 21 days",
                Icons.Outlined.Timer to "Weekly and monthly timed tests with full review",
                Icons.Outlined.CalendarMonth to "Full archive with Catch up for skipped days, and subject-wise practice",
                Icons.Outlined.Search to "Offline search across every day, bookmarks with your own notes",
                Icons.Outlined.PictureAsPdf to "Monthly notes as PDF for revision",
            ).forEach { (icon, text) ->
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Text(text, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Text("Free for everyone, always: the latest day's news with its official source links.",
                 Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(20.dp))
            Button(onClick = { ctx.findActivity()?.let { app.billing.buy(it) } }, modifier = Modifier.fillMaxWidth().height(50.dp)) {
                Text(price?.let { "Unlock for $it" } ?: "Unlock full version", fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = { app.billing.restore() }, modifier = Modifier.fillMaxWidth()) { Text("Restore purchase") }
            msg?.let { Text(it, Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.primary) }
            Text("Payment is handled by Google Play. One-time purchase, linked to your Google account.",
                 Modifier.padding(top = 12.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
