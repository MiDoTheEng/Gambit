package com.midotheeng.gambit.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.midotheeng.gambit.Bad
import com.midotheeng.gambit.EngineFile
import com.midotheeng.gambit.Gold
import com.midotheeng.gambit.Good
import com.midotheeng.gambit.Muted
import com.midotheeng.gambit.Scan
import com.midotheeng.gambit.Store
import com.midotheeng.gambit.chess.Engine
import com.midotheeng.gambit.chess.Eval
import com.midotheeng.gambit.chess.Move
import com.midotheeng.gambit.chess.Position
import com.midotheeng.gambit.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class SS { HOME, READING, EDIT, SOLVE }

/** Photo → position → puzzle. */
@Composable
fun ScanScreen(modifier: Modifier, onBack: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    Store.rev.intValue
    val scope = rememberCoroutineScope()
    var stage by remember { mutableStateOf(SS.HOME) }
    var photo by remember { mutableStateOf<Bitmap?>(null) }
    val board = remember { mutableStateListOf<Int>().apply { repeat(64) { add(0) } } }
    var whiteToMove by remember { mutableStateOf(true) }
    var sideKnown by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    var solveFen by remember { mutableStateOf("") }
    var key by remember { mutableStateOf(Store.geminiKey) }

    fun readPhoto(uri: Uri) {
        stage = SS.READING; err = ""
        scope.launch {
            runCatching {
                val bmp = withContext(Dispatchers.IO) { Scan.loadImage(ctx, uri) }
                photo = bmp
                val r = withContext(Dispatchers.IO) { Scan.read(bmp) }
                for (i in 0 until 64) board[i] = r.board[i]
                sideKnown = r.whiteToMove != null
                whiteToMove = r.whiteToMove ?: true
                stage = SS.EDIT
            }.onFailure { err = it.message ?: ""; stage = if (photo != null) SS.EDIT else SS.HOME }
        }
    }

    val shotFile = remember { File(ctx.cacheDir, "scan.jpg") }
    val shotUri = remember { FileProvider.getUriForFile(ctx, ctx.packageName + ".files", shotFile) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) readPhoto(shotUri) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) readPhoto(uri) }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).widthIn(max = 760.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RowSpaced {
            H1(t("📷 صوّر وضع", "📷 Scan a position"))
            if (stage != SS.HOME || onBack != null) TextButton({ if (stage == SS.HOME) onBack?.invoke() else stage = SS.HOME }) { Text(t("رجوع", "Back"), color = Muted) }
        }

        when (stage) {
            SS.HOME -> {
                Panel {
                    Body(t(
                        "صوّر أي وضع: رسمة من كتاب أو رقعة حقيقية. الأبلكيشن هيقرا القطع، وانت تصلّح أي غلطة، وبعدين تحله كلغز والمحرك بيراجع نقلاتك.",
                        "Photograph any position, a book diagram or a real board. The app reads the pieces, you fix any mistakes, then solve it as a puzzle while the engine checks your moves.",
                    ))
                    Small(t("صوّر الرقعة من فوق ومستقيمة، وخليها مالية الصورة.", "Shoot the board straight from above and fill the frame with it."))
                    if (Store.geminiKey.isBlank()) {
                        Small(t("قراءة الصورة محتاجة مفتاح Gemini بتاعك (نفس اللي في أبلكيشناتك التانية). طلب واحد لكل صورة.", "Reading photos needs your Gemini API key (the same as in your other apps). One request per photo."), Gold)
                        OutlinedTextField(key, { key = it.trim() }, label = { Text(t("مفتاح Gemini", "Gemini key")) }, singleLine = true,
                            visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                        GoldButton(t("احفظ المفتاح", "Save key"), Modifier.fillMaxWidth()) { Store.geminiKey = key }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GoldButton(t("📷 صوّر", "📷 Camera"), Modifier.weight(1f)) { camera.launch(shotUri) }
                            GhostButton(t("🖼 من الصور", "🖼 Gallery"), Modifier.weight(1f)) { gallery.launch("image/*") }
                        }
                        GhostButton(t("أو ابدأ من رقعة فاضية", "Or set it up by hand"), Modifier.fillMaxWidth()) {
                            for (i in 0 until 64) board[i] = 0
                            board[4] = 6; board[60] = -6
                            photo = null; sideKnown = false; stage = SS.EDIT
                        }
                    }
                    if (err.isNotBlank()) Small(err, Bad)
                }
                if (Scan.saved.isNotEmpty()) Panel {
                    H2(t("أوضاعك المتصوّرة", "Your scanned positions"))
                    Scan.saved.take(30).forEach { p ->
                        RowSpaced {
                            Text((if (p.solved) "✓ " else "• ") + p.fen.substringBefore(' ').take(26) + "…",
                                color = if (p.solved) Good else Color(0xFFDDDDDD), fontSize = 13.sp,
                                modifier = Modifier.weight(1f).clickable { solveFen = p.fen; stage = SS.SOLVE })
                            TextButton({ Scan.remove(p) }) { Text("✕", color = Muted) }
                        }
                    }
                }
            }

            SS.READING -> Panel {
                photo?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxWidth().height(220.dp)) }
                Small(t("بقرا الوضع من الصورة…", "Reading the position from the photo…"), Gold)
                Bar(0.5f)
            }

            SS.EDIT -> {
                if (err.isNotBlank()) Small(err, Bad)
                Panel {
                    H2(t("اتأكد إن الوضع مظبوط", "Check the position"))
                    Small(t("اختار قطعة من تحت ودوس على المربع عشان تحطها. دوس على نفس القطعة تاني تشيلها.", "Pick a piece below and tap a square to place it. Tap the same piece again to remove it."))
                }
                photo?.let {
                    Image(it.asImageBitmap(), null, Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(10.dp)))
                }
                var tool by remember { mutableIntStateOf(1) }
                EditorBoard(board) { sq -> board[sq] = if (board[sq] == tool) 0 else tool }
                // palette
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(listOf(6, 5, 4, 3, 2, 1), listOf(-6, -5, -4, -3, -2, -1)).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                row.forEach { p ->
                                    Box(
                                        Modifier.size(46.dp).clip(RoundedCornerShape(8.dp))
                                            .background(if (tool == p) Gold else Color(0xFF222222))
                                            .clickable { tool = p },
                                        contentAlignment = Alignment.Center,
                                    ) { Image(painterResource(pieceRes(p)), null, Modifier.size(38.dp)) }
                                }
                                if (row.first() > 0) Box(
                                    Modifier.size(46.dp).clip(RoundedCornerShape(8.dp)).background(if (tool == 0) Gold else Color(0xFF222222)).clickable { tool = 0 },
                                    contentAlignment = Alignment.Center,
                                ) { Text("⌫", color = Color.White, fontSize = 20.sp) }
                            }
                        }
                    }
                }
                Panel {
                    Small(if (sideKnown) t("الدور (من الصورة):", "To move (read from the photo):") else t("مين عليه الدور؟", "Who is to move?"), if (sideKnown) Muted else Gold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(whiteToMove, { whiteToMove = true }, { Text(t("⚪ الأبيض", "⚪ White")) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Gold, selectedLabelColor = Color.White))
                        FilterChip(!whiteToMove, { whiteToMove = false }, { Text(t("⚫ الأسود", "⚫ Black")) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Gold, selectedLabelColor = Color.White))
                    }
                }
                val b = board.toIntArray()
                val problem = Scan.problem(b, whiteToMove)
                if (problem != null) Small(problem, Bad)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton(t("صوّر تاني", "Scan again"), Modifier.weight(1f)) { stage = SS.HOME; err = "" }
                    GoldButton(t("حلّه كلغز", "Solve it"), Modifier.weight(1f), enabled = problem == null) {
                        solveFen = Scan.fen(b, whiteToMove)
                        Scan.keep(solveFen)
                        stage = SS.SOLVE
                    }
                }
            }

            SS.SOLVE -> ScanSolver(solveFen) { stage = SS.HOME }
        }
    }
}

