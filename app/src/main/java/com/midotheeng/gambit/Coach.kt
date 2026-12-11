package com.midotheeng.gambit

import java.time.DayOfWeek
import java.time.LocalDate

sealed class CoachAction(val label: String) {
    class NewLine(val id: String) : CoachAction(t("اتعلّم الخط", "Learn the line"))
    class Drill(val id: String) : CoachAction(t("سمّع الافتتاحيات", "Drill openings"))
    class Tactics(val theme: String) : CoachAction(t("ابدأ", "Start"))
    class Review : CoachAction(t("راجع", "Review"))
    class Link(val url: String) : CoachAction(t("افتح", "Open"))
    class Play : CoachAction(t("العب على Lichess", "Play on Lichess"))
}

class Advice(val title: String, val body: String, val action: CoachAction?, val notes: List<String>)

/**
 * The "teacher": a weekly rhythm (openings, tactics, endgames, games) adjusted by what
 * your own games say you need.
 */
object Coach {
    fun today(): Advice {
        val dow = LocalDate.now().dayOfWeek
        val newLine = Openings.nextNew()
        val dueLines = Openings.dueLines()
        val lesson = Course.current()
        val endgame = Course.stages[2].lessons.firstOrNull { !Course.done(it) }

        fun openingDay(): Advice = when {
            dueLines.isNotEmpty() -> Advice(t("يوم الافتتاحيات", "Openings day"), t("عندك ${dueLines.size} خط مستحق تسميع. سمّعهم الأول، وبعدين اتعلّم خط جديد لو لسه عندك وقت.", "${dueLines.size} lines are due for a drill. Drill them first, then learn a new line if you have time."), CoachAction.Drill(dueLines.first().id), emptyList())
            newLine != null -> Advice(t("يوم الافتتاحيات", "Openings day"), t("خط جديد النهارده: ${newLine.name}. اتعلّمه نقلة نقلة وافهم ليه كل نقلة اتلعبت، وبعدين سمّعه مرتين.", "New line today: ${newLine.name}. Learn it move by move, understand why each move is played, then drill it twice."), CoachAction.NewLine(newLine.id), emptyList())
            else -> Advice(t("يوم الافتتاحيات", "Openings day"), t("خلصت الريبرتوار كله. العب ماتش بطيء بافتتاحيتك وشوف هتطلع منها فين.", "You've learned the whole repertoire. Play a slow game with it and see where you leave it."), CoachAction.Play(), emptyList())
        }

        fun tacticsDay(): Advice = Advice(
            t("يوم التكتيك", "Tactics day"),
            lesson?.let { t("ركّز النهارده على \"${it.title}\". ${it.why} الدقة أهم من السرعة: خد وقتك في كل لغز.", "Focus today on \"${it.title}\". ${it.why} Accuracy beats speed: take your time on every puzzle.") }
                ?: t("ألغاز متنوعة النهارده. خد وقتك في كل لغز.", "Mixed puzzles today. Take your time on each one."),
            CoachAction.Tactics(lesson?.theme ?: "mix"), emptyList(),
        )

        val base = when (dow) {
            DayOfWeek.SATURDAY, DayOfWeek.TUESDAY -> openingDay()
            DayOfWeek.SUNDAY, DayOfWeek.WEDNESDAY -> tacticsDay()
            DayOfWeek.MONDAY -> {
                val eg = endgame
                val th = eg?.theme
                val l = eg?.link
                when {
                    eg != null && th != null -> Advice(t("يوم النهايات", "Endgames day"), "${eg.title}: ${eg.why}", CoachAction.Tactics(th), emptyList())
                    eg != null && l != null -> Advice(t("يوم النهايات", "Endgames day"), "${eg.title}: ${eg.why}", CoachAction.Link(l), emptyList())
                    else -> tacticsDay()
                }
            }
            DayOfWeek.THURSDAY -> Advice(
                t("يوم الماتشات", "Games day"),
                t("العب ماتشين ١٥+١٠ بافتتاحياتك. بعد كل ماتش حلّله بنفسك الأول: فين غلطت؟ وبعدين زامن عشان المحرك يكمّل.", "Play two 15+10 games with your repertoire. After each one, analyse it yourself first: where did you go wrong? Then sync so the engine finishes the job."),
                CoachAction.Play(), emptyList(),
            )
            else -> Advice(
                t("يوم خفيف", "Light day"),
                t("راجع الغلطات المستحقة، واتفرج على فيديو واحد من Climbing the Rating Ladder. ركّز على طريقة تفكيره في كل نقلة.", "Review your due mistakes and watch one Climbing the Rating Ladder video. Focus on how he thinks about every move."),
                CoachAction.Link("https://www.youtube.com/results?search_query=" + Net.enc("John Bartholomew Climbing the Rating Ladder")),
                emptyList(),
            )
        }

        val notes = mutableListOf<String>()
        val due = Store.dueMistakes()
        val book = due.count { it.kind == "book" }
        if (book > 0) notes += t("خرجت من الريبرتوار في $book ماتش. هتلاقيهم في المراجعة.", "You left your repertoire in $book games. They're in your reviews.")
        if (dueLines.isNotEmpty() && base.action !is CoachAction.Drill) notes += t("عندك ${dueLines.size} خط افتتاحية مستحق تسميع.", "${dueLines.size} opening lines are due for a drill.")
        val engine = synchronized(Store) { Store.mistakes.filter { it.kind == "engine" } }
        if (engine.size >= 8) {
            val worst = engine.groupingBy { it.phase }.eachCount().maxByOrNull { it.value }?.key
            notes += when (worst) {
                "opening" -> t("أغلب غلطاتك في أول ١٠ نقلات. الريبرتوار والمبادئ هيفرقوا معاك جدًا.", "Most of your mistakes come in the first 10 moves. The repertoire and opening principles will make a big difference.")
                "endgame" -> t("أغلب غلطاتك في النهايات. ادّي يوم الاتنين حقه.", "Most of your mistakes are in endgames. Give Monday its due.")
                else -> t("أغلب غلطاتك في وسط الماتش. روتين التفكير قبل كل نقلة هو الحل.", "Most of your mistakes are in the middlegame. The before-every-move routine is the fix.")
            }
        }
        val blunders = engine.count { it.blunder }
        if (engine.isNotEmpty() && blunders * 2 > engine.size) notes += t("أكتر من نص غلطاتك كبيرة (Blunders): يعني قطع بتتساب. اسأل نفسك قبل كل نقلة: نقلتي بتسيب حاجة؟", "Over half your mistakes are blunders: pieces left hanging. Before every move ask: does my move leave anything hanging?")
        return Advice(base.title, base.body, base.action, notes)
    }
}
