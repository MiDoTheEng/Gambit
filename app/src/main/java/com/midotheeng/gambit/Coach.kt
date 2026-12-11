package com.midotheeng.gambit

import java.time.DayOfWeek
import java.time.LocalDate

sealed class CoachAction(val label: String) {
    class NewLine(val id: String) : CoachAction("اتعلّم الخط")
    class Drill(val id: String) : CoachAction("سمّع الافتتاحيات")
    class Tactics(val theme: String) : CoachAction("ابدأ")
    object Review : CoachAction("راجع")
    class Link(val url: String) : CoachAction("افتح")
    object Play : CoachAction("العب على Lichess")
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
            dueLines.isNotEmpty() -> Advice("يوم الافتتاحيات", "عندك ${dueLines.size} خط مستحق تسميع. سمّعهم الأول، وبعدين اتعلّم خط جديد لو لسه عندك وقت.", CoachAction.Drill(dueLines.first().id), emptyList())
            newLine != null -> Advice("يوم الافتتاحيات", "خط جديد النهارده: ${newLine.name}. اتعلّمه نقلة نقلة وافهم ليه كل نقلة اتلعبت، وبعدين سمّعه مرتين.", CoachAction.NewLine(newLine.id), emptyList())
            else -> Advice("يوم الافتتاحيات", "خلصت الريبرتوار كله. العب ماتش بطيء بافتتاحيتك وشوف هتطلع منها فين.", CoachAction.Play, emptyList())
        }

        fun tacticsDay(): Advice = Advice(
            "يوم التكتيك",
            lesson?.let { "ركّز النهارده على \"${it.title}\". ${it.why} الدقة أهم من السرعة: خد وقتك في كل لغز." }
                ?: "ألغاز متنوعة النهارده. خد وقتك في كل لغز.",
            CoachAction.Tactics(lesson?.theme ?: "mix"), emptyList(),
        )

        val base = when (dow) {
            DayOfWeek.SATURDAY, DayOfWeek.TUESDAY -> openingDay()
            DayOfWeek.SUNDAY, DayOfWeek.WEDNESDAY -> tacticsDay()
            DayOfWeek.MONDAY -> {
                val eg = endgame
                val t = eg?.theme
                val l = eg?.link
                when {
                    eg != null && t != null -> Advice("يوم النهايات", "${eg.title}: ${eg.why}", CoachAction.Tactics(t), emptyList())
                    eg != null && l != null -> Advice("يوم النهايات", "${eg.title}: ${eg.why}", CoachAction.Link(l), emptyList())
                    else -> tacticsDay()
                }
            }
            DayOfWeek.THURSDAY -> Advice(
                "يوم الماتشات",
                "العب ماتشين ١٥+١٠ بافتتاحياتك. بعد كل ماتش حلّله بنفسك الأول: فين غلطت؟ وبعدين زامن عشان المحرك يكمّل.",
                CoachAction.Play, emptyList(),
            )
            else -> Advice(
                "يوم خفيف",
                "راجع الغلطات المستحقة، واتفرج على فيديو واحد من Climbing the Rating Ladder. ركّز على طريقة تفكيره في كل نقلة.",
                CoachAction.Link("https://www.youtube.com/results?search_query=" + Net.enc("John Bartholomew Climbing the Rating Ladder")),
                emptyList(),
            )
        }

        val notes = mutableListOf<String>()
        val due = Store.dueMistakes()
        val book = due.count { it.kind == "book" }
        if (book > 0) notes += "خرجت من الريبرتوار في $book ماتش. هتلاقيهم في المراجعة."
        if (dueLines.isNotEmpty() && base.action !is CoachAction.Drill) notes += "عندك ${dueLines.size} خط افتتاحية مستحق تسميع."
        val engine = synchronized(Store) { Store.mistakes.filter { it.kind == "engine" } }
        if (engine.size >= 8) {
            val worst = engine.groupingBy { it.phase }.eachCount().maxByOrNull { it.value }?.key
            notes += when (worst) {
                "opening" -> "أغلب غلطاتك في أول ١٠ نقلات. الريبرتوار والمبادئ هيفرقوا معاك جدًا."
                "endgame" -> "أغلب غلطاتك في النهايات. ادّي يوم الاتنين حقه."
                else -> "أغلب غلطاتك في وسط الماتش. روتين التفكير قبل كل نقلة هو الحل."
            }
        }
        val blunders = engine.count { it.blunder }
        if (engine.isNotEmpty() && blunders * 2 > engine.size) notes += "أكتر من نص غلطاتك كبيرة (Blunders): يعني قطع بتتساب. اسأل نفسك قبل كل نقلة: نقلتي بتسيب حاجة؟"
        return Advice(base.title, base.body, base.action, notes)
    }
}
