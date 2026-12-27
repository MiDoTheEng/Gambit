package com.midotheeng.gambit

import org.json.JSONArray
import org.json.JSONObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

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
    private val http = okhttp3.OkHttpClient.Builder()
        .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
        .build()
    private val JSON = "application/json".toMediaType()

    private class GitHubError(msg: String) : RuntimeException(msg)

    /** One GitHub API call (PATCH works properly through OkHttp). Errors carry GitHub's own reason. */
    private fun call(method: String, path: String, body: String? = null): String {
        val req = okhttp3.Request.Builder()
            .url(API + path)
            .header("Authorization", "Bearer ${Store.ghToken}")
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "Gambit")
            .method(method, body?.toRequestBody(JSON))
            .build()
        http.newCall(req).execute().use { r ->
            val text = r.body?.string() ?: ""
            if (r.isSuccessful) return text
            val reason = runCatching { JSONObject(text).optString("message") }.getOrNull().orEmpty()
            val scopes = r.header("X-OAuth-Scopes")
            throw GitHubError(
                when {
                    r.code == 401 -> t("التوكن غلط أو انتهى. اعمل توكن جديد.", "The token is wrong or expired. Create a new one.")
                    scopes != null && !scopes.split(",").map { it.trim() }.contains("gist") ->
                        t("التوكن ده مالوش صلاحية gist. اعمل توكن جديد وعلّم على gist.", "This token has no gist permission. Create a new one with gist ticked.")
                    r.code == 404 && path.startsWith("/gists") && method != "GET" ->
                        t("GitHub رفض: اتأكد إن التوكن Classic وعليه علامة gist.", "GitHub refused: make sure it's a classic token with gist ticked.")
                    else -> "GitHub ${r.code} $reason"
                }
            )
        }
    }

    private fun gistBody(content: String) = JSONObject()
        .put("description", "Gambit chess training progress (synced between devices)")
        .put("files", JSONObject().put(FILE, JSONObject().put("content", content)))

    /**
     * Every Gambit gist on the account, oldest first. Both devices always pick the oldest one,
     * so they can never end up writing to two different gists.
     */
    private fun allGists(): List<String> {
        val found = mutableListOf<Pair<String, String>>() // created_at to id
        var page = 1
        while (page <= 10) {
            val arr = JSONArray(call("GET", "/gists?per_page=100&page=$page"))
            for (i in 0 until arr.length()) {
                val g = arr.getJSONObject(i)
                if (g.optJSONObject("files")?.has(FILE) == true) found += g.optString("created_at") to g.getString("id")
            }
            if (arr.length() < 100) break
            page++
        }
        return found.sortedBy { it.first }.map { it.second }
    }

    private fun download(id: String): JSONObject? {
        val g = JSONObject(call("GET", "/gists/$id"))
        val f = g.optJSONObject("files")?.optJSONObject(FILE) ?: return null
        val text = if (f.optBoolean("truncated")) {
            val req = okhttp3.Request.Builder().url(f.getString("raw_url")).header("Authorization", "Bearer ${Store.ghToken}").build()
            http.newCall(req).execute().use { it.body?.string() ?: "" }
        } else f.optString("content")
        return if (text.isBlank()) null else JSONObject(text)
    }

    @Volatile private var running = false

    /** Download → merge → upload. Safe to call from any background thread. */
    fun sync(full: Boolean = true): Boolean {
        if (Store.ghToken.isBlank() || running) return false
        running = true
        syncing = true
        Store.bump()
        return try {
            // quick checks use the known gist; opening the app does the full search (also catches duplicates)
            var gists = if (!full && Store.gistId.isNotBlank()) listOf(Store.gistId) else allGists()
            val wasDirty = Store.dirty
            var hasMe = false
            // merge every copy that exists (normally just one); a failed download stops the sync,
            // because uploading without merging would drop the other device's changes
            for (id in gists) {
                val doc = runCatching { download(id) }.getOrElse { e ->
                    if (!full && e.message?.contains("404") == true) { gists = allGists(); null } else throw e
                } ?: continue
                if (doc.optJSONObject("devices")?.has(Store.deviceId) == true) hasMe = true
                merge(doc)
            }
            if (!full && gists.isNotEmpty() && gists.first() != Store.gistId) gists.forEach { id -> download(id)?.let { merge(it) } }
            // nothing new from this device and the cloud already has it: no upload needed
            if (!wasDirty && hasMe && gists.size == 1) {
                Store.save(changed = false)
                val others = Store.remoteDays.keys.size
                Store.cloudStatus = t("اتزامن ✓ ", "Synced ✓ ") +
                    java.text.SimpleDateFormat("d MMM HH:mm", java.util.Locale.US).format(java.util.Date()) +
                    (if (others > 0) t(" • مع ${others} جهاز تاني", " • with $others other device(s)") else t(" • لسه مفيش جهاز تاني", " • no other device yet"))
                return true
            }
            Store.dirty = false // anything changed from here on goes up next time
            val doc = snapshot().toString()
            val main = gists.firstOrNull()
            if (main == null) {
                val created = JSONObject(call("POST", "/gists", gistBody(doc).put("public", false).toString()))
                Store.gistId = created.getString("id")
            } else {
                call("PATCH", "/gists/$main", gistBody(doc).toString())
                Store.gistId = main
                // extra copies left by an earlier version: already merged above, remove them
                gists.drop(1).forEach { runCatching { call("DELETE", "/gists/$it") } }
            }
            Store.save(changed = false)
            val others = Store.remoteDays.keys.size
            Store.cloudStatus = t("اتزامن ✓ ", "Synced ✓ ") +
                java.text.SimpleDateFormat("d MMM HH:mm", java.util.Locale.US).format(java.util.Date()) +
                (if (others > 0) t(" • مع ${others} جهاز تاني", " • with $others other device(s)") else t(" • لسه مفيش جهاز تاني", " • no other device yet"))
            true
        } catch (e: Exception) {
            Store.dirty = true
            Store.cloudStatus = t("المزامنة وقفت: ", "Sync failed: ") + when (e) {
                is GitHubError -> e.message
                is java.net.UnknownHostException, is java.net.SocketTimeoutException -> t("مفيش نت", "no internet")
                else -> e.message ?: e.javaClass.simpleName
            }
            false
        } finally {
            running = false
            syncing = false
            Store.bump()
        }
    }

    // ---------- live sync while the app is open ----------
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    @Volatile var foreground = false
    @Volatile var syncing = false
        private set
    private const val PUSH_DELAY_MS = 4_000L   // send a change a few seconds after you make it
    private const val PULL_EVERY_MS = 45_000L  // and look for the other device's changes while open

    private val pushRunnable = Runnable { syncInBackground(onlyIfDirty = true, full = false) }
    private val pullRunnable = object : Runnable {
        override fun run() {
            if (!foreground) return
            syncInBackground(full = false)
            main.postDelayed(this, PULL_EVERY_MS)
        }
    }

    /** Called on every local save: batch changes for a few seconds, then upload. */
    fun changedLocally() {
        if (Store.ghToken.isBlank() || !foreground) return
        main.removeCallbacks(pushRunnable)
        main.postDelayed(pushRunnable, PUSH_DELAY_MS)
    }

    /** App on screen: get the latest right away, then check now and then. */
    fun appOpened() {
        foreground = true
        main.removeCallbacks(pullRunnable)
        syncInBackground()
        main.postDelayed(pullRunnable, PULL_EVERY_MS)
    }

    /** App left: stop checking and send anything not yet sent. */
    fun appClosed() {
        foreground = false
        main.removeCallbacks(pullRunnable)
        main.removeCallbacks(pushRunnable)
        syncInBackground(onlyIfDirty = true, full = false)
    }

    fun syncInBackground(onlyIfDirty: Boolean = false, full: Boolean = true) {
        if (Store.ghToken.isBlank()) return
        if (onlyIfDirty && !Store.dirty) return
        Thread { sync(full) }.start()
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
            .put("woodpecker", Woodpecker.syncJson())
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

        r.optJSONObject("woodpecker")?.let { Woodpecker.mergeFrom(it) }
        val best = r.optInt("bestStreak")
        if (best > Store.bestStreak) Store.bestStreak = best
    }
}
