package com.midotheeng.gambit.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.midotheeng.gambit.Bad
import com.midotheeng.gambit.Course
import com.midotheeng.gambit.Gold
import com.midotheeng.gambit.Good
import com.midotheeng.gambit.Lesson
import com.midotheeng.gambit.Muted
import com.midotheeng.gambit.Openings
import com.midotheeng.gambit.Store
import com.midotheeng.gambit.SyncWorker
import com.midotheeng.gambit.open

// ======================= Course =======================

@Composable
fun CourseScreen(modifier: Modifier, goTactics: (String) -> Unit, openLine: (String, Boolean) -> Unit) {
    val ctx = LocalContext.current
    Store.rev.intValue
    val current = Course.current()
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        H1("المنهج")
        Small("أربع مراحل بالترتيب. درس التكتيك بيخلص لما تحل ${Course.stages[0].lessons[1].target} لغز صح من نوعه. الدروس التانية بتفتح مصدر مجاني وانت اللي بتعلّم عليها.")
        OpeningsPanel(openLine)
        Course.stages.forEach { stage ->
            Panel {
                RowSpaced {
                    H2(stage.title, Gold)
                    Text("${(Course.stageProgress(stage) * 100).toInt()}%", color = Muted)
                }
                Bar(Course.stageProgress(stage))
                Small(stage.goal)
                stage.lessons.forEach { l -> LessonRow(l, l == current, goTactics) { ctx.open(it) } }
            }
        }
        Panel {
            H2("مصادر للمتابعة", Gold)
            Body("• John Bartholomew: سلسلة Chess Fundamentals و Climbing the Rating Ladder\n• Hanging Pawns: الافتتاحيات والخطط بشكل منظّم\n• GothamChess: للمتعة\n• كتاب Logical Chess Move by Move: بيشرح كل نقلة ليه اتلعبت\n• منهج Steps Method: كتب تمارين بالمستويات")
            Small("الافتتاحيات: افتتاحية واحدة بالأبيض ورد واحد على e4 وواحد على d4. افهم الفكرة ومتحفظش.")
        }
    }
}

