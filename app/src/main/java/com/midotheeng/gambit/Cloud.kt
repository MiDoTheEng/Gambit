package com.midotheeng.gambit

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Keeps progress the same on every device through one private GitHub Gist.
 * Each sync is: download, merge with what's on this device, upload the result.
 * Runs when the app opens, when it goes to the background with changes, when a part of the plan is
 * finished, just before the daily reminder, and after a games sync. Nothing polls in between.
 *
 * Merge rules
 *  - daily counts and theme counts are kept per device and added up, so training on two devices the same day adds up
 *  - mistake cards and opening lines: the most recently reviewed copy wins
 *  - plan ticks, own notes, reminder and target settings: the newest change wins
 *  - games, ratings, finished lessons: union
 */
object Cloud {
    private const val FILE = "gambit-progress.json"
    private const val API = "https://api.github.com"

    private fun call(method: String, path: String, body: String? = null): String {
        val c = URL(API + path).openConnection() as HttpURLConnection
        c.requestMethod = if (method == "PATCH") "POST" else method
        if (method == "PATCH") c.setRequestProperty("X-HTTP-Method-Override", "PATCH") // fallback route only
        c.connectTimeout = 15000
        c.readTimeout = 30000
        c.setRequestProperty("Authorization", "Bearer ${Store.ghToken}")
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("User-Agent", "Gambit")
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toByteArray()) }
        }
        try {
            val code = c.responseCode
            if (code == 401) throw RuntimeException(t("التوكن غلط أو انتهى", "token is wrong or expired"))
            if (code !in 200..299) throw RuntimeException("GitHub HTTP $code")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    /** Android's HttpURLConnection refuses "PATCH", which GitHub needs to update a gist; set it directly. */
    private fun patch(path: String, body: String): String =
        runCatching { realPatch(path, body) }.getOrElse { call("PATCH", path, body) }

    private fun realPatch(path: String, body: String): String {
        val c = URL(API + path).openConnection() as HttpURLConnection
        runCatching { c.requestMethod = "PATCH" }.onFailure {
            // HttpURLConnection rejects PATCH on some versions; force it
            val f = HttpURLConnection::class.java.getDeclaredField("method")
            f.isAccessible = true
            f.set(c, "PATCH")
        }
        c.connectTimeout = 15000
        c.readTimeout = 30000
        c.setRequestProperty("Authorization", "Bearer ${Store.ghToken}")
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("User-Agent", "Gambit")
        c.setRequestProperty("Content-Type", "application/json")
        c.doOutput = true
        c.outputStream.use { it.write(body.toByteArray()) }
        try {
            val code = c.responseCode
            if (code == 401) throw RuntimeException(t("التوكن غلط أو انتهى", "token is wrong or expired"))
            if (code !in 200..299) throw RuntimeException("GitHub HTTP $code")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun gistBody(content: String) = JSONObject()
        .put("description", "Gambit chess training progress (synced between devices)")
        .put("files", JSONObject().put(FILE, JSONObject().put("content", content)))

    /** Finds the gist, creating it the first time. */
    private fun findGist(): String? {
        if (Store.gistId.isNotBlank()) return Store.gistId
        var page = 1
        while (page <= 5) {
            val arr = JSONArray(call("GET", "/gists?per_page=100&page=$page"))
            for (i in 0 until arr.length()) {
                val g = arr.getJSONObject(i)
                if (g.optJSONObject("files")?.has(FILE) == true) {
                    Store.gistId = g.getString("id"); return Store.gistId
                }
            }
            if (arr.length() < 100) break
            page++
        }
        return null
    }

    private fun download(id: String): JSONObject? {
        val g = JSONObject(call("GET", "/gists/$id"))
        val f = g.optJSONObject("files")?.optJSONObject(FILE) ?: return null
        val text = if (f.optBoolean("truncated")) {
            val c = URL(f.getString("raw_url")).openConnection() as HttpURLConnection
            c.setRequestProperty("Authorization", "Bearer ${Store.ghToken}")
            try { c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
        } else f.optString("content")
        return if (text.isBlank()) null else JSONObject(text)
    }

    @Volatile private var running = false

    /** Download → merge → upload. Safe to call from any background thread. */
    fun sync(): Boolean {
        if (Store.ghToken.isBlank() || running) return false
        running = true
        return try {
            var id = findGist()
            // a failed download must stop here: uploading without merging would drop the other device's changes
            val remote = id?.let { download(it) }
            if (remote != null) merge(remote)
            Store.dirty = false // anything changed from here on goes up next time
            val doc = snapshot().toString()
            if (id == null) {
                val created = JSONObject(call("POST", "/gists", gistBody(doc).put("public", false).toString()))
                id = created.getString("id")
                Store.gistId = id
            } else {
                patch("/gists/$id", gistBody(doc).toString())
            }
            Store.save(changed = false)
            Store.cloudStatus = t("اتزامن ✓ ", "Synced ✓ ") +
                java.text.SimpleDateFormat("d MMM HH:mm", java.util.Locale.US).format(java.util.Date())
            true
        } catch (e: Exception) {
            Store.dirty = true
            Store.cloudStatus = t("المزامنة وقفت: ", "Sync failed: ") + (e.message ?: "")
            if (e.message?.contains("404") == true) Store.gistId = ""
            false
        } finally {
            running = false
        }
    }

    fun syncInBackground(onlyIfDirty: Boolean = false) {
        if (Store.ghToken.isBlank()) return
        if (onlyIfDirty && !Store.dirty) return
        Thread { sync() }.start()
    }

    // ---------------- document ----------------

    private fun daysJson(m: Map<Long, DayLog>) = JSONObject().apply {
        m.forEach { (k, v) -> if (v.tacticsTried > 0 || v.reviews > 0) put(k.toString(), JSONArray(listOf(v.tacticsSolved, v.tacticsTried, v.reviews))) }
    }

    private fun themesJson(m: Map<String, IntArray>) = JSONObject().apply {
        m.forEach { (k, v) -> put(k, JSONArray(listOf(v[0], v[1]))) }
    }

    /** Other devices' counts, kept in this device's own file so they show offline too. */
    fun writeRemoteDevices(): JSONObject = JSONObject().apply {
        (Store.remoteDays.keys + Store.remoteThemes.keys).forEach { dev ->
            put(dev, JSONObject()
                .put("days", daysJson(Store.remoteDays[dev] ?: emptyMap()))
                .put("themes", themesJson(Store.remoteThemes[dev] ?: emptyMap())))
        }
    }

    /** Reads a {device: {days, themes}} object into the remote maps, skipping [mine]. */
    fun readDevices(o: JSONObject, mine: String?) {
        o.keys().forEach { dev ->
            if (dev == mine) return@forEach
            val d = o.getJSONObject(dev)
            val days = mutableMapOf<Long, DayLog>()
            d.optJSONObject("days")?.let { j ->
                j.keys().forEach { k -> val v = j.getJSONArray(k); days[k.toLong()] = DayLog(v.optInt(0), v.optInt(1), v.optInt(2)) }
            }
            val themes = mutableMapOf<String, IntArray>()
            d.optJSONObject("themes")?.let { j ->
                j.keys().forEach { k -> val v = j.getJSONArray(k); themes[k] = intArrayOf(v.optInt(0), v.optInt(1)) }
            }
            Store.remoteDays[dev] = days
            Store.remoteThemes[dev] = themes
        }
    }

    private fun snapshot(): JSONObject = synchronized(Store) {
        val devices = writeRemoteDevices()
        devices.put(Store.deviceId, JSONObject().put("days", daysJson(Store.days)).put("themes", themesJson(Store.themes)))
        JSONObject()
            .put("v", 1)
            .put("devices", devices)
            .put("mistakes", JSONArray().apply { Store.mistakes.forEach { put(it.toJson()) } })
            .put("games", JSONArray().apply { Store.games.forEach { put(it.toJson()) } })
            .put("ratings", JSONArray().apply {
                Store.ratings.forEach { p -> put(JSONObject().put("d", p.day).put("v", JSONObject(p.values as Map<*, *>))) }
            })
            .put("lessons", JSONArray(Store.doneLessons.toList()))
            .put("lines", JSONObject().apply {
                Store.lineState.forEach { (k, v) -> put(k, JSONArray(listOf(v[0], v[1], v.getOrElse(2) { 0L }))) }
            })
            .put("plan", JSONObject(Store.planLog as Map<*, *>))
            .put("notes", JSONArray().apply { Store.notes.forEach { put(it.toJson()) } })
            .put("settings", JSONObject().put("at", Store.settingsAt).put("reminderOn", Store.reminderOn)
                .put("reminderMin", Store.reminderMin).put("target", Store.dailyTarget).put("difficulty", Store.difficulty))
            .put("bestStreak", Store.bestStreak)
    }

    private fun merge(r: JSONObject) = synchronized(Store) {
        r.optJSONObject("devices")?.let { readDevices(it, Store.deviceId) }

        r.optJSONArray("mistakes")?.let { a ->
            val local = Store.mistakes.associateBy { it.id }.toMutableMap()
            for (i in 0 until a.length()) {
                val m = runCatching { Mistake.from(a.getJSONObject(i)) }.getOrNull() ?: continue
                val mine = local[m.id]
                if (mine == null || m.updated > mine.updated) local[m.id] = m
            }
            Store.mistakes.clear(); Store.mistakes += local.values
        }

        r.optJSONArray("games")?.let { a ->
            val local = Store.games.associateBy { it.id }.toMutableMap()
            for (i in 0 until a.length()) {
                val g = runCatching { GameRec.from(a.getJSONObject(i)) }.getOrNull() ?: continue
                val mine = local[g.id]
                if (mine == null) local[g.id] = g
                else {
                    if (g.mistakes > mine.mistakes) mine.mistakes = g.mistakes
                    if (mine.moves.isBlank() && g.moves.isNotBlank()) { mine.moves = g.moves; mine.startFen = g.startFen }
                    if (mine.whiteName.isBlank() && g.whiteName.isNotBlank()) {
                        mine.whiteName = g.whiteName; mine.blackName = g.blackName; mine.whiteElo = g.whiteElo; mine.blackElo = g.blackElo
                    }
                }
            }
            Store.games.clear(); Store.games += local.values.sortedByDescending { it.date }.take(200)
        }

        r.optJSONArray("ratings")?.let { a ->
            val byDay = Store.ratings.associateBy { it.day }.toMutableMap()
            for (i in 0 until a.length()) {
                val p = a.getJSONObject(i)
                val day = p.getLong("d")
                val vals = mutableMapOf<String, Int>()
                p.getJSONObject("v").let { v -> v.keys().forEach { vals[it] = v.getInt(it) } }
                byDay[day] = RatingPoint(day, vals + (byDay[day]?.values ?: emptyMap()))
            }
            Store.ratings.clear(); Store.ratings += byDay.values.sortedBy { it.day }
        }

        r.optJSONArray("lessons")?.let { a -> for (i in 0 until a.length()) Store.doneLessons += a.getString(i) }

        r.optJSONObject("lines")?.let { l ->
            l.keys().forEach { k ->
                val v = l.getJSONArray(k)
                val theirs = longArrayOf(v.getLong(0), v.getLong(1), v.optLong(2))
                val mine = Store.lineState[k]
                if (mine == null || theirs[2] > mine.getOrElse(2) { 0L }) Store.lineState[k] = theirs
            }
        }

        r.optJSONObject("plan")?.let { p ->
            p.keys().forEach { k ->
                val theirs = p.getLong(k)
                if (kotlin.math.abs(theirs) > kotlin.math.abs(Store.planLog[k] ?: 0L)) Store.planLog[k] = theirs
            }
        }

        r.optJSONArray("notes")?.let { a ->
            val local = Store.notes.associateBy { it.id }.toMutableMap()
            for (i in 0 until a.length()) {
                val n = runCatching { GameNote.from(a.getJSONObject(i)) }.getOrNull() ?: continue
                val mine = local[n.id]
                if (mine == null || n.updated > mine.updated) local[n.id] = n
            }
            Store.notes.clear(); Store.notes += local.values.sortedBy { it.updated }
        }

        r.optJSONObject("settings")?.let { s ->
            if (s.optLong("at") > Store.settingsAt) {
                Store.reminderOn = s.optBoolean("reminderOn", Store.reminderOn)
                Store.reminderMin = s.optInt("reminderMin", Store.reminderMin)
                Store.dailyTarget = s.optInt("target", Store.dailyTarget)
                Store.difficulty = s.optString("difficulty", Store.difficulty)
                Store.settingsAt = s.optLong("at")
                Reminders.schedule(Store.app)
            }
        }

        val best = r.optInt("bestStreak")
        if (best > Store.bestStreak) Store.bestStreak = best
    }
}
