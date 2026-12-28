package com.midotheeng.gambit

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.midotheeng.gambit.ui.CourseScreen
import com.midotheeng.gambit.ui.GameScreen
import com.midotheeng.gambit.ui.OpeningScreen
import com.midotheeng.gambit.ui.ProgressScreen
import com.midotheeng.gambit.ui.ReviewScreen
import com.midotheeng.gambit.ui.TacticsScreen
import com.midotheeng.gambit.ui.TodayScreen
import com.midotheeng.gambit.ui.WoodScreen
import com.midotheeng.gambit.ui.ScanScreen

val Gold = Color(0xFFE53935) // accent: red
val Card = Color(0xFF151515)
val Muted = Color(0xFF9A9A9A)
val Good = Color(0xFF66BB6A)
val Bad = Color(0xFFFF8A80)

private val scheme = darkColorScheme(
    primary = Gold,
    onPrimary = Color.White,
    secondary = Gold,
    background = Color.Black,
    surface = Color.Black,
    surfaceVariant = Card,
    surfaceContainer = Color(0xFF0E0E0E),
    onBackground = Color(0xFFEDEDED),
    onSurface = Color(0xFFEDEDED),
)

private val showToday = mutableIntStateOf(0)

class MainActivity : ComponentActivity() {
    // progress sync between devices: pull when opened, push when leaving with changes
    // live while open: changes go up a few seconds after you make them, the other device's come in on open and every ~45 s
    override fun onStart() { super.onStart(); Store.init(this); Store.bump(); Cloud.appOpened() }
    override fun onStop() { super.onStop(); Cloud.appClosed() }

    // tapping a reminder brings you to today's plan
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra("today", false)) showToday.intValue++
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        Store.bump()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        SyncWorker.schedule(this)
        Reminders.schedule(this)
        if (savedInstanceState == null && android.os.Build.VERSION.SDK_INT >= 33 && Store.reminderOn && !Reminders.allowed(this))
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        // have the first puzzles of today's lesson ready before you open Tactics
        Thread { Puzzles.prefetch(Course.current()?.theme ?: "mix", Store.difficulty) }.start()
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = scheme) {
                Store.rev.intValue
                val dir = if (Store.lang == "en") LayoutDirection.Ltr else LayoutDirection.Rtl
                CompositionLocalProvider(LocalLayoutDirection provides dir) {
                    App()
                }
            }
        }
    }
}

/** Opens links in the Lichess / Chess.com apps when installed, otherwise in the browser. */
fun Ctx.open(url: String) {
    val apps = when {
        url.contains("lichess.org") -> listOf("org.lichess.mobileV2", "org.lichess.mobileapp")
        url.contains("chess.com") -> listOf("com.chess")
        else -> emptyList()
    }
    for (pkg in apps) {
        // 1) let the app open this exact link (game, puzzle…)
        val view = Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (view.resolveActivity(packageManager) != null) {
            if (runCatching { startActivity(view) }.isSuccess) return
        }
        // 2) otherwise just launch the app
        val launch = packageManager.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (launch != null && runCatching { startActivity(launch) }.isSuccess) return
    }
    runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
typealias Ctx = android.content.Context

@Composable
fun App() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var theme by rememberSaveable { mutableStateOf("mix") }
    var line by rememberSaveable { mutableStateOf<String?>(null) }
    var lineDrill by rememberSaveable { mutableStateOf(false) }
    val openLine: (String, Boolean) -> Unit = { id, d -> line = id; lineDrill = d }
    var game by rememberSaveable { mutableStateOf<String?>(null) }
    var gamePly by rememberSaveable { mutableIntStateOf(0) }
    val openGame: (String, Int) -> Unit = { id, ply -> game = id; gamePly = ply }
    var wood by rememberSaveable { mutableStateOf(false) }
    var scan by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = line != null || game != null || wood || scan) {
        if (game != null) game = null else if (scan) scan = false else if (wood) wood = false else line = null
    }
    var shown by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(showToday.intValue) {
        if (showToday.intValue > shown) { game = null; line = null; tab = 0 }
        shown = showToday.intValue
    }
    // every screen keeps its scroll position when you leave it and come back
    val saved = rememberSaveableStateHolder()
    Store.rev.intValue // recompose on any data change

    val tabs = listOf(
        t("اليوم", "Today") to Icons.Filled.Home,
        t("أخطائي", "Mistakes") to Icons.Filled.Refresh,
        t("تكتيك", "Tactics") to Icons.Filled.Star,
        t("المنهج", "Course") to Icons.AutoMirrored.Filled.List,
        t("تقدّمي", "Progress") to Icons.Filled.CheckCircle,
        t("ألغاز", "Puzzles") to Icons.Filled.DateRange,
        t("صوّر", "Scan") to Icons.Filled.Search,
    )
    Scaffold(
        containerColor = Color.Black,
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF0A0A0A)) {
                tabs.forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i; line = null; game = null; wood = false; scan = false },
                        icon = { Icon(icon, null) },
                        label = { Text(label, maxLines = 1) },
                        alwaysShowLabel = false, // 7 tabs: only the selected one shows its name
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color.White, indicatorColor = Gold,
                            selectedTextColor = Gold, unselectedIconColor = Muted, unselectedTextColor = Muted,
                        ),
                    )
                }
            }
        },
    ) { pad ->
        val m = Modifier.padding(pad)
        val g = game
        if (g != null) {
            saved.SaveableStateProvider("game:$g") { GameScreen(m, g, gamePly, onBack = { game = null }) }
            return@Scaffold
        }
        if (scan) {
            saved.SaveableStateProvider("scan") { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { ScanScreen(m, onBack = { scan = false }) } }
            return@Scaffold
        }
        if (wood) {
            saved.SaveableStateProvider("wood") { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { WoodScreen(m, onBack = { wood = false }) } }
            return@Scaffold
        }
        val current = line
        if (current != null) {
            saved.SaveableStateProvider("line:$current") { OpeningScreen(m, current, lineDrill, onBack = { line = null }) }
            return@Scaffold
        }
        saved.SaveableStateProvider("tab:$tab") {
            // on the tablet, reading screens stay a comfortable width instead of stretching edge to edge
            val narrow = Modifier.padding(pad).widthIn(max = 760.dp)
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { when (tab) {
                0 -> TodayScreen(narrow, goTactics = { th -> theme = th; tab = 2 }, goReview = { tab = 1 }, openLine = openLine, goPuzzles = { tab = 5 })
                1 -> ReviewScreen(m, openGame)
                2 -> TacticsScreen(m, theme, onTheme = { theme = it }, openWood = { tab = 5 })
                3 -> CourseScreen(narrow, goTactics = { th -> theme = th; tab = 2 }, openLine = openLine)
                4 -> ProgressScreen(narrow, openGame)
                5 -> WoodScreen(narrow, openScan = { tab = 6 })
                else -> ScanScreen(narrow)
            } }
        }
    }
}