/** A plain board where any square can be tapped (for setting up a position). */
@Composable
private fun EditorBoard(board: List<Int>, onTap: (Int) -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().aspectRatio(1f).border(1.dp, Color(0xFF333333))
                .pointerInput(Unit) {
                    detectTapGestures { o ->
                        val cell = size.width / 8f
                        val f = (o.x / cell).toInt().coerceIn(0, 7)
                        val r = 7 - (o.y / cell).toInt().coerceIn(0, 7)
                        onTap(r * 8 + f)
                    }
                }
        ) {
            val cell = maxWidth / 8
            for (s in 0 until 64) {
                val f = s and 7; val r = s shr 3
                Box(
                    Modifier.offset(cell * f, cell * (7 - r)).size(cell)
                        .background(if ((f + r) % 2 == 1) Color(0xFFF0D9B5) else Color(0xFFB58863)),
                    contentAlignment = Alignment.Center,
                ) {
                    val p = board[s]
                    if (p != 0) Image(painterResource(pieceRes(p)), null, Modifier.fillMaxSize().padding(1.dp))
                }
            }
        }
    }
}

private enum class PS { THINKING, YOUR_MOVE, CHECKING, WRONG, SHOWN, SOLVED }

/**
 * The scanned position as a puzzle. Stockfish finds the best move; any move that keeps the same result
 * counts as right. It answers for the other side and stops after three of your moves or when it's decided.
 */
