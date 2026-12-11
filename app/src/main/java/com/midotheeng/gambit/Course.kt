package com.midotheeng.gambit

/**
 * The method. Four stages, in order. Tactics lessons are trained in-app on Lichess
 * puzzles of that theme and count as done after [Lesson.target] solved puzzles;
 * "link" lessons open a free resource and are ticked by hand.
 */
data class Lesson(
    val id: String,
    val title: String,
    val why: String,
    val theme: String? = null,   // Lichess puzzle theme
    val target: Int = 25,
    val link: String? = null,
)

data class Stage(val title: String, val goal: String, val lessons: List<Lesson>)

object Course {
    private fun yt(q: String) = "https://www.youtube.com/results?search_query=" + Net.enc(q)

    val stages get() = listOf(
        Stage(
            t("المرحلة ١ • ماتسيبش حاجة", "Stage 1 • Stop hanging pieces"),
            t("أغلب الماتشات تحت ١٥٠٠ بتتحسم بقطعة سايبة. الهدف هنا إنك تبطّل تسيب، وتاخد اللي الخصم بيسيبه.", "Most games under 1500 are decided by a hanging piece. The goal: stop leaving pieces, and grab the ones your opponent leaves."),
            listOf(
                Lesson("think", t("روتين التفكير قبل كل نقلة", "The before-every-move routine"),
                    t("هو عمل إيه؟ عندي كش أو أكل أو تهديد؟ نقلتي بتسيب حاجة؟ اتفرج على شرح الفكرة وطبّقها في كل ماتش.", "What did they do? Do I have a check, capture or threat? Does my move hang anything? Watch the idea explained and apply it every game."),
                    link = yt("John Bartholomew chess fundamentals blunder check")),
                Lesson("hanging", t("القطع السايبة", "Hanging pieces"), t("شوف كل قطعة مش محمية، عندك وعند الخصم.", "Spot every undefended piece, yours and theirs."), "hangingPiece"),
                Lesson("mate1", t("مات في نقلة", "Mate in one"), t("عينك لازم تشوف المات قبل أي حاجة تانية.", "Your eye must see mate before anything else."), "mateIn1"),
                Lesson("fork", t("الشوكة", "Forks"), t("قطعة واحدة بتهاجم اتنين في نفس الوقت. أشهر تكتيك في الشطرنج.", "One piece attacks two at once. The most common tactic in chess."), "fork"),
                Lesson("pin", t("التثبيت", "Pins"), t("قطعة مش قادرة تتحرك عشان ورّاها حاجة أغلى.", "A piece can't move because something more valuable is behind it."), "pin"),
                Lesson("skewer", t("السيخ", "Skewers"), t("عكس التثبيت: القطعة الغالية قدّام، ولما تتحرك تاخد اللي ورّاها.", "A reverse pin: the valuable piece is in front; when it moves you take what's behind."), "skewer"),
            ),
        ),
        Stage(
            t("المرحلة ٢ • التكتيك اللي بيكسب ماتشات", "Stage 2 • Tactics that win games"),
            t("دلوقتي بتدور على الضربة بنفسك. الأفكار دي بتظهر في كل ماتش تقريبًا.", "Now you hunt for the blow yourself. These ideas show up in almost every game."),
            listOf(
                Lesson("disc", t("الهجوم المكشوف", "Discovered attacks"), t("تحرك قطعة فتفتح خط لقطعة تانية وراها.", "Move one piece to open a line for the piece behind it."), "discoveredAttack"),
                Lesson("backrank", t("مات الصف الأخير", "Back-rank mate"), t("الملك محبوس ورا عساكره. الغلطة دي بتتكرر كتير.", "The king is trapped behind its own pawns. A very common mistake."), "backRankMate"),
                Lesson("mate2", t("مات في نقلتين", "Mate in two"), t("أول تمرين حقيقي على الحساب: كش، رد، مات.", "Your first real calculation drill: check, reply, mate."), "mateIn2"),
                Lesson("trapped", t("القطعة المحبوسة", "Trapped pieces"), t("قطعة مالهاش مربعات تهرب لها، فتتاكل.", "A piece with no squares to escape to gets won."), "trappedPiece"),
                Lesson("deflect", t("الإبعاد", "Deflection"), t("تبعد المدافع عن المربع اللي بيحميه.", "Pull the defender away from what it guards."), "deflection"),
                Lesson("attract", t("الجذب", "Attraction"), t("تضحي عشان تجيب قطعة الخصم لمربع وحش.", "Sacrifice to lure an enemy piece onto a bad square."), "attraction"),
            ),
        ),
        Stage(
            t("المرحلة ٣ • النهايات", "Stage 3 • Endgames"),
            t("النهايات بتعلّمك قيمة كل قطعة وكل عسكري. لاعيبة كتير بتخسر ماتشات كسبانة هنا.", "Endgames teach you the value of every piece and pawn. Many players throw away won games here."),
            listOf(
                Lesson("basicmates", t("الماتات الأساسية", "Basic mates"), t("مات بالطابية، وبالوزير، وبطابيتين. لازم تعملها وانت مغمّض.", "Mate with a rook, a queen, and two rooks. You should be able to do it blindfolded."),
                    link = "https://lichess.org/practice"),
                Lesson("pawnend", t("نهايات العساكر", "Pawn endgames"), t("المربع، والـ opposition، وإمتى العسكري يترقّى.", "The square rule, opposition, and when a pawn queens."), "pawnEndgame"),
                Lesson("promo", t("الترقية", "Promotion"), t("سباق العساكر وإزاي توصل الأول.", "Pawn races and how to get there first."), "promotion"),
                Lesson("rookend", t("نهايات الطوابي", "Rook endgames"), t("أكتر نهاية بتحصل في الماتشات. الطابية الفعّالة هي اللي بتكسب.", "The most common endgame. The active rook wins."), "rookEndgame"),
                Lesson("silman", t("كورس النهايات بالترتيب", "An endgame course, in order"), t("كتاب Silman's Complete Endgame Course متقسم حسب التقييم. ذاكر الفصل بتاع مستواك بس.", "Silman's Complete Endgame Course is split by rating. Study only your level's chapter."),
                    link = yt("Silman complete endgame course explained")),
            ),
        ),
        Stage(
            t("المرحلة ٤ • الحساب والأفكار الأعمق", "Stage 4 • Calculation and deeper ideas"),
            t("هنا بتبدأ تحسب أعمق وتشوف نقلات هادية قوية. مع ماتش ١٥+١٠ يوميًا ده اللي بيطلّعك لفوق.", "Here you calculate deeper and spot strong quiet moves. With a daily 15+10 game, this is what moves you up."),
            listOf(
                Lesson("sac", t("التضحية", "Sacrifices"), t("تدّي حاجة عشان تاخد حاجة أكبر. لازم تحسب لآخر السطر.", "Give something to get something bigger. Calculate to the end of the line."), "sacrifice"),
                Lesson("zwischen", t("النقلة الوسيطة", "Intermezzo"), t("قبل ما ترد على التهديد، فيه نقلة أقوى في النص؟", "Before answering a threat: is there a stronger move in between?"), "intermezzo"),
                Lesson("quiet", t("النقلة الهادية", "Quiet moves"), t("مش كل ضربة قوية بتبقى كش أو أكل.", "Not every strong blow is a check or a capture."), "quietMove"),
                Lesson("defend", t("الدفاع", "Defence"), t("لاقي النقلة الوحيدة اللي بتنقذك.", "Find the only move that saves you."), "defensiveMove"),
                Lesson("mate3", t("مات في ٣", "Mate in three"), t("حساب أطول وأدق.", "Longer, more precise calculation."), "mateIn3"),
                Lesson("plans", t("الخطط والاستراتيجية", "Plans and strategy"), t("سلسلة Climbing the Rating Ladder: ماتشات بشرح التفكير نقلة بنقلة.", "Climbing the Rating Ladder: games with the thinking explained move by move."),
                    link = yt("John Bartholomew Climbing the Rating Ladder")),
            ),
        ),
    )

    fun solved(l: Lesson): Int = l.theme?.let { Store.themes[it]?.get(0) } ?: 0

    fun done(l: Lesson): Boolean =
        if (l.theme != null) solved(l) >= l.target else l.id in Store.doneLessons

    /** First lesson not finished yet: that's today's focus. */
    fun current(): Lesson? = stages.flatMap { it.lessons }.firstOrNull { !done(it) }

    fun stageProgress(s: Stage): Float = s.lessons.count { done(it) }.toFloat() / s.lessons.size
}
