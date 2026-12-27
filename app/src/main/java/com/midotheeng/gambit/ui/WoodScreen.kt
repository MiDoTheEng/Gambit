package com.midotheeng.gambit.ui

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.midotheeng.gambit.Bad
import com.midotheeng.gambit.Gold
import com.midotheeng.gambit.Good
import com.midotheeng.gambit.Muted
import com.midotheeng.gambit.Store
import com.midotheeng.gambit.Woodpecker
import com.midotheeng.gambit.chess.Move
import com.midotheeng.gambit.chess.Position
import com.midotheeng.gambit.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class WS { SOLVING, WRONG, SHOWN, DONE }

/** The Woodpecker Method: one fixed set, solved in cycles, each cycle in half the time. */
@Composable
fun WoodScreen(modifier: Modifier, onBack: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    Store.rev.intValue
    val scope = rememberCoroutineScope()
    val set = Woodpecker.set
    var building by remember { mutableStateOf(-1f) }
    var err by remember { mutableStateOf("") }
    var size by rememberSaveable { mutableIntStateOf(300) }
    var confirmReset by remember { mutableStateOf(false) }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            err = ""
            runCatching {
                withContext(Dispatchers.IO) {
                    val name = ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                        val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME); if (c.moveToFirst() && i >= 0) c.getString(i) else null
                    } ?: "puzzles.pgn"
                    val text = ctx.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
                    Woodpecker.importPgn(name, text)
                }
            }.onFailure { err = it.message ?: "" }
        }
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).widthIn(max = 760.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RowSpaced {
            H1(t("ألغاز نقّار الخشب", "Woodpecker puzzles"))
            if (onBack != null) TextButton(onBack) { Text(t("رجوع", "Back"), color = Muted) }
        }

        // today's share of the cycle
        Panel {
            val done = Woodpecker.doneToday()
            val goal = Woodpecker.dailyGoal
            RowSpaced {
                H2(t("النهارده", "Today"))
                Text("$done / $goal" + (if (Woodpecker.streak() > 0) "   🔥 ${Woodpecker.streak()}" else ""),
                    color = if (done >= goal) Good else Gold, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Bar(done / goal.toFloat(), if (done >= goal) Good else Gold)
            Small(if (done >= goal) t("خلصت هدف النهارده ✓ تقدر تكمّل لو حابب.", "Today's goal done ✓ Keep going if you like.")
                else t("حل ${goal - done} لغز كمان من دورتك النهارده.", "Solve ${goal - done} more puzzles from your cycle today."))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(10, 20, 30, 50).forEach { n ->
                    FilterChip(goal == n, { Woodpecker.setGoal(n) }, { Text(t("$n في اليوم", "$n / day")) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Gold, selectedLabelColor = Color.White))
                }
            }
            // how long the current cycle takes at this pace
            val left = Woodpecker.bookCurrent?.let { it.to - it.next + 1 }
                ?: Woodpecker.set?.current?.let { Woodpecker.set!!.puzzles.size - it.index }
            if (left != null && left > 0) Small(t("بالمعدل ده، الدورة هتخلص في ${(left + goal - 1) / goal} يوم.", "At this pace the cycle ends in ${(left + goal - 1) / goal} days."))
        }

        BookCompanion()
        H2(t("أو مجموعة ألغاز تحلها هنا على الرقعة", "Or a puzzle set you solve here on the board"), Muted)

        if (set == null) {
            Panel {
                H2(t("إزاي الطريقة دي بتشتغل", "How the method works"), Gold)
                Body(t(
                    "مجموعة ألغاز واحدة ثابتة، بتحلها كلها مرة ورا مرة. كل دورة بتحاول تخلّصها في نص وقت الدورة اللي قبلها، لحد ما الأفكار تبقى أوتوماتيك في دماغك. خد يوم أو اتنين راحة بين كل دورة.",
                    "One fixed set of puzzles, solved all the way through again and again. Each cycle you try to finish in half the time of the last, until the patterns are automatic. Rest a day or two between cycles.",
                ))
            }
            Panel {
                H2(t("مجموعة مجانية من Lichess", "Free set from Lichess"))
                Small(t("من سهل لصعب، تلت سهل وتلت متوسط وتلت صعب. بتتجاب مرة واحدة وتتحفظ على الجهاز.", "Easy to hard: a third easier, a third normal, a third harder. Downloaded once and kept on the device."))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(150, 300, 600).forEach { n ->
                        FilterChip(size == n, { size = n }, { Text("$n") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Gold, selectedLabelColor = Color.White))
                    }
                }
                if (building >= 0f) {
                    Small(t("بجيب الألغاز… ${(building * 100).toInt()}%", "Getting puzzles… ${(building * 100).toInt()}%"), Gold)
                    Bar(building)
                } else GoldButton(t("اعمل المجموعة", "Build the set"), Modifier.fillMaxWidth()) {
                    building = 0f; err = ""
                    scope.launch {
                        runCatching { withContext(Dispatchers.IO) { Woodpecker.buildFromLichess(size) { d, tot -> building = d / tot.toFloat() } } }
                            .onFailure { err = it.message ?: "" }
                        building = -1f
                    }
                }
            }
            Panel {
                H2(t("أو ملف ألغاز بتاعك", "Or your own puzzle file"))
                Small(t("ملف PGN فيه ألغاز: كل لغز ليه [FEN] والحل. لو عندك كتاب بنسخة رقمية بتسمح تصدّر الألغاز كـ PGN، تقدر تحطه هنا.", "A PGN of puzzles: each with a [FEN] header and the solution. If you own a digital edition of a puzzle book that exports PGN, you can load it here."))
                GhostButton(t("اختار ملف PGN", "Choose a PGN file"), Modifier.fillMaxWidth()) { importer.launch(arrayOf("*/*")) }
            }
            if (err.isNotBlank()) Small(err, Bad)
            return@Column
        }

        // ---- a set exists ----
        val cycle = set.current
        Panel {
            RowSpaced {
                H2(set.name, Gold)
                Text(t("${set.cycles.count { it.finishedDay >= 0 }} دورة خلصت", "${set.cycles.count { it.finishedDay >= 0 }} cycles done"), color = Muted, fontSize = 13.sp)
            }
            set.cycles.forEach { c ->
                val pct = if (c.solved + c.failed == 0) 0 else c.solved * 100 / (c.solved + c.failed)
                RowSpaced {
                    Text(t("دورة ${c.number}", "Cycle ${c.number}"), color = Color.White)
                    Text(
                        "${Woodpecker.clock(c.timeMs)} • $pct% • ${c.index}/${set.puzzles.size}" + if (c.finishedDay < 0) t(" (شغّالة)", " (in progress)") else "",
                        color = if (c.finishedDay < 0) Gold else Muted, fontSize = 13.sp,
                    )
                }
            }
            set.targetMs?.let { Small(t("هدف الدورة الجاية: ${Woodpecker.clock(it)} (نص وقت اللي فاتت)", "Next cycle target: ${Woodpecker.clock(it)} (half the last one)"), Gold) }
            if (cycle == null) GoldButton(
                if (set.cycles.isEmpty()) t("ابدأ الدورة الأولى", "Start cycle 1") else t("ابدأ الدورة ${set.cycles.size + 1}", "Start cycle ${set.cycles.size + 1}"),
                Modifier.fillMaxWidth(),
            ) { Woodpecker.startCycle() }
        }

        if (cycle != null && cycle.index < set.puzzles.size) WoodSolver(set.puzzles.size, cycle.index, cycle.timeMs, set.targetMs)
        else if (cycle == null && set.cycles.isNotEmpty()) Panel {
            val last = set.lastFinished
            if (last != null) {
                H2(t("خلصت الدورة ${last.number} ✓", "Cycle ${last.number} done ✓"), Good)
                Small(t("خد يوم أو اتنين راحة، وبعدين ابدأ الدورة الجاية وحاول تخلّصها في نص الوقت.", "Rest a day or two, then start the next cycle and aim for half the time."))
            }
        }

        if (err.isNotBlank()) Small(err, Bad)
        if (!confirmReset) GhostButton(t("مجموعة جديدة", "New set"), Modifier.fillMaxWidth()) { confirmReset = true }
        else Panel {
            Small(t("ده هيمسح المجموعة دي وكل دوراتها. متأكد؟", "This deletes this set and all its cycles. Sure?"), Bad)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostButton(t("لأ", "No"), Modifier.weight(1f)) { confirmReset = false }
                GoldButton(t("امسح", "Delete"), Modifier.weight(1f)) { Woodpecker.clear(); confirmReset = false }
            }
        }
    }
}

