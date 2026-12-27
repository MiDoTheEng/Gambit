package com.midotheeng.gambit.ui

import com.midotheeng.gambit.t
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
        RowSpaced {
            Column {
                H1("Gambit")
                Small(t("يوم بيوم، من أخطاءك انت", "Day by day, from your own mistakes"))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🔥 $streak", fontSize = 22.sp, color = Gold, fontWeight = FontWeight.Bold)
                IconButton({ settings = true }) { Icon(Icons.Filled.Settings, null, tint = Muted) }
            }
        }

        Small(t("أطول سلسلة: ${Store.bestStreak} يوم • اليوم بيتحسب لما تخلّص التكتيك وكل المراجعات", "Best streak: ${Store.bestStreak} days • a day counts when tactics and all reviews are done"))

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
}
