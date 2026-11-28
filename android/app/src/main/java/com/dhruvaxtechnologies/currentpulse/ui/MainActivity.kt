package com.dhruvaxtechnologies.currentpulse.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.dhruvaxtechnologies.currentpulse.CurrentPulseApp
import com.dhruvaxtechnologies.currentpulse.data.Planner
import com.dhruvaxtechnologies.currentpulse.QuizSpec
import com.dhruvaxtechnologies.currentpulse.ui.admin.AdminScreen
import com.dhruvaxtechnologies.currentpulse.ui.screens.ArchiveScreen
import com.dhruvaxtechnologies.currentpulse.ui.screens.BookmarksScreen
import com.dhruvaxtechnologies.currentpulse.ui.screens.DayScreen
import com.dhruvaxtechnologies.currentpulse.ui.screens.OnboardingScreen
import com.dhruvaxtechnologies.currentpulse.ui.screens.PracticeScreen
import com.dhruvaxtechnologies.currentpulse.ui.screens.ProgressScreen
import com.dhruvaxtechnologies.currentpulse.ui.screens.QuizScreen
import com.dhruvaxtechnologies.currentpulse.ui.screens.ReaderScreen
import com.dhruvaxtechnologies.currentpulse.ui.screens.SettingsScreen
import com.dhruvaxtechnologies.currentpulse.ui.screens.TablesScreen
import com.dhruvaxtechnologies.currentpulse.ui.screens.TodayScreen
import com.dhruvaxtechnologies.currentpulse.ui.screens.UnlockScreen
import com.dhruvaxtechnologies.currentpulse.ui.theme.PulseTheme
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    private val openRequest = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        openRequest.value = intent?.getStringExtra(com.dhruvaxtechnologies.currentpulse.sync.Notifier.EXTRA_OPEN)
        val app = application as CurrentPulseApp
        setContent {
            val s by app.prefs.settings.collectAsStateWithLifecycle()
            PulseTheme(s.theme, s.textScale) {
                if (!s.onboarded) OnboardingScreen(app)
                else AppNav(app, openRequest.value) { openRequest.value = null }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openRequest.value = intent.getStringExtra(com.dhruvaxtechnologies.currentpulse.sync.Notifier.EXTRA_OPEN)
    }

    override fun onStart() {
        super.onStart()
        (application as CurrentPulseApp).onAppOpened()
    }

    override fun onStop() {
        super.onStop()
        (application as CurrentPulseApp).speaker.stop()
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("today", "Today", Icons.Outlined.WbSunny),
    Tab("practice", "Practice", Icons.Outlined.Quiz),
    Tab("archive", "Archive", Icons.Outlined.CalendarMonth),
    Tab("progress", "Progress", Icons.Outlined.Insights),
)

fun NavHostController.goTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@Composable
fun AppNav(app: CurrentPulseApp, openRequest: String?, consumed: () -> Unit) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    // The four tabs have dark colourful headers → white status-bar icons; other screens follow the theme.
    val view = androidx.compose.ui.platform.LocalView.current
    val darkTheme = com.dhruvaxtechnologies.currentpulse.ui.theme.isDark()
    LaunchedEffect(route, darkTheme) {
        val window = (view.context as? android.app.Activity)?.window ?: return@LaunchedEffect
        androidx.core.view.WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars =
            !(route in tabs.map { it.route } || darkTheme)
    }
    LaunchedEffect(openRequest) {
        when (openRequest) {
            "today" -> nav.goTab("today")
            "weekly" -> {
                val spec = Planner.weeklyTest(app.repo.library.value, LocalDate.now())
                if (spec != null && app.fullAccess()) {
                    app.quiz = QuizSpec(spec.kind, spec.title, spec.questions, spec.minutes)
                    nav.navigate("quiz")
                } else nav.goTab("practice")
            }
        }
        if (openRequest != null) consumed()
    }
    Scaffold(
        bottomBar = {
            if (route in tabs.map { it.route }) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    tabs.forEach { t ->
                        NavigationBarItem(selected = route == t.route, onClick = { nav.goTab(t.route) },
                                          icon = { Icon(t.icon, null) }, label = { Text(t.label) },
                                          colors = NavigationBarItemDefaults.colors(
                                              selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                              selectedTextColor = MaterialTheme.colorScheme.primary,
                                              indicatorColor = MaterialTheme.colorScheme.secondaryContainer))
                    }
                }
            }
        },
    ) { pad ->
        NavHost(nav, startDestination = "today", modifier = Modifier.padding(bottom = pad.calculateBottomPadding())) {
            composable("today") { TodayScreen(app, nav) }
            composable("practice") { PracticeScreen(app, nav) }
            composable("archive") { ArchiveScreen(app, nav) }
            composable("progress") { ProgressScreen(app, nav) }
            composable("reader") { ReaderScreen(app, nav) }
            composable("quiz") { QuizScreen(app, nav) }
            composable("day/{date}") { e -> DayScreen(app, nav, e.arguments?.getString("date") ?: "") }
            composable("bookmarks") { BookmarksScreen(app, nav) }
            composable("tables") { TablesScreen(app, nav) }
            composable("settings") { SettingsScreen(app, nav) }
            composable("unlock") { UnlockScreen(app, nav) }
            composable("admin") { AdminScreen(app, nav) }
        }
    }
}
