package com.midotheeng.gambit

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableIntStateOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

fun today(): Long = LocalDate.now().toEpochDay()

/** Arabic / English: every UI string is written as t(arabic, english). */
fun t(ar: String, en: String): String = if (Store.lang == "en") en else ar

/** One of the user's own mistakes, kept as a spaced-repetition card. */
data class Mistake(
    val id: String,
    val site: String,
    val gameUrl: String,
    val opponent: String,
    val date: Long,          // epoch day the game was played
    val fen: String,
    val bestUci: String,
    val bestSan: String,
    val playedUci: String,
    val playedSan: String,
    val cpBefore: Int,
    val cpAfter: Int,
    val blunder: Boolean,
    val phase: String,
    val userWhite: Boolean,
    val moveNo: Int,
    var box: Int = 0,
    var due: Long = today(),
    var reviews: Int = 0,
    var lapses: Int = 0,
    val kind: String = "engine", // engine = engine-found mistake, book = left the repertoire
    var updated: Long = 0,       // last review time (ms), newest wins when devices merge
) {
    fun toJson() = JSONObject().apply {
        put("id", id); put("site", site); put("gameUrl", gameUrl); put("opponent", opponent)
        put("date", date); put("fen", fen); put("bestUci", bestUci); put("bestSan", bestSan)
        put("playedUci", playedUci); put("playedSan", playedSan); put("cpBefore", cpBefore)
        put("cpAfter", cpAfter); put("blunder", blunder); put("phase", phase); put("userWhite", userWhite)
        put("moveNo", moveNo); put("box", box); put("due", due); put("reviews", reviews); put("lapses", lapses)
        put("kind", kind); put("updated", updated)
    }

    companion object {
        fun from(o: JSONObject) = Mistake(
            o.getString("id"), o.getString("site"), o.optString("gameUrl"), o.optString("opponent"),
            o.optLong("date"), o.getString("fen"), o.getString("bestUci"), o.getString("bestSan"),
            o.getString("playedUci"), o.getString("playedSan"), o.optInt("cpBefore"), o.optInt("cpAfter"),
            o.optBoolean("blunder"), o.optString("phase", "middlegame"), o.optBoolean("userWhite", true),
            o.optInt("moveNo"), o.optInt("box"), o.optLong("due"), o.optInt("reviews"), o.optInt("lapses"),
            o.optString("kind", "engine"), o.optLong("updated"),
        )
    }
}

data class GameRec(
    val id: String,
    val site: String,
    val url: String,
    val date: Long,
    val opponent: String,
    val userWhite: Boolean,
    val result: String, // W / L / D
    val speed: String,
    var mistakes: Int = -1, // -1 = not analysed yet
    var moves: String = "",  // UCI moves separated by spaces, for the game review
    var startFen: String = "",
    var whiteName: String = "",
    var blackName: String = "",
    var whiteElo: Int = 0,      // 0 = unknown
    var blackElo: Int = 0,
    var whiteCountry: String = "", // ISO code from the player's profile ("EG", "GB-ENG"); "-" = looked up, none
    var blackCountry: String = "",
) {
    /** The account name of one side, falling back to the usernames we know. */
    fun name(white: Boolean): String = (if (white) whiteName else blackName).ifBlank {
        if (white == userWhite) (if (site == "Chess.com") Store.chesscomUser else Store.lichessUser).ifBlank { "Me" } else opponent
    }

    /** "🇪🇬 name (rating)" for one side; the flag shows once the country is known. */
    fun player(white: Boolean, withFlag: Boolean = false): String {
        val elo = if (white) whiteElo else blackElo
        val base = if (elo > 0) "${name(white)} ($elo)" else name(white)
        val f = if (withFlag) Countries.flag(if (white) whiteCountry else blackCountry) else ""
        return if (f.isNotEmpty()) "$f $base" else base
    }

    fun toJson() = JSONObject().apply {
        put("id", id); put("site", site); put("url", url); put("date", date); put("opponent", opponent)
        put("userWhite", userWhite); put("result", result); put("speed", speed); put("mistakes", mistakes)
        put("moves", moves); put("startFen", startFen)
        put("wn", whiteName); put("bn", blackName); put("we", whiteElo); put("be", blackElo)
        put("wc", whiteCountry); put("bc", blackCountry)
    }

    companion object {
        fun from(o: JSONObject) = GameRec(
            o.getString("id"), o.getString("site"), o.optString("url"), o.optLong("date"),
            o.optString("opponent"), o.optBoolean("userWhite"), o.optString("result"),
            o.optString("speed"), o.optInt("mistakes", -1), o.optString("moves"), o.optString("startFen"),
            o.optString("wn"), o.optString("bn"), o.optInt("we"), o.optInt("be"),
            o.optString("wc"), o.optString("bc"),
        )
    }
}