@Composable
private fun ScanSolver(fen: String, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val start = remember(fen) { Position.fromFen(fen) }
    val solverWhite = start.whiteToMove()
    var pos by remember(fen) { mutableStateOf(start) }
    var state by remember(fen) { mutableStateOf(PS.THINKING) }
    var best by remember(fen) { mutableStateOf<Eval?>(null) }
    var last by remember(fen) { mutableStateOf<Move?>(null) }
    var good by remember(fen) { mutableIntStateOf(-1) }
    var bad by remember(fen) { mutableIntStateOf(-1) }
    var done by remember(fen) { mutableIntStateOf(0) }
    var missed by remember(fen) { mutableStateOf(false) }
    var err by remember(fen) { mutableStateOf("") }
    val holder = remember { arrayOfNulls<Engine>(1) }
    DisposableEffect(Unit) { onDispose { holder[0]?.close() } }

    suspend fun engine(): Engine = withContext(Dispatchers.IO) {
        holder[0] ?: Engine(EngineFile.get(ctx) ?: throw RuntimeException(t("المحرك مش موجود على الجهاز ده", "The engine isn't available on this device")), 1000).also { holder[0] = it }
    }

    suspend fun think(p: Position) {
        state = PS.THINKING
        best = withContext(Dispatchers.IO) { engine().eval(p.toFen(), 1200) }
        state = PS.YOUR_MOVE
    }

    LaunchedEffect(fen) { runCatching { think(start) }.onFailure { err = it.message ?: "" } }

    fun finishIfOver(p: Position): Boolean {
        if (p.isCheckmate() || p.isStalemate() || done >= 3) {
            state = PS.SOLVED
            Scan.saved.firstOrNull { it.fen == fen }?.let { if (!missed) { it.solved = true; Scan.save() } }
            return true
        }
        return false
    }

    Panel {
        H2(if (solverWhite) t("⚪ الأبيض يلعب: لاقي أحسن نقلة", "⚪ White to move: find the best move") else t("⚫ الأسود يلعب: لاقي أحسن نقلة", "⚫ Black to move: find the best move"))
        Small(t("نقلة ${done + 1} من ٣ على الأكتر", "Move ${done + 1} of up to 3"))
    }
    ChessBoard(pos, flipped = !solverWhite, enabled = state == PS.YOUR_MOVE || state == PS.SHOWN, lastMove = last, good = good, bad = bad) { m ->
        val b = best ?: return@ChessBoard
        val before = pos
        scope.launch {
            val after = before.play(m)
            val ok = if (m.uci() == b.best || after.isCheckmate()) true else {
                state = PS.CHECKING
                val e = runCatching { withContext(Dispatchers.IO) { engine().eval(after.toFen(), 800) } }.getOrNull()
                if (e == null) false else {
                    val mine = -e.cp()
                    if (b.cp() >= 9000) mine >= 9000 else Eval.winChance(b.cp()) - Eval.winChance(mine) < 0.05
                }
            }
            if (!ok) { bad = m.to; missed = true; state = PS.WRONG; return@launch }
            pos = after; last = m; good = -1; bad = -1; done++
            if (finishIfOver(after)) return@launch
            // the other side answers with the engine's move
            state = PS.THINKING
            val reply = runCatching { withContext(Dispatchers.IO) { engine().eval(after.toFen(), 900) } }.getOrNull()?.best?.let { after.parseUci(it) }
            delay(250)
            if (reply == null) { state = PS.SOLVED; return@launch }
            val next = after.play(reply)
            pos = next; last = reply
            if (next.isCheckmate() || next.isStalemate()) { state = PS.SOLVED; return@launch }
            runCatching { think(next) }
        }
    }
    when (state) {
        PS.THINKING -> Small(if (err.isNotBlank()) err else t("المحرك بيفكّر…", "The engine is thinking…"), if (err.isNotBlank()) Bad else Gold)
        PS.CHECKING -> Small(t("بشوف نقلتك…", "Checking your move…"), Gold)
        PS.YOUR_MOVE -> Small(t("دورك.", "Your move."))
        PS.WRONG -> Panel {
            H2(t("مش دي ✗ فكّر تاني", "Not that ✗ think again"), Bad)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostButton(t("شوف الحل", "Show solution"), Modifier.weight(1f)) {
                    val m = best?.best?.let { pos.parseUci(it) }
                    good = m?.to ?: -1; last = m; bad = -1; state = PS.SHOWN
                }
                GoldButton(t("حاول تاني", "Try again"), Modifier.weight(1f)) { bad = -1; state = PS.YOUR_MOVE }
            }
        }
        PS.SHOWN -> Small(t("أحسن نقلة متعلّم عليها بالأخضر. العبها وكمّل.", "The best move is highlighted in green. Play it to continue."), Bad)
        PS.SOLVED -> Panel {
            H2(if (missed) t("خلصت ✓ (بعد محاولة)", "Done ✓ (after a retry)") else t("حليته ✓", "Solved ✓"), Good)
            best?.let { b -> Small(t("تقييم المحرك للوضع الأول: ", "Engine's view of the start: ") + pawns(if (solverWhite) b.cp() else -b.cp())) }
            GoldButton(t("صوّر وضع تاني", "Scan another"), Modifier.fillMaxWidth(), onClick = onDone)
        }
    }
}
