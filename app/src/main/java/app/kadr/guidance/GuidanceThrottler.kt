package app.kadr.guidance

import app.kadr.model.GuidanceKey

/**
 * يمنع الوميض: الرسالة الجديدة لازم تثبت [stableMs] قبل ما تظهر،
 * وأي رسالة ظاهرة تفضل [minHoldMs] على الأقل، واختفاؤها (الكادر تمام) يحتاج [clearMs] ثبات.
 * وميض لحظي لشرط ثم رجوعه لا يغيّر الرسالة الظاهرة.
 */
class GuidanceThrottler(
    private val stableMs: Long = 600,
    private val minHoldMs: Long = 1800,
    private val clearMs: Long = 500
) {
    private var shown: GuidanceKey? = null
    private var shownSince = 0L
    private var pending: GuidanceKey? = null
    private var pendingSince = 0L

    fun update(candidate: GuidanceKey?, nowMs: Long): GuidanceKey? {
        if (candidate != pending) { pending = candidate; pendingSince = nowMs }
        if (pending == shown) return shown

        if (shown != null && nowMs - shownSince < minHoldMs) return shown

        val needed = if (pending == null) clearMs else stableMs
        if (nowMs - pendingSince >= needed) { shown = pending; shownSince = nowMs }
        return shown
    }
}
