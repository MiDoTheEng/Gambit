package com.midotheeng.gambit.ui

import com.midotheeng.gambit.t
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import com.midotheeng.gambit.ColoursSheet
import com.midotheeng.gambit.Plan
import com.midotheeng.gambit.R
import com.midotheeng.gambit.Skin
import com.midotheeng.gambit.accent
import com.midotheeng.gambit.heroLight
import com.midotheeng.gambit.today
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.midotheeng.gambit.Coach
import com.midotheeng.gambit.Course
import com.midotheeng.gambit.Gold
import com.midotheeng.gambit.Good
import com.midotheeng.gambit.Muted
import com.midotheeng.gambit.Store
import com.midotheeng.gambit.SyncWorker
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TodayScreen(modifier: Modifier, goTactics: (String) -> Unit, goReview: () -> Unit, openLine: (String, Boolean) -> Unit, goPuzzles: () -> Unit = {}) {
    val ctx = LocalContext.current
    Store.rev.intValue
    var settings by remember { mutableStateOf(false) }
    var colours by remember { mutableStateOf(false) }
    val infos by WorkManager.getInstance(ctx).getWorkInfosForUniqueWorkFlow(SyncWorker.MANUAL)
        .collectAsState(initial = emptyList())
    val running = infos.firstOrNull { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED }
    val progressText = running?.progress?.getString("p")

    val log = Store.total()
    val target = Store.dailyTarget
    val due = Store.dueMistakes().size
    val streak = Store.streak()
    val lesson = Course.current()

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        TodayHero(streak, onColours = { colours = true }, onSettings = { settings = true })

        PlanPanel(goTactics, openLine)

        // the teacher
        val advice = Coach.notes()
        if (advice.isNotEmpty()) Panel {
            Small(t("المعلم يقولك", "Your coach says"), Gold)
            advice.forEach { Body("• $it") }
        }

        // Woodpecker: today's share of the cycle
        run {
            val wd = com.midotheeng.gambit.Woodpecker.doneToday()
            val wg = com.midotheeng.gambit.Woodpecker.dailyGoal
            Panel {
                RowSpaced {
                    H2(t("🪵 ألغاز نقّار الخشب", "🪵 Woodpecker puzzles"))
                    Text("$wd/$wg", color = if (wd >= wg) Good else Gold)
                }
                Bar(wd / wg.toFloat(), if (wd >= wg) Good else Gold)
                GoldButton(if (wd >= wg) t("كمّل", "Keep going") else t("حل ألغاز النهارده", "Solve today's puzzles"), Modifier.fillMaxWidth(), onClick = goPuzzles)
            }
        }

        // tactics
        Panel {
            RowSpaced {
                H2(t("ألغاز النهارده", "Today's puzzles"))
                Text("${log.tacticsSolved}/$target", color = if (log.tacticsSolved >= target) Good else Gold)
            }
            Bar(log.tacticsSolved / target.toFloat(), if (log.tacticsSolved >= target) Good else Gold)
            Small(lesson?.theme?.let { t("الدرس الحالي: ${lesson.title}. ركّز على الدقة مش السرعة.", "Current lesson: ${lesson.title}. Accuracy over speed.") }
                ?: t("ألغاز متنوعة. ركّز على الدقة مش السرعة.", "Mixed puzzles. Accuracy over speed."))
            GoldButton(t("ابدأ الألغاز", "Start puzzles"), Modifier.fillMaxWidth()) { goTactics(lesson?.theme ?: "mix") }
        }

        // own mistakes
        Panel {
            RowSpaced {
                H2(t("راجع أخطاءك", "Review your mistakes"))
                Text(if (due == 0) "✓" else "$due", color = if (due == 0) Good else Gold)
            }
            Small(
                when {
                    Store.mistakes.isEmpty() -> t("زامن ماتشاتك والمحرك هيطلّع الغلطات اللي عملتها ويحوّلها لألغاز.", "Sync your games and the engine will turn your mistakes into puzzles.")
                    due == 0 -> t("خلصت مراجعات النهارده. الغلطات بترجع لك على فترات (١، ٣، ٧، ١٤، ٣٠ يوم) لحد ما تتثبت.", "Today's reviews are done. Mistakes come back after 1, 3, 7, 14, 30 days until they stick.")
                    else -> t("$due غلطة من ماتشاتك مستنياك. كل واحدة بتحلها صح بتبعد أكتر.", "$due mistakes from your games are waiting. Each one you solve comes back later.")
                }
            )
            if (due > 0) GoldButton(t("راجع دلوقتي", "Review now"), Modifier.fillMaxWidth(), onClick = goReview)
        }

        // the thinking routine
        Panel {
            H2(t("قبل كل نقلة", "Before every move"), Gold)
            Body(t("١. هو عمل إيه بنقلته؟ بيهدد إيه؟\n٢. عندي كش؟ أكل؟ تهديد؟\n٣. نقلتي دي بتسيب حاجة؟", "1. What did their move do? What does it threaten?\n2. Do I have a check, capture or threat?\n3. Does my move leave anything hanging?"))
        }

        // phone <-> tablet
        Panel {
            H2(t("بين التليفون والتابلت", "Between phone and tablet"))
            if (Store.ghToken.isBlank()) {
                Small(t("لسه مش متوصل على الجهاز ده. افتح الإعدادات وحط توكن GitHub على كل جهاز مرة واحدة.", "Not connected on this device yet. Open Settings and add a GitHub token once on each device."))
                GhostButton(t("وصّل الجهاز ده", "Connect this device"), Modifier.fillMaxWidth()) { settings = true }
            } else {
                if (com.midotheeng.gambit.Cloud.syncing) Small(t("بيجيب آخر تقدّم من جهازك التاني…", "Getting the latest from your other device…"), Gold)
                else Small(Store.cloudStatus.ifBlank { t("متوصل، ولسه متزامنش.", "Connected, not synced yet.") })
                GhostButton(t("زامن التقدّم دلوقتي", "Sync progress now"), Modifier.fillMaxWidth()) {
                    Store.cloudStatus = t("بزامن…", "Syncing…")
                    com.midotheeng.gambit.Cloud.syncInBackground()
                }
            }
        }

        // sync
        Panel {
            RowSpaced {
                H2(t("مزامنة الماتشات", "Games sync"))
                Text(
                    if (Store.lastSync == 0L) t("لسه", "never") else SimpleDateFormat("d MMM HH:mm", if (Store.lang == "en") Locale.ENGLISH else Locale("ar")).format(Date(Store.lastSync)),
                    color = Muted, fontSize = 13.sp,
                )
            }
            if (running != null) Small(progressText ?: t("جاري…", "Working…"), Gold)
            else if (Store.syncMessage.isNotBlank()) Small(Store.syncMessage)
            Small(t("التحليل التلقائي بيشتغل مرة في اليوم وانت بتشحن على Wi-Fi بس، عشان مايصرفش بطارية.", "Auto-analysis runs once a day, only while charging on Wi-Fi, so it never costs battery."))
            GoldButton(if (running != null) t("شغّال…", "Running…") else t("زامن وحلّل دلوقتي", "Sync & analyse now"), Modifier.fillMaxWidth(), enabled = running == null) {
                SyncWorker.runNow(ctx)
            }
        }
        Spacer(Modifier.width(1.dp))
    }

    if (settings) SettingsDialog { settings = false }
    if (colours) ColoursSheet { colours = false }
}

