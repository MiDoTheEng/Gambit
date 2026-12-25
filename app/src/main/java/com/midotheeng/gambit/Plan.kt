package com.midotheeng.gambit

import java.time.DayOfWeek
import java.time.LocalDate

/** Something to study from. [by] says who made it and how long it is. */
data class Source(val title: String, val by: String, val url: String)

/** One timed part of the day's session. */
data class Step(
    val id: String,
    val title: String,
    val minutes: Int,
    val how: String,
    val sources: List<Source>,
)

/** What you wrote yourself about a game, before opening the engine. */
data class GameNote(
    val id: String,
    val day: Long,
    val turning: String,   // where the game turned
    val thinking: String,  // what I was thinking
    val type: String,      // tactic / opening / endgame / plan / time
    val updated: Long,
    val deleted: Boolean = false, // kept as a marker so a delete reaches the other device too
) {
    fun toJson() = org.json.JSONObject().put("id", id).put("day", day).put("turning", turning)
        .put("thinking", thinking).put("type", type).put("updated", updated).put("deleted", deleted)

    companion object {
        fun from(o: org.json.JSONObject) = GameNote(
            o.getString("id"), o.optLong("day"), o.optString("turning"), o.optString("thinking"),
            o.optString("type", "tactic"), o.optLong("updated"), o.optBoolean("deleted"),
        )
    }
}

/**
 * The weekly plan (from the Takkat Chess training-schedule video): about 25% tactics, 40% study,
 * 20% play and the rest analysing your own games, plus one classical game a week.
 * An hour can't hold all four parts, so study days and game days alternate.
 */
object Plan {
    /** First day of week 1 (Saturday). Weeks run Saturday to Friday. */
    private val START = LocalDate.of(2026, 12, 26).toEpochDay()

    enum class Topic { TACTICS, ENDGAME, OPENING, THINKING }

    val noteTypes get() = listOf(
        "tactic" to t("تكتيك / قطعة سايبة", "Tactic / hung piece"),
        "opening" to t("افتتاح", "Opening"),
        "endgame" to t("نهاية", "Endgame"),
        "plan" to t("خطة", "Plan"),
        "time" to t("وقت", "Time"),
    )

    // ---------------- sources ----------------

    private const val PL = "https://www.youtube.com/playlist?list="
    private fun vids(n: Int) = t("Takkat Chess • $n فيديو • عربي", "Takkat Chess • $n videos • Arabic")

    private val lichessPractice get() = Source(t("تمارين Lichess التفاعلية", "Lichess interactive practice"), t("مجاني", "Free"), "https://lichess.org/practice")

    val tacticsSources get() = listOf(
        Source(t("كورس نقار الخشب", "The Woodpecker Method"), vids(18), PL + "PL3CAr9hfToBex8BaK-hOS-8VZoPBGyErH"),
        Source(t("التعرف على الأنماط", "Pattern recognition"), vids(11), PL + "PL3CAr9hfToBdkp7b2kdInpH57InNuoDvK"),
        Source(t("ألغاز Lichess حسب النوع", "Lichess puzzles by theme"), t("مجاني", "Free"), "https://lichess.org/training/themes"),
    )

    fun topicSources(tp: Topic): List<Source> = when (tp) {
        Topic.TACTICS -> listOf(
            Source(t("الوقاية من البلاندر", "Preventing blunders"), vids(2), PL + "PL3CAr9hfToBejEutd-H6cXRM0pi2hp6-K"),
            Source(t("تعلم التاكتيكس في الشطرنج", "Learn chess tactics"), vids(6), PL + "PL3CAr9hfToBcy2I-faQjAGlI1bfNwFQgf"),
            lichessPractice,
        )
        Topic.ENDGAME -> listOf(
            Source(t("كورس النهايات الكامل (كتاب Silman)", "Complete endgame course (Silman's book)"), vids(10), PL + "PL3CAr9hfToBfWza4s60yC3Gec8yez1wcR"),
            lichessPractice,
        )
        Topic.OPENING -> listOf(
            Source(t("كورس الافتتاح الإيطالي", "The Italian Game"), vids(1), PL + "PL3CAr9hfToBcmUlBrPHNJjgFvRS159ycJ"),
            Source(t("مستكشف الافتتاحيات", "Opening explorer"), "Lichess", "https://lichess.org/analysis#explorer"),
        )
        Topic.THINKING -> listOf(
            Source(t("الشطرنج المنطقي نقلة بنقلة", "Logical Chess, move by move"), vids(11), PL + "PL3CAr9hfToBeBxLpjy283GduwAVVDRHFk"),
            Source(t("ارفع تقييمك (Pump Up Your Rating)", "Pump Up Your Rating"), vids(8), PL + "PL3CAr9hfToBd2_R0Ux6uquO2SkhomkX0X"),
            Source("Mastering Chess Strategy", vids(23), PL + "PL3CAr9hfToBeA4dKedFYM-R4QafejYlTd"),
        )
    }

    val playSources get() = listOf(
        Source(t("العب على Lichess", "Play on Lichess"), t("مجاني", "Free"), "https://lichess.org/"),
        Source(t("العب على Chess.com", "Play on Chess.com"), t("مجاني", "Free"), "https://www.chess.com/play/online"),
    )

    val analysisSources get() = buildList {
        if (Store.lichessUser.isNotBlank())
            add(Source(t("ماتشاتك على Lichess", "Your Lichess games"), "@${Store.lichessUser}", "https://lichess.org/@/${Store.lichessUser}/all"))
        if (Store.chesscomUser.isNotBlank())
            add(Source(t("ماتشاتك على Chess.com", "Your Chess.com games"), "@${Store.chesscomUser}", "https://www.chess.com/games/archive/${Store.chesscomUser.lowercase()}"))
        add(Source(t("لوحة التحليل", "Analysis board"), t("اقفل المحرك في الأول", "Keep the engine off at first"), "https://lichess.org/analysis"))
    }