@Composable
private fun WoodSolver(total: Int, index: Int, cycleMs: Long, target: Long?) {
    val scope = rememberCoroutineScope()
    val p = Woodpecker.set!!.puzzles[index]
    var pos by remember(index) { mutableStateOf(Position.fromFen(p.fen)) }
    var step by remember(index) { mutableIntStateOf(0) }
    var state by remember(index) { mutableStateOf(WS.SOLVING) }
    var missed by remember(index) { mutableStateOf(false) }
    var last by remember(index) { mutableStateOf<Move?>(null) }
    var good by remember(index) { mutableIntStateOf(-1) }
    var bad by remember(index) { mutableIntStateOf(-1) }
    val solverWhite = remember(index) { Position.fromFen(p.fen).whiteToMove() }
    // time on this puzzle; the cycle clock only runs while you're here
    var startedAt by remember(index) { mutableLongStateOf(System.currentTimeMillis()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }
    DisposableEffect(index) {
        onDispose { if (state == WS.SOLVING || state == WS.WRONG) Woodpecker.addTime(System.currentTimeMillis() - startedAt) }
    }

    fun finish(solved: Boolean) {
        val spent = System.currentTimeMillis() - startedAt
        startedAt = System.currentTimeMillis()
        state = WS.DONE
        Woodpecker.record(solved, spent) // moves to the next puzzle
    }

    Panel {
        RowSpaced {
            Text(t("لغز ${index + 1} من $total", "Puzzle ${index + 1} of $total"), color = Color.White, fontWeight = FontWeight.SemiBold)
            val running = if (state == WS.SOLVING || state == WS.WRONG) now - startedAt else 0
            Text("⏱ " + Woodpecker.clock(cycleMs + running) + (target?.let { " / " + Woodpecker.clock(it) } ?: ""),
                color = if (target != null && cycleMs + running > target) Bad else Gold, fontSize = 15.sp)
        }
        Bar(index / total.toFloat())
        Small(if (solverWhite) t("الأبيض يلعب", "White to move") else t("الأسود يلعب", "Black to move"))
    }

    ChessBoard(pos, flipped = !solverWhite, enabled = state == WS.SOLVING || state == WS.SHOWN, lastMove = last, good = good, bad = bad) { m ->
        val exp = pos.parseUci(p.solution.getOrNull(step) ?: return@ChessBoard)
        val after = pos.play(m)
        if ((exp != null && m.from == exp.from && m.to == exp.to) || after.isCheckmate()) {
            val played = if (exp != null && m.from == exp.from && m.to == exp.to) exp else m
            pos = pos.play(played); last = played; step++; good = -1; bad = -1
            if (step >= p.solution.size || after.isCheckmate()) {
                finish(!missed)
            } else scope.launch {
                delay(350)
                pos.parseUci(p.solution[step])?.let { r -> pos = pos.play(r); last = r }
                step++
                if (step >= p.solution.size) finish(!missed)
            }
        } else {
            bad = m.to
            missed = true
            if (state != WS.SHOWN) state = WS.WRONG
        }
    }

    when (state) {
        WS.WRONG -> Panel {
            H2(t("مش دي ✗", "Not that ✗"), Bad)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostButton(t("شوف الحل", "Show solution"), Modifier.weight(1f)) {
                    val r = pos.parseUci(p.solution[step]); good = r?.to ?: -1; last = r; bad = -1; state = WS.SHOWN
                }
                GoldButton(t("حاول تاني", "Try again"), Modifier.weight(1f)) { bad = -1; state = WS.SOLVING }
            }
            Small(t("أي غلطة بتتحسب اللغز ده غلط في الدورة دي.", "Any wrong try counts this puzzle as missed in this cycle."))
        }
        WS.SHOWN -> Small(t("الحل متعلّم عليه بالأخضر. العبه وكمّل.", "The solution is highlighted in green. Play it to continue."), Bad)
        else -> {}
    }
}