data class DayLog(var tacticsSolved: Int = 0, var tacticsTried: Int = 0, var reviews: Int = 0)

data class RatingPoint(val day: Long, val values: Map<String, Int>)

/** Tiny JSON-file store. Everything is local; nothing runs in the background except the charging-time sync. */
object Store {
    val rev = mutableIntStateOf(0)
    private lateinit var dir: File
    private lateinit var ctx: Context
    private val main = Handler(Looper.getMainLooper())

    val mistakes = mutableListOf<Mistake>()
    val games = mutableListOf<GameRec>()
    val days = mutableMapOf<Long, DayLog>()
    val themes = mutableMapOf<String, IntArray>() // theme -> [solved, tried]
    val ratings = mutableListOf<RatingPoint>()
    val doneLessons = mutableSetOf<String>()
    val lineState = mutableMapOf<String, LongArray>() // opening line -> [box, due day, updated ms]
    val planLog = mutableMapOf<String, Long>() // "epochDay:part" -> time ticked (negative = unticked)
    val notes = mutableListOf<GameNote>()
    // progress made on the user's other devices (from cloud sync), added on top of this device's own
    val remoteDays = mutableMapOf<String, Map<Long, DayLog>>()
    val remoteThemes = mutableMapOf<String, Map<String, IntArray>>()

    private const val PREFS = "gambit"

    fun init(c: Context) {
        if (::dir.isInitialized) return
        ctx = c.applicationContext
        dir = ctx.filesDir
        load()
        Openings.init(ctx)
        Puzzles.init(dir)
        Woodpecker.init(dir)
        Scan.init(dir)
    }

    private val prefs get() = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var lichessUser: String
        get() = prefs.getString("lichess", "midoegy") ?: ""
        set(v) { prefs.edit().putString("lichess", v.trim()).apply(); bump() }
    var chesscomUser: String
        get() = prefs.getString("chesscom", "MiDoEGY27") ?: ""
        set(v) { prefs.edit().putString("chesscom", v.trim()).apply(); bump() }
    var lang: String
        get() = if (::ctx.isInitialized) prefs.getString("lang", "ar") ?: "ar" else "ar"
        set(v) { prefs.edit().putString("lang", v).apply(); bump() }
    val deviceId: String
        get() = prefs.getString("deviceId", null) ?: java.util.UUID.randomUUID().toString().also {
            prefs.edit().putString("deviceId", it).apply()
        }
    var geminiKey: String
        get() = prefs.getString("geminiKey", "") ?: ""
        set(v) { prefs.edit().putString("geminiKey", v.trim()).apply(); bump() }
    var ghToken: String
        get() = prefs.getString("ghToken", "") ?: ""
        set(v) { prefs.edit().putString("ghToken", v.trim()).apply(); bump() }
    var gistId: String
        get() = prefs.getString("gistId", "") ?: ""
        set(v) { prefs.edit().putString("gistId", v).apply() }
    var cloudStatus: String
        get() = prefs.getString("cloudStatus", "") ?: ""
        set(v) { prefs.edit().putString("cloudStatus", v).apply(); bump() }
    var autoSync: Boolean
        get() = prefs.getBoolean("autoSync", true)
        set(v) { prefs.edit().putBoolean("autoSync", v).apply(); bump() }
    var difficulty: String
        get() = prefs.getString("difficulty", "normal") ?: "normal"
        set(v) { prefs.edit().putString("difficulty", v).apply(); bump() }
    var analysisMs: Int
        get() = prefs.getInt("analysisMs", 150)
        set(v) { prefs.edit().putInt("analysisMs", v).apply(); bump() }
    var dailyTarget: Int
        get() = prefs.getInt("dailyTarget", 10)
        set(v) { prefs.edit().putInt("dailyTarget", v).apply(); bump() }
    var lastSync: Long
        get() = prefs.getLong("lastSync", 0)
        set(v) { prefs.edit().putLong("lastSync", v).apply() }
    var syncMessage: String
        get() = prefs.getString("syncMsg", "") ?: ""
        set(v) { prefs.edit().putString("syncMsg", v).apply(); bump() }
    var reminderOn: Boolean
        get() = prefs.getBoolean("reminderOn", true)
        set(v) { prefs.edit().putBoolean("reminderOn", v).apply(); bump() }
    /** Minutes after midnight. */
    var reminderMin: Int
        get() = prefs.getInt("reminderMin", 20 * 60)
        set(v) { prefs.edit().putInt("reminderMin", v).apply(); bump() }
    /** When settings were last saved by hand; the newest wins between devices. */
    var settingsAt: Long
        get() = prefs.getLong("settingsAt", 0)
        set(v) { prefs.edit().putLong("settingsAt", v).apply() }
    val app: Context get() = ctx
    val timerKey: String get() = prefs.getString("timerKey", "") ?: ""
    val timerEnd: Long get() = prefs.getLong("timerEnd", 0)
    val timerLeft: Long get() = prefs.getLong("timerLeft", 0)
    fun setTimer(key: String, end: Long, left: Long) {
        prefs.edit().putString("timerKey", key).putLong("timerEnd", end).putLong("timerLeft", left).commit()
        bump()
    }
    var bestStreak: Int
        get() = prefs.getInt("bestStreak", 0)
        set(v) { prefs.edit().putInt("bestStreak", v).apply() }

