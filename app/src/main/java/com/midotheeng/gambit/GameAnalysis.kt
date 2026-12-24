package com.midotheeng.gambit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import com.midotheeng.gambit.chess.Engine
import com.midotheeng.gambit.chess.Eval
import com.midotheeng.gambit.chess.Move
import com.midotheeng.gambit.chess.Pgn
import com.midotheeng.gambit.chess.Position
import com.midotheeng.gambit.ui.pieceRes
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.abs
import kotlin.math.exp

enum class MoveClass(val symbol: String) { BEST("✓"), GOOD(""), INACCURACY("?!"), MISTAKE("?"), BLUNDER("??") }

/** A full engine pass over one game: an evaluation (white's point of view) and best line for every position. */
class Analysis(val cpWhite: IntArray, val best: Array<String?>, val pv: Array<String>)

/** Everything the review screen needs about one game. */
class ReviewGame(val rec: GameRec, val start: Position, val moves: List<Move>) {
    val positions: List<Position> = buildList {
        var p = start; add(p)
        for (m in moves) { p = p.play(m); add(p) }
    }
    val sans: List<String> = moves.mapIndexed { i, m -> positions[i].san(m) }
    fun moverWhite(ply: Int) = positions[ply].whiteToMove()
    fun isMine(ply: Int) = moverWhite(ply) == rec.userWhite
}

object GameAnalysis {
    private fun dir(ctx: Context) = File(ctx.filesDir, "analysis").apply { mkdirs() }
    private fun file(ctx: Context, id: String) = File(dir(ctx), id.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".json")

    fun load(rec: GameRec): ReviewGame? {
        if (rec.moves.isBlank()) return null
        val start = if (rec.startFen.isNotBlank()) Position.fromFen(rec.startFen) else Position.start()
        val moves = mutableListOf<Move>()
        var p = start
        for (u in rec.moves.split(" ")) {
            val m = p.parseUci(u) ?: break
            moves += m; p = p.play(m)
        }
        return ReviewGame(rec, start, moves)
    }

    fun cached(ctx: Context, g: ReviewGame): Analysis? = runCatching {
        val o = JSONObject(file(ctx, g.rec.id).readText())
        val cp = o.getJSONArray("cp"); val b = o.getJSONArray("best"); val pv = o.getJSONArray("pv")
        if (cp.length() != g.positions.size) return null
        Analysis(
            IntArray(cp.length()) { cp.getInt(it) },
            Array(b.length()) { b.optString(it).ifBlank { null } },
            Array(pv.length()) { pv.optString(it) },
        )
    }.getOrNull()

    /** Runs Stockfish over every position (one thread, short think per move). */
    fun analyze(ctx: Context, g: ReviewGame, progress: (Int, Int) -> Unit): Analysis {
        val n = g.positions.size
        val cp = IntArray(n)
        val best = arrayOfNulls<String>(n)
        val pv = Array(n) { "" }
        val bin = EngineFile.get(ctx) ?: throw RuntimeException(t("المحرك مش موجود على الجهاز ده", "The engine isn't available on this device"))
        Engine(bin, Store.analysisMs).use { e ->
            e.newGame()
            for (i in 0 until n) {
                val p = g.positions[i]
                val side = if (p.whiteToMove()) 1 else -1
                when {
                    p.isCheckmate() -> cp[i] = -10000 * side
                    p.isStalemate() -> cp[i] = 0
                    else -> {
                        val ev = e.eval(p.toFen())
                        cp[i] = ev.cp() * side
                        best[i] = ev.best
                        pv[i] = ev.pv
                    }
                }
                progress(i + 1, n)
            }
        }
        val a = Analysis(cp, best, pv)
        runCatching {
            file(ctx, g.rec.id).writeText(
                JSONObject().put("cp", JSONArray(cp.toList())).put("best", JSONArray(best.map { it ?: "" }))
                    .put("pv", JSONArray(pv.toList())).toString()
            )
        }
        addToDeck(g, a)
        return a
    }

    private fun moverCp(a: Analysis, g: ReviewGame, idx: Int, ply: Int): Int =
        a.cpWhite[idx] * (if (g.moverWhite(ply)) 1 else -1)

    fun classify(a: Analysis, g: ReviewGame, ply: Int): MoveClass {
        val before = moverCp(a, g, ply, ply)
        val after = moverCp(a, g, ply + 1, ply)
        if (g.moves[ply].uci() == a.best[ply]) return MoveClass.BEST
        if (before < -700 && after < -700) return MoveClass.GOOD // already lost, nothing to learn
        if (before > 700 && after > 700 && after > 300) return MoveClass.GOOD // still completely winning
        val drop = Eval.winChance(before) - Eval.winChance(after)
        return when {
            drop >= 0.30 -> MoveClass.BLUNDER
            drop >= 0.20 -> MoveClass.MISTAKE
            drop >= 0.10 -> MoveClass.INACCURACY
            else -> MoveClass.GOOD
        }
    }