/**
 * Training with the printed book: you solve each numbered puzzle from your copy, check the book's
 * solution, and tap ✓ or ✗. The app keeps the clock, the cycles, and the numbers you missed.
 */
@Composable
private fun BookCompanion() {
    Store.rev.intValue
    val c = Woodpecker.bookCurrent
    var part by rememberSaveable { mutableStateOf("easy") }
    var startedAt by remember(c?.next, c?.number) { mutableLongStateOf(System.currentTimeMillis()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var confirmReset by remember { mutableStateOf(false) }
    LaunchedEffect(c != null) { while (c != null) { now = System.currentTimeMillis(); delay(1000) } }
    DisposableEffect(c?.number) { onDispose { if (Woodpecker.bookCurrent != null) Woodpecker.bookTime(System.currentTimeMillis() - startedAt) } }

    Panel {
        H2(t("📖 مع الكتاب: The Woodpecker Method", "📖 With the book: The Woodpecker Method"), Gold)
        Small(t(
            "حل كل لغز من نسختك، وراجع الحل في الكتاب، ودوس ✓ أو ✗. الأبلكيشن بيحسب الوقت والدورات وأرقام الألغاز اللي غلطت فيها.",
            "Solve each puzzle from your copy, check the solution in the book, then tap ✓ or ✗. The app keeps the clock, the cycles and the numbers you missed.",
        ))

        if (c == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                Woodpecker.bookParts.forEach { (k, f, to) ->
                    FilterChip(part == k, { part = k }, { Text("${Woodpecker.partName(k)} $f–$to") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Gold, selectedLabelColor = Color.White))
                }
            }
            val (_, f, to) = Woodpecker.bookParts.first { it.first == part }
            Woodpecker.bookTarget(f, to)?.let { Small(t("الهدف: ${Woodpecker.clock(it)} (نص وقت آخر دورة على نفس الجزء)", "Target: ${Woodpecker.clock(it)} (half your last cycle on this part)"), Gold) }
            GoldButton(t("ابدأ دورة ${Woodpecker.book.size + 1}", "Start cycle ${Woodpecker.book.size + 1}"), Modifier.fillMaxWidth()) {
                Woodpecker.startBookCycle(f, to)
            }
        } else {
            val running = now - startedAt
            val target = Woodpecker.bookTarget(c.from, c.to)
            RowSpaced {
                Text(t("دورة ${c.number} • ${c.from}–${c.to}", "Cycle ${c.number} • ${c.from}–${c.to}"), color = Color.White)
                Text("⏱ " + Woodpecker.clock(c.timeMs + running) + (target?.let { " / " + Woodpecker.clock(it) } ?: ""),
                    color = if (target != null && c.timeMs + running > target) Bad else Gold)
            }
            Bar(c.done / c.total.toFloat())
            Text(t("لغز رقم ${c.next}", "Puzzle #${c.next}"), color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.Button(
                    { Woodpecker.bookAnswer(false, System.currentTimeMillis() - startedAt) }, Modifier.weight(1f),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFF5A1A1A), contentColor = Color.White),
                ) { Text(t("✗ غلطت", "✗ Missed"), fontSize = 18.sp) }
                androidx.compose.material3.Button(
                    { Woodpecker.bookAnswer(true, System.currentTimeMillis() - startedAt) }, Modifier.weight(1f),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFF1E5A2A), contentColor = Color.White),
                ) { Text(t("✓ حليته", "✓ Solved"), fontSize = 18.sp) }
            }
            RowSpaced {
                Small(t("صح ${c.done - c.missed.size} • غلط ${c.missed.size}", "Right ${c.done - c.missed.size} • missed ${c.missed.size}"))
                TextButton({ Woodpecker.bookUndo() }) { Text(t("↶ رجّع آخر واحد", "↶ Undo last"), color = Muted) }
            }
        }

        // history, and the numbers to look at again
        Woodpecker.book.filter { it.finishedDay >= 0 }.forEach { b ->
            val pct = if (b.total == 0) 0 else (b.total - b.missed.size) * 100 / b.total
            RowSpaced {
                Text(t("دورة ${b.number} • ${b.from}–${b.to}", "Cycle ${b.number} • ${b.from}–${b.to}"), color = Color(0xFFDDDDDD), fontSize = 14.sp)
                Text("${Woodpecker.clock(b.timeMs)} • $pct%", color = Muted, fontSize = 13.sp)
            }
        }
        Woodpecker.book.lastOrNull { it.finishedDay >= 0 }?.let { b ->
            if (b.missed.isNotEmpty()) Small(t("راجع دول من الدورة اللي فاتت: ", "Look again at these from your last cycle: ") + b.missed.joinToString(", "), Bad)
            if (c == null) Small(t("خد يوم أو اتنين راحة قبل الدورة الجاية.", "Rest a day or two before the next cycle."))
        }
        if (Woodpecker.book.isNotEmpty()) {
            if (!confirmReset) TextButton({ confirmReset = true }) { Text(t("امسح دورات الكتاب", "Clear book cycles"), color = Muted) }
            else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostButton(t("لأ", "No"), Modifier.weight(1f)) { confirmReset = false }
                GoldButton(t("امسح", "Delete"), Modifier.weight(1f)) { Woodpecker.clearBook(); confirmReset = false }
            }
        }
    }
}