@Composable
private fun OpeningsPanel(openLine: (String, Boolean) -> Unit) {
    Panel {
        val learned = Openings.lines.count { Openings.learned(it.id) }
        RowSpaced {
            H2("الافتتاحيات: ريبرتوارك", Gold)
            Text("$learned/${Openings.lines.size}", color = Muted)
        }
        Bar(learned / Openings.lines.size.toFloat())
        Small("ريبرتوار واحد ثابت، مبني على المبادئ: الإيطالية بالأبيض، و1...e5 ضد e4، وجامبيت الوزير المرفوض ضد d4. اتعلّم خط، وبعدين سمّعه. الخطوط بترجعلك للتسميع على فترات، ولما تزامن ماتشاتك هقولك فين خرجت منها.")
        Body("المبادئ قبل الحفظ:\n١. سيطر على السنتر بالعساكر والقطع\n٢. طوّر الحصنة والفيلة قبل الوزير\n٣. بيّت بدري\n٤. متحرّكش نفس القطعة مرتين من غير سبب\n٥. متاخدش عساكر وانت متأخر في التطوير")
        Openings.groups.forEach { (g, title) ->
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
            Openings.lines.filter { it.group == g }.forEach { l ->
                val isLearned = Openings.learned(l.id)
                val isDue = Openings.due(l.id)
                Row(
                    Modifier.fillMaxWidth().clickable { openLine(l.id, isLearned) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(if (isLearned) "✓" else "•", color = if (isLearned) Good else Muted, fontSize = 18.sp)
                    Column(Modifier.weight(1f)) {
                        Text(l.name, color = Color.White, fontSize = 15.sp)
                        Small(l.why)
                    }
                    Text(
                        when { !isLearned -> "اتعلّم"; isDue -> "سمّع"; else -> "تمام" },
                        color = when { !isLearned -> Gold; isDue -> Bad; else -> Good }, fontSize = 13.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun LessonRow(l: Lesson, isCurrent: Boolean, goTactics: (String) -> Unit, openLink: (String) -> Unit) {
    val done = Course.done(l)
    Column(
        Modifier
            .fillMaxWidth()
            .clickable { if (l.theme != null) goTactics(l.theme) else l.link?.let(openLink) }
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (l.theme == null) {
                Checkbox(
                    checked = done,
                    onCheckedChange = { c -> if (c) Store.doneLessons += l.id else Store.doneLessons -= l.id; Store.save() },
                    colors = CheckboxDefaults.colors(checkedColor = Good),
                    modifier = Modifier.size(24.dp),
                )
            } else Text(if (done) "✓" else "•", color = if (done) Good else Muted, fontSize = 18.sp)
            Text(
                l.title, fontSize = 15.sp,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                color = if (isCurrent) Gold else Color.White,
                modifier = Modifier.weight(1f),
            )
            if (l.theme != null) Text("${Course.solved(l).coerceAtMost(l.target)}/${l.target}", color = Muted, fontSize = 13.sp)
            else Text("افتح ↗", color = Gold, fontSize = 13.sp)
        }
        Small(l.why)
        if (l.theme != null && !done) Bar(Course.solved(l) / l.target.toFloat())
    }
}

// ======================= Progress =======================

private val ratingNames = linkedMapOf(
    "li_rapid" to "Lichess رابيد", "li_blitz" to "Lichess بلِتز", "li_classical" to "Lichess كلاسيك",
    "li_puzzle" to "Lichess ألغاز", "cc_rapid" to "Chess.com رابيد", "cc_blitz" to "Chess.com بلِتز",
    "cc_daily" to "Chess.com يومي", "cc_tactics" to "Chess.com ألغاز (أعلى)",
)

@Composable
fun ProgressScreen(modifier: Modifier) {
    Store.rev.intValue
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        H1("تقدّمي")

        Panel {
            H2("التقييمات", Gold)
            val keys = ratingNames.keys.filter { Store.latestRating(it) != null }
            if (keys.isEmpty()) Small("زامن من صفحة اليوم عشان أجيب تقييماتك من الموقعين.")
            keys.forEach { k ->
                val now = Store.latestRating(k)!!
                val first = Store.firstRating(k)!!
                val d = now - first
                RowSpaced {
                    Text(ratingNames[k]!!, color = Color.White)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (d != 0) Text((if (d > 0) "+$d" else "$d"), color = if (d > 0) Good else Bad, fontSize = 13.sp)
                        Text("$now", color = Gold, fontWeight = FontWeight.Bold)
                    }
                }
            }
            val chartKey = listOf("li_rapid", "cc_rapid", "li_blitz", "cc_blitz").firstOrNull { k ->
                Store.ratings.count { k in it.values } >= 2
            }
            if (chartKey != null) {
                Small("${ratingNames[chartKey]} مع الوقت")
                RatingChart(Store.ratings.mapNotNull { it.values[chartKey] })
            }
        }

        Panel {
            H2("التمرين", Gold)
            val solved = Store.themes.values.sumOf { it[0] }
            val tried = Store.themes.values.sumOf { it[1] }
            Stat("السلسلة الحالية", "🔥 ${Store.streak()} يوم")
            Stat("أطول سلسلة", "${Store.bestStreak} يوم")
            Stat("ألغاز اتحلّت", "$solved")
            Stat("الدقة", if (tried == 0) "—" else "${solved * 100 / tried}%")
            Stat("أيام اتمرنت فيها", "${Store.days.count { it.value.tacticsTried > 0 || it.value.reviews > 0 }}")
        }

        Panel {
            H2("غلطاتك", Gold)
            val ms = synchronized(Store) { Store.mistakes.toList() }
            Stat("غلطات متسجلة", "${ms.size}")
            Stat("اتثبتت (مراجعة ٣ مرات صح)", "${ms.count { it.box >= 3 }}")
            if (ms.isNotEmpty()) {
                val byPhase = ms.groupingBy { it.phase }.eachCount()
                val names = mapOf("opening" to "الافتتاح", "middlegame" to "وسط الماتش", "endgame" to "النهاية")
                names.forEach { (k, n) -> Stat("في $n", "${byPhase[k] ?: 0}") }
                val worst = byPhase.maxByOrNull { it.value }?.key
                if (worst != null) Small("أغلب غلطاتك في ${names[worst]}. ده المكان اللي هيرفع مستواك أسرع.", Gold)
            }
        }

        Panel {
            H2("آخر ماتشات", Gold)
            if (Store.games.isEmpty()) Small("لسه مفيش ماتشات متزامنة.")
            synchronized(Store) { Store.games.take(12) }.forEach { g ->
                RowSpaced {
                    Text(
                        "${if (g.result == "W") "✓" else if (g.result == "D") "½" else "✗"}  ${g.opponent}",
                        color = when (g.result) { "W" -> Good; "L" -> Bad; else -> Muted },
                        modifier = Modifier.weight(1f),
                    )
                    Small("${g.site} • ${g.speed}" + if (g.mistakes >= 0) " • ${g.mistakes} غلطة" else "")
                }
            }
        }
    }
}

@Composable
private fun Stat(name: String, value: String) = RowSpaced {
    Text(name, color = Color(0xFFCCCCCC), fontSize = 14.sp)
    Text(value, color = Color.White, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun RatingChart(points: List<Int>) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(Modifier.fillMaxWidth().height(140.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                if (points.size < 2) return@Canvas
                val lo = points.min() - 20
                val hi = points.max() + 20
                val path = Path()
                points.forEachIndexed { i, v ->
                    val x = size.width * i / (points.size - 1)
                    val y = size.height * (1f - (v - lo).toFloat() / (hi - lo))
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawLine(Color(0xFF2A2A2A), Offset(0f, size.height), Offset(size.width, size.height), 2f)
                drawPath(path, Gold, style = Stroke(width = 5f))
            }
        }
    }
}

// ======================= Settings =======================

@Composable
fun SettingsDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    var li by remember { mutableStateOf(Store.lichessUser) }
    var cc by remember { mutableStateOf(Store.chesscomUser) }
    var auto by remember { mutableStateOf(Store.autoSync) }
    var diff by remember { mutableStateOf(Store.difficulty) }
    var target by remember { mutableStateOf(Store.dailyTarget.toString()) }
    var strength by remember { mutableStateOf(Store.analysisMs) }

    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Color(0xFF151515),
        title = { Text("الإعدادات") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(li, { li = it }, label = { Text("اسمك على Lichess") }, singleLine = true)
                OutlinedTextField(cc, { cc = it }, label = { Text("اسمك على Chess.com") }, singleLine = true)
                OutlinedTextField(
                    target, { target = it.filter(Char::isDigit).take(2) },
                    label = { Text("عدد الألغاز في اليوم") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Small("صعوبة الألغاز")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("easier" to "أسهل", "normal" to "عادي", "harder" to "أصعب").forEach { (k, n) ->
                        FilterChip(diff == k, { diff = k }, { Text(n) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Gold, selectedLabelColor = Color.Black))
                    }
                }
                Small("دقة التحليل (أدق = بطارية أكتر)")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(100 to "سريع", 150 to "عادي", 300 to "دقيق").forEach { (k, n) ->
                        FilterChip(strength == k, { strength = k }, { Text(n) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Gold, selectedLabelColor = Color.Black))
                    }
                }
                RowSpaced {
                    Column(Modifier.weight(1f)) {
                        Text("مزامنة تلقائية")
                        Small("مرة في اليوم، وانت بتشحن على Wi-Fi بس")
                    }
                    Switch(auto, { auto = it }, colors = SwitchDefaults.colors(checkedTrackColor = Gold))
                }
            }
        },
        confirmButton = {
            TextButton({
                Store.lichessUser = li
                Store.chesscomUser = cc
                Store.difficulty = diff
                Store.analysisMs = strength
                Store.dailyTarget = (target.toIntOrNull() ?: 10).coerceIn(3, 50)
                Store.autoSync = auto
                SyncWorker.schedule(ctx)
                onClose()
            }) { Text("حفظ", color = Gold) }
        },
        dismissButton = { TextButton(onClose) { Text("إلغاء", color = Muted) } },
    )
}
