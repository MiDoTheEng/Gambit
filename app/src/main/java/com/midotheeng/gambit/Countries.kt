package com.midotheeng.gambit

import org.json.JSONObject

/**
 * Players' countries from their public profiles (Chess.com and Lichess), shown as flags on the
 * game review, the GIF and the picture. Looked up once per player and kept with the game.
 */
object Countries {
    private val cache = mutableMapOf<String, String>() // "site:name" -> code ("-" = none)

    /** Emoji flag for an ISO code; England/Scotland/Wales use their own flags. */
    fun flag(code: String): String {
        val c = code.uppercase()
        fun tag(sub: String): String {
            val sb = StringBuilder("\uD83C\uDFF4") // black flag
            for (ch in sub.lowercase()) sb.appendCodePoint(0xE0000 + ch.code)
            sb.appendCodePoint(0xE007F)
            return sb.toString()
        }
        return when {
            c == "GB-ENG" || c == "XE" -> tag("gbeng")
            c == "GB-SCT" || c == "XS" -> tag("gbsct")
            c == "GB-WLS" || c == "XW" -> tag("gbwls")
            c.length == 2 && c.all { it in 'A'..'Z' } && c != "XX" ->
                String(Character.toChars(0x1F1E6 + (c[0] - 'A'))) + String(Character.toChars(0x1F1E6 + (c[1] - 'A')))
            else -> ""
        }
    }

    private fun lookup(site: String, name: String): String {
        if (name.isBlank() || name == "AI" || name == "?") return "-"
        val key = "$site:${name.lowercase()}"
        cache[key]?.let { return it }
        val code = runCatching {
            when (site) {
                "Chess.com" -> JSONObject(Net.get("https://api.chess.com/pub/player/${Net.enc(name.lowercase())}"))
                    .optString("country").substringAfterLast('/')
                "Lichess" -> JSONObject(Net.get("https://lichess.org/api/user/${Net.enc(name)}")).optJSONObject("profile")
                    ?.let { p -> p.optString("flag").ifBlank { p.optString("country") } } ?: ""
                else -> ""
            }
        }.getOrDefault("").ifBlank { "-" }
        cache[key] = code
        return code
    }

    /** Fills in both players' countries if not looked up yet (network; call off the main thread). */
    fun fill(rec: GameRec): Boolean {
        if (rec.site != "Chess.com" && rec.site != "Lichess") return false
        var changed = false
        if (rec.whiteCountry.isBlank()) { rec.whiteCountry = lookup(rec.site, rec.name(true)); changed = true }
        if (rec.blackCountry.isBlank()) { rec.blackCountry = lookup(rec.site, rec.name(false)); changed = true }
        if (changed) Store.save()
        return changed
    }
}
