package com.midotheeng.gambit.ui

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.midotheeng.gambit.Analysis
import com.midotheeng.gambit.Bad
import com.midotheeng.gambit.GameAnalysis
import com.midotheeng.gambit.Gold
import com.midotheeng.gambit.Good
import com.midotheeng.gambit.MoveClass
import com.midotheeng.gambit.Muted
import com.midotheeng.gambit.Store
import com.midotheeng.gambit.open
import com.midotheeng.gambit.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Inacc = Color(0xFFFFCA28)
private val Mist = Color(0xFFFF9800)

private fun classColor(c: MoveClass) = when (c) {
    MoveClass.BLUNDER -> Color(0xFFFF5252)
    MoveClass.MISTAKE -> Mist
    MoveClass.INACCURACY -> Inacc
    MoveClass.BEST -> Good
    MoveClass.GOOD -> Color(0xFFDDDDDD)
}

private fun className(c: MoveClass) = when (c) {
    MoveClass.BLUNDER -> t("غلطة كبيرة", "Blunder")
    MoveClass.MISTAKE -> t("غلطة", "Mistake")
    MoveClass.INACCURACY -> t("مش دقيقة", "Inaccuracy")
    MoveClass.BEST -> t("أحسن نقلة", "Best move")
    MoveClass.GOOD -> t("كويسة", "Good")
}

