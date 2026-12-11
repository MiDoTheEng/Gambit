package com.midotheeng.gambit.ui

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

private enum class St { LOADING, SOLVING, CHECKING, SOLVED, FAILED, ERROR }

/** Does the user's move match the expected one (allowing any promotion piece the solution uses)? */
private fun matches(pos: Position, user: Move, expectedUci: String): Move? {
    val exp = pos.parseUci(expectedUci) ?: return null
    if (user.from == exp.from && user.to == exp.to) return exp
    return null
}

// ======================= Lichess tactics =======================

@Composable
fun TacticsScreen(modifier: Modifier, theme: String, onTheme: (String) -> Unit) {
    var puzzle by remember { mutableStateOf<Puzzle?>(null) }
    var pos by remember { mutableStateOf(Position.start()) }
    var step by remember { mutableIntStateOf(0) }
    var state by remember { mutableStateOf(St.LOADING) }
    var last by remember { mutableStateOf<Move?>(null) }
    var good by remember { mutableIntStateOf(-1) }
    var bad by remember { mutableIntStateOf(-1) }
    var error by remember { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    Store.rev.intValue

    LaunchedEffect(theme, reload) {
        state = St.LOADING; good = -1; bad = -1; last = null
        try {
            val p = withContext(Dispatchers.IO) { Puzzles.next(theme, Store.difficulty) }
            puzzle = p; pos = p.start; step = 0; state = St.SOLVING
        } catch (e: Exception) {
            error = "مش قادر أجيب لغز دلوقتي. اتأكد من النت."; state = St.ERROR
        }
    }

    val userWhite = puzzle?.start?.whiteToMove() ?: true
    val log = Store.day()

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RowSpaced {
            H1("تكتيك")
            Text("النهارده ${log.tacticsSolved}/${Store.dailyTarget}", color = Gold)
        }
        val lessons = Course.stages.flatMap { it.lessons }.filter { it.theme != null }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (listOf("mix" to "متنوع") + lessons.map { it.theme!! to it.title }).forEach { (t, name) ->
                FilterChip(
                    selected = t == theme, onClick = { onTheme(t) }, label = { Text(name) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Gold, selectedLabelColor = Color.Black),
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
                if (step >= p.solution.size || after.isCheckmate()) {
                    state = St.SOLVED; good = played.to
                    Store.recordTactic(theme, true)
                } else scope.launch {
                    delay(450)
                    val reply = pos.parseUci(p.solution[step])
                    if (reply != null) { pos = pos.play(reply); last = reply }
                    step++
                    if (step >= p.solution.size) { state = St.SOLVED; Store.recordTactic(theme, true) }
                }
            } else {
                bad = m.to
                val right = pos.parseUci(p.solution[step])
                good = right?.to ?: -1
                last = right
                state = St.FAILED
                Store.recordTactic(theme, false)
            }
        }

        when (state) {
            St.LOADING -> Small("بجيب لغز…")
            St.ERROR -> {
                Small(error, Bad)
                GoldButton("حاول تاني", Modifier.fillMaxWidth()) { reload++ }
            }
            St.SOLVING, St.CHECKING -> {
                H2(if (userWhite) "دور الأبيض: لاقي أحسن نقلة" else "دور الأسود: لاقي أحسن نقلة")
                puzzle?.let { Small("تقييم اللغز ${it.rating}") }
            }
            St.SOLVED -> {
                H2("صح ✓", Good)
                GoldButton("اللي بعده", Modifier.fillMaxWidth()) { reload++ }
            }
            St.FAILED -> {
                H2("مش دي ✗", Bad)
                Small("المربع الأخضر هو النقلة الصح. بص كويس ليه هي صح قبل ما تكمّل: إيه اللي بتهاجمه؟")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton("على Lichess", Modifier.weight(1f)) { puzzle?.let { ctx.open("https://lichess.org/training/${it.id}") } }
                    GoldButton("اللي بعده", Modifier.weight(1f)) { reload++ }
                }
            }
        }
    }
}

// ======================= Your own mistakes =======================

