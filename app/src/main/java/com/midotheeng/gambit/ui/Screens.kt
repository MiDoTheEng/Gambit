package com.midotheeng.gambit.ui

import com.midotheeng.gambit.t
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.midotheeng.gambit.Bad
import com.midotheeng.gambit.Cloud
import com.midotheeng.gambit.Course
import com.midotheeng.gambit.Gold
import com.midotheeng.gambit.Good
import com.midotheeng.gambit.Lesson
import com.midotheeng.gambit.Muted
import com.midotheeng.gambit.Openings
import com.midotheeng.gambit.Reminders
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
        H1(t("المنهج", "Course"))
        Small(t("أربع مراحل بالترتيب. درس التكتيك بيخلص لما تحل ${Course.stages[0].lessons[1].target} لغز صح من نوعه. الدروس التانية بتفتح مصدر مجاني وانت اللي بتعلّم عليها.", "Four stages, in order. A tactics lesson is done after ${Course.stages[0].lessons[1].target} correct puzzles of its theme. Other lessons open a free resource and you tick them yourself."))
        WeekPanel()
        SourcesPanel()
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
    }
}

@Composable
private fun OpeningsPanel(openLine: (String, Boolean) -> Unit) {
    Panel {
        val learned = Openings.lines.count { Openings.learned(it.id) }
        RowSpaced {
            H2(t("الافتتاحيات: ريبرتوارك", "Openings: your repertoire"), Gold)
            Text("$learned/${Openings.lines.size}", color = Muted)
        }
        Bar(learned / Openings.lines.size.toFloat())
        Small(t("ريبرتوار واحد ثابت، مبني على المبادئ: الإيطالية بالأبيض، و1...e5 ضد e4، وجامبيت الوزير المرفوض ضد d4. اتعلّم خط، وبعدين سمّعه. الخطوط بترجعلك للتسميع على فترات، ولما تزامن ماتشاتك هقولك فين خرجت منها.", "One fixed, principle-based repertoire: the Italian with White, 1...e5 against e4, and the Queen's Gambit Declined against d4. Learn a line, then drill it. Lines come back for drills at intervals, and when you sync I'll show where you left them in your games."))
        Body(t("المبادئ قبل الحفظ:\n١. سيطر على السنتر بالعساكر والقطع\n٢. طوّر الحصنة والفيلة قبل الوزير\n٣. بيّت بدري\n٤. متحرّكش نفس القطعة مرتين من غير سبب\n٥. متاخدش عساكر وانت متأخر في التطوير", "Principles before memorising:\n1. Control the centre with pawns and pieces\n2. Develop knights and bishops before the queen\n3. Castle early\n4. Don't move the same piece twice without a reason\n5. Don't grab pawns while behind in development"))
        Openings.groups.forEach { (g, title) ->
            Text(title, color = com.midotheeng.gambit.Txt, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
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
                        Text(l.name, color = com.midotheeng.gambit.Txt, fontSize = 15.sp)
                        Small(l.why)
                    }
                    Text(
                        when { !isLearned -> t("اتعلّم", "Learn"); isDue -> t("سمّع", "Drill"); else -> t("تمام", "Done") },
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
                color = if (isCurrent) Gold else com.midotheeng.gambit.Txt,
                modifier = Modifier.weight(1f),
            )
            if (l.theme != null) Text("${Course.solved(l).coerceAtMost(l.target)}/${l.target}", color = Muted, fontSize = 13.sp)
            else Text(t("افتح ↗", "Open ↗"), color = Gold, fontSize = 13.sp)
        }
        Small(l.why)
        if (l.theme != null && !done) Bar(Course.solved(l) / l.target.toFloat())
    }
}

// ======================= Progress =======================

private val ratingNames get() = linkedMapOf(
    "li_rapid" to t("Lichess رابيد", "Lichess rapid"), "li_blitz" to t("Lichess بلِتز", "Lichess blitz"), "li_classical" to t("Lichess كلاسيك", "Lichess classical"),
    "li_puzzle" to t("Lichess ألغاز", "Lichess puzzles"), "cc_rapid" to t("Chess.com رابيد", "Chess.com rapid"), "cc_blitz" to t("Chess.com بلِتز", "Chess.com blitz"),
    "cc_daily" to t("Chess.com يومي", "Chess.com daily"), "cc_tactics" to t("Chess.com ألغاز (أعلى)", "Chess.com puzzles (best)"),
)

