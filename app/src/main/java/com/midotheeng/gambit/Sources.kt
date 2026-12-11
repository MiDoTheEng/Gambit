package com.midotheeng.gambit

import com.midotheeng.gambit.chess.Move
import com.midotheeng.gambit.chess.Pgn
import com.midotheeng.gambit.chess.Position
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneId

object Net {
    private const val UA = "Gambit/1.0 (personal chess trainer; github.com/MiDoTheEng/gambit)"

    fun get(url: String, accept: String = "application/json"): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 30000
        c.setRequestProperty("User-Agent", UA)
        c.setRequestProperty("Accept", accept)
        try {
            val code = c.responseCode
            if (code !in 200..299) throw RuntimeException("HTTP $code")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
}

/** A full game ready for analysis. */
class FullGame(val rec: GameRec, val start: Position, val moves: List<Move>)

object Sources {
    private fun epochDay(ms: Long): Long =
        Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

    fun lichessGames(user: String, max: Int = 20): List<FullGame> {
        if (user.isBlank()) return emptyList()
        val url = "https://lichess.org/api/games/user/${Net.enc(user)}?max=$max" +
            "&perfType=blitz,rapid,classical,correspondence&moves=true&tags=false&clocks=false&evals=false&opening=false"
        val body = Net.get(url, "application/x-ndjson")
        val out = mutableListOf<FullGame>()
        for (line in body.lines()) {
            if (line.isBlank()) continue
            val o = runCatching { JSONObject(line) }.getOrNull() ?: continue
            if (o.optString("variant") != "standard") continue
            val players = o.getJSONObject("players")
            val w = players.optJSONObject("white")
            val b = players.optJSONObject("black")
            val wName = w?.optJSONObject("user")?.optString("name") ?: "AI"
            val bName = b?.optJSONObject("user")?.optString("name") ?: "AI"
            val userWhite = wName.equals(user, true)
            if (!userWhite && !bName.equals(user, true)) continue
            val winner = o.optString("winner", "")
            val result = when {
                winner.isEmpty() -> "D"
                (winner == "white") == userWhite -> "W"
                else -> "L"
            }
            val start = o.optString("initialFen").takeIf { it.isNotBlank() }?.let { Position.fromFen(it) } ?: Position.start()
            val sans = o.optString("moves").split(" ").filter { it.isNotBlank() }
            val moves = Pgn.replay(start, sans)
            val id = "li:" + o.getString("id")
            val opp = if (userWhite) bName else wName
            out += FullGame(
                GameRec(id, "Lichess", "https://lichess.org/" + o.getString("id"), epochDay(o.optLong("createdAt")),
                    opp, userWhite, result, o.optString("speed")),
                start, moves,
            )
        }
        return out
    }

    fun chesscomGames(user: String, max: Int = 20): List<FullGame> {
        if (user.isBlank()) return emptyList()
        val u = user.lowercase()
        val archives = JSONObject(Net.get("https://api.chess.com/pub/player/${Net.enc(u)}/games/archives"))
            .optJSONArray("archives") ?: JSONArray()
        val out = mutableListOf<FullGame>()
        var i = archives.length() - 1
        while (i >= 0 && out.size < max && i >= archives.length() - 3) {
            val games = JSONObject(Net.get(archives.getString(i))).optJSONArray("games") ?: JSONArray()
            for (j in games.length() - 1 downTo 0) {
                if (out.size >= max) break
                val g = games.getJSONObject(j)
                if (g.optString("rules") != "chess") continue
                val tc = g.optString("time_class")
                if (tc == "bullet") continue
                val pgn = g.optString("pgn")
                if (pgn.isBlank()) continue
                val w = g.getJSONObject("white")
                val b = g.getJSONObject("black")
                val userWhite = w.optString("username").equals(user, true)
                val me = if (userWhite) w else b
                val result = when (me.optString("result")) {
                    "win" -> "W"
                    "agreed", "repetition", "stalemate", "insufficient", "50move", "timevsinsufficient" -> "D"
                    else -> "L"
                }
                val fen = Pgn.header(pgn, "FEN")
                val start = if (fen != null) Position.fromFen(fen) else Position.start()
                val moves = Pgn.replay(start, Pgn.sanTokens(pgn))
                val url = g.optString("url")
                val id = "cc:" + (g.optString("uuid").ifBlank { url.substringAfterLast('/') })
                out += FullGame(
                    GameRec(id, "Chess.com", url, epochDay(g.optLong("end_time") * 1000),
                        (if (userWhite) b else w).optString("username"), userWhite, result, tc),
                    start, moves,
                )
            }
            i--
        }
        return out
    }

    /** Current ratings from both sites, keyed like "li_rapid", "cc_rapid", "li_puzzle". */
    fun ratings(lichess: String, chesscom: String): Map<String, Int> {
        val out = mutableMapOf<String, Int>()
        if (lichess.isNotBlank()) runCatching {
            val perfs = JSONObject(Net.get("https://lichess.org/api/user/${Net.enc(lichess)}")).optJSONObject("perfs")
            for (k in listOf("blitz", "rapid", "classical", "puzzle")) {
                val p = perfs?.optJSONObject(k) ?: continue
                if (p.optInt("games") > 0) out["li_$k"] = p.optInt("rating")
            }
        }
        if (chesscom.isNotBlank()) runCatching {
            val s = JSONObject(Net.get("https://api.chess.com/pub/player/${Net.enc(chesscom.lowercase())}/stats"))
            for (k in listOf("blitz", "rapid", "daily")) {
                s.optJSONObject("chess_$k")?.optJSONObject("last")?.optInt("rating")?.takeIf { it > 0 }?.let { out["cc_$k"] = it }
            }
            s.optJSONObject("tactics")?.optJSONObject("highest")?.optInt("rating")?.takeIf { it > 0 }?.let { out["cc_tactics"] = it }
        }
        return out
    }
}

/** A Lichess puzzle: the position to solve and the full solution line (UCI). */
class Puzzle(val id: String, val rating: Int, val themes: List<String>, val start: Position, val solution: List<String>)

object Puzzles {
    fun next(theme: String, difficulty: String): Puzzle {
        val angle = if (theme == "mix") "" else "angle=${Net.enc(theme)}&"
        val o = JSONObject(Net.get("https://lichess.org/api/puzzle/next?${angle}difficulty=$difficulty"))
        val game = o.getJSONObject("game")
        val pz = o.getJSONObject("puzzle")
        val sol = pz.getJSONArray("solution").let { a -> List(a.length()) { a.getString(it) } }
        val sans = game.optString("pgn").split(" ").filter { it.isNotBlank() }
        // The game moves lead to the puzzle position; fall back to initialPly if needed.
        var pos = Position.start()
        for (m in Pgn.replay(pos, sans)) pos = pos.play(m)
        if (pos.parseUci(sol.first()) == null) {
            pos = Position.start()
            val ply = pz.optInt("initialPly")
            for ((n, m) in Pgn.replay(Position.start(), sans).withIndex()) {
                if (n > ply) break
                pos = pos.play(m)
            }
        }
        val themes = pz.optJSONArray("themes")?.let { a -> List(a.length()) { a.getString(it) } } ?: emptyList()
        return Puzzle(pz.getString("id"), pz.optInt("rating"), themes, pos, sol)
    }
}
