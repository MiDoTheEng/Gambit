package com.midotheeng.gambit

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.midotheeng.gambit.ui.Smooth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.res.painterResource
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
        Skin.load(this)
        // always a dark app, so the bar icons stay light even when the phone is in light mode
        val bars = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        setContent {
            GambitTheme {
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
        t("اليوم", "Today") to R.drawable.i_house,
        t("أخطائي", "Mistakes") to R.drawable.i_rotate_ccw,
        t("تكتيك", "Tactics") to R.drawable.i_swords,
        t("المنهج", "Course") to R.drawable.i_graduation_cap,
        t("تقدّمي", "Progress") to R.drawable.i_chart_line,
        t("ألغاز", "Puzzles") to R.drawable.i_puzzle,
        t("صوّر", "Scan") to R.drawable.i_scan_line,
    )
    Scaffold(
        modifier = Modifier.drawBehind { pageLight(Skin.now) },
        containerColor = Color.Transparent,
        bottomBar = {
            // Seven tabs: each gets an equal share, so the lit one always fits inside the screen.
            Row(Modifier.fillMaxWidth().background(Card).navigationBarsPadding().padding(horizontal = 6.dp, vertical = 8.dp)) {
                tabs.forEachIndexed { i, (label, icon) ->
                    val on = tab == i
                    val glow by animateFloatAsState(if (on) 1f else 0f, tween(260, easing = Smooth), label = "tab")
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(18.dp))
                            .selectable(on, role = Role.Tab) { tab = i; line = null; game = null; wood = false; scan = false }
                            .padding(vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.width(46.dp).height(36.dp).clip(RoundedCornerShape(18.dp)).drawBehind { drawRect(accent, alpha = glow) },
                            contentAlignment = Alignment.Center,
                        ) { Icon(painterResource(icon), label, tint = if (on) OnGold else Muted) }
                        Text(if (on) label else "", maxLines = 1, fontSize = 11.sp, color = Gold, fontWeight = FontWeight.Bold)
                    }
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