    fun bump() {
        if (Looper.myLooper() == Looper.getMainLooper()) rev.intValue++
        else main.post { rev.intValue++ }
    }

    // ---------------- persistence ----------------

    private fun file(n: String) = File(dir, n)

    @Synchronized
    private fun load() {
        runCatching {
            val a = JSONArray(file("mistakes.json").readText())
            for (i in 0 until a.length()) mistakes += Mistake.from(a.getJSONObject(i))
        }
        runCatching {
            val a = JSONArray(file("games.json").readText())
            for (i in 0 until a.length()) games += GameRec.from(a.getJSONObject(i))
        }
        runCatching {
            val o = JSONObject(file("stats.json").readText())
            o.optJSONObject("days")?.let { d ->
                d.keys().forEach { k ->
                    val v = d.getJSONArray(k)
                    days[k.toLong()] = DayLog(v.optInt(0), v.optInt(1), v.optInt(2))
                }
            }
            o.optJSONObject("themes")?.let { t ->
                t.keys().forEach { k ->
                    val v = t.getJSONArray(k); themes[k] = intArrayOf(v.optInt(0), v.optInt(1))
                }
            }
            o.optJSONArray("ratings")?.let { r ->
                for (i in 0 until r.length()) {
                    val p = r.getJSONObject(i)
                    val vals = mutableMapOf<String, Int>()
                    p.getJSONObject("v").let { v -> v.keys().forEach { vals[it] = v.getInt(it) } }
                    ratings += RatingPoint(p.getLong("d"), vals)
                }
            }
            o.optJSONArray("lessons")?.let { l -> for (i in 0 until l.length()) doneLessons += l.getString(i) }
            o.optJSONObject("lines")?.let { l ->
                l.keys().forEach { k -> val v = l.getJSONArray(k); lineState[k] = longArrayOf(v.getLong(0), v.getLong(1), v.optLong(2)) }
            }
            o.optJSONObject("plan")?.let { p -> p.keys().forEach { planLog[it] = p.getLong(it) } }
            o.optJSONArray("notes")?.let { a -> for (i in 0 until a.length()) notes += GameNote.from(a.getJSONObject(i)) }
            o.optJSONObject("remote")?.let { Cloud.readDevices(it, mine = null) }
        }
    }