@Composable
fun ReviewScreen(modifier: Modifier) {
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
    val scope = rememberCoroutineScope()
    val engineHolder = remember { arrayOfNulls<Engine>(1) }
    DisposableEffect(Unit) { onDispose { engineHolder[0]?.close() } }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RowSpaced {
            H1("أخطائي")
            if (queue.isNotEmpty()) Text("${(idx + 1).coerceAtMost(queue.size)}/${queue.size}", color = Gold)
        }
        if (m == null || pos == null) {
            Panel {
                H2(if (queue.isEmpty()) "مفيش مراجعات النهارده" else "خلصت كل مراجعات النهارده ✓", Good)
                Small("عندك ${Store.mistakes.size} غلطة متسجلة من ماتشاتك، و${Store.mistakes.count { it.box >= 3 }} منهم اتثبتوا خلاص.")
                Small("العب ماتش وزامن من صفحة اليوم عشان يطلعلك غلطات جديدة.")
            }
            return@Column
        }
        val p = pos!!
        Panel {
            H2("نقلة ${m.moveNo} ضد ${m.opponent} • ${m.site}")
            if (m.kind == "book") Small("هنا خرجت من الريبرتوار بتاعك ولعبت ${m.playedSan}. إيه نقلة منهجك؟")
            else Small("في الماتش لعبت ${m.playedSan} وده خسّرك (${pawns(m.cpBefore)} ← ${pawns(m.cpAfter)}). لاقي أحسن نقلة.")
        }
        ChessBoard(p, flipped = !m.userWhite, enabled = state == St.SOLVING, lastMove = last, good = good, bad = bad) { mv ->
            val best = p.parseUci(m.bestUci)
            if (best != null && mv.from == best.from && mv.to == best.to) {
                pos = p.play(best); last = best; good = best.to
                verdict = "صح ✓ دي النقلة الأحسن: ${m.bestSan}"
                state = St.SOLVED
                Store.review(m, true)
                return@ChessBoard
            }
            if (m.kind == "book") {
                val ok = mv.uci() in Openings.bookFor(m.fen, m.userWhite) ||
                    Openings.bookFor(m.fen, m.userWhite).any { it.take(4) == mv.uci().take(4) }
                if (ok) {
                    pos = p.play(mv); last = mv; good = mv.to
                    verdict = "صح ✓ دي نقلة منهجك"; state = St.SOLVED
                } else {
                    bad = mv.to; good = best?.to ?: -1; last = best
                    verdict = "مش دي ✗ نقلة منهجك ${m.bestSan}"; state = St.FAILED
                }
                Store.review(m, ok)
                return@ChessBoard
            }
            if (p.play(mv).isCheckmate()) {
                pos = p.play(mv); last = mv; good = mv.to
                verdict = "مات ✓"; state = St.SOLVED; Store.review(m, true)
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
                    pos = p.play(mv); good = mv.to
                    verdict = "نقلة كويسة برضه ✓ المحرك كان مفضّل ${m.bestSan}"
                    state = St.SOLVED; Store.review(m, true)
                } else {
                    bad = mv.to; good = best?.to ?: -1; last = best
                    verdict = "مش دي ✗ الأحسن كان ${m.bestSan}"
                    state = St.FAILED; Store.review(m, false)
                }
            }
        }
        when (state) {
            St.CHECKING -> Small("بشوف نقلتك مع المحرك…", Gold)
            St.SOLVED, St.FAILED -> {
                H2(verdict, if (state == St.SOLVED) Good else Bad)
                if (state == St.FAILED) Small("الغلطة دي هترجعلك بكرة. حاول تفهم الفكرة: إيه اللي ${m.bestSan} بتعمله ومكانش في ${m.playedSan}؟")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton("افتح الماتش", Modifier.weight(1f)) { ctx.open(m.gameUrl) }
                    GoldButton("التالي", Modifier.weight(1f)) { idx++ }
                }
            }
            else -> Small(
                when {
                    m.kind == "book" -> "الافتتاحية من منهجك. راجع الخط بتاعها في تاب المنهج لو نسيته."
                    m.blunder -> "دي كانت غلطة كبيرة (Blunder)"
                    else -> "دي كانت غلطة (Mistake)"
                }
            )
        }
    }
}
