package com.midotheeng.gambit.ui

import com.midotheeng.gambit.t
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.midotheeng.gambit.Bad
import com.midotheeng.gambit.Course
import com.midotheeng.gambit.EngineFile
import com.midotheeng.gambit.Gold
import com.midotheeng.gambit.Good
import com.midotheeng.gambit.Mistake
import com.midotheeng.gambit.Openings
import com.midotheeng.gambit.Puzzle
import com.midotheeng.gambit.Puzzles
import com.midotheeng.gambit.Store
import com.midotheeng.gambit.chess.Engine
import com.midotheeng.gambit.chess.Eval
import com.midotheeng.gambit.chess.Move
import com.midotheeng.gambit.chess.Position
import com.midotheeng.gambit.open
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class St { LOADING, SOLVING, CHECKING, WRONG, SOLVED, FAILED, ERROR }

/** Does the user's move match the expected one (allowing any promotion piece the solution uses)? */
private fun matches(pos: Position, user: Move, expectedUci: String): Move? {
    val exp = pos.parseUci(expectedUci) ?: return null
    if (user.from == exp.from && user.to == exp.to) return exp
    return null
}

// ======================= Lichess tactics =======================

@Composable
fun TacticsScreen(modifier: Modifier, theme: String, onTheme: (String) -> Unit, openWood: () -> Unit = {}) {
    var puzzle by remember { mutableStateOf<Puzzle?>(null) }
    var pos by remember { mutableStateOf(Position.start()) }
    var step by remember { mutableIntStateOf(0) }
    var state by remember { mutableStateOf(St.LOADING) }
    var last by remember { mutableStateOf<Move?>(null) }
    var good by remember { mutableIntStateOf(-1) }
    var bad by remember { mutableIntStateOf(-1) }
    var error by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    var missed by remember { mutableStateOf(false) } // got it wrong at least once: counts as a miss, but you can keep trying
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    Store.rev.intValue

    LaunchedEffect(theme, reload) {
        state = St.LOADING; good = -1; bad = -1; last = null; missed = false
        try {
            val diff = Store.difficulty
            val p = withContext(Dispatchers.IO) { Puzzles.take(theme, diff) }
            puzzle = p; pos = p.start; step = 0; state = St.SOLVING
            // get the next ones ready while you think
            scope.launch(Dispatchers.IO) { Puzzles.prefetch(theme, diff) }
        } catch (e: Exception) {
            error = t("مش قادر أجيب لغز دلوقتي. اتأكد من النت.", "Couldn't load a puzzle. Check your connection."); state = St.ERROR
        }
    }

    val userWhite = puzzle?.start?.whiteToMove() ?: true
    val log = Store.total()

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RowSpaced {
            H1(t("تكتيك", "Tactics"))
            Text(t("النهارده ${log.tacticsSolved}/${Store.dailyTarget}", "Today ${log.tacticsSolved}/${Store.dailyTarget}"), color = Gold)
        }
        // Woodpecker Method: one fixed set in cycles
        val ws = com.midotheeng.gambit.Woodpecker.set
        GhostButton(
            if (ws == null) t("🪵 نقّار الخشب: حل نفس المجموعة في دورات", "🪵 Woodpecker: one set, solved in cycles")
            else t("🪵 نقّار الخشب • ", "🪵 Woodpecker • ") + (ws.current?.let { c -> t("دورة ${c.number}: ${c.index}/${ws.puzzles.size}", "cycle ${c.number}: ${c.index}/${ws.puzzles.size}") }
                ?: t("${ws.cycles.size} دورة", "${ws.cycles.size} cycles")),
            Modifier.fillMaxWidth(), onClick = openWood,
        )
        val lessons = Course.stages.flatMap { it.lessons }.filter { it.theme != null }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (listOf("mix" to t("متنوع", "Mixed")) + lessons.map { it.theme!! to it.title }).forEach { (th, name) ->
                FilterChip(
                    selected = th == theme, onClick = { onTheme(th) }, label = { Text(name) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Gold, selectedLabelColor = com.midotheeng.gambit.OnGold),
                )
            }
        }

        ChessBoard(pos, flipped = !userWhite, enabled = state == St.SOLVING, lastMove = last, good = good, bad = bad) { m ->
            val p = puzzle ?: return@ChessBoard
            val expected = matches(pos, m, p.solution[step])
            val after = pos.play(m)
            if (expected != null || after.isCheckmate()) {
                val played = expected ?: m
                pos = pos.play(played); last = played; step++
                bad = -1; good = -1
                if (step >= p.solution.size || after.isCheckmate()) {
                    state = St.SOLVED; good = played.to
                    if (!missed) Store.recordTactic(theme, true)
                } else scope.launch {
                    delay(450)
                    val reply = pos.parseUci(p.solution[step])
                    if (reply != null) { pos = pos.play(reply); last = reply }
                    step++
                    if (step >= p.solution.size) { state = St.SOLVED; if (!missed) Store.recordTactic(theme, true) }
                }
            } else {
                // wrong: don't give the answer away, let him try again
                bad = m.to
                if (!missed) { missed = true; Store.recordTactic(theme, false) }
                state = St.WRONG
            }
        }

        when (state) {
            St.LOADING -> Small(t("بجيب لغز…", "Loading puzzle…"))
            St.ERROR -> {
                Small(error, Bad)
                GoldButton(t("حاول تاني", "Try again"), Modifier.fillMaxWidth()) { reload++ }
            }
            St.SOLVING, St.CHECKING -> {
                H2(if (userWhite) t("دور الأبيض: لاقي أحسن نقلة", "White to move: find the best move") else t("دور الأسود: لاقي أحسن نقلة", "Black to move: find the best move"))
                puzzle?.let { Small(t("تقييم اللغز ${it.rating}", "Puzzle rating ${it.rating}")) }
            }
            St.WRONG -> {
                H2(t("مش دي ✗ فكّر تاني", "Not that ✗ think again"), Bad)
                Small(t("اسأل نفسك: فيه كش؟ أكل؟ تهديد؟ إيه القطعة اللي مش محمية؟", "Ask yourself: any checks? captures? threats? Which piece is undefended?"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton(t("شوف الحل", "Show solution"), Modifier.weight(1f)) {
                        val right = puzzle?.let { pz -> pos.parseUci(pz.solution[step]) }
                        good = right?.to ?: -1; last = right; bad = -1
                        state = St.FAILED
                    }
                    GoldButton(t("حاول تاني", "Try again"), Modifier.weight(1f)) { bad = -1; state = St.SOLVING }
                }
            }
            St.SOLVED -> {
                if (missed) {
                    H2(t("حلّيته ✓ بعد محاولة", "Solved ✓ after a retry"), Good)
                    Small(t("مش هيتحسب في عدّاد اليوم، بس كده فهمت الفكرة.", "It doesn't count toward today's total, but now you've got the idea."))
                } else H2(t("صح ✓", "Correct ✓"), Good)
                GoldButton(t("اللي بعده", "Next"), Modifier.fillMaxWidth()) { reload++ }
            }
            St.FAILED -> {
                H2(t("الحل متعلّم عليه بالأخضر", "The solution is highlighted in green"), Bad)
                Small(t("بص كويس ليه هي صح: إيه اللي بتهاجمه؟ وبعدين العبها انت وكمّل اللغز.", "Look at why it works: what does it attack? Then play it yourself and finish the puzzle."))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton(t("هلعبها", "I'll play it"), Modifier.weight(1f)) { state = St.SOLVING }
                    GoldButton(t("اللي بعده", "Next"), Modifier.weight(1f)) { reload++ }
                }
            }
        }
    }
}

