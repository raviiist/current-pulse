package com.dhruvaxtechnologies.currentpulse.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dhruvaxtechnologies.currentpulse.BuildConfig
import com.dhruvaxtechnologies.currentpulse.data.Catalog
import com.dhruvaxtechnologies.currentpulse.data.Item
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

object Texts {
    const val DISCLAIMER_SHORT = "Summaries are written with AI from official releases and checked automatically, " +
        "but can still contain mistakes. Always confirm with the official source before relying on it."
    const val DISCLAIMER_FULL = "Current Pulse is an independent study app by DhruvaX Technologies. It is NOT affiliated " +
        "with, endorsed by, or acting on behalf of the Government of India, Prasar Bharati / All India Radio, the " +
        "Reserve Bank of India, the United Nations or any other organisation whose public information it summarises.\n\n" +
        "Every item is based on a public official release (sources: All India Radio News – newsonair.gov.in, " +
        "Reserve Bank of India – rbi.org.in, UN News – news.un.org, Wikipedia Current events – CC BY-SA 4.0) and links to it. " +
        "Summaries and questions are written with the help of AI and checked by software against the source text, " +
        "but they can still contain errors or omissions. We cannot guarantee 100% correctness. Always check the " +
        "official source before using any information for an exam, application or decision.\n\n" +
        "Background notes marked \"General knowledge\" are not taken from the release."
}

fun Context.openUrl(url: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(this, "No browser found to open the link", Toast.LENGTH_SHORT).show()
    }
}

fun Context.shareItem(item: Item, lang: String, date: String?) {
    val b = item.block(lang)
    val text = buildString {
        append("📰 ").append(b.title).append("\n\n")
        b.bullets.forEach { append("• ").append(it).append("\n") }
        if (b.angle.isNotBlank()) append("\n🎯 ").append(b.angle).append("\n")
        append("\nSource: ").append(item.source.name)
        if (item.source.url.isNotBlank()) append("\n").append(item.source.url)
        append("\n\nvia Current Pulse – daily current affairs")
        if (BuildConfig.PLAY_URL.isNotBlank()) append("\n").append(BuildConfig.PLAY_URL)
    }
    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    startActivity(Intent.createChooser(i, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private val nice = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)
private val short = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
fun niceDate(iso: String?): String = runCatching { LocalDate.parse(iso).format(nice) }.getOrDefault(iso ?: "")
fun shortDate(iso: String?): String = runCatching { LocalDate.parse(iso).format(short) }.getOrDefault(iso ?: "")

fun relativeDay(iso: String): String {
    val d = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return iso
    val t = LocalDate.now()
    return when (d) {
        t -> "Today"
        t.minusDays(1) -> "Yesterday"
        else -> shortDate(iso)
    }
}

/**
 * Name of a day's digest. The newest digest is published late at night, so in the morning it is
 * still "Today's Pulse" (the latest news), not "Yesterday's"; older days use their date.
 */
fun pulseName(iso: String, latest: Boolean): String {
    val d = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return iso
    val t = LocalDate.now()
    return when {
        latest && !d.isBefore(t.minusDays(1)) -> "Today's"
        d == t.minusDays(1) -> "Yesterday's"
        else -> shortDate(iso) + "'s"
    }
}

@Composable
fun CategoryChip(cat: String, lang: String, modifier: Modifier = Modifier) {
    val c = Color(Catalog.cat(cat).color)
    Row(
        modifier.clip(RoundedCornerShape(50)).background(c.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(c))
        Spacer(Modifier.width(6.dp))
        Text(Catalog.catName(cat, lang), style = MaterialTheme.typography.labelSmall, color = c)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        action?.invoke()
    }
}

@Composable
fun SoftCard(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.surface, onClick: (() -> Unit)? = null,
             content: @Composable () -> Unit) {
    val m = if (onClick != null) modifier.clip(MaterialTheme.shapes.medium).clickable(onClick = onClick) else modifier
    Card(m, shape = MaterialTheme.shapes.medium, colors = CardDefaults.cardColors(containerColor = color),
         elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)) {
        Box(Modifier.padding(16.dp)) { content() }
    }
}

@Composable
fun ProgressRing(fraction: Float, size: Dp = 64.dp, stroke: Dp = 7.dp, color: Color = MaterialTheme.colorScheme.secondary,
                 track: Color = Color.White.copy(alpha = 0.25f), center: @Composable () -> Unit = {}) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val s = stroke.toPx()
            val arc = Size(this.size.width - s, this.size.height - s)
            drawArc(track, 0f, 360f, false, Offset(s / 2, s / 2), arc, style = Stroke(s))
            drawArc(color, -90f, 360f * fraction.coerceIn(0f, 1f), false, Offset(s / 2, s / 2), arc,
                    style = Stroke(s, cap = StrokeCap.Round))
        }
        center()
    }
}

@Composable
fun EmptyState(title: String, text: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
             textAlign = TextAlign.Center)
    }
}

@Composable
fun LockedCard(text: String, onUnlock: () -> Unit) {
    SoftCard(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondaryContainer, onClick = onUnlock) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Lock, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Full version", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
    }
}

@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    Text(text, modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.15f))
        .padding(horizontal = 10.dp, vertical = 3.dp), color = color, style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold)
}

/** "Report a mistake" dialog. [onSend] gets (reason, note). */
@Composable
fun ReportDialog(what: String, onDismiss: () -> Unit, onSend: (String, String) -> Unit) {
    val reasons = listOf("Wrong fact or number", "Wrong answer in a question", "Hindi translation problem",
                         "Old or repeated news", "Something else")
    var reason by remember { mutableStateOf(reasons[0]) }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Report a mistake") },
        text = {
            Column {
                Text(what, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                     maxLines = 2)
                Spacer(Modifier.height(8.dp))
                reasons.forEach { r ->
                    Row(Modifier.fillMaxWidth().clickable { reason = r }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = reason == r, onClick = { reason = r })
                        Text(r, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                OutlinedTextField(note, { note = it.take(400) }, Modifier.fillMaxWidth(), label = { Text("What is wrong? (optional)") },
                                  minLines = 2)
                Spacer(Modifier.height(6.dp))
                Text("Sent anonymously. We check it against the official source.", style = MaterialTheme.typography.labelSmall,
                     color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton({ onSend(reason, note) }) { Text("Send") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun Bar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.height(8.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(8.dp).clip(RoundedCornerShape(50)).background(color))
    }
}

@Composable
fun Spaced(content: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }

/** White status-bar icons while this screen shows (for screens with a dark header); restored on leave. */
@Composable
fun StatusBarOnDark() {
    val view = androidx.compose.ui.platform.LocalView.current
    val darkTheme = com.dhruvaxtechnologies.currentpulse.ui.theme.isDark()
    if (view.isInEditMode) return
    androidx.compose.runtime.DisposableEffect(darkTheme) {
        val window = (view.context as? android.app.Activity)?.window
        val ctrl = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
        ctrl?.isAppearanceLightStatusBars = false
        onDispose { ctrl?.isAppearanceLightStatusBars = !darkTheme }
    }
}
