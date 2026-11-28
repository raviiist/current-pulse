package com.dhruvaxtechnologies.currentpulse.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.dhruvaxtechnologies.currentpulse.CurrentPulseApp
import com.dhruvaxtechnologies.currentpulse.data.Catalog
import com.dhruvaxtechnologies.currentpulse.ui.EmptyState
import com.dhruvaxtechnologies.currentpulse.ui.Page
import com.dhruvaxtechnologies.currentpulse.ui.shortDate
import java.time.YearMonth

/**
 * Quick revision tables: the facts students cram before an exam — schemes, appointments, awards, reports &
 * indices, sports, defence, days — one line per news with its key facts, month by month.
 */
@Composable
fun TablesScreen(app: CurrentPulseApp, nav: NavController) {
    val lib by app.repo.library.collectAsStateWithLifecycle()
    val s by app.prefs.settings.collectAsStateWithLifecycle()
    val lang = if (s.lang == "hi") "hi" else "en"
    val cats = listOf("schemes", "appointments", "awards", "reports", "sports", "defence", "science_tech", "culture",
                      "international", "economy", "polity", "states", "environment", "social")
    val months = lib.days.map { YearMonth.from(it.localDate) }.distinct().take(6)
    var cat by rememberSaveable { mutableStateOf("schemes") }
    var monthIdx by rememberSaveable { mutableStateOf(0) }
    val month = months.getOrNull(monthIdx)
    val rows = lib.days.filter { month == null || YearMonth.from(it.localDate) == month }
        .flatMap { d -> d.items.filter { it.category == cat }.map { d.date to it } }
        .sortedBy { it.first }

    Page("Revision tables", nav) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad)) {
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(cats) { c ->
                        FilterChip(cat == c, { cat = c }, { Text(Catalog.catName(c, lang)) })
                    }
                }
            }
            if (months.size > 1) item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(months.size) { i -> FilterChip(monthIdx == i, { monthIdx = i }, { Text(monthName(months[i])) }) }
                }
            }
            item {
                Text("${rows.size} entr${if (rows.size == 1) "y" else "ies"} · ${Catalog.catName(cat, lang)}${month?.let { " · " + monthName(it) } ?: ""}",
                     Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge,
                     color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (rows.isEmpty()) item { EmptyState("Nothing here yet", "Entries appear as daily digests arrive.") }
            items(rows, key = { it.second.id }) { (date, item) ->
                val b = item.block(lang)
                Column(Modifier.fillMaxWidth().clickable { openItems(app, nav, "Revision", date, listOf(item), 0) }
                    .padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Row {
                        Text(shortDate(date), Modifier.width(56.dp), style = MaterialTheme.typography.labelLarge,
                             color = Color(Catalog.cat(cat).color))
                        Column(Modifier.weight(1f)) {
                            Text(b.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                            if (b.facts.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                b.facts.forEach { f ->
                                    Text("${f.k}: ${f.v}", style = MaterialTheme.typography.bodyMedium,
                                         color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}
