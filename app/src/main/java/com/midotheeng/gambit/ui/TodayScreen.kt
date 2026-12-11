package com.midotheeng.gambit.ui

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
import com.midotheeng.gambit.CoachAction
import com.midotheeng.gambit.Course
import com.midotheeng.gambit.Gold
import com.midotheeng.gambit.Good
import com.midotheeng.gambit.Muted
import com.midotheeng.gambit.Store
import com.midotheeng.gambit.SyncWorker
import com.midotheeng.gambit.open
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TodayScreen(modifier: Modifier, goTactics: (String) -> Unit, goReview: () -> Unit, openLine: (String, Boolean) -> Unit) {
    val ctx = LocalContext.current
    Store.rev.intValue
    var settings by remember { mutableStateOf(false) }
    val infos by WorkManager.getInstance(ctx).getWorkInfosForUniqueWorkFlow(SyncWorker.MANUAL)
        .collectAsState(initial = emptyList())
    val running = infos.firstOrNull { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED }
    val progressText = running?.progress?.getString("p")

    val log = Store.day()
    val target = Store.dailyTarget
    val due = Store.dueMistakes().size
    val played = Store.playedToday()
    val streak = Store.streak()
    val lesson = Course.current()

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        RowSpaced {
            Column {
                H1("Gambit")
                Small("يوم بيوم، من أخطاءك انت")
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🔥 $streak", fontSize = 22.sp, color = Gold, fontWeight = FontWeight.Bold)
                IconButton({ settings = true }) { Icon(Icons.Filled.Settings, null, tint = Muted) }
            }
        }

        Small("أطول سلسلة: ${Store.bestStreak} يوم • اليوم بيتحسب لما تخلّص التكتيك وكل المراجعات")

        // the teacher
        val advice = Coach.today()
        Panel {
            Small("المعلم يقولك", Gold)
            H2(advice.title)
            Body(advice.body)
            advice.notes.forEach { Small("• $it") }
            advice.action?.let { a ->
                GoldButton(a.label, Modifier.fillMaxWidth()) {
                    when (a) {
                        is CoachAction.NewLine -> openLine(a.id, false)
                        is CoachAction.Drill -> openLine(a.id, true)
                        is CoachAction.Tactics -> goTactics(a.theme)
                        is CoachAction.Review -> goReview()
                        is CoachAction.Link -> ctx.open(a.url)
                        is CoachAction.Play -> ctx.open("https://lichess.org/")
                    }
                }
            }
        }

        // 1. tactics
        Panel {
            RowSpaced {
                H2("١. تكتيك اليوم")
                Text("${log.tacticsSolved}/$target", color = if (log.tacticsSolved >= target) Good else Gold)
            }
            Bar(log.tacticsSolved / target.toFloat(), if (log.tacticsSolved >= target) Good else Gold)
            Small(lesson?.theme?.let { "الدرس الحالي: ${lesson.title}. ركّز على الدقة مش السرعة." }
                ?: "ألغاز متنوعة. ركّز على الدقة مش السرعة.")
            GoldButton("ابدأ الألغاز", Modifier.fillMaxWidth()) { goTactics(lesson?.theme ?: "mix") }
        }

        // 2. own mistakes
        Panel {
            RowSpaced {
                H2("٢. راجع أخطاءك")
                Text(if (due == 0) "✓" else "$due", color = if (due == 0) Good else Gold)
            }
            Small(
                when {
                    Store.mistakes.isEmpty() -> "زامن ماتشاتك والمحرك هيطلّع الغلطات اللي عملتها ويحوّلها لألغاز."
                    due == 0 -> "خلصت مراجعات النهارده. الغلطات بترجع لك على فترات (١، ٣، ٧، ١٤، ٣٠ يوم) لحد ما تتثبت."
                    else -> "$due غلطة من ماتشاتك مستنياك. كل واحدة بتحلها صح بتبعد أكتر."
                }
            )
            if (due > 0) GoldButton("راجع دلوقتي", Modifier.fillMaxWidth(), onClick = goReview)
        }

        // 3. one slow game
        Panel {
            RowSpaced {
                H2("٣. ماتش ١٥+١٠")
                Text(if (played) "✓" else "⭐", color = if (played) Good else Muted)
            }
            Small("ماتش واحد بطيء أحسن من عشرة بلِتز. بعده حلّله بنفسك الأول، وبعدين زامن عشان المحرك يلقط غلطاتك.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostButton("Lichess", Modifier.weight(1f)) { ctx.open("https://lichess.org/") }
                GhostButton("Chess.com", Modifier.weight(1f)) { ctx.open("https://www.chess.com/play/online") }
            }
        }

        // the thinking routine
        Panel {
            H2("قبل كل نقلة", Gold)
            Body("١. هو عمل إيه بنقلته؟ بيهدد إيه؟\n٢. عندي كش؟ أكل؟ تهديد؟\n٣. نقلتي دي بتسيب حاجة؟")
        }

        // sync
        Panel {
            RowSpaced {
                H2("المزامنة")
                Text(
                    if (Store.lastSync == 0L) "لسه" else SimpleDateFormat("d MMM HH:mm", Locale("ar")).format(Date(Store.lastSync)),
                    color = Muted, fontSize = 13.sp,
                )
            }
            if (running != null) Small(progressText ?: "جاري…", Gold)
            else if (Store.syncMessage.isNotBlank()) Small(Store.syncMessage)
            Small("التحليل التلقائي بيشتغل مرة في اليوم وانت بتشحن على Wi-Fi بس، عشان مايصرفش بطارية.")
            GoldButton(if (running != null) "شغّال…" else "زامن وحلّل دلوقتي", Modifier.fillMaxWidth(), enabled = running == null) {
                SyncWorker.runNow(ctx)
            }
        }
        Spacer(Modifier.width(1.dp))
    }

    if (settings) SettingsDialog { settings = false }
}
