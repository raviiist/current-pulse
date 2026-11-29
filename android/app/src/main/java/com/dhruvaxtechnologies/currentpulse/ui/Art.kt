package com.dhruvaxtechnologies.currentpulse.ui

import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.CurrencyRupee
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Park
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SportsCricket
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.dhruvaxtechnologies.currentpulse.CurrentPulseApp
import com.dhruvaxtechnologies.currentpulse.data.Catalog
import com.dhruvaxtechnologies.currentpulse.data.Item

fun categoryIcon(cat: String): ImageVector = when (cat) {
    "polity" -> Icons.Outlined.Gavel
    "economy" -> Icons.Outlined.CurrencyRupee
    "international" -> Icons.Outlined.Public
    "science_tech" -> Icons.Outlined.RocketLaunch
    "environment" -> Icons.Outlined.Park
    "defence" -> Icons.Outlined.Shield
    "schemes" -> Icons.Outlined.Campaign
    "social" -> Icons.Outlined.HealthAndSafety
    "reports" -> Icons.Outlined.Assessment
    "appointments" -> Icons.Outlined.Badge
    "awards" -> Icons.Outlined.EmojiEvents
    "sports" -> Icons.Outlined.SportsCricket
    "states" -> Icons.Outlined.Map
    "culture" -> Icons.Outlined.Palette
    else -> Icons.Outlined.Public
}

/** Rings, dots and a pulse line — the app's decorative motif, drawn (no image files). */
@Composable
fun PulseMotif(modifier: Modifier = Modifier, line: Color = Color(0xFFF59E0B), alpha: Float = 1f) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        // soft rings, top right
        for (i in 0..2) {
            drawCircle(Color.White.copy(alpha = 0.07f * alpha), radius = h * (0.55f + i * 0.28f), center = Offset(w * 0.92f, h * 0.05f),
                       style = Stroke(width = 2.dp.toPx()))
        }
        drawCircle(Color.White.copy(alpha = 0.05f * alpha), radius = h * 0.35f, center = Offset(w * 0.92f, h * 0.05f))
        // dot grid, left
        val step = 14.dp.toPx()
        for (x in 0 until 5) for (y in 0 until 4) {
            drawCircle(Color.White.copy(alpha = 0.10f * alpha), radius = 1.6.dp.toPx(),
                       center = Offset(w * 0.55f + x * step, h * 0.18f + y * step))
        }
        // heartbeat line across the bottom
        val p = Path()
        val base = h * 0.86f
        p.moveTo(0f, base)
        p.lineTo(w * 0.52f, base)
        p.lineTo(w * 0.56f, base - h * 0.16f)
        p.lineTo(w * 0.61f, base + h * 0.10f)
        p.lineTo(w * 0.66f, base - h * 0.28f)
        p.lineTo(w * 0.70f, base)
        p.lineTo(w, base)
        drawPath(p, line.copy(alpha = 0.55f * alpha), style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Colourful subject artwork: shown when a news item has no photo (and behind photos while they load). */
@Composable
fun CategoryArt(cat: String, modifier: Modifier = Modifier, iconSize: Dp = 64.dp) {
    val c = Color(Catalog.cat(cat).color)
    val dark = lerp(c, Color(0xFF0B1730), 0.55f)
    Box(modifier.background(Brush.linearGradient(listOf(c, dark))), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension
            drawCircle(Color.White.copy(alpha = 0.10f), radius = r * 0.55f, center = Offset(size.width * 0.85f, size.height * 0.15f))
            drawCircle(Color.White.copy(alpha = 0.07f), radius = r * 0.40f, center = Offset(size.width * 0.10f, size.height * 0.95f))
            drawCircle(Color.White.copy(alpha = 0.12f), radius = r * 0.30f, center = Offset(size.width * 0.5f, size.height * 0.5f),
                       style = Stroke(width = 1.5.dp.toPx()))
        }
        Icon(categoryIcon(cat), null, tint = Color.White.copy(alpha = 0.92f), modifier = Modifier.size(iconSize))
    }
}

private fun onMetered(context: Context): Boolean = runCatching {
    (context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).isActiveNetworkMetered
}.getOrDefault(false)

/**
 * The news picture: the linked official/free photo when allowed by Settings › Images, over the subject
 * artwork (which stays visible if there is no photo, no internet, or the photo fails to load).
 */
@Composable
fun NewsImage(app: CurrentPulseApp, item: Item, modifier: Modifier = Modifier, iconSize: Dp = 64.dp, showCredit: Boolean = false) {
    val s by app.prefs.settings.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val allowed = remember(s.images) { s.images == "always" || (s.images == "wifi" && !onMetered(ctx)) }
    Box(modifier) {
        CategoryArt(item.category, Modifier.fillMaxSize(), iconSize)
        val img = item.image
        if (img != null && img.url.isNotBlank() && allowed) {
            AsyncImage(model = img.url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (showCredit && img.credit.isNotBlank()) {
                // PIB photos are of the event itself; Wikimedia ones only illustrate the topic — say so.
                val label = if (img.credit.contains("Wikimedia", true)) "Illustrative photo · Wikimedia Commons" else "Photo: ${img.credit}"
                val page = img.page
                Text(label + if (page != null) "  ↗" else "", color = Color.White, style = MaterialTheme.typography.labelSmall,
                     modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(RoundedCornerShape(6.dp))
                         .background(Color.Black.copy(alpha = 0.45f))
                         .then(if (page != null) Modifier.clickable { ctx.openUrl(page) } else Modifier)
                         .padding(horizontal = 6.dp, vertical = 2.dp))
            }
        }
    }
}

/** Big colourful header for the main tabs (Practice, Archive, Progress). */
@Composable
fun TabHeader(title: String, subtitle: String, icon: ImageVector, colors: List<Color>, content: @Composable BoxScope.() -> Unit = {}) {
    Box(Modifier.fillMaxWidth().background(Brush.linearGradient(colors))) {
        PulseMotif(Modifier.matchParentSize())
        Icon(icon, null, tint = Color.White.copy(alpha = 0.16f), modifier = Modifier.align(Alignment.CenterEnd).padding(end = 18.dp).size(96.dp))
        Column(Modifier.statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 26.dp)) {
            Text(title, style = MaterialTheme.typography.headlineMedium, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
        }
        content()
    }
}

object HeaderColors {
    val today = listOf(Color(0xFF0E2148), Color(0xFF1B3A6B), Color(0xFF2B5797))
    val practice = listOf(Color(0xFF4A1D6E), Color(0xFF7B2FA0), Color(0xFFB4477A))
    val archive = listOf(Color(0xFF07453F), Color(0xFF0E7466), Color(0xFF2A9D8F))
    val progress = listOf(Color(0xFF7A2E0B), Color(0xFFC2410C), Color(0xFFF59E0B))
}

/** Main-tab page: colourful header on top, content below (content gets zero padding). */
@Composable
fun TabPage(title: String, subtitle: String, icon: ImageVector, colors: List<Color>,
            content: @Composable (androidx.compose.foundation.layout.PaddingValues) -> Unit) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TabHeader(title, subtitle, icon, colors)
        Box(Modifier.weight(1f).fillMaxWidth()) { content(androidx.compose.foundation.layout.PaddingValues(0.dp)) }
    }
}
