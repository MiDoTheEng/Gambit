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

    val stages = listOf(
        Stage(
            "المرحلة ١ • ماتسيبش حاجة",
            "أغلب الماتشات تحت ١٥٠٠ بتتحسم بقطعة سايبة. الهدف هنا إنك تبطّل تسيب، وتاخد اللي الخصم بيسيبه.",
            listOf(
                Lesson("think", "روتين التفكير قبل كل نقلة",
                    "هو عمل إيه؟ عندي كش أو أكل أو تهديد؟ نقلتي بتسيب حاجة؟ اتفرج على شرح الفكرة وطبّقها في كل ماتش.",
                    link = yt("John Bartholomew chess fundamentals blunder check")),
                Lesson("hanging", "القطع السايبة", "شوف كل قطعة مش محمية، عندك وعند الخصم.", "hangingPiece"),
                Lesson("mate1", "مات في نقلة", "عينك لازم تشوف المات قبل أي حاجة تانية.", "mateIn1"),
                Lesson("fork", "الشوكة", "قطعة واحدة بتهاجم اتنين في نفس الوقت. أشهر تكتيك في الشطرنج.", "fork"),
                Lesson("pin", "التثبيت", "قطعة مش قادرة تتحرك عشان ورّاها حاجة أغلى.", "pin"),
                Lesson("skewer", "السيخ", "عكس التثبيت: القطعة الغالية قدّام، ولما تتحرك تاخد اللي ورّاها.", "skewer"),
            ),
        ),
        Stage(
            "المرحلة ٢ • التكتيك اللي بيكسب ماتشات",
            "دلوقتي بتدور على الضربة بنفسك. الأفكار دي بتظهر في كل ماتش تقريبًا.",
            listOf(
                Lesson("disc", "الهجوم المكشوف", "تحرك قطعة فتفتح خط لقطعة تانية وراها.", "discoveredAttack"),
                Lesson("backrank", "مات الصف الأخير", "الملك محبوس ورا عساكره. الغلطة دي بتتكرر كتير.", "backRankMate"),
                Lesson("mate2", "مات في نقلتين", "أول تمرين حقيقي على الحساب: كش، رد، مات.", "mateIn2"),
                Lesson("trapped", "القطعة المحبوسة", "قطعة مالهاش مربعات تهرب لها، فتتاكل.", "trappedPiece"),
                Lesson("deflect", "الإبعاد", "تبعد المدافع عن المربع اللي بيحميه.", "deflection"),
                Lesson("attract", "الجذب", "تضحي عشان تجيب قطعة الخصم لمربع وحش.", "attraction"),
            ),
        ),
        Stage(
            "المرحلة ٣ • النهايات",
            "النهايات بتعلّمك قيمة كل قطعة وكل عسكري. لاعيبة كتير بتخسر ماتشات كسبانة هنا.",
            listOf(
                Lesson("basicmates", "الماتات الأساسية", "مات بالطابية، وبالوزير، وبطابيتين. لازم تعملها وانت مغمّض.",
                    link = "https://lichess.org/practice"),
                Lesson("pawnend", "نهايات العساكر", "المربع، والـ opposition، وإمتى العسكري يترقّى.", "pawnEndgame"),
                Lesson("promo", "الترقية", "سباق العساكر وإزاي توصل الأول.", "promotion"),
                Lesson("rookend", "نهايات الطوابي", "أكتر نهاية بتحصل في الماتشات. الطابية الفعّالة هي اللي بتكسب.", "rookEndgame"),
                Lesson("silman", "كورس النهايات بالترتيب", "كتاب Silman's Complete Endgame Course متقسم حسب التقييم. ذاكر الفصل بتاع مستواك بس.",
                    link = yt("Silman complete endgame course explained")),
            ),
        ),
        Stage(
            "المرحلة ٤ • الحساب والأفكار الأعمق",
            "هنا بتبدأ تحسب أعمق وتشوف نقلات هادية قوية. مع ماتش ١٥+١٠ يوميًا ده اللي بيطلّعك لفوق.",
            listOf(
                Lesson("sac", "التضحية", "تدّي حاجة عشان تاخد حاجة أكبر. لازم تحسب لآخر السطر.", "sacrifice"),
                Lesson("zwischen", "النقلة الوسيطة", "قبل ما ترد على التهديد، فيه نقلة أقوى في النص؟", "intermezzo"),
                Lesson("quiet", "النقلة الهادية", "مش كل ضربة قوية بتبقى كش أو أكل.", "quietMove"),
                Lesson("defend", "الدفاع", "لاقي النقلة الوحيدة اللي بتنقذك.", "defensiveMove"),
                Lesson("mate3", "مات في ٣", "حساب أطول وأدق.", "mateIn3"),
                Lesson("plans", "الخطط والاستراتيجية", "سلسلة Climbing the Rating Ladder: ماتشات بشرح التفكير نقلة بنقلة.",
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
