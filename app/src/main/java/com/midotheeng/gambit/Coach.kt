package com.midotheeng.gambit

/** The "teacher": what your own games say you need. The daily schedule itself is in [Plan]. */
object Coach {
    fun notes(): List<String> {
        val dueLines = Openings.dueLines()
        val notes = mutableListOf<String>()
        val due = Store.dueMistakes()
        val book = due.count { it.kind == "book" }
        if (book > 0) notes += t("خرجت من الريبرتوار في $book ماتش. هتلاقيهم في المراجعة.", "You left your repertoire in $book games. They're in your reviews.")
        if (dueLines.isNotEmpty()) notes += t("عندك ${dueLines.size} خط افتتاحية مستحق تسميع.", "${dueLines.size} opening lines are due for a drill.")
        val engine = synchronized(Store) { Store.mistakes.filter { it.kind == "engine" } }
        if (engine.size >= 8) {
            val worst = engine.groupingBy { it.phase }.eachCount().maxByOrNull { it.value }?.key
            notes += when (worst) {
                "opening" -> t("أغلب غلطاتك في أول ١٠ نقلات. الريبرتوار والمبادئ هيفرقوا معاك جدًا.", "Most of your mistakes come in the first 10 moves. The repertoire and opening principles will make a big difference.")
                "endgame" -> t("أغلب غلطاتك في النهايات. ادّي كورس النهايات حقه.", "Most of your mistakes are in endgames. Give the endgame course its due.")
                else -> t("أغلب غلطاتك في وسط الماتش. روتين التفكير قبل كل نقلة هو الحل.", "Most of your mistakes are in the middlegame. The before-every-move routine is the fix.")
            }
        }
        val blunders = engine.count { it.blunder }
        if (engine.isNotEmpty() && blunders * 2 > engine.size) notes += t("أكتر من نص غلطاتك كبيرة (Blunders): يعني قطع بتتساب. اسأل نفسك قبل كل نقلة: نقلتي بتسيب حاجة؟", "Over half your mistakes are blunders: pieces left hanging. Before every move ask: does my move leave anything hanging?")
        return notes
    }
}
