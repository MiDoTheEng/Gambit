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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.midotheeng.gambit.Analysis
import com.midotheeng.gambit.Bad
import com.midotheeng.gambit.Countries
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

private fun classColor(c: MoveClass) = Color(c.color)
private fun className(c: MoveClass) = c.label()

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

    LaunchedEffect(gameId) { withContext(Dispatchers.IO) { runCatching { Countries.fill(rec) } } }
    LaunchedEffect(gameId) {
        if (analysis == null) {
            try {
                analysis = withContext(Dispatchers.IO) { GameAnalysis.analyze(ctx, game) { d, _ -> done = d } }
            } catch (e: Exception) { error = e.message ?: "" }
        }
    }

    val a = analysis
    val classes = remember(a) { a?.let { an -> List(n) { GameAnalysis.classify(an, game, it) } } }
    val myMistakes = classes?.indices?.filter { game.isMine(it) && classes[it].bad } ?: emptyList()
    var suggestNext by rememberSaveable { mutableStateOf(false) }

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
    val mi = ply - 1 // the move that led to the board position (-1 at the start)
    val cls = if (mi >= 0) classes?.getOrNull(mi) else null
    val bestOfPlayed = if (mi >= 0) a?.best?.getOrNull(mi)?.let { game.positions[mi].parseUci(it) } else null
    val playedIsBest = bestOfPlayed != null && game.moves[mi].from == bestOfPlayed.from && game.moves[mi].to == bestOfPlayed.to
    // "show best": play the engine's move instead of yours, so you see the position you should have had
    val showingBest = showBest && bestOfPlayed != null && !playedIsBest
    val boardPos = if (showingBest) game.positions[mi].play(bestOfPlayed!!) else game.positions[ply]
    val cpNow = a?.cpWhite?.getOrNull(if (showingBest) mi else ply)

    val header: @Composable () -> Unit = {
        RowSpaced {
            Column(Modifier.weight(1f)) {
                H2(t("ضد ${rec.player(!rec.userWhite, withFlag = true)}", "vs ${rec.player(!rec.userWhite, withFlag = true)}"), Gold)
                Small(
                    "${rec.site} • ${if (rec.userWhite) t("⚪ انت بالأبيض", "⚪ you had White") else t("⚫ انت بالأسود", "⚫ you had Black")} • " +
                        when (rec.result) { "W" -> t("كسبت", "won"); "L" -> t("خسرت", "lost"); else -> t("تعادل", "draw") }
                )
            }
            TextButton(onBack) { Text(t("رجوع", "Back"), color = Muted) }
        }
    }

    val summary: @Composable () -> Unit = {
        if (a != null) {
            RowSpaced {
                Column {
                    Small(t("دقتك", "Your accuracy"))
                    Text("${GameAnalysis.accuracy(a, game, rec.userWhite)}%", color = com.midotheeng.gambit.Txt, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Small(t("دقة الخصم", "Opponent"))
                    Text("${GameAnalysis.accuracy(a, game, !rec.userWhite)}%", color = Muted, fontSize = 18.sp)
                }
            }
        }
    }

    /** Chess.com-style table: how many moves of each kind, you vs your opponent. */
    val table: @Composable () -> Unit = {
        val mc = classes
        if (mc != null) Panel {
            H2(t("ملخص الماتش", "Game summary"))
            RowSpaced {
                Small("")
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Small(t("انت", "You")); Small(t("الخصم", "Opp."))
                }
            }
            MoveClass.values().forEach { c ->
                val mine = mc.indices.count { game.isMine(it) && mc[it] == c }
                val theirs = mc.indices.count { !game.isMine(it) && mc[it] == c }
                RowSpaced {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(22.dp).clip(androidx.compose.foundation.shape.CircleShape).background(classColor(c)), contentAlignment = Alignment.Center) {
                            Text(c.badge, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        Text(c.label(), color = com.midotheeng.gambit.TxtSoft, fontSize = 14.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(30.dp)) {
                        Text("$mine", color = if (mine > 0) classColor(c) else Muted, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text("$theirs", color = Muted, fontSize = 15.sp)
                    }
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
        val shown = if (showingBest) bestOfPlayed else if (mi >= 0) game.moves[mi] else null
        val shownCls = if (showingBest) MoveClass.BEST else cls
        val tint = if (shown != null && shownCls != null) classColor(shownCls).copy(alpha = 0.55f) else null
        val arrows = buildList {
            // what should have been played instead (green), like Chess.com
            if (!showingBest && bestOfPlayed != null && !playedIsBest && cls != null && cls != MoveClass.BOOK) add(bestOfPlayed to Color(0xCC15781B))
            // optional hint for the next move (blue)
            if (suggestNext) a?.best?.getOrNull(ply)?.let { game.positions[ply].parseUci(it) }?.let { add(it to Color(0xCC2F7DD1)) }
        }
        ChessBoard(
            boardPos, flipped = !rec.userWhite, enabled = false,
            lastMove = if (tint == null) shown else null,
            modifier = mod,
            colorArrows = arrows,
            tints = if (shown != null && tint != null) mapOf(shown.from to tint, shown.to to tint) else emptyMap(),
            badge = if (shown != null && shownCls != null) Triple(shown.to, shownCls.badge, classColor(shownCls)) else null,
        ) {}
    }

    // chess board controls always run left-to-right, also in Arabic
    val controls: @Composable () -> Unit = {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    GhostButton("⏮", Modifier.weight(1f)) { ply = 0; showBest = false }
                    GhostButton("◀", Modifier.weight(1f)) { if (ply > 0) ply--; showBest = false }
                    GhostButton("▶", Modifier.weight(1f)) { if (ply < n) ply++; showBest = false }
                    GhostButton("⏭", Modifier.weight(1f)) { ply = n; showBest = false }
                }
                if (myMistakes.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    GhostButton(t("◀ الغلطة اللي فاتت", "◀ Previous mistake"), Modifier.weight(1f)) {
                        myMistakes.lastOrNull { it + 1 < ply }?.let { ply = it + 1; showBest = false }
                    }
                    GoldButton(t("الغلطة الجاية ▶", "Next mistake ▶"), Modifier.weight(1f)) {
                        myMistakes.firstOrNull { it + 1 > ply }?.let { ply = it + 1; showBest = false }
                    }
                }
            }
        }
    }

    /** The coach panel: what you played, how good it was, and what should have been played. */
    /** Always on screen, right under the board: the move, its rating and the coach's sentence. */
    val coachCard: @Composable () -> Unit = {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                .background(if (cls != null) classColor(cls).copy(alpha = 0.16f) else com.midotheeng.gambit.Card)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (mi >= 0 && a != null && cls != null) {
                val no = game.positions[mi].fullmoveNumber()
                val dots = if (game.moverWhite(mi)) "." else "..."
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(28.dp).clip(androidx.compose.foundation.shape.CircleShape).background(classColor(cls)), contentAlignment = Alignment.Center) {
                        Text(cls.badge, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Text("$no$dots ${game.sans[mi]}${cls.nag}", color = com.midotheeng.gambit.Txt, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(cls.label(), color = classColor(cls), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(pawns(a.cpWhite[ply] * (if (rec.userWhite) 1 else -1)), color = Muted, fontSize = 13.sp)
                }
                Text(
                    (if (game.isMine(mi)) "" else t("الخصم: ", "Opponent: ")) + GameAnalysis.coach(a, game, mi, cls),
                    color = com.midotheeng.gambit.TxtSoft, fontSize = 15.sp, lineHeight = 21.sp, maxLines = 3,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            } else if (a == null) {
                if (error.isNotBlank()) Small(error, Bad)
                else {
                    Small(t("المحرك بيحلل الماتش… ${done}/${n + 1}", "The engine is analysing… ${done}/${n + 1}"), Gold)
                    Bar(done / (n + 1f))
                }
            } else Text(t("اضغط ▶ أو \"الغلطة الجاية ▶\" عشان تبدأ.", "Press ▶ or \"Next mistake ▶\" to start."), color = com.midotheeng.gambit.TxtSoft, fontSize = 15.sp)
        }
    }

    /** Details under the fixed part: played vs best, why, the best line. */
    val info: @Composable () -> Unit = {
        Panel {
            if (mi >= 0 && a != null && cls != null) {
                // played vs best, side by side
                if (bestOfPlayed != null && !playedIsBest && cls != MoveClass.BOOK) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(classColor(cls).copy(alpha = 0.18f)).padding(10.dp)
                            ) {
                                Small(t("اتلعبت", "Played"))
                                Text(game.sans[mi], color = classColor(cls), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Small(pawns(a.cpWhite[mi + 1] * (if (game.moverWhite(mi)) 1 else -1)))
                            }
                            Column(
                                Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(Color(0x2681B64C)).padding(10.dp)
                            ) {
                                Small(t("أحسن نقلة", "Best"))
                                Text(game.positions[mi].san(bestOfPlayed), color = Color(0xFF81B64C), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Small(pawns(a.cpWhite[mi] * (if (game.moverWhite(mi)) 1 else -1)))
                            }
                        }
                    }
                    if (cls.bad) Small(GameAnalysis.explain(a, game, mi))
                    val line = GameAnalysis.line(game.positions[mi], a.pv[mi], 6)
                    if (line.isNotBlank()) Small(t("الخط الأحسن: ", "Best line: ") + line)
                    GhostButton(
                        if (showBest) t("ارجع للنقلة اللي اتلعبت", "Back to the move played") else t("العب أحسن نقلة على الرقعة", "Play the best move on the board"),
                        Modifier.fillMaxWidth(),
                    ) { showBest = !showBest }
                }
                else Small(t("مفيش نقلة أحسن بفرق يُذكر هنا.", "No clearly better move here."), Good)
            }

            if (a != null && ply < n) {
                androidx.compose.material3.FilterChip(
                    suggestNext, { suggestNext = !suggestNext },
                    { Text(t("وريني أحسن نقلة جاية (سهم أزرق)", "Show the best next move (blue arrow)")) },
                    colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFF2F7DD1), selectedLabelColor = Color.White),
                )
            }
        }
    }

    val graph: @Composable () -> Unit = {
        if (a != null && n > 1) CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Canvas(
                Modifier.fillMaxWidth().height(80.dp).clip(RoundedCornerShape(10.dp)).background(com.midotheeng.gambit.Card)
                    .pointerInput(n) {
                        detectTapGestures { o -> ply = ((o.x / size.width) * n).toInt().coerceIn(0, n); showBest = false }
                    }
            ) {
                val mid = size.height / 2
                drawLine(com.midotheeng.gambit.Line, Offset(0f, mid), Offset(size.width, mid), 2f)
                val path = Path()
                for (i in 0..n) {
                    val x = size.width * i / n
                    val y = mid - mid * com.midotheeng.gambit.chess.Eval.winChance(a.cpWhite[i]).toFloat() * 0.92f
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, com.midotheeng.gambit.Txt, style = Stroke(width = 3f))
                classes?.forEachIndexed { i, c ->
                    if (game.isMine(i) && (c.serious || c == MoveClass.BRILLIANT || c == MoveClass.GREAT)) {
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
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val firstBlack = n > 0 && !game.moverWhite(0)
                    val rows = (if (firstBlack) listOf(-1) else emptyList()) + (0 until n).filter { game.moverWhite(it) }
                    rows.forEach { wi ->
                        val bi = if (wi < 0) 0 else wi + 1
                        val no = game.positions[if (wi >= 0) wi else 0].fullmoveNumber()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("$no.", color = Muted, fontSize = 13.sp, modifier = Modifier.width(34.dp))
                            listOf(wi, bi.takeIf { it < n && !game.moverWhite(it) } ?: -2).forEach { i ->
                                Box(Modifier.weight(1f)) {
                                    if (i >= 0) {
                                        val c = classes?.get(i)
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (i == ply - 1) com.midotheeng.gambit.Gold.copy(alpha = 0.28f) else Color.Transparent)
                                                .clickable { ply = i + 1; showBest = false }
                                                .padding(horizontal = 6.dp, vertical = 4.dp),
                                        ) {
                                            if (c != null && c != MoveClass.GOOD && c != MoveClass.EXCELLENT) Box(
                                                Modifier.size(16.dp).clip(androidx.compose.foundation.shape.CircleShape).background(classColor(c)),
                                                contentAlignment = Alignment.Center,
                                            ) { Text(c.badge, color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold) }
                                            Text(
                                                game.sans[i],
                                                color = if (c != null && c.bad) classColor(c) else com.midotheeng.gambit.TxtSoft,
                                                fontSize = 14.sp,
                                                fontWeight = if (i == ply - 1) FontWeight.Bold else FontWeight.Normal,
                                            )
                                        }
                                    } else if (i == -1) Text("…", color = Muted)
                                }
                            }
                        }
                    }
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
                        colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(selectedContainerColor = Gold, selectedLabelColor = com.midotheeng.gambit.OnGold),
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
        if (landscape) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Row(Modifier.fillMaxSize().padding(start = 12.dp, top = 8.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    // board stays put on the left, as big as the height allows
                    val boardSize = minOf(H - 34.dp, W * 0.56f)
                    Column(Modifier.width(boardSize), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        evalBar()
                        board(Modifier.size(boardSize - 18.dp))
                    }
                    val dir = if (Store.lang == "en") LayoutDirection.Ltr else LayoutDirection.Rtl
                    CompositionLocalProvider(LocalLayoutDirection provides dir) {
                        Column(Modifier.weight(1f).fillMaxHeight().padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            header()
                            coachCard() // always visible
                            Column(
                                Modifier.weight(1f).verticalScroll(scroll),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) { summary(); info(); graph(); table(); movesList(); export() }
                            controls()
                        }
                    }
                }
            }
        } else {
            // One scroll for the whole page, so it's never squeezed into a small strip.
            // The coach card sticks to the top once you scroll past it, and the buttons never move.
            var coachBottom by remember { mutableIntStateOf(Int.MAX_VALUE) }
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        header()
                        evalBar()
                        val boardSize = minOf(W - 24.dp, H - 350.dp).coerceAtLeast(240.dp)
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { board(Modifier.size(boardSize)) }
                        Box(Modifier.onGloballyPositioned { coachBottom = (it.positionInParent().y + it.size.height).toInt() }) { coachCard() }
                        summary(); info(); graph(); table(); movesList(); export()
                    }
                    if (scroll.value > coachBottom) {
                        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().background(com.midotheeng.gambit.Page).padding(horizontal = 12.dp, vertical = 6.dp)) { coachCard() }
                    }
                }
                Box(Modifier.fillMaxWidth().background(com.midotheeng.gambit.Card).padding(horizontal = 12.dp, vertical = 8.dp)) { controls() }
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
        containerColor = com.midotheeng.gambit.Card,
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
                            colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(selectedContainerColor = Gold, selectedLabelColor = com.midotheeng.gambit.OnGold),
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