@Composable
fun ProgressScreen(modifier: Modifier, openGame: (String, Int) -> Unit) {
    var importing by remember { mutableStateOf(false) }
    Store.rev.intValue
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        H1(t("تقدّمي", "Progress"))

        Panel {
            H2(t("التقييمات", "Ratings"), Gold)
            val keys = ratingNames.keys.filter { Store.latestRating(it) != null }
            if (keys.isEmpty()) Small(t("زامن من صفحة اليوم عشان أجيب تقييماتك من الموقعين.", "Sync from Today to fetch your ratings from both sites."))
            keys.forEach { k ->
                val now = Store.latestRating(k)!!
                val first = Store.firstRating(k)!!
                val d = now - first
                RowSpaced {
                    Text(ratingNames[k]!!, color = com.midotheeng.gambit.Txt)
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
                Small(t("${ratingNames[chartKey]} مع الوقت", "${ratingNames[chartKey]} over time"))
                RatingChart(Store.ratings.mapNotNull { it.values[chartKey] })
            }
        }

        Panel {
            H2(t("التمرين", "Training"), Gold)
            val tot = Store.allThemeTotals()
            val solved = tot[0]
            val tried = tot[1]
            Stat(t("السلسلة الحالية", "Current streak"), t("🔥 ${Store.streak()} يوم", "🔥 ${Store.streak()} days"))
            Stat(t("أطول سلسلة", "Best streak"), t("${Store.bestStreak} يوم", "${Store.bestStreak} days"))
            Stat(t("ألغاز اتحلّت", "Puzzles solved"), "$solved")
            Stat(t("الدقة", "Accuracy"), if (tried == 0) "—" else "${solved * 100 / tried}%")
            Stat(t("أيام اتمرنت فيها", "Days trained"), "${Store.trainedDays()}")
        }

        Panel {
            H2(t("غلطاتك", "Your mistakes"), Gold)
            val ms = synchronized(Store) { Store.mistakes.toList() }
            Stat(t("غلطات متسجلة", "Saved mistakes"), "${ms.size}")
            Stat(t("اتثبتت (مراجعة ٣ مرات صح)", "Mastered (3 correct reviews)"), "${ms.count { it.box >= 3 }}")
            if (ms.isNotEmpty()) {
                val byPhase = ms.groupingBy { it.phase }.eachCount()
                val names = mapOf("opening" to t("الافتتاح", "the opening"), "middlegame" to t("وسط الماتش", "the middlegame"), "endgame" to t("النهاية", "the endgame"))
                names.forEach { (k, n) -> Stat(t("في $n", "In $n"), "${byPhase[k] ?: 0}") }
                val worst = byPhase.maxByOrNull { it.value }?.key
                if (worst != null) Small(t("أغلب غلطاتك في ${names[worst]}. ده المكان اللي هيرفع مستواك أسرع.", "Most of your mistakes are in ${names[worst]}. That's where you'll improve fastest."), Gold)
            }
        }

        NotesPanel()

        Panel {
            H2(t("ماتشاتي: دوس على أي ماتش تحلّله", "My games: tap one to review it"), Gold)
            if (Store.games.isEmpty()) Small(t("لسه مفيش ماتشات متزامنة.", "No synced games yet."))
            GhostButton(t("حلّل ماتش من PGN", "Analyse a game from PGN"), Modifier.fillMaxWidth()) { importing = true }
            // grouped by site: Chess.com first, then Lichess, then games pasted as PGN
            val all = synchronized(Store) { Store.games.toList() }
            listOf("Chess.com", "Lichess", "PGN").forEach { site ->
                val list = all.filter { it.site == site }.take(30)
                if (list.isEmpty()) return@forEach
                Text(
                    when (site) { "PGN" -> t("ماتشات من PGN", "Pasted games (PGN)"); else -> site } + "  (${list.size})",
                    color = com.midotheeng.gambit.Txt, fontWeight = FontWeight.Bold, fontSize = 16.sp,
                    modifier = Modifier.padding(top = 10.dp),
                )
                list.forEach { g ->
                    Row(
                        Modifier.fillMaxWidth().clickable(enabled = g.moves.isNotBlank()) { openGame(g.id, 0) }.padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${if (g.result == "W") "✓" else if (g.result == "D") "½" else "✗"}  ${g.opponent}",
                            color = when (g.result) { "W" -> Good; "L" -> Bad; else -> Muted },
                            modifier = Modifier.weight(1f),
                        )
                        Small(g.speed + if (g.mistakes >= 0) t(" • ${g.mistakes} غلطة", " • ${g.mistakes} mistakes") else "")
                        if (g.moves.isNotBlank()) Text(t("  حلّل ›", "  review ›"), color = Gold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
    if (importing) ImportPgnDialog(onClose = { importing = false }) { id -> importing = false; openGame(id, 0) }
}

@Composable
private fun Stat(name: String, value: String) = RowSpaced {
    Text(name, color = com.midotheeng.gambit.TxtSoft, fontSize = 14.sp)
    Text(value, color = com.midotheeng.gambit.Txt, fontWeight = FontWeight.SemiBold)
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
                drawLine(com.midotheeng.gambit.Line, Offset(0f, size.height), Offset(size.width, size.height), 2f)
                drawPath(path, Gold, style = Stroke(width = 5f))
            }
        }
    }
}

// ======================= Settings =======================

@Composable
fun SettingsDialog(onClose: () -> Unit) {
    val ctx = LocalContext.current
    Store.rev.intValue
    var li by remember { mutableStateOf(Store.lichessUser) }
    var cc by remember { mutableStateOf(Store.chesscomUser) }
    var token by remember { mutableStateOf(Store.ghToken) }
    var auto by remember { mutableStateOf(Store.autoSync) }
    var diff by remember { mutableStateOf(Store.difficulty) }
    var target by remember { mutableStateOf(Store.dailyTarget.toString()) }
    var strength by remember { mutableStateOf(Store.analysisMs) }
    var lang by remember { mutableStateOf(Store.lang) }
    var remind by remember { mutableStateOf(Store.reminderOn) }
    var remindAt by remember { mutableStateOf(Store.reminderMin) }

    AlertDialog(
        onDismissRequest = onClose,
        containerColor = com.midotheeng.gambit.Card,
        title = { Text(t("الإعدادات", "Settings")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("ar" to "العربية", "en" to "English").forEach { (k, n) ->
                        FilterChip(lang == k, { lang = k }, { Text(n) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Gold, selectedLabelColor = com.midotheeng.gambit.OnGold))
                    }
                }
                RowSpaced {
                    Column(Modifier.weight(1f)) {
                        Text(t("تنبيه المذاكرة كل يوم", "Daily study reminder"))
                        TextButton({
                            android.app.TimePickerDialog(ctx, { _, h, m -> remindAt = h * 60 + m }, remindAt / 60, remindAt % 60, true).show()
                        }, enabled = remind) { Text(t("الساعة ${clock(remindAt)} • غيّر", "At ${clock(remindAt)} • change"), color = if (remind) Gold else Muted) }
                    }
                    Switch(remind, { remind = it }, colors = SwitchDefaults.colors(checkedTrackColor = Gold, checkedThumbColor = com.midotheeng.gambit.OnGold))
                }
                OutlinedTextField(li, { li = it }, label = { Text(t("اسمك على Lichess", "Lichess username")) }, singleLine = true)
                OutlinedTextField(cc, { cc = it }, label = { Text(t("اسمك على Chess.com", "Chess.com username")) }, singleLine = true)
                OutlinedTextField(
                    target, { target = it.filter(Char::isDigit).take(2) },
                    label = { Text(t("عدد الألغاز في اليوم", "Puzzles per day")) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Small(t("صعوبة الألغاز", "Puzzle difficulty"))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("easier" to t("أسهل", "Easier"), "normal" to t("عادي", "Normal"), "harder" to t("أصعب", "Harder")).forEach { (k, n) ->
                        FilterChip(diff == k, { diff = k }, { Text(n) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Gold, selectedLabelColor = com.midotheeng.gambit.OnGold))
                    }
                }
                Small(t("دقة التحليل (أدق = بطارية أكتر)", "Analysis depth (deeper = more battery)"))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(100 to t("سريع", "Fast"), 150 to t("عادي", "Normal"), 300 to t("دقيق", "Deep")).forEach { (k, n) ->
                        FilterChip(strength == k, { strength = k }, { Text(n) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Gold, selectedLabelColor = com.midotheeng.gambit.OnGold))
                    }
                }
                // ---- progress on all devices ----
                H2(t("التقدّم على كل أجهزتك", "Progress on all your devices"), Gold)
                Small(t(
                    "اعمل توكن من الزرار ده على كل جهاز، بنفس حساب GitHub، والصقه هنا. اختار Expiration: No expiration، وسيب علامة gist بس. التقدّم بيتحفظ في Gist سري على حسابك.",
                    "On each device, create a token with this button using the same GitHub account, and paste it here. Choose Expiration: No expiration, with only the gist box ticked. Progress is saved in a secret Gist on your account.",
                ))
                GhostButton(t("اعمل توكن على GitHub ↗", "Create a GitHub token ↗"), Modifier.fillMaxWidth()) {
                    ctx.open("https://github.com/settings/tokens/new?scopes=gist&description=Gambit%20" + android.net.Uri.encode(android.os.Build.MODEL))
                }
                OutlinedTextField(
                    token, { token = it.trim() }, label = { Text(t("توكن GitHub", "GitHub token")) }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                )
                if (Store.cloudStatus.isNotBlank()) Small(Store.cloudStatus)
                GhostButton(t("زامن التقدّم دلوقتي", "Sync progress now"), Modifier.fillMaxWidth()) {
                    Store.ghToken = token
                    Store.cloudStatus = t("بزامن…", "Syncing…")
                    Cloud.syncInBackground()
                }
                RowSpaced {
                    Column(Modifier.weight(1f)) {
                        Text(t("مزامنة تلقائية", "Auto sync"))
                        Small(t("مرة في اليوم، وانت بتشحن على Wi-Fi بس", "Once a day, only while charging on Wi-Fi"))
                    }
                    Switch(auto, { auto = it }, colors = SwitchDefaults.colors(checkedTrackColor = Gold, checkedThumbColor = com.midotheeng.gambit.OnGold))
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
                Store.lang = lang
                if (token != Store.ghToken) { Store.ghToken = token; Store.gistId = "" }
                Cloud.syncInBackground()
                Store.reminderOn = remind
                Store.reminderMin = remindAt
                Store.settingsAt = System.currentTimeMillis()
                Store.dirty = true
                Reminders.schedule(ctx)
                SyncWorker.schedule(ctx)
                onClose()
            }) { Text(t("حفظ", "Save"), color = Gold) }
        },
        dismissButton = { TextButton(onClose) { Text(t("إلغاء", "Cancel"), color = Muted) } },
    )
}