    /** Lichess-style accuracy for one side, 0-100. */
    fun accuracy(a: Analysis, g: ReviewGame, white: Boolean): Int {
        val accs = g.moves.indices.filter { g.moverWhite(it) == white }.map { ply ->
            val wb = 50 + 50 * Eval.winChance(moverCp(a, g, ply, ply))
            val wa = 50 + 50 * Eval.winChance(moverCp(a, g, ply + 1, ply))
            (103.1668 * exp(-0.04354 * (wb - wa).coerceAtLeast(0.0)) - 3.1669).coerceIn(0.0, 100.0)
        }
        return if (accs.isEmpty()) 0 else accs.average().toInt()
    }

    fun pieceName(p: Int): String = when (abs(p)) {
        1 -> t("العسكري", "pawn"); 2 -> t("الحصان", "knight"); 3 -> t("الفيل", "bishop")
        4 -> t("الطابية", "rook"); 5 -> t("الوزير", "queen"); else -> t("الملك", "king")
    }

    /** UCI line → SAN text from a position, e.g. "Nxe5 dxe5 Qh5". */
    fun line(from: Position, uciLine: String, max: Int = 5): String {
        var p = from
        val out = mutableListOf<String>()
        for (u in uciLine.split(" ").filter { it.isNotBlank() }.take(max)) {
            val m = p.parseUci(u) ?: break
            out += p.san(m); p = p.play(m)
        }
        return out.joinToString(" ")
    }

    /** A plain-language reason for a mistake, built from what the engine found. */
    fun explain(a: Analysis, g: ReviewGame, ply: Int): String {
        val before = g.positions[ply]
        val after = g.positions[ply + 1]
        val parts = mutableListOf<String>()
        val afterCp = moverCp(a, g, ply + 1, ply)
        val reply = a.best[ply + 1]?.let { after.parseUci(it) }
        if (afterCp <= -9000) {
            parts += t("بعد النقلة دي الخصم عنده مات: ", "After this move your opponent has mate: ") + line(after, a.pv[ply + 1])
        } else if (reply != null && after.pieceAt(reply.to) != 0 && abs(after.pieceAt(reply.to)) >= 2) {
            parts += t(
                "النقلة دي سابت ${pieceName(after.pieceAt(reply.to))} على ${Position.squareName(reply.to)}، والخصم ياخده بـ ${after.san(reply)}.",
                "This move left your ${pieceName(after.pieceAt(reply.to))} on ${Position.squareName(reply.to)}; your opponent takes it with ${after.san(reply)}.",
            )
        }
        val b = a.best[ply]?.let { before.parseUci(it) }
        if (b != null) {
            val bestCp = moverCp(a, g, ply, ply)
            parts += when {
                bestCp >= 9000 -> t("كان عندك مات: ", "You had mate: ") + line(before, a.pv[ply])
                before.pieceAt(b.to) != 0 -> t(
                    "فاتك تاخد ${pieceName(before.pieceAt(b.to))} على ${Position.squareName(b.to)} بـ ${before.san(b)}.",
                    "You missed winning the ${pieceName(before.pieceAt(b.to))} on ${Position.squareName(b.to)} with ${before.san(b)}.",
                )
                else -> t("الأحسن كان ${before.san(b)}. الخط: ", "Better was ${before.san(b)}. The line: ") + line(before, a.pv[ply])
            }
        }
        return parts.joinToString("\n")
    }

    /** The user's mistakes from a freshly analysed game go into the review deck (only once per game). */
    private fun addToDeck(g: ReviewGame, a: Analysis) {
        synchronized(Store) {
            var count = 0
            for (ply in g.moves.indices) {
                if (!g.isMine(ply)) continue
                val c = classify(a, g, ply)
                if (c != MoveClass.MISTAKE && c != MoveClass.BLUNDER) continue
                count++
                val id = "${g.rec.id}:$ply"
                val best = a.best[ply]?.let { g.positions[ply].parseUci(it) } ?: continue
                if (Store.mistakes.any { it.id == id }) continue
                val sign = if (g.moverWhite(ply)) 1 else -1
                Store.mistakes += Mistake(
                    id = id, site = g.rec.site, gameUrl = g.rec.url, opponent = g.rec.opponent, date = g.rec.date,
                    fen = g.positions[ply].toFen(), bestUci = best.uci(), bestSan = g.positions[ply].san(best),
                    playedUci = g.moves[ply].uci(), playedSan = g.sans[ply],
                    cpBefore = a.cpWhite[ply] * sign, cpAfter = a.cpWhite[ply + 1] * sign,
                    blunder = c == MoveClass.BLUNDER, phase = phaseOf(g.positions[ply], ply),
                    userWhite = g.rec.userWhite, moveNo = ply / 2 + 1,
                )
            }
            if (g.rec.mistakes < 0) Store.games.find { it.id == g.rec.id }?.mistakes = count
        }
        Store.save()
    }

