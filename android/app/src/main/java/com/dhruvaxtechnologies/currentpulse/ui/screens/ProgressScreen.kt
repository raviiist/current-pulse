package com.dhruvaxtechnologies.currentpulse.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Insights
import com.dhruvaxtechnologies.currentpulse.ui.HeaderColors
import com.dhruvaxtechnologies.currentpulse.ui.TabPage
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.dhruvaxtechnologies.currentpulse.CurrentPulseApp
import com.dhruvaxtechnologies.currentpulse.data.Catalog
import com.dhruvaxtechnologies.currentpulse.ui.Bar
import com.dhruvaxtechnologies.currentpulse.ui.Page
import com.dhruvaxtechnologies.currentpulse.ui.SectionTitle
import com.dhruvaxtechnologies.currentpulse.ui.SoftCard

@Composable
fun ProgressScreen(app: CurrentPulseApp, nav: NavController) {
    val lib by app.repo.library.collectAsStateWithLifecycle()
    val progress by app.progress.data.collectAsStateWithLifecycle()
    val s by app.prefs.settings.collectAsStateWithLifecycle()
    val lang = if (s.lang == "hi") "hi" else "en"
    val st = app.progress.stats(lib)
    val streak = app.progress.streak(lib)
    val acc = if (st.answered > 0) st.right * 100 / st.answered else 0
    TabPage("Progress", "Streaks, accuracy and badges", Icons.Outlined.Insights, HeaderColors.progress) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("🔥 $streak", "day streak", Modifier.weight(1f))
                Stat("${maxOf(progress.bestStreak, streak)}", "best streak", Modifier.weight(1f))
                Stat("${st.daysDone}", "days done", Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("${st.itemsRead}", "news read", Modifier.weight(1f))
                Stat("${st.answered}", "answers", Modifier.weight(1f))
                Stat(if (st.answered > 0) "$acc%" else "–", "accuracy", Modifier.weight(1f))
            }

            SectionTitle("Accuracy by subject")
            if (st.byCategory.isEmpty()) Text("Answer a few quizzes to see your strong and weak subjects.",
                                              style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Catalog.categories.mapNotNull { c -> st.byCategory[c.id]?.let { c to it } }
                .sortedBy { (_, v) -> v.first.toFloat() / v.second.coerceAtLeast(1) }
                .forEach { (c, v) ->
                    val pct = v.first * 100 / v.second.coerceAtLeast(1)
                    Column(Modifier.padding(vertical = 6.dp)) {
                        Row {
                            Text(Catalog.catName(c.id, lang), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Text("$pct% · ${v.second} q", style = MaterialTheme.typography.labelLarge)
                        }
                        Spacer(Modifier.height(4.dp))
                        Bar(pct / 100f, Color(c.color), Modifier.fillMaxWidth())
                    }
                }
            if (st.byCategory.size >= 2) {
                val weakest = st.byCategory.filter { it.value.second >= 5 }.minByOrNull { it.value.first.toFloat() / it.value.second }
                if (weakest != null) Text("Tip: practise ${Catalog.catName(weakest.key, lang)} in Practice › by subject.",
                                          style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                                          modifier = Modifier.padding(top = 6.dp))
            }

            SectionTitle("Badges")
            app.progress.badges(lib).chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                    row.forEach { b ->
                        SoftCard(Modifier.weight(1f), color = if (b.earned) MaterialTheme.colorScheme.secondaryContainer
                                                              else MaterialTheme.colorScheme.surfaceVariant) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                Text(if (b.earned) "🏅" else "🔒", style = MaterialTheme.typography.headlineSmall)
                                Text(b.title, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                                Text(b.desc, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center,
                                     color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) {
    SoftCard(modifier) {
        Column {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(2.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
