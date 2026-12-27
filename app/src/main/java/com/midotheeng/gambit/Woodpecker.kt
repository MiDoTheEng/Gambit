package com.midotheeng.gambit

import com.midotheeng.gambit.chess.Pgn
import com.midotheeng.gambit.chess.Position
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One puzzle in a Woodpecker set: a start position and the full solution line (UCI, both sides). */
class WoodPuzzle(val fen: String, val solution: List<String>, val rating: Int = 0)

/** One pass through the whole set. Time only runs while you're on the screen. */
class WoodCycle(
    var number: Int,
    var startedDay: Long,
    var timeMs: Long = 0,
    var index: Int = 0,          // next puzzle to solve
    var solved: Int = 0,
    var failed: Int = 0,
    var finishedDay: Long = -1,
)

/** A cycle done from the printed book: the app keeps the clock and which puzzle numbers you missed. */
class BookCycle(
    val number: Int,
    val from: Int,
    val to: Int,
    var next: Int,              // next puzzle number to solve
    var timeMs: Long = 0,
    val missed: MutableList<Int> = mutableListOf(),
    var finishedDay: Long = -1,
    val startedDay: Long = today(),
) {
    val done get() = next - from
    val total get() = to - from + 1
}

class WoodSet(val name: String, val source: String, val puzzles: List<WoodPuzzle>, val cycles: MutableList<WoodCycle>) {
    val current: WoodCycle? get() = cycles.lastOrNull()?.takeIf { it.finishedDay < 0 }
    val lastFinished: WoodCycle? get() = cycles.lastOrNull { it.finishedDay >= 0 }
    /** The method: every new cycle tries to do the same set in half the time. */
    val targetMs: Long? get() = lastFinished?.timeMs?.div(2)
}

/**
 * The Woodpecker Method: solve one fixed set of puzzles again and again, each cycle faster,
 * until the patterns are automatic. The set is either built from the free Lichess puzzle
 * database (easy → hard) or imported from the user's own PGN file.
 */
object Woodpecker {
    var set: WoodSet? = null
        private set

    /** Book companion: cycles done from the reader's own copy of The Woodpecker Method. */
    val book = mutableListOf<BookCycle>()
    val bookParts = listOf(
        Triple("easy", 1, 222), Triple("intermediate", 223, 984), Triple("advanced", 985, 1128), Triple("all", 1, 1128),
    )
    fun partName(k: String) = when (k) {
        "easy" -> t("سهل", "Easy"); "intermediate" -> t("متوسط", "Intermediate"); "advanced" -> t("متقدم", "Advanced"); else -> t("الكتاب كله", "Whole book")
    }
    val bookCurrent: BookCycle? get() = book.lastOrNull()?.takeIf { it.finishedDay < 0 }

    // ---------- daily goal: a fixed number of cycle puzzles every day ----------
    var dailyGoal = 20
        private set
    private val daily = mutableMapOf<Long, Int>() // day -> puzzles done (board set + book)
    fun doneToday() = daily[today()] ?: 0
    fun setGoal(n: Int) { dailyGoal = n; save() }
    /** Days in a row the daily goal was met. */
    fun streak(): Int {
        var d = today(); if ((daily[d] ?: 0) < dailyGoal) d--
        var n = 0
        while ((daily[d] ?: 0) >= dailyGoal) { n++; d-- }
        return n
    }
    private fun countToday(delta: Int) { daily[today()] = ((daily[today()] ?: 0) + delta).coerceAtLeast(0) }

    fun startBookCycle(from: Int, to: Int) {
        if (bookCurrent != null) return
        book += BookCycle(book.size + 1, from, to, from)
        save()
    }

    fun bookAnswer(solved: Boolean, elapsedMs: Long) {
        val c = bookCurrent ?: return
        if (!solved) c.missed += c.next
        c.next++
        countToday(1)
        c.timeMs += elapsedMs
        if (c.next > c.to) c.finishedDay = today()
        save()
    }

    fun bookUndo() {
        val c = bookCurrent ?: return
        if (c.next <= c.from) return
        c.next--
        c.missed.remove(c.next)
        countToday(-1)
        save()
    }