    private fun phaseOf(p: Position, ply: Int): String {
        var material = 0
        for (s in 0 until 64) material += when (abs(p.pieceAt(s))) { 2, 3 -> 3; 4 -> 5; 5 -> 9; else -> 0 }
        return when { material <= 26 -> "endgame"; ply < 20 -> "opening"; else -> "middlegame" }
    }

    // ---------------- export ----------------

    fun pgn(g: ReviewGame, a: Analysis?): String {
        val white = g.rec.whiteName.ifBlank { g.rec.player(true) }
        val black = g.rec.blackName.ifBlank { g.rec.player(false) }
        val result = when (g.rec.result) {
            "W" -> if (g.rec.userWhite) "1-0" else "0-1"
            "L" -> if (g.rec.userWhite) "0-1" else "1-0"
            "D" -> "1/2-1/2"
            else -> "*"
        }
        val sb = StringBuilder()
        sb.append("[Event \"${g.rec.site} game\"]\n[Site \"${g.rec.url}\"]\n")
        sb.append("[Date \"${java.time.LocalDate.ofEpochDay(g.rec.date).toString().replace('-', '.')}\"]\n")
        sb.append("[White \"$white\"]\n[Black \"$black\"]\n[Result \"$result\"]\n")
        if (g.rec.whiteElo > 0) sb.append("[WhiteElo \"${g.rec.whiteElo}\"]\n")
        if (g.rec.blackElo > 0) sb.append("[BlackElo \"${g.rec.blackElo}\"]\n")
        if (g.start.toFen() != Position.START) sb.append("[SetUp \"1\"]\n[FEN \"${g.start.toFen()}\"]\n")
        sb.append("[Annotator \"Gambit (Stockfish)\"]\n\n")
        for (ply in g.moves.indices) {
            val p = g.positions[ply]
            if (p.whiteToMove()) sb.append("${p.fullmoveNumber()}. ") else if (ply == 0) sb.append("${p.fullmoveNumber()}... ")
            sb.append(g.sans[ply])
            if (a != null) {
                val c = classify(a, g, ply)
                when (c) {
                    MoveClass.BLUNDER, MoveClass.MISTAKE, MoveClass.INACCURACY -> {
                        sb.append(c.symbol)
                        a.best[ply]?.let { p.parseUci(it) }?.let { b -> sb.append(" { ${t("الأحسن", "Best")}: ${p.san(b)} }") }
                    }
                    else -> {}
                }
            }
            sb.append(' ')
        }
        sb.append(result).append('\n')
        return sb.toString()
    }

