package com.midotheeng.gambit.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.midotheeng.gambit.R
import com.midotheeng.gambit.chess.Move
import com.midotheeng.gambit.chess.Position

private val Light = Color(0xFFF0D9B5)
private val Dark = Color(0xFFB58863)
private val LastMove = Color(0x99CDD26A)
private val Selected = Color(0xCC829769)
private val GoodSq = Color(0xAA4CAF50)
private val BadSq = Color(0xAAE53935)

fun pieceRes(p: Int): Int = when (p) {
    1 -> R.drawable.piece_wp; 2 -> R.drawable.piece_wn; 3 -> R.drawable.piece_wb
    4 -> R.drawable.piece_wr; 5 -> R.drawable.piece_wq; 6 -> R.drawable.piece_wk
    -1 -> R.drawable.piece_bp; -2 -> R.drawable.piece_bn; -3 -> R.drawable.piece_bb
    -4 -> R.drawable.piece_br; -5 -> R.drawable.piece_bq; else -> R.drawable.piece_bk
}

/**
 * Tap-to-move board. Promotions default to a queen; the trainers accept the
 * right promotion piece when from/to match the solution.
 */
@Composable
fun ChessBoard(
    pos: Position,
    flipped: Boolean,
    enabled: Boolean,
    lastMove: Move? = null,
    good: Int = -1,
    bad: Int = -1,
    onMove: (Move) -> Unit,
) {
    var selected by remember(pos) { mutableIntStateOf(-1) }
    val legal = remember(pos) { pos.legalMoves() }
    val targets = if (selected >= 0) legal.filter { it.from == selected }.map { it.to }.toSet() else emptySet()

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .pointerInput(pos, enabled, selected, flipped) {
                    detectTapGestures { o ->
                        if (!enabled) return@detectTapGestures
                        val cell = size.width / 8f
                        var f = (o.x / cell).toInt().coerceIn(0, 7)
                        var r = 7 - (o.y / cell).toInt().coerceIn(0, 7)
                        if (flipped) { f = 7 - f; r = 7 - r }
                        val s = r * 8 + f
                        val p = pos.pieceAt(s)
                        if (selected >= 0 && s in targets) {
                            val cands = legal.filter { it.from == selected && it.to == s }
                            val m = cands.firstOrNull { it.promo == 0 || it.promo == Position.Q } ?: cands.first()
                            selected = -1
                            onMove(m)
                        } else if (p != 0 && Integer.signum(p) == pos.side) {
                            selected = if (selected == s) -1 else s
                        } else selected = -1
                    }
                }
        ) {
            val cell = maxWidth / 8
            for (s in 0 until 64) {
                val f = s and 7
                val r = s shr 3
                val col = if (flipped) 7 - f else f
                val row = if (flipped) r else 7 - r
                val base = if ((f + r) % 2 == 1) Light else Dark
                val tint = when {
                    s == good -> GoodSq
                    s == bad -> BadSq
                    s == selected -> Selected
                    lastMove != null && (s == lastMove.from || s == lastMove.to) -> LastMove
                    else -> Color.Transparent
                }
                Box(
                    Modifier
                        .offset(cell * col, cell * row)
                        .size(cell)
                        .background(base)
                        .background(tint),
                    contentAlignment = Alignment.Center,
                ) {
                    val p = pos.pieceAt(s)
                    if (p != 0) Image(painterResource(pieceRes(p)), null, Modifier.fillMaxSize().padding(1.dp))
                    if (s in targets) {
                        Box(
                            Modifier
                                .size(cell * (if (p != 0) 0.9f else 0.3f))
                                .clip(CircleShape)
                                .background(Color(if (p != 0) 0x33000000 else 0x55000000))
                        )
                    }
                    // coordinates on the edge squares
                    if (col == 0) Text(
                        "${r + 1}", fontSize = 9.sp, color = if (base == Light) Dark else Light,
                        modifier = Modifier.align(Alignment.TopStart).padding(start = 2.dp),
                    )
                    if (row == 7) Text(
                        "${'a' + f}", fontSize = 9.sp, color = if (base == Light) Dark else Light,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 2.dp),
                    )
                }
            }
        }
    }
}