    fun bookTime(ms: Long) { bookCurrent?.let { it.timeMs += ms; save() } }

    /** Last finished cycle over the same range, for the "half the time" target. */
    fun bookTarget(from: Int, to: Int): Long? = book.lastOrNull { it.finishedDay >= 0 && it.from == from && it.to == to }?.timeMs?.div(2)
    private var file: File? = null

    fun init(dir: File) {
        if (file != null) return
        file = File(dir, "woodpecker.json")
        runCatching {
            val o = JSONObject(file!!.readText())
            updated = o.optLong("updated")
            readBook(o.optJSONArray("book"))
            readDaily(o)
            if (!o.optBoolean("empty")) set = fromJson(o)
        }
    }

    /** Last local change (ms); the newer copy wins when devices sync. */
    var updated: Long = 0
        private set

    @Synchronized fun save(fromSync: Boolean = false) {
        if (!fromSync) updated = System.currentTimeMillis()
        val s = set
        runCatching {
            if (s == null && updated == 0L) file?.delete()
            else file?.writeText(syncJson().toString())
        }
        if (!fromSync) { Store.dirty = true; Cloud.changedLocally() }
        Store.bump()
    }

    fun syncJson(): JSONObject = (set?.let { toJson(it) } ?: JSONObject().put("empty", true)).put("updated", updated).put("book", bookJson())
        .put("goal", dailyGoal)
        .put("daily", JSONObject().apply { daily.forEach { (k, v) -> put(k.toString(), v) } })

    private fun bookJson() = JSONArray().apply {
        book.forEach { c ->
            put(JSONObject().put("n", c.number).put("f", c.from).put("t", c.to).put("x", c.next).put("ms", c.timeMs)
                .put("m", JSONArray(c.missed)).put("end", c.finishedDay).put("d", c.startedDay))
        }
    }

    private fun readDaily(o: JSONObject) {
        dailyGoal = o.optInt("goal", dailyGoal)
        o.optJSONObject("daily")?.let { d -> daily.clear(); d.keys().forEach { k -> daily[k.toLong()] = d.getInt(k) } }
    }

    private fun readBook(a: JSONArray?) {
        book.clear()
        if (a == null) return
        for (i in 0 until a.length()) {
            val o = a.getJSONObject(i)
            val m = o.optJSONArray("m")
            book += BookCycle(o.getInt("n"), o.getInt("f"), o.getInt("t"), o.getInt("x"), o.optLong("ms"),
                MutableList(m?.length() ?: 0) { m!!.getInt(it) }, o.optLong("end", -1), o.optLong("d"))
        }
    }

    fun mergeFrom(o: JSONObject) {
        val theirs = o.optLong("updated")
        if (theirs <= updated) return
        set = if (o.optBoolean("empty")) null else runCatching { fromJson(o) }.getOrNull()
        readBook(o.optJSONArray("book"))
        readDaily(o)
        updated = theirs
        save(fromSync = true)
    }

    fun clear() { set = null; save() }
    fun clearBook() { book.clear(); save() }

    // ---------- building a set ----------

    /**
     * Builds a fixed set from Lichess puzzles: a third easier, a third normal, a third harder,
     * in that order (like the book's easy / intermediate / advanced parts).
     */
    fun buildFromLichess(size: Int, progress: (Int, Int) -> Unit): WoodSet {
        val parts = listOf("easier" to size / 3, "normal" to size / 3, "harder" to size - 2 * (size / 3))
        val out = mutableListOf<WoodPuzzle>()
        val seen = mutableSetOf<String>()
        for ((difficulty, want) in parts) {
            var got = 0
            var tries = 0
            while (got < want && tries < want / 10 + 10) {
                tries++
                val o = runCatching { JSONObject(Net.get("https://lichess.org/api/puzzle/batch/mix?nb=50&difficulty=$difficulty")) }.getOrNull()
                val arr = o?.optJSONArray("puzzles") ?: continue
                val batch = (0 until arr.length()).mapNotNull { runCatching { Puzzles.parse(arr.getJSONObject(it)) }.getOrNull() }
                    .filter { seen.add(it.id) }
                    .sortedBy { it.rating }
                for (p in batch) {
                    if (got >= want) break
                    out += WoodPuzzle(p.start.toFen(), p.solution, p.rating)
                    got++
                }
                progress(out.size, size)
            }
        }
        if (out.isEmpty()) throw RuntimeException(t("مش قادر أجيب ألغاز من Lichess دلوقتي. اتأكد من النت.", "Couldn't get puzzles from Lichess. Check your connection."))
        val s = WoodSet(t("مجموعة Lichess", "Lichess set") + " (${out.size})", "lichess", out, mutableListOf())
        set = s
        save()
        return s
    }