    private const val LIGHT = 0xFFF0D9B5.toInt()
    private const val DARK = 0xFFB58863.toInt()
    private fun blend(base: Int, over: Int, a: Float): Int {
        fun ch(c: Int, sh: Int) = (c shr sh) and 255
        val r = (ch(base, 16) * (1 - a) + ch(over, 16) * a).toInt()
        val g = (ch(base, 8) * (1 - a) + ch(over, 8) * a).toInt()
        val b = (ch(base, 0) * (1 - a) + ch(over, 0) * a).toInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
    private const val HL = 0xFFCDD26A.toInt()
    private const val RED = 0xFFE53935.toInt()
    private const val GREEN = 0xFF4CAF50.toInt()

    /**
     * Draws one board picture. [bad]/[good] squares get a red/green tint;
     * [caption] adds a strip on top (used for GIF frames).
     */
    fun render(
        ctx: Context, pos: Position, flipped: Boolean, last: Move?, size: Int = 960,
        bad: Int = -1, good: Int = -1, caption: String? = null, captionColor: Int = 0xFFFFFFFF.toInt(),
        cache: MutableMap<Int, Bitmap> = mutableMapOf(),
        top: String? = null,    // player shown above the board (opponent)
        bottom: String? = null, // player shown below the board (you)
        site: String? = null,   // "Lichess" / "Chess.com", written next to the app's logo
    ): Bitmap {
        val bars = top != null || bottom != null || caption != null
        val strip = if (bars) size / 10 else 0
        val cell = size / 8
        val bmp = Bitmap.createBitmap(size, size + strip * 2, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = cell * 0.2f; isFakeBoldText = true }
        if (bars) {
            paint.color = 0xFF000000.toInt()
            c.drawRect(0f, 0f, size.toFloat(), strip.toFloat(), paint)
            c.drawRect(0f, (strip + size).toFloat(), size.toFloat(), (size + 2 * strip).toFloat(), paint)
            val name = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = strip * 0.44f; isFakeBoldText = true; color = 0xFFFFFFFF.toInt() }
            fun fit(t: String, maxW: Float): String {
                var s = t
                while (s.length > 3 && name.measureText(s) > maxW) s = s.dropLast(2)
                return if (s == t) t else s.trimEnd() + "…"
            }
            top?.let { c.drawText(fit(it, size * (if (site.isNullOrBlank() || site == "PGN") 0.75f else 0.52f)), strip * 0.3f, strip * 0.66f, name) }
            // top right: the Gambit logo, with the site name beside it
            val logoSize = (strip * 0.78f).toInt()
            val logo = cache.getOrPut(Int.MIN_VALUE) {
                Bitmap.createScaledBitmap(BitmapFactory.decodeResource(ctx.resources, com.midotheeng.gambit.R.mipmap.ic_launcher), logoSize, logoSize, true)
            }
            val lx = size - strip * 0.2f - logoSize
            val ly = (strip - logoSize) / 2f
            c.drawBitmap(logo, lx, ly, paint)
            if (!site.isNullOrBlank() && site != "PGN") {
                val sp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = strip * 0.36f; color = 0xFFAAAAAA.toInt(); isFakeBoldText = true; textAlign = Paint.Align.RIGHT }
                c.drawText(site, lx - strip * 0.2f, strip * 0.64f, sp)
            }
            val by = size + strip + strip * 0.66f
            bottom?.let { c.drawText(fit(it, size * 0.55f), strip * 0.3f, by, name) }
            caption?.let {
                val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = strip * 0.48f; isFakeBoldText = true; color = captionColor; textAlign = Paint.Align.RIGHT }
                c.drawText(it, size - strip * 0.3f, by, tp)
            }
        }
        for (s in 0 until 64) {
            val f = s and 7; val r = s shr 3
            val col = if (flipped) 7 - f else f
            val row = if (flipped) r else 7 - r
            val rect = Rect(col * cell, strip + row * cell, (col + 1) * cell, strip + (row + 1) * cell)
            val base = if ((f + r) % 2 == 1) LIGHT else DARK
            paint.color = when {
                s == bad -> blend(base, RED, 0.6f)
                s == good -> blend(base, GREEN, 0.6f)
                last != null && (s == last.from || s == last.to) -> blend(base, HL, 0.6f)
                else -> base
            }
            c.drawRect(rect, paint)
            val p = pos.pieceAt(s)
            if (p != 0) {
                val b = cache.getOrPut(p) { BitmapFactory.decodeResource(ctx.resources, pieceRes(p)) }
                c.drawBitmap(b, null, rect, paint)
            }
            text.color = if ((f + r) % 2 == 1) DARK else LIGHT
            if (col == 0) c.drawText("${r + 1}", rect.left + cell * 0.05f, rect.top + cell * 0.22f, text)
            if (row == 7) c.drawText("${'a' + f}", rect.right - cell * 0.18f, rect.bottom - cell * 0.06f, text)
        }
        return bmp
    }

    fun image(ctx: Context, pos: Position, flipped: Boolean, last: Move?, rec: GameRec? = null): Bitmap =
        render(ctx, pos, flipped, last, top = rec?.player(!rec.userWhite), bottom = rec?.player(rec.userWhite), site = rec?.site)

    /**
     * The whole game as an animated GIF, made on the phone: one frame per move, your mistakes marked,
     * the move and its symbol written on top. [msPerMove] sets the speed.
     */
    fun gif(ctx: Context, g: ReviewGame, a: Analysis?, out: java.io.OutputStream, msPerMove: Int, progress: (Int, Int) -> Unit) {
        val size = 480
        val strip = size / 10
        val pal = com.midotheeng.gambit.chess.GifWriter.palette(intArrayOf(
            LIGHT, DARK, blend(LIGHT, HL, 0.6f), blend(DARK, HL, 0.6f), blend(LIGHT, RED, 0.6f), blend(DARK, RED, 0.6f),
            blend(LIGHT, GREEN, 0.6f), blend(DARK, GREEN, 0.6f), 0xFF000000.toInt(), 0xFFFFFFFF.toInt(), RED,
            0xFFFF9800.toInt(), 0xFFFFCA28.toInt(), 0xFF66BB6A.toInt(), 0xFFAAAAAA.toInt(), 0xFF0A0A0A.toInt(), 0xFFE53935.toInt(),
        ))
        val gw = com.midotheeng.gambit.chess.GifWriter(java.io.BufferedOutputStream(out), size, size + 2 * strip, pal)
        val cache = mutableMapOf<Int, Bitmap>()
        val px = IntArray(size * (size + 2 * strip))
        val opp = g.rec.player(!g.rec.userWhite)
        val me = g.rec.player(g.rec.userWhite)
        val n = g.moves.size
        val classes = a?.let { an -> List(n) { classify(an, g, it) } }
        for (k in 0..n) {
            val last = if (k > 0) g.moves[k - 1] else null
            val c = if (k > 0) classes?.get(k - 1) else null
            val caption: String
            var color = 0xFFFFFFFF.toInt()
            var bad = -1
            if (k == 0) caption = ""
            else {
                val mi = k - 1
                val no = g.positions[mi].fullmoveNumber()
                val dots = if (g.moverWhite(mi)) "." else "..."
                val sym = c?.symbol?.takeIf { it != "✓" } ?: ""
                caption = "$no$dots ${g.sans[mi]}$sym"
                when (c) {
                    MoveClass.BLUNDER -> { color = RED; bad = last!!.to }
                    MoveClass.MISTAKE -> { color = 0xFFFF9800.toInt(); bad = last!!.to }
                    MoveClass.INACCURACY -> color = 0xFFFFCA28.toInt()
                    MoveClass.BEST -> color = 0xFF66BB6A.toInt()
                    else -> {}
                }
            }
            val result = if (k == n) when (g.rec.result) {
                "W" -> if (g.rec.userWhite) "1-0" else "0-1"
                "L" -> if (g.rec.userWhite) "0-1" else "1-0"
                else -> "½-½"
            } else null
            val bmp = render(
                ctx, g.positions[k], !g.rec.userWhite, last, size, bad = bad,
                caption = if (result != null) "$caption  $result" else caption, captionColor = color, cache = cache,
                top = opp, bottom = me, site = g.rec.site,
            )
            bmp.getPixels(px, 0, size, 0, 0, size, size + 2 * strip)
            bmp.recycle()
            val delay = when {
                k == 0 -> 1500
                k == n -> 3500
                c == MoveClass.BLUNDER || c == MoveClass.MISTAKE -> msPerMove * 2 // linger on mistakes
                else -> msPerMove
            }
            gw.frame(px, delay)
            progress(k + 1, n + 1)
        }
        gw.finish()
    }

    /** A game pasted as PGN text. */
    fun importPgn(text: String, userWhite: Boolean?): GameRec? {
        val fen = Pgn.header(text, "FEN")
        val start = if (fen != null) Position.fromFen(fen) else Position.start()
        val moves = Pgn.replay(start, Pgn.sanTokens(text))
        if (moves.isEmpty()) return null
        val w = Pgn.header(text, "White") ?: "?"
        val b = Pgn.header(text, "Black") ?: "?"
        val me = userWhite ?: when {
            b.equals(Store.lichessUser, true) || b.equals(Store.chesscomUser, true) -> false
            else -> true
        }
        val res = Pgn.header(text, "Result") ?: "*"
        val result = when (res) { "1-0" -> if (me) "W" else "L"; "0-1" -> if (me) "L" else "W"; "1/2-1/2" -> "D"; else -> "D" }
        val uci = moves.joinToString(" ") { it.uci() }
        val rec = GameRec(
            "pgn:" + Integer.toHexString((start.toFen() + uci).hashCode()), "PGN",
            Pgn.header(text, "Site")?.takeIf { it.startsWith("http") } ?: "",
            today(), if (me) b else w, me, result, "pgn", -1, uci, start.toFen(),
            w.takeIf { it != "?" } ?: "", b.takeIf { it != "?" } ?: "",
            Pgn.header(text, "WhiteElo")?.toIntOrNull() ?: 0, Pgn.header(text, "BlackElo")?.toIntOrNull() ?: 0,
        )
        synchronized(Store) {
            if (Store.games.none { it.id == rec.id }) Store.games.add(0, rec)
        }
        Store.save()
        return Store.games.first { it.id == rec.id }
    }
}
