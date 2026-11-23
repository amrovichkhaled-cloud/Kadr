package app.kadr.guidance

import app.kadr.model.DeviceTilt
import app.kadr.model.LevelState
import app.kadr.model.ShootMode
import kotlin.math.abs

/** يحدد "متزن/غير متزن" مع hysteresis: يدخل عند ≤1.5° ويخرج عند >3° فلا يتذبذب. */
class LevelDetector(private val enterDeg: Float = 1.5f, private val exitDeg: Float = 3f) {

    private var level = false

    fun evaluate(t: DeviceTilt, mode: ShootMode): LevelState {
        val valid: Boolean
        val deviation: Float
        val offset: Float
        if (mode == ShootMode.FLAT) {
            valid = true; deviation = t.flatDeg; offset = t.flatDeg
        } else {
            // الموبايل قائم تقريباً وغير مقلوب: غير كده ضبط الأفق مالوش معنى
            valid = t.flatDeg in 55f..125f && abs(t.rollDeg) <= 45f
            deviation = abs(t.rollDeg); offset = t.rollDeg
        }
        if (!valid) { level = false; return LevelState() }
        level = if (level) deviation <= exitDeg else deviation <= enterDeg
        return LevelState(valid = true, isLevel = level, offsetDeg = offset)
    }
}