/** Full review of one game: step through it with the engine, jump between your mistakes, export. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GameScreen(modifier: Modifier, gameId: String, startPly: Int, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val rec = remember(gameId) { synchronized(Store) { Store.games.firstOrNull { it.id == gameId } } }
    val game = remember(gameId) { rec?.let { GameAnalysis.load(it) } }
    var analysis by remember(gameId) { mutableStateOf<Analysis?>(game?.let { GameAnalysis.cached(ctx, it) }) }
    var done by remember(gameId) { mutableIntStateOf(0) }
    var error by remember(gameId) { mutableStateOf("") }
    var ply by rememberSaveable(gameId) { mutableIntStateOf(startPly.coerceAtLeast(0)) } // position index: 0 = start
    var showBest by remember(gameId) { mutableStateOf(false) }
    val scroll = rememberScrollState()

    if (rec == null || game == null) {
        Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            H2(t("مش لاقي نقلات الماتش ده. زامن ماتشاتك تاني من صفحة اليوم.", "Can't find this game's moves. Sync your games again from Today."))
            GoldButton(t("رجوع", "Back"), onClick = onBack)
        }
        return
    }
    val n = game.moves.size
    if (ply > n) ply = n

    LaunchedEffect(gameId) {
        if (analysis == null) {
            try {
                analysis = withContext(Dispatchers.IO) { GameAnalysis.analyze(ctx, game) { d, _ -> done = d } }
            } catch (e: Exception) { error = e.message ?: "" }
        }
    }

    val a = analysis
    val classes = remember(a) { a?.let { an -> List(n) { GameAnalysis.classify(an, game, it) } } }
    val myMistakes = classes?.indices?.filter { game.isMine(it) && classes[it] >= MoveClass.INACCURACY } ?: emptyList()

    // PGN / PNG export
    val savePgn = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-chess-pgn")) { uri ->
        if (uri != null) runCatching {
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(GameAnalysis.pgn(game, a).toByteArray()) }
            Toast.makeText(ctx, t("اتحفظ PGN ✓", "PGN saved ✓"), Toast.LENGTH_SHORT).show()
        }
    }
    var gifProgress by remember(gameId) { mutableStateOf(-1f) } // -1 = not making a GIF
    var gifSpeed by rememberSaveable { mutableIntStateOf(900) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val saveGif = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/gif")) { uri ->
        if (uri != null) {
            gifProgress = 0f
            scope.launch {
                val ok = withContext(Dispatchers.Default) {
                    runCatching {
                        ctx.contentResolver.openOutputStream(uri)?.use { os ->
                            GameAnalysis.gif(ctx, game, a, os, gifSpeed) { d, total -> gifProgress = d / total.toFloat() }
                        }
                    }.isSuccess
                }
                gifProgress = -1f
                Toast.makeText(ctx, if (ok) t("اتحفظ الـ GIF ✓", "GIF saved ✓") else t("معرفتش أعمل الـ GIF", "Couldn't make the GIF"), Toast.LENGTH_SHORT).show()
            }
        }
    }
    val savePng = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        if (uri != null) runCatching {
            val bmp = GameAnalysis.image(ctx, game.positions[ply], !rec.userWhite, if (ply > 0) game.moves[ply - 1] else null, rec)
            ctx.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            Toast.makeText(ctx, t("اتحفظت الصورة ✓", "Image saved ✓"), Toast.LENGTH_SHORT).show()
        }
    }

    // ---------- pieces of the screen ----------
    val showingBest = showBest && ply > 0 && a?.best?.getOrNull(ply - 1) != null
    val boardPos = if (showingBest) game.positions[ply - 1] else game.positions[ply]
    val betterMove = if (showingBest) game.positions[ply - 1].parseUci(a!!.best[ply - 1]!!) else null
    // the engine's best move in the position on the board, always shown as an arrow
    val bestHere = a?.best?.getOrNull(if (showingBest) ply - 1 else ply)?.let { boardPos.parseUci(it) }
    val cpNow = a?.cpWhite?.getOrNull(if (showingBest) ply - 1 else ply)

    val header: @Composable () -> Unit = {
        RowSpaced {
            Column(Modifier.weight(1f)) {
                H2(t("ضد ${rec.player(!rec.userWhite)}", "vs ${rec.player(!rec.userWhite)}"), Gold)
                Small(
                    "${rec.site} • ${if (rec.userWhite) t("⚪ انت بالأبيض", "⚪ you had White") else t("⚫ انت بالأسود", "⚫ you had Black")} • " +
                        when (rec.result) { "W" -> t("كسبت", "won"); "L" -> t("خسرت", "lost"); else -> t("تعادل", "draw") }
                )
            }
            TextButton(onBack) { Text(t("رجوع", "Back"), color = Muted) }
        }
    }

    val summary: @Composable () -> Unit = {
        if (a == null) {
            if (error.isNotBlank()) Small(error, Bad)
            else {
                Small(t("المحرك بيحلل الماتش… ${done}/${n + 1}", "The engine is analysing… ${done}/${n + 1}"), Gold)
                Bar(done / (n + 1f))
            }
        } else {
            val mc = classes!!
            val mineIdx = mc.indices.filter { game.isMine(it) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${GameAnalysis.accuracy(a, game, rec.userWhite)}%", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Small(t("دقتك • الخصم ${GameAnalysis.accuracy(a, game, !rec.userWhite)}%", "your accuracy • opponent ${GameAnalysis.accuracy(a, game, !rec.userWhite)}%"))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(MoveClass.BLUNDER, MoveClass.MISTAKE, MoveClass.INACCURACY).forEach { c ->
                    Text("${c.symbol} ${mineIdx.count { mc[it] == c }} ${className(c)}", color = classColor(c), fontSize = 13.sp)
                }
            }
        }
    }

    val evalBar: @Composable () -> Unit = {
        if (cpNow != null) {
            val share = (0.5f + 0.5f * com.midotheeng.gambit.chess.Eval.winChance(cpNow).toFloat()).coerceIn(0.03f, 0.97f)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp))) {
                    val first = if (rec.userWhite) share else 1f - share
                    Box(Modifier.weight(first).fillMaxHeight().background(if (rec.userWhite) Color(0xFFEEEEEE) else Color(0xFF333333)))
                    Box(Modifier.weight(1f - first).fillMaxHeight().background(if (rec.userWhite) Color(0xFF333333) else Color(0xFFEEEEEE)))
                }
            }
        }
    }

    val board: @Composable (Modifier) -> Unit = { mod ->
        ChessBoard(
            boardPos, flipped = !rec.userWhite, enabled = false,
            lastMove = if (showingBest) null else if (ply > 0) game.moves[ply - 1] else null,
            good = betterMove?.to ?: -1,
            bad = if (!showingBest && ply > 0 && classes != null && classes[ply - 1] >= MoveClass.MISTAKE) game.moves[ply - 1].to else -1,
            modifier = mod,
            arrows = listOfNotNull(bestHere),
        ) {}
    }

    val controls: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                GhostButton("⏮", Modifier.weight(1f)) { ply = 0; showBest = false }
                GhostButton("◀", Modifier.weight(1f)) { if (ply > 0) ply--; showBest = false }
                GhostButton("▶", Modifier.weight(1f)) { if (ply < n) ply++; showBest = false }
                GhostButton("⏭", Modifier.weight(1f)) { ply = n; showBest = false }
            }
            if (myMistakes.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                GhostButton(t("◀ غلطتي", "◀ My mistake"), Modifier.weight(1f)) {
                    myMistakes.lastOrNull { it + 1 < ply }?.let { ply = it + 1; showBest = false }
                }
                GoldButton(t("غلطتي ▶", "My mistake ▶"), Modifier.weight(1f)) {
                    myMistakes.firstOrNull { it + 1 > ply }?.let { ply = it + 1; showBest = false }
                }
            }
        }
    }

    val info: @Composable () -> Unit = {
        Panel {
            if (ply > 0) {
                val mi = ply - 1
                val c = classes?.get(mi)
                val no = game.positions[mi].fullmoveNumber()
                val dots = if (game.moverWhite(mi)) "." else "..."
                RowSpaced {
                    Text("$no$dots ${game.sans[mi]}${c?.symbol?.takeIf { it != "✓" } ?: ""}", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    if (c != null) Text(className(c), color = classColor(c), fontSize = 14.sp)
                }
                Small(if (game.isMine(mi)) t("نقلتك", "Your move") else t("نقلة ${rec.opponent}", "${rec.opponent}'s move"))
                if (a != null && c != null && c >= MoveClass.INACCURACY) {
                    Body(GameAnalysis.explain(a, game, mi))
                    GhostButton(
                        if (showBest) t("ارجع للنقلة اللي اتلعبت", "Back to the move played") else t("ورّيني كان المفروض ألعب إيه", "Show what I should have played"),
                        Modifier.fillMaxWidth(),
                    ) { showBest = !showBest }
                } else if (a != null && c == MoveClass.BEST) Small(t("دي نفس نقلة المحرك 👌", "Same as the engine's choice 👌"), Good)
            } else Small(t("اضغط ▶ أو \"غلطتي ▶\" عشان تبدأ.", "Press ▶ or \"My mistake ▶\" to start."))

            // the best move in the position on the board right now
            if (a != null && bestHere != null) {
                val who = if (boardPos.whiteToMove() == rec.userWhite) t("ليك", "for you") else t("للخصم", "for your opponent")
                Text(
                    t("➜ أحسن نقلة هنا $who: ", "➜ Best move here $who: ") + boardPos.san(bestHere) + "  (" + pawns(cpNow ?: 0) + ")",
                    color = Good, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                )
                val pvIdx = if (showingBest) ply - 1 else ply
                val line = GameAnalysis.line(boardPos, a.pv[pvIdx], 6)
                if (line.isNotBlank()) Small(t("الخط: ", "Line: ") + line)
            } else if (a != null && ply == n) Small(t("آخر الماتش.", "End of the game."))
        }
    }

    val graph: @Composable () -> Unit = {
        if (a != null && n > 1) CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Canvas(
                Modifier.fillMaxWidth().height(80.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF151515))
                    .pointerInput(n) {
                        detectTapGestures { o -> ply = ((o.x / size.width) * n).toInt().coerceIn(0, n); showBest = false }
                    }
            ) {
                val mid = size.height / 2
                drawLine(Color(0xFF333333), Offset(0f, mid), Offset(size.width, mid), 2f)
                val path = Path()
                for (i in 0..n) {
                    val x = size.width * i / n
                    val y = mid - mid * com.midotheeng.gambit.chess.Eval.winChance(a.cpWhite[i]).toFloat() * 0.92f
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, Color.White, style = Stroke(width = 3f))
                classes?.forEachIndexed { i, c ->
                    if (game.isMine(i) && c >= MoveClass.MISTAKE) {
                        val x = size.width * (i + 1) / n
                        drawCircle(classColor(c), 6f, Offset(x, mid - mid * com.midotheeng.gambit.chess.Eval.winChance(a.cpWhite[i + 1]).toFloat() * 0.92f))
                    }
                }
                val cx = size.width * ply / n
                drawLine(Gold, Offset(cx, 0f), Offset(cx, size.height), 3f)
            }
        }
    }

    val movesList: @Composable () -> Unit = {
        Panel {
            H2(t("النقلات", "Moves"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                game.sans.forEachIndexed { i, san ->
                    val c = classes?.get(i)
                    val label = (if (game.moverWhite(i)) "${game.positions[i].fullmoveNumber()}. " else "") + san + (c?.symbol?.takeIf { it != "✓" } ?: "")
                    Text(
                        label,
                        color = if (c != null && c >= MoveClass.INACCURACY) classColor(c) else Color(0xFFDDDDDD),
                        fontSize = 14.sp,
                        fontWeight = if (i == ply - 1) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (i == ply - 1) Color(0xFF3A1416) else Color.Transparent)
                            .clickable { ply = i + 1; showBest = false }
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
            }
        }
    }

    val export: @Composable () -> Unit = {
        Panel {
            H2(t("اعمل GIF للماتش", "Make a GIF of the game"))
            Small(t("الأبلكيشن بيعمله على الموبايل: نقلة نقلة، وغلطاتك متعلّم عليها، وبيقف أطول شوية عند كل غلطة.", "Made right on your phone: move by move, with your mistakes marked, pausing a little longer on each mistake."))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1500 to t("بطيء", "Slow"), 900 to t("عادي", "Normal"), 500 to t("سريع", "Fast")).forEach { (ms, name) ->
                    androidx.compose.material3.FilterChip(
                        gifSpeed == ms, { gifSpeed = ms }, { Text(name) },
                        colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(selectedContainerColor = Gold, selectedLabelColor = Color.White),
                    )
                }
            }
            if (gifProgress >= 0f) {
                Small(t("بعمل الـ GIF… ${(gifProgress * 100).toInt()}%", "Making the GIF… ${(gifProgress * 100).toInt()}%"), Gold)
                Bar(gifProgress)
            } else GoldButton(t("احفظ GIF", "Save GIF"), Modifier.fillMaxWidth()) {
                saveGif.launch("${rec.opponent}-${rec.id.substringAfterLast(':')}.gif".replace(Regex("[^A-Za-z0-9._-]"), "_"))
            }
            if (a == null) Small(t("لو استنيت التحليل يخلص، الـ GIF هيبقى فيه علامات الغلطات.", "Wait for the analysis to finish and the GIF will include the mistake marks."))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            GhostButton(t("احفظ PGN", "Save PGN"), Modifier.weight(1f)) {
                savePgn.launch("${rec.opponent}-${rec.id.substringAfterLast(':')}.pgn".replace(Regex("[^A-Za-z0-9._-]"), "_"))
            }
            GhostButton(t("احفظ صورة", "Save image"), Modifier.weight(1f)) { savePng.launch("gambit-move-$ply.png") }
        }
        if (rec.url.isNotBlank()) GhostButton(t("افتح على ${rec.site}", "Open on ${rec.site}"), Modifier.fillMaxWidth()) { ctx.open(rec.url) }
    }

    // ---------- layout: the buttons are pinned at the bottom, everything else scrolls in the full height ----------
    BoxWithConstraints(modifier.fillMaxSize()) {
        val W = maxWidth
        val H = maxHeight
        val landscape = W > H
        val pinned: @Composable () -> Unit = {
            Column(Modifier.fillMaxWidth().background(Color(0xFF0A0A0A)).padding(horizontal = 12.dp, vertical = 8.dp)) { controls() }
        }
        if (landscape) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(Modifier.fillMaxSize().padding(start = 12.dp, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    // board stays put on the left, as big as the height allows
                    val boardSize = minOf(H - 34.dp, W * 0.58f)
                    Column(Modifier.width(boardSize), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        evalBar()
                        board(Modifier.size(boardSize - 18.dp))
                    }
                    val dir = if (Store.lang == "en") LayoutDirection.Ltr else LayoutDirection.Rtl
                    CompositionLocalProvider(LocalLayoutDirection provides dir) {
                        Column(Modifier.weight(1f).fillMaxHeight()) {
                            Column(
                                Modifier.weight(1f).verticalScroll(scroll).padding(end = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) { header(); summary(); info(); graph(); movesList(); export() }
                            pinned()
                        }
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Column(
                    Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    header(); summary(); evalBar()
                    // big board, but the explanation under it still shows on a tablet without scrolling
                    val boardSize = minOf(W - 24.dp, H * 0.62f)
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { board(Modifier.size(boardSize)) }
                    info(); graph(); movesList(); export()
                }
                pinned()
            }
        }
    }
}

/** Paste a PGN from anywhere (over-the-board, a friend's game…) and review it. */
@Composable
fun ImportPgnDialog(onClose: () -> Unit, onImported: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    var side by remember { mutableStateOf<Boolean?>(null) }
    var err by remember { mutableStateOf("") }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose,
        containerColor = Color(0xFF151515),
        title = { Text(t("حلّل ماتش من PGN", "Analyse a game from PGN")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.material3.OutlinedTextField(
                    text, { text = it }, label = { Text(t("الصق الـ PGN هنا", "Paste the PGN here")) },
                    modifier = Modifier.fillMaxWidth().height(180.dp),
                )
                Small(t("انت كنت بأنهي لون؟", "Which colour were you?"))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(null to t("حسب اسمي", "By my name"), true to t("أبيض", "White"), false to t("أسود", "Black")).forEach { (k, n) ->
                        androidx.compose.material3.FilterChip(
                            side == k, { side = k }, { Text(n) },
                            colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(selectedContainerColor = Gold, selectedLabelColor = Color.White),
                        )
                    }
                }
                if (err.isNotBlank()) Small(err, Bad)
            }
        },
        confirmButton = {
            TextButton({
                val rec = GameAnalysis.importPgn(text, side)
                if (rec == null) err = t("مش قادر أقرا الماتش ده. اتأكد إن الـ PGN كامل.", "Couldn't read that game. Make sure the PGN is complete.")
                else onImported(rec.id)
            }) { Text(t("حلّل", "Analyse"), color = Gold) }
        },
        dismissButton = { TextButton(onClose) { Text(t("إلغاء", "Cancel"), color = Muted) } },
    )
}