    /**
     * Imports puzzles from a PGN file: every game needs a [FEN] start position, and its moves are the solution.
     * The side to move in the FEN is the side that solves.
     */
    fun importPgn(name: String, text: String): WoodSet {
        val games = text.split(Regex("(?=\\[Event )")).filter { it.contains("[FEN") }
        val out = mutableListOf<WoodPuzzle>()
        for (g in games) {
            val fen = Pgn.header(g, "FEN") ?: continue
            val start = runCatching { Position.fromFen(fen) }.getOrNull() ?: continue
            val moves = Pgn.replay(start, Pgn.sanTokens(g))
            if (moves.isEmpty()) continue
            out += WoodPuzzle(start.toFen(), moves.map { it.uci() })
        }
        if (out.isEmpty()) throw RuntimeException(t(
            "مالقيتش ألغاز في الملف ده. كل لغز لازم يبقى فيه [FEN] والحل.",
            "No puzzles found in that file. Each puzzle needs a [FEN] header and the solution moves.",
        ))
        val s = WoodSet(name.substringBeforeLast('.') + " (${out.size})", "pgn", out, mutableListOf())
        set = s
        save()
        return s
    }

    // ---------- cycles ----------

    fun startCycle() {
        val s = set ?: return
        if (s.current != null) return
        s.cycles += WoodCycle(s.cycles.size + 1, today())
        save()
    }

    fun record(solved: Boolean, elapsedMs: Long) {
        val c = set?.current ?: return
        if (solved) c.solved++ else c.failed++
        c.index++
        countToday(1)
        c.timeMs += elapsedMs
        if (c.index >= (set?.puzzles?.size ?: 0)) c.finishedDay = today()
        save()
    }

    fun addTime(ms: Long) {
        val c = set?.current ?: return
        c.timeMs += ms
        save()
    }

    // ---------- json ----------

    private fun toJson(s: WoodSet) = JSONObject()
        .put("name", s.name).put("source", s.source)
        .put("puzzles", JSONArray().apply {
            s.puzzles.forEach { p -> put(JSONObject().put("f", p.fen).put("s", p.solution.joinToString(" ")).put("r", p.rating)) }
        })
        .put("cycles", JSONArray().apply {
            s.cycles.forEach { c ->
                put(JSONObject().put("n", c.number).put("d", c.startedDay).put("t", c.timeMs).put("i", c.index)
                    .put("ok", c.solved).put("bad", c.failed).put("end", c.finishedDay))
            }
        })

    private fun fromJson(o: JSONObject): WoodSet {
        val pa = o.getJSONArray("puzzles")
        val puzzles = List(pa.length()) {
            val p = pa.getJSONObject(it)
            WoodPuzzle(p.getString("f"), p.getString("s").split(" ").filter { u -> u.isNotBlank() }, p.optInt("r"))
        }
        val ca = o.optJSONArray("cycles") ?: JSONArray()
        val cycles = MutableList(ca.length()) {
            val c = ca.getJSONObject(it)
            WoodCycle(c.getInt("n"), c.getLong("d"), c.optLong("t"), c.optInt("i"), c.optInt("ok"), c.optInt("bad"), c.optLong("end", -1))
        }
        return WoodSet(o.getString("name"), o.optString("source"), puzzles, cycles)
    }

    fun clock(ms: Long): String {
        val s = ms / 1000
        val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
    }
}
