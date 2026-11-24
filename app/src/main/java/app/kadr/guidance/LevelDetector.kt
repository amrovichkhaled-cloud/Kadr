package app.kadr.guidance

import app.kadr.model.DeviceTilt
import app.kadr.model.LevelState
import app.kadr.model.ShootMode
import kotlin.math.abs

/**
 * اتزان مزدوج (أفقي Roll + رأسي Pitch) مع hysteresis لكل محور: يدخل عند ≤1.2° ويخرج عند >2.5° فلا يتذبذب.
 * المسطح: ميزان ثنائي المحور (الجهاز موازٍ للسطح 0°). غير المسطح: Roll=0° وPitch=90° (قائم).
 */
class LevelDetector(private val enterDeg: Float = 1.2f, private val exitDeg: Float = 2.5f) {

    private var rollLevel = false
    private var pitchLevel = false

    fun evaluate(t: DeviceTilt, mode: ShootMode): LevelState {
        if (mode == ShootMode.FLAT) {
            rollLevel = hyst(rollLevel, t.flatDeg)
            pitchLevel = rollLevel
            return LevelState(true, rollLevel, t.flatDeg, t.flatDeg, 0f, rollLevel, pitchLevel, t.gx, t.gy)
        }
        val valid = t.flatDeg in 55f..125f && abs(t.rollDeg) <= 45f
        if (!valid) {
            rollLevel = false; pitchLevel = false
            return LevelState(flatDeg = t.flatDeg, gx = t.gx, gy = t.gy)
        }
        val pitchDev = t.flatDeg - 90f
        rollLevel = hyst(rollLevel, abs(t.rollDeg))
        pitchLevel = hyst(pitchLevel, abs(pitchDev))
        return LevelState(
            valid = true, isLevel = rollLevel && pitchLevel, offsetDeg = t.rollDeg, flatDeg = t.flatDeg,
            pitchDev = pitchDev, rollOk = rollLevel, pitchOk = pitchLevel, gx = t.gx, gy = t.gy
        )
    }

    private fun hyst(current: Boolean, dev: Float) = if (current) dev <= exitDeg else dev <= enterDeg
}
