package com.midotheeng.gambit

import android.content.Context
import com.midotheeng.gambit.chess.Move
import com.midotheeng.gambit.chess.Position

data class OMove(val san: String, val uci: String, val noteAr: String, val noteEn: String) {
    val note get() = t(noteAr, noteEn)
}

data class OLine(
    val id: String,
    val userWhite: Boolean,
    val group: String,
    val nameAr: String,
    val whyAr: String,
    val nameEn: String,
    val whyEn: String,
    val moves: List<OMove>,
) {
    val name get() = t(nameAr, nameEn)
    val why get() = t(whyAr, whyEn)
}

/** Where the user left their repertoire in a real game. */
data class Deviation(val ply: Int, val fen: String, val expectedUci: String, val expectedSan: String, val playedSan: String, val playedUci: String)

/**
 * The fixed repertoire (assets/openings.txt): Italian with white, 1...e5 against e4,
 * Queen's Gambit Declined against d4. Every move carries a short "why".
 */
object Openings {
    val lines = mutableListOf<OLine>()
    private val bookMoves = mapOf(true to mutableMapOf<String, MutableSet<String>>(), false to mutableMapOf())
    private val nodes = mapOf(true to mutableSetOf<String>(), false to mutableSetOf())
    private val allLineMoves = mutableSetOf<String>() // "position key|uci" for every move of every line

    /** Is this move part of any repertoire line (either colour)? Used to mark "book" moves in reviews. */
    fun isBook(p: Position, uci: String) = (key(p) + "|" + uci) in allLineMoves

    val groups get() = linkedMapOf(
        "black-e4" to t("بالأسود ضد 1.e4", "Black vs 1.e4"),
        "white" to t("بالأبيض: 1.e4 والإيطالية", "White: 1.e4 and the Italian"),
        "black-d4" to t("بالأسود ضد 1.d4", "Black vs 1.d4"),
    )

    fun key(p: Position): String = p.toFen().split(" ").take(4).joinToString(" ")

    fun init(ctx: Context) {
        if (lines.isNotEmpty()) return
        val text = ctx.assets.open("openings.txt").bufferedReader().use { it.readText() }
        var header: List<String>? = null
        var pos = Position.start()
        var moves = mutableListOf<OMove>()
        fun flush() {
            val h = header ?: return
            lines += OLine(h[0].removePrefix("@"), h[1] == "w", h[2], h[3], h.getOrElse(4) { "" },
                h.getOrElse(5) { h[3] }, h.getOrElse(6) { h.getOrElse(4) { "" } }, moves)
            header = null
        }
        for (raw in text.lines()) {
            val l = raw.trimEnd()
            if (l.startsWith("#")) continue
            if (l.startsWith("@")) { flush(); header = l.split("|"); pos = Position.start(); moves = mutableListOf(); continue }
            if (l.isBlank()) { flush(); continue }
            if (header == null) continue
            val parts = l.split(" :: ", limit = 2)
            val m = pos.parseSan(parts[0].trim()) ?: continue
            val note = parts.getOrElse(1) { "" }.split(" || ", limit = 2)
            moves += OMove(pos.san(m), m.uci(), note[0].trim(), note.getOrElse(1) { note[0] }.trim())
            pos = pos.play(m)
        }
        flush()

        for (line in lines) {
            var p = Position.start()
            nodes[line.userWhite]!!.add(key(p))
            for (om in line.moves) {
                val m = p.parseUci(om.uci) ?: break
                if (p.whiteToMove() == line.userWhite) bookMoves[line.userWhite]!!.getOrPut(key(p)) { mutableSetOf() }.add(om.uci)
                allLineMoves += key(p) + "|" + om.uci
                p = p.play(m)
                nodes[line.userWhite]!!.add(key(p))
            }
        }
    }

    fun line(id: String) = lines.firstOrNull { it.id == id }

    fun bookFor(fen: String, userWhite: Boolean): Set<String> =
        bookMoves[userWhite]!![key(Position.fromFen(fen))] ?: emptySet()

    /** First move where the user played something other than their repertoire, while still "in book". */
    fun deviation(start: Position, moves: List<Move>, userWhite: Boolean): Deviation? {
        if (key(start) != key(Position.start())) return null
        val book = bookMoves[userWhite]!!
        val known = nodes[userWhite]!!
        var p = start
        for ((i, m) in moves.withIndex()) {
            val k = key(p)
            if (k !in known) return null
            if (p.whiteToMove() == userWhite) {
                val exp = book[k] ?: return null // end of the prepared line
                if (m.uci() !in exp) {
                    val e = p.parseUci(exp.first()) ?: return null
                    return Deviation(i, p.toFen(), e.uci(), p.san(e), p.san(m), m.uci())
                }
            }
            p = p.play(m)
        }
        return null
    }

    // ---------- spaced repetition per line ----------
    private val intervals = intArrayOf(1, 3, 7, 14, 30, 60)

    fun learned(id: String) = Store.lineState[id] != null
    fun due(id: String) = Store.lineState[id]?.let { it[1] <= today() } ?: false
    fun dueLines() = lines.filter { due(it.id) }
    fun nextNew() = groups.keys.flatMap { g -> lines.filter { it.group == g } }.firstOrNull { !learned(it.id) }

    fun markLearned(id: String) {
        if (Store.lineState[id] == null) { Store.lineState[id] = longArrayOf(0, today() + 1, System.currentTimeMillis()); Store.save() }
    }

    fun drilled(id: String, perfect: Boolean) {
        var s = Store.lineState.getOrPut(id) { longArrayOf(0, today(), 0) }
        if (s.size < 3) { s = longArrayOf(s[0], s[1], 0); Store.lineState[id] = s }
        s[2] = System.currentTimeMillis()
        val box = if (perfect) (s[0] + 1).coerceAtMost(intervals.size - 1L) else 0L
        s[0] = box
        s[1] = today() + if (perfect) intervals[box.toInt()] else 1
        Store.save()
    }
}