    @Synchronized
    fun save(changed: Boolean = true) {
        val m = JSONArray(); mistakes.forEach { m.put(it.toJson()) }
        file("mistakes.json").writeText(m.toString())
        val g = JSONArray(); games.forEach { g.put(it.toJson()) }
        file("games.json").writeText(g.toString())
        val o = JSONObject()
        val d = JSONObject()
        days.forEach { (k, v) -> d.put(k.toString(), JSONArray(listOf(v.tacticsSolved, v.tacticsTried, v.reviews))) }
        o.put("days", d)
        val t = JSONObject()
        themes.forEach { (k, v) -> t.put(k, JSONArray(listOf(v[0], v[1]))) }
        o.put("themes", t)
        val r = JSONArray()
        ratings.forEach { p ->
            r.put(JSONObject().put("d", p.day).put("v", JSONObject(p.values as Map<*, *>)))
        }
        o.put("ratings", r)
        o.put("lessons", JSONArray(doneLessons.toList()))
        val ln = JSONObject()
        lineState.forEach { (k, v) -> ln.put(k, JSONArray(listOf(v[0], v[1], v.getOrElse(2) { 0L }))) }
        o.put("lines", ln)
        o.put("plan", JSONObject(planLog as Map<*, *>))
        o.put("notes", JSONArray().apply { notes.forEach { put(it.toJson()) } })
        o.put("remote", Cloud.writeRemoteDevices())
        file("stats.json").writeText(o.toString())
        if (changed) { dirty = true; Cloud.changedLocally() }
        bump()
    }

    // ---------------- daily plan ----------------

    @Volatile var dirty = false

    /** This device's own log for a day (the one that gets incremented). */
    @Synchronized fun day(d: Long = today()): DayLog = days.getOrPut(d) { DayLog() }

    /** A day's totals across all devices. */
    @Synchronized fun total(d: Long = today()): DayLog {
        val s = DayLog()
        (listOf<Map<Long, DayLog>>(days) + remoteDays.values).forEach { m ->
            m[d]?.let { s.tacticsSolved += it.tacticsSolved; s.tacticsTried += it.tacticsTried; s.reviews += it.reviews }
        }
        return s
    }

    @Synchronized fun themeTotal(th: String): IntArray {
        val r = intArrayOf(0, 0)
        (listOf<Map<String, IntArray>>(themes) + remoteThemes.values).forEach { m -> m[th]?.let { r[0] += it[0]; r[1] += it[1] } }
        return r
    }

    @Synchronized fun allThemeTotals(): IntArray {
        val r = intArrayOf(0, 0)
        (listOf<Map<String, IntArray>>(themes) + remoteThemes.values).forEach { m -> m.values.forEach { r[0] += it[0]; r[1] += it[1] } }
        return r
    }

    @Synchronized fun trainedDays(): Int =
        (listOf<Map<Long, DayLog>>(days) + remoteDays.values).flatMap { m ->
            m.filter { it.value.tacticsTried > 0 || it.value.reviews > 0 }.keys
        }.toSet().size

    @Synchronized
    fun dueMistakes(): List<Mistake> =
        mistakes.filter { it.due <= today() }.sortedWith(compareBy({ it.due }, { -it.cpBefore + it.cpAfter }))

    /** A day counts when the tactics target is met and no mistake reviews are left over. */
    fun dayComplete(d: Long): Boolean {
        val log = total(d)
        if (log.tacticsSolved < dailyTarget) return false
        return if (d == today()) dueMistakes().isEmpty() else true
    }

    fun streak(): Int {
        var d = today()
        if (!dayComplete(d)) d -= 1
        var n = 0
        while (dayComplete(d)) { n++; d-- }
        if (n > bestStreak) bestStreak = n
        return n
    }

    @Synchronized
    fun recordTactic(theme: String, solved: Boolean) {
        val log = day()
        log.tacticsTried++
        if (solved) log.tacticsSolved++
        val t = themes.getOrPut(theme) { intArrayOf(0, 0) }
        t[1]++
        if (solved) t[0]++
        save()
    }

    private val intervals = intArrayOf(1, 3, 7, 14, 30, 60)

    @Synchronized
    fun review(m: Mistake, correct: Boolean) {
        m.reviews++
        m.updated = System.currentTimeMillis()
        if (correct) {
            m.box = (m.box + 1).coerceAtMost(intervals.size - 1)
            m.due = today() + intervals[m.box]
        } else {
            m.box = 0
            m.lapses++
            m.due = today() + 1
        }
        day().reviews++
        save()
    }

    @Synchronized
    fun addRatings(values: Map<String, Int>) {
        if (values.isEmpty()) return
        ratings.removeAll { it.day == today() }
        ratings += RatingPoint(today(), values)
        ratings.sortBy { it.day }
    }

    fun latestRating(key: String): Int? = ratings.lastOrNull { key in it.values }?.values?.get(key)

    fun firstRating(key: String): Int? = ratings.firstOrNull { key in it.values }?.values?.get(key)
}
