package com.midotheeng.gambit

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.midotheeng.gambit.chess.Engine
import com.midotheeng.gambit.chess.MistakeFinder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

object EngineFile {
    fun get(ctx: Context): File? =
        File(ctx.applicationInfo.nativeLibraryDir, "libstockfish.so").takeIf { it.exists() }
}

/**
 * Pulls new games from Lichess + Chess.com, runs Stockfish over them and turns the
 * user's mistakes into review cards. Runs on demand, and once a day only while charging.
 */
class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        Store.init(applicationContext)
        val maxGames = 12
        try {
            progress(t("بجيب الماتشات…", "Fetching games…"))
            val errors = mutableListOf<String>()
            val fetched = mutableListOf<FullGame>()
            runCatching { fetched += Sources.lichessGames(Store.lichessUser) }.onFailure { errors += "Lichess" }
            runCatching { fetched += Sources.chesscomGames(Store.chesscomUser) }.onFailure { errors += "Chess.com" }

            val known = synchronized(Store) { Store.games.associateBy { it.id } }
            val fresh = fetched.filter { it.rec.id !in known }
            synchronized(Store) {
                // older records saved before reviews existed: give them their moves
                fetched.forEach { g ->
                    known[g.rec.id]?.let { k ->
                        if (k.moves.isBlank()) { k.moves = g.rec.moves; k.startFen = g.rec.startFen }
                        if (k.whiteName.isBlank()) { k.whiteName = g.rec.whiteName; k.blackName = g.rec.blackName; k.whiteElo = g.rec.whiteElo; k.blackElo = g.rec.blackElo }
                    }
                }
                fresh.forEach { Store.games += it.rec }
                Store.games.sortByDescending { it.date }
                while (Store.games.size > 200) Store.games.removeAt(Store.games.size - 1)
            }

            // analyse the newest games that haven't been analysed yet
            val pending = fetched
                .filter { (known[it.rec.id]?.mistakes ?: it.rec.mistakes) < 0 && it.moves.size >= 10 }
                .sortedByDescending { it.rec.date }
                .take(maxGames)

            var added = 0
            // repertoire check needs no engine: where did I leave my openings?
            synchronized(Store) {
                fetched.forEach { g ->
                    val d = Openings.deviation(g.start, g.moves, g.rec.userWhite) ?: return@forEach
                    val id = "${g.rec.id}:book"
                    if (Store.mistakes.none { it.id == id }) {
                        Store.mistakes += Mistake(
                            id = id, site = g.rec.site,
                            gameUrl = if (g.rec.site == "Lichess") "${g.rec.url}#${d.ply + 1}" else g.rec.url,
                            opponent = g.rec.opponent, date = g.rec.date, fen = d.fen,
                            bestUci = d.expectedUci, bestSan = d.expectedSan, playedUci = d.playedUci,
                            playedSan = d.playedSan, cpBefore = 0, cpAfter = 0, blunder = false,
                            phase = "opening", userWhite = g.rec.userWhite, moveNo = d.ply / 2 + 1, kind = "book",
                        )
                        added++
                    }
                }
            }
            val bin = EngineFile.get(applicationContext)
            if (pending.isNotEmpty() && bin != null) {
                Engine(bin, Store.analysisMs).use { engine ->
                    pending.forEachIndexed { gi, g ->
                        engine.newGame()
                        val side = if (g.rec.userWhite) 1 else -1
                        val found = MistakeFinder.find(g.start, g.moves, side, engine, 6) { d, tot ->
                            setProgressAsync(workDataOf("p" to t("بحلل ماتش ${gi + 1} من ${pending.size} • نقلة $d/$tot", "Analysing game ${gi + 1} of ${pending.size} • move $d/$tot")))
                        }
                        synchronized(Store) {
                            found.forEach { f ->
                                val id = "${g.rec.id}:${f.ply}"
                                if (Store.mistakes.none { it.id == id }) {
                                    Store.mistakes += Mistake(
                                        id = id, site = g.rec.site,
                                        gameUrl = if (g.rec.site == "Lichess") "${g.rec.url}#${f.ply + 1}" else g.rec.url,
                                        opponent = g.rec.opponent, date = g.rec.date, fen = f.fen,
                                        bestUci = f.bestUci, bestSan = f.bestSan, playedUci = f.playedUci,
                                        playedSan = f.playedSan, cpBefore = f.cpBefore, cpAfter = f.cpAfter,
                                        blunder = f.blunder, phase = f.phase, userWhite = g.rec.userWhite,
                                        moveNo = f.ply / 2 + 1,
                                    )
                                    added++
                                }
                            }
                            Store.games.find { it.id == g.rec.id }?.mistakes = found.size
                        }
                        Store.save()
                    }
                }
            }

            progress(t("بجيب التقييمات…", "Fetching ratings…"))
            val r = Sources.ratings(Store.lichessUser, Store.chesscomUser)
            synchronized(Store) { Store.addRatings(r) }

            Store.lastSync = System.currentTimeMillis()
            Store.syncMessage = buildString {
                append(t("${fresh.size} ماتش جديد • $added غلطة اتضافت للمراجعة", "${fresh.size} new games • $added mistakes added for review"))
                if (bin == null && pending.isNotEmpty()) append(t(" • المحرك مش موجود على الجهاز ده", " • engine not available on this device"))
                if (errors.isNotEmpty()) append(t(" • تعذّر الاتصال بـ ${errors.joinToString(" و ")}", " • couldn't reach ${errors.joinToString(" and ")}"))
            }
            Store.save()
            runCatching { Cloud.sync() }
            Result.success()
        } catch (e: Exception) {
            Store.syncMessage = t("حصلت مشكلة في المزامنة: ${e.message}", "Sync failed: ${e.message}")
            Result.retry()
        }
    }

    private suspend fun progress(s: String) = setProgress(workDataOf("p" to s))

    companion object {
        const val MANUAL = "sync-now"
        private const val DAILY = "sync-daily"

        fun runNow(ctx: Context) {
            val req = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(ctx).enqueueUniqueWork(MANUAL, ExistingWorkPolicy.KEEP, req)
        }

        /** Daily sync only while charging and online, so analysis never costs battery. */
        fun schedule(ctx: Context) {
            val wm = WorkManager.getInstance(ctx)
            if (!Store.autoSync) { wm.cancelUniqueWork(DAILY); return }
            val req = PeriodicWorkRequestBuilder<SyncWorker>(1, TimeUnit.DAYS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiresCharging(true)
                        .setRequiredNetworkType(NetworkType.UNMETERED)
                        .build()
                ).build()
            wm.enqueueUniquePeriodicWork(DAILY, ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}
