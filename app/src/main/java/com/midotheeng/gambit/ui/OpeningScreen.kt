package com.midotheeng.gambit.ui

import com.midotheeng.gambit.t
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.midotheeng.gambit.Bad
import com.midotheeng.gambit.Gold
import com.midotheeng.gambit.Good
import com.midotheeng.gambit.Muted
import com.midotheeng.gambit.Openings
import com.midotheeng.gambit.chess.Move
import com.midotheeng.gambit.chess.Position
import kotlinx.coroutines.delay

/**
 * Teacher mode for one repertoire line.
 * LEARN: every move is shown with its idea; your own moves are highlighted and you play them.
 * DRILL: play the whole line from memory; one slip and it comes back tomorrow.
 */
@Composable
fun OpeningScreen(modifier: Modifier, lineId: String, startDrill: Boolean, onBack: () -> Unit) {
    val line = Openings.line(lineId) ?: run { onBack(); return }
    var drill by remember(lineId) { mutableStateOf(startDrill) }
    var round by remember { mutableIntStateOf(0) }
    var ply by remember(lineId, drill, round) { mutableIntStateOf(0) }
    var pos by remember(lineId, drill, round) { mutableStateOf(Position.start()) }
    var last by remember(lineId, drill, round) { mutableStateOf<Move?>(null) }
    var bad by remember(lineId, drill, round) { mutableIntStateOf(-1) }
    var errors by remember(lineId, drill, round) { mutableIntStateOf(0) }
    var showAnswer by remember(lineId, drill, round) { mutableStateOf(false) }
    var finished by remember(lineId, drill, round) { mutableStateOf(false) }

    val done = ply >= line.moves.size
    val userTurn = !done && pos.whiteToMove() == line.userWhite
    val next = line.moves.getOrNull(ply)
    val nextMove = next?.let { pos.parseUci(it.uci) }

    fun advance() {
        val m = nextMove ?: return
        pos = pos.play(m); last = m; ply++; bad = -1; showAnswer = false
    }

    // opponent moves play themselves (in learn mode after a short pause so you can read)
    LaunchedEffect(ply, drill, round, lineId) {
        if (!done && !userTurn) {
            delay(if (drill) 400 else 700)
            advance()
        }
        if (ply >= line.moves.size && !finished) {
            finished = true
            if (drill) Openings.drilled(lineId, errors == 0) else Openings.markLearned(lineId)
        }
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RowSpaced {
            Column(Modifier.weight(1f)) {
                H2(line.name, Gold)
                Small(if (drill) t("تسميع: العب الخط من الذاكرة", "Drill: play the line from memory") else t("تعلّم: اقرا فكرة كل نقلة والعب نقلاتك", "Learn: read the idea of each move and play yours"))
            }
            TextButton(onBack) { Text(t("رجوع", "Back"), color = Muted) }
        }

        val hint = userTurn && (!drill || showAnswer)
        ChessBoard(
            pos, flipped = !line.userWhite, enabled = userTurn, lastMove = last,
            good = if (hint) nextMove?.to ?: -1 else -1, bad = bad,
        ) { mv ->
            val exp = nextMove ?: return@ChessBoard
            if (mv.from == exp.from && mv.to == exp.to) advance()
            else {
                bad = mv.to
                if (drill && !showAnswer) { errors++; showAnswer = true }
            }
        }

        // what just happened
        val prevNote = line.moves.getOrNull(ply - 1)
        Panel {
            if (prevNote == null) Body(line.why)
            else {
                val n = (ply - 1) / 2 + 1
                val dots = if ((ply - 1) % 2 == 0) "." else "..."
                Text("$n$dots ${prevNote.san}", color = Gold, fontSize = 18.sp)
                if (!drill && prevNote.note.isNotBlank()) Body(prevNote.note)
            }
        }

        when {
            done -> Panel {
                if (drill) {
                    if (errors == 0) H2(t("ممتاز ✓ الخط ده هيرجعلك بعد فترة أطول", "Perfect ✓ this line comes back after a longer gap"), Good)
                    else H2(t("غلطت في $errors نقلة. الخط هيرجعلك بكرة.", "$errors wrong move(s). This line comes back tomorrow."), Bad)
                } else {
                    H2(t("خلصت الخط ✓", "Line done ✓"), Good)
                    Small(t("دلوقتي سمّعه من الذاكرة. ده اللي بيثبّته.", "Now play it from memory. That's what makes it stick."))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton(if (drill) t("عيده", "Again") else t("اتفرج تاني", "Watch again"), Modifier.weight(1f)) { round++ }
                    GoldButton(t("سمّعه", "Drill it"), Modifier.weight(1f)) { drill = true; round++ }
                }
            }
            userTurn -> {
                if (!drill) {
                    Small(t("دورك: العب النقلة اللي متعلّم عليها بالأخضر (${next?.san}).", "Your move: play the highlighted green move (${next?.san})."), Gold)
                    next?.note?.takeIf { it.isNotBlank() }?.let { Small(t("ليه؟ $it", "Why? $it")) }
                }
                else if (showAnswer) Small(t("النقلة الصح متعلّم عليها بالأخضر. العبها وكمّل.", "The right move is highlighted in green. Play it and continue."), Bad)
                else Small(t("دورك. إيه نقلة منهجك هنا؟", "Your move. What's your repertoire move here?"))
            }
            else -> Small(t("الخصم بيلعب…", "Opponent is moving…"))
        }

        if (!done) Small(t("نقلة ${ply / 2 + 1} من ${(line.moves.size + 1) / 2}", "Move ${ply / 2 + 1} of ${(line.moves.size + 1) / 2}"))
    }
}