/** The glowing card: today's plan as a ring, the streak, and the two puzzle counts. */
@Composable
private fun TodayHero(streak: Int, onColours: () -> Unit, onSettings: () -> Unit) {
    val day = today()
    val steps = Plan.steps(day)
    val done = steps.filter { Plan.done(it.id, day) }.sumOf { it.minutes }
    val total = steps.sumOf { it.minutes }.coerceAtLeast(1)
    // Fills from empty when the screen opens, then glides whenever a part is ticked.
    var filled by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { filled = true }
    val sweep = animateFloatAsState(if (filled) (done / total.toFloat()).coerceIn(0f, 1f) else 0f, tween(1100, easing = Smooth), label = "ring")
    val soft = Color.White.copy(alpha = 0.92f)
    val shape = RoundedCornerShape(34.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).drawBehind { heroLight(Skin.now) }
            .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(alpha = 0.35f), Color.White.copy(alpha = 0.04f))), shape).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Gambit", fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                Text(t("يوم بيوم، من أخطاءك انت", "Day by day, from your own mistakes"), fontSize = 14.sp, color = soft)
            }
            GlassButton(R.drawable.i_palette, t("الألوان", "Colours"), onColours)
            Spacer(Modifier.width(10.dp))
            GlassButton(R.drawable.i_settings_2, t("الإعدادات", "Settings"), onSettings)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Box(Modifier.size(136.dp), Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = 13.dp.toPx()
                    val box = Size(size.width - w, size.height - w)
                    val at = Offset(w / 2, w / 2)
                    drawArc(Color.White.copy(alpha = 0.14f), 0f, 360f, false, at, box, style = Stroke(w))
                    if (sweep.value > 0.002f) drawArc(if (Skin.now.light) androidx.compose.ui.graphics.SolidColor(com.midotheeng.gambit.OnHero) else accent, -90f, 360f * sweep.value, false, at, box, style = Stroke(w, cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    RollingText("$done", done.toDouble(), 34.sp, Color.White, FontWeight.ExtraBold)
                    Text(t("من $total دقيقة", "of $total min"), fontSize = 12.sp, color = soft)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.i_flame), null, Modifier.size(26.dp), tint = com.midotheeng.gambit.OnHero)
                    Spacer(Modifier.width(6.dp))
                    RollingText("$streak", streak.toDouble(), 34.sp, Color.White, FontWeight.ExtraBold)
                }
                Text(t("يوم ورا بعض", if (streak == 1) "day in a row" else "days in a row"), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(t("أطول سلسلة: ${Store.bestStreak}", "Best: ${Store.bestStreak}"), color = soft, fontSize = 13.sp)
            }
        }
        Text(t("اليوم بيتحسب لما تخلّص التكتيك وكل المراجعات", "A day counts when tactics and all reviews are done"), fontSize = 13.sp, color = soft)
    }
}

@Composable
private fun GlassButton(icon: Int, says: String, onClick: () -> Unit) =
    Box(Modifier.size(46.dp).tappable(CircleShape, (if (Skin.now.light) Color(0x40000000) else Color.White.copy(alpha = 0.15f)), onClick), Alignment.Center) {
        Icon(painterResource(icon), says, Modifier.size(20.dp), tint = Color.White)
    }