// ======================= Your own mistakes =======================

@Composable
fun ReviewScreen(modifier: Modifier, openGame: (String, Int) -> Unit) {
    val ctx = LocalContext.current
    val queue = remember { Store.dueMistakes().toMutableList() }
    var idx by remember { mutableIntStateOf(0) }
    val m: Mistake? = queue.getOrNull(idx)
    var state by remember(idx) { mutableStateOf(St.SOLVING) }
    var pos by remember(idx) { mutableStateOf(m?.let { Position.fromFen(it.fen) }) }
    var last by remember(idx) { mutableStateOf<Move?>(null) }
    var good by remember(idx) { mutableIntStateOf(-1) }
    var bad by remember(idx) { mutableIntStateOf(-1) }
    var verdict by remember(idx) { mutableStateOf("") }
    var missed by remember(idx) { mutableStateOf(false) } // a wrong try counts the card as wrong, but you can keep trying
    val scope = rememberCoroutineScope()
    val engineHolder = remember { arrayOfNulls<Engine>(1) }
    DisposableEffect(Unit) { onDispose { engineHolder[0]?.close() } }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RowSpaced {
            H1(t("أخطائي", "My mistakes"))
            if (queue.isNotEmpty()) Text("${(idx + 1).coerceAtMost(queue.size)}/${queue.size}", color = Gold)
        }
        if (m == null || pos == null) {
            Panel {
                H2(if (queue.isEmpty()) t("مفيش مراجعات النهارده", "No reviews today") else t("خلصت كل مراجعات النهارده ✓", "All of today's reviews done ✓"), Good)
                Small(t("عندك ${Store.mistakes.size} غلطة متسجلة من ماتشاتك، و${Store.mistakes.count { it.box >= 3 }} منهم اتثبتوا خلاص.", "You have ${Store.mistakes.size} mistakes saved from your games; ${Store.mistakes.count { it.box >= 3 }} of them have stuck."))
                Small(t("العب ماتش وزامن من صفحة اليوم عشان يطلعلك غلطات جديدة.", "Play a game and sync from Today to get new mistakes."))
            }
            return@Column
        }
        val p = pos!!
        Panel {
            H2(t("نقلة ${m.moveNo} ضد ${m.opponent} • ${m.site}", "Move ${m.moveNo} vs ${m.opponent} • ${m.site}"))
            Text(
                if (m.userWhite) t("⚪ كنت بتلعب بالأبيض، ودورك تلعب", "⚪ You had White, and it's your move")
                else t("⚫ كنت بتلعب بالأسود، ودورك تلعب", "⚫ You had Black, and it's your move"),
                color = com.midotheeng.gambit.Txt, fontSize = 15.sp,
            )
            if (m.kind == "book") Small(t("هنا خرجت من الريبرتوار بتاعك ولعبت ${m.playedSan}. إيه نقلة منهجك؟", "Here you left your repertoire and played ${m.playedSan}. What's your repertoire move?"))
            else Small(t("في الماتش لعبت ${m.playedSan} وده خسّرك (${pawns(m.cpBefore)} ← ${pawns(m.cpAfter)}). لاقي أحسن نقلة.", "In the game you played ${m.playedSan} and it cost you (${pawns(m.cpBefore)} → ${pawns(m.cpAfter)}). Find the best move."))
        }
        ChessBoard(p, flipped = !m.userWhite, enabled = state == St.SOLVING, lastMove = last, good = good, bad = bad) { mv ->
            val best = p.parseUci(m.bestUci)
            if (best != null && mv.from == best.from && mv.to == best.to) {
                pos = p.play(best); last = best; good = best.to
                verdict = t("صح ✓ دي النقلة الأحسن: ${m.bestSan}", "Correct ✓ the best move: ${m.bestSan}")
                state = St.SOLVED
                Store.review(m, !missed)
                return@ChessBoard
            }
            if (m.kind == "book") {
                val ok = mv.uci() in Openings.bookFor(m.fen, m.userWhite) ||
                    Openings.bookFor(m.fen, m.userWhite).any { it.take(4) == mv.uci().take(4) }
                if (ok) {
                    pos = p.play(mv); last = mv; good = mv.to; bad = -1
                    verdict = t("صح ✓ دي نقلة منهجك", "Correct ✓ that's your repertoire move"); state = St.SOLVED
                    Store.review(m, !missed)
                } else {
                    bad = mv.to; missed = true; state = St.WRONG
                }
                return@ChessBoard
            }
            if (p.play(mv).isCheckmate()) {
                pos = p.play(mv); last = mv; good = mv.to
                verdict = t("مات ✓", "Mate ✓"); state = St.SOLVED; Store.review(m, !missed)
                return@ChessBoard
            }
            // Not the engine's move: check whether it is just as good.
            state = St.CHECKING
            last = mv
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        val bin = EngineFile.get(ctx) ?: return@runCatching false
                        val e = engineHolder[0] ?: Engine(bin, 400).also { engineHolder[0] = it }
                        val after = p.play(mv)
                        val userCp = -e.eval(after.toFen(), 500).cp()
                        Eval.winChance(m.cpBefore) - Eval.winChance(userCp) < 0.08
                    }.getOrDefault(false)
                }
                if (ok) {
                    pos = p.play(mv); good = mv.to; bad = -1
                    verdict = t("نقلة كويسة برضه ✓ المحرك كان مفضّل ${m.bestSan}", "Also a good move ✓ the engine preferred ${m.bestSan}")
                    state = St.SOLVED; Store.review(m, !missed)
                } else {
                    bad = mv.to; last = null; missed = true; state = St.WRONG
                }
            }
        }
        when (state) {
            St.CHECKING -> Small(t("بشوف نقلتك مع المحرك…", "Checking your move with the engine…"), Gold)
            St.WRONG -> {
                H2(t("مش دي ✗ فكّر تاني", "Not that ✗ think again"), Bad)
                Small(t("إيه اللي ${m.playedSan} كانت سايباه؟ فيه كش؟ أكل؟ تهديد؟", "What did ${m.playedSan} leave behind? Any checks? captures? threats?"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton(t("شوف الحل", "Show solution"), Modifier.weight(1f)) {
                        val best = p.parseUci(m.bestUci)
                        good = best?.to ?: -1; last = best; bad = -1
                        verdict = if (m.kind == "book") t("نقلة منهجك: ${m.bestSan}", "Your repertoire move: ${m.bestSan}")
                        else t("الأحسن كان ${m.bestSan}", "The best was ${m.bestSan}")
                        state = St.FAILED; Store.review(m, false)
                    }
                    GoldButton(t("حاول تاني", "Try again"), Modifier.weight(1f)) { bad = -1; state = St.SOLVING }
                }
            }
            St.SOLVED, St.FAILED -> {
                H2(verdict, if (state == St.SOLVED) Good else Bad)
                if (state == St.SOLVED && missed) Small(t("حلّيتها بعد محاولة، فهترجعلك بكرة عشان تتثبت.", "Solved after a retry, so it comes back tomorrow to make it stick."))
                if (state == St.FAILED) Small(t("الغلطة دي هترجعلك بكرة. حاول تفهم الفكرة: إيه اللي ${m.bestSan} بتعمله ومكانش في ${m.playedSan}؟", "This one comes back tomorrow. Understand the idea: what does ${m.bestSan} do that ${m.playedSan} didn't?"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val gid = m.id.substringBeforeLast(':')
                    val inApp = synchronized(Store) { Store.games.any { it.id == gid && it.moves.isNotBlank() } }
                    GhostButton(if (inApp) t("حلّل الماتش", "Review game") else t("افتح الماتش", "Open game"), Modifier.weight(1f)) {
                        val ply = m.id.substringAfterLast(':').toIntOrNull()
                        if (inApp) openGame(gid, (ply ?: 0) + 1) else ctx.open(m.gameUrl)
                    }
                    GoldButton(t("التالي", "Next"), Modifier.weight(1f)) { idx++ }
                }
            }
            else -> Small(
                when {
                    m.kind == "book" -> t("الافتتاحية من منهجك. راجع الخط بتاعها في تاب المنهج لو نسيته.", "This opening is in your repertoire. Revisit its line in the Course tab if you've forgotten it.")
                    m.blunder -> t("دي كانت غلطة كبيرة (Blunder)", "This was a blunder")
                    else -> t("دي كانت غلطة (Mistake)", "This was a mistake")
                }
            )
        }
    }
}