    val scheduleVideo get() = Source(t("فيديو الجدول التدريبي", "The training-schedule video"), "Takkat Chess", "https://www.youtube.com/watch?v=8XDIZK7BEMw")

    // ---------------- this week's topic ----------------

    /** 1-based week of the plan. */
    fun week(d: Long = today()): Int = if (d < START) 1 else ((d - START) / 7).toInt() + 1

    fun topicName(tp: Topic) = when (tp) {
        Topic.TACTICS -> t("التكتيك ومنع الغلطات", "Tactics and blunder-proofing")
        Topic.ENDGAME -> t("النهايات", "Endgames")
        Topic.OPENING -> t("الافتتاح الإيطالي", "The Italian Game")
        Topic.THINKING -> t("طريقة التفكير والخطط", "Thinking and planning")
    }

    /** Weeks 1-3 are fixed; from week 4 it follows the mistakes you make most. */
    fun topic(d: Long = today()): Topic = when (week(d)) {
        1 -> Topic.TACTICS
        2 -> Topic.ENDGAME
        3 -> Topic.OPENING
        else -> weakest()
    }

    private fun weakest(): Topic = synchronized(Store) {
        val n = mutableMapOf<Topic, Int>()
        fun add(tp: Topic, k: Int = 1) { n[tp] = (n[tp] ?: 0) + k }
        val since = today() - 30
        Store.notes.filter { !it.deleted && it.day >= since }.forEach {
            // your own analysis counts double
            add(when (it.type) { "tactic" -> Topic.TACTICS; "opening" -> Topic.OPENING; "endgame" -> Topic.ENDGAME; else -> Topic.THINKING }, 2)
        }
        Store.mistakes.filter { it.date >= since }.forEach {
            add(when (it.phase) { "opening" -> Topic.OPENING; "endgame" -> Topic.ENDGAME; else -> Topic.TACTICS })
        }
        n.maxByOrNull { it.value }?.key ?: Topic.THINKING
    }

    // ---------------- the day ----------------

    fun isStudyDay(dow: DayOfWeek) = dow == DayOfWeek.MONDAY || dow == DayOfWeek.WEDNESDAY || dow == DayOfWeek.FRIDAY

    fun dayTitle(d: Long = today()): String {
        val dow = LocalDate.ofEpochDay(d).dayOfWeek
        return when {
            dow == DayOfWeek.SUNDAY -> t("يوم الدور الكلاسيك", "Classical game day")
            isStudyDay(dow) -> t("يوم مذاكرة", "Study day")
            else -> t("يوم لعب وتحليل", "Play and analyse day")
        }
    }

    fun steps(d: Long = today()): List<Step> {
        val dow = LocalDate.ofEpochDay(d).dayOfWeek
        val analyse = t("من غير محرك الأول: فين اتقلب الدور؟ كنت بفكر في إيه؟ الغلطة نوعها إيه؟ سجّلها، وبعدين افتح المحرك وقارن.", "No engine at first: where did the game turn? What were you thinking? What kind of mistake was it? Write it down, then open the engine and compare.")
        if (dow == DayOfWeek.SUNDAY) return listOf(
            Step("classical", t("دور كلاسيك 30+10", "One 30+10 classical game"), 75, t("دور واحد بتركيز كامل. قبل كل نقلة: هو بيهدد إيه؟ ونقلتي بتسيب حاجة؟", "One game with full focus. Before every move: what is the threat? Does my move leave anything hanging?"), playSources),
            Step("analysis", t("حلّل الدور", "Analyse the game"), 45, analyse, analysisSources),
        )
        val tactics = Step("tactics", t("تكتيك وحساب", "Tactics and calculation"), 15, t("احسب لآخر الخط قبل ما تحرك. الدقة أهم من السرعة.", "Calculate the whole line before you move. Accuracy over speed."), tacticsSources)
        if (isStudyDay(dow)) {
            val tp = topic(d)
            return listOf(
                tactics,
                Step("course", t("كورس: ${topicName(tp)}", "Study: ${topicName(tp)}"), 45, t("وقّف الفيديو قبل كل نقلة وخمّنها. كمّل من مكان ما وقفت المرة اللي فاتت.", "Pause before each move and guess it. Pick up where you stopped last time."), topicSources(tp)),
            )
        }
        return listOf(
            tactics,
            Step("play", t("دور رابيد 10 دقايق", "One 10-minute rapid game"), 25, t("دور واحد بتركيز. بلاش بوليت وبليتز.", "One focused game. No bullet or blitz."), playSources),
            Step("analysis", t("حلّل الدور", "Analyse the game"), 20, analyse, analysisSources),
        )
    }

    fun minutes(d: Long = today()) = steps(d).sumOf { it.minutes }

    // ---------------- done ----------------

    fun key(id: String, d: Long = today()) = "$d:$id"

    /** Positive time = done, negative = unticked; the later one wins between devices. */
    fun done(id: String, d: Long = today()): Boolean = (Store.planLog[key(id, d)] ?: 0L) > 0

    fun setDone(key: String, on: Boolean) {
        synchronized(Store) { Store.planLog[key] = System.currentTimeMillis() * (if (on) 1 else -1) }
        Store.save()
        Cloud.syncInBackground(onlyIfDirty = true)
    }

    fun allDone(d: Long = today()) = steps(d).all { done(it.id, d) }
}
