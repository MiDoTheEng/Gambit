package com.midotheeng.gambit

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.midotheeng.gambit.ui.CourseScreen
import com.midotheeng.gambit.ui.OpeningScreen
import com.midotheeng.gambit.ui.ProgressScreen
import com.midotheeng.gambit.ui.ReviewScreen
import com.midotheeng.gambit.ui.TacticsScreen
import com.midotheeng.gambit.ui.TodayScreen

val Gold = Color(0xFFE8B84A)
val Card = Color(0xFF151515)
val Muted = Color(0xFF9A9A9A)
val Good = Color(0xFF66BB6A)
val Bad = Color(0xFFEF5350)

private val scheme = darkColorScheme(
    primary = Gold,
    onPrimary = Color.Black,
    secondary = Gold,
    background = Color.Black,
    surface = Color.Black,
    surfaceVariant = Card,
    surfaceContainer = Color(0xFF0E0E0E),
    onBackground = Color(0xFFEDEDED),
    onSurface = Color(0xFFEDEDED),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        SyncWorker.schedule(this)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = scheme) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    App()
                }
            }
        }
    }
}

fun Ctx.open(url: String) {
    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
typealias Ctx = android.content.Context

@Composable
fun App() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var theme by rememberSaveable { mutableStateOf("mix") }
    var line by rememberSaveable { mutableStateOf<String?>(null) }
    var lineDrill by rememberSaveable { mutableStateOf(false) }
    val openLine: (String, Boolean) -> Unit = { id, d -> line = id; lineDrill = d }
    BackHandler(enabled = line != null) { line = null }
    Store.rev.intValue // recompose on any data change

    val tabs = listOf(
        "اليوم" to Icons.Filled.Home,
        "أخطائي" to Icons.Filled.Refresh,
        "تكتيك" to Icons.Filled.Star,
        "المنهج" to Icons.AutoMirrored.Filled.List,
        "تقدّمي" to Icons.Filled.CheckCircle,
    )
    Scaffold(
        containerColor = Color.Black,
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF0A0A0A)) {
                tabs.forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i; line = null },
                        icon = { Icon(icon, null) },
                        label = { Text(label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color.Black, indicatorColor = Gold,
                            selectedTextColor = Gold, unselectedIconColor = Muted, unselectedTextColor = Muted,
                        ),
                    )
                }
            }
        },
    ) { pad ->
        val m = Modifier.padding(pad)
        val current = line
        if (current != null) {
            OpeningScreen(m, current, lineDrill, onBack = { line = null })
            return@Scaffold
        }
        when (tab) {
            0 -> TodayScreen(m, goTactics = { t -> theme = t; tab = 2 }, goReview = { tab = 1 }, openLine = openLine)
            1 -> ReviewScreen(m)
            2 -> TacticsScreen(m, theme, onTheme = { theme = it })
            3 -> CourseScreen(m, goTactics = { t -> theme = t; tab = 2 }, openLine = openLine)
            else -> ProgressScreen(m)
        }
    }
}
