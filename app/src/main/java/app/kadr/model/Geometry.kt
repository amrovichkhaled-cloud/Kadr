package app.kadr.model

/** قطعة خط مكتشفة بإحداثيات مطبّعة (0..1) بالنسبة للكادر المرئي. */
data class LineSeg(
    val x1: Float, val y1: Float, val x2: Float, val y2: Float,
    val strength: Float,
    /** زاوية الخط عن الأفقي بالدرجات في (-90, 90]. */
    val angleDeg: Float
) {
    val mx get() = (x1 + x2) / 2f
    val my get() = (y1 + y2) / 2f
    val isAxis: Boolean get() = angleDeg.let { kotlin.math.abs(it) < 12f || kotlin.math.abs(it) > 78f }
    val isDiagonal: Boolean get() = angleDeg.let { kotlin.math.abs(it) in 18f..72f }
}

data class RectN(val l: Float, val t: Float, val r: Float, val b: Float) {
    val cx get() = (l + r) / 2f
    val cy get() = (t + b) / 2f
    val area get() = (r - l).coerceAtLeast(0f) * (b - t).coerceAtLeast(0f)
}

/** هندسة المشهد الخام من محلل الإطار (قبل التنعيم الزمني). */
data class SceneGeometry(
    val lines: List<LineSeg> = emptyList(),
    val frame: RectN? = null,
    /** شبكة 8×6 (صفوف) للمناطق الفارغة. */
    val empty: BooleanArray = BooleanArray(EMPTY_COLS * EMPTY_ROWS)
) {
    companion object {
        const val EMPTY_COLS = 8
        const val EMPTY_ROWS = 6
    }
}

/** سبب الاقتراح التلقائي (يُعرض كنص قصير تحت الشارة). */
enum class Reason { LEADING, PARALLEL, SYMMETRY, FRAME, NEGATIVE, THIRDS_FACE, THIRDS_SUBJECT, ANGLE_LOW_TALL, ANGLE_LOW, ANGLE_HIGH, ANGLE_DUTCH }

/** حالة المدرّب: كل ما تحتاجه الطبقة البصرية، مُنعَّمة زمنياً. */
data class CoachState(
    val enabled: Boolean = false,
    val auto: Boolean = true,
    /** المبادئ المرسومة الآن (تلقائي: المقفول + زاوية إن وُجدت؛ يدوي: المختارة). */
    val drawn: List<Principle> = emptyList(),
    val autoLock: Principle? = null,
    val confidence: Float = 0f,
    val reason: Reason? = null,
    val angleReason: Reason? = null,
    val lines: List<LineSeg> = emptyList(),
    val frame: RectN? = null,
    val empty: BooleanArray? = null,
    val subject: Pair<Float, Float>? = null,
    val target: Pair<Float, Float>? = null,
    val axisVertical: Boolean = true,
    val axisPos: Float = 0.5f,
    val symScore: Float = 0f,
    val vanish: Pair<Float, Float>? = null,
    val lineDevDeg: Float = 0f,
    val angleUp: Float = 0f,
    /** نطاق pitchDev المطلوب للزاوية المثبتة/المقترحة (لشريط الميزان الرأسي). */
    val angleBand: ClosedFloatingPointRange<Float>? = null,
    val okSet: Set<Principle> = emptySet(),
    val rollGood: Boolean = false,
    val pitchGood: Boolean = false,
    val tipPrinciple: Principle? = null,
    val front: Boolean = false
) {
    override fun equals(other: Any?): Boolean = false   // الحالة تتغير كل إطار؛ لا نهدر وقت المقارنة
    override fun hashCode(): Int = System.identityHashCode(this)
}
