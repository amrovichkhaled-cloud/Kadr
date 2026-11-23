package app.kadr.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import app.kadr.model.DeviceTilt
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** يقرأ حساس الجاذبية (أو التسارع كبديل) ويحوّله لزوايا ميل. يسجّل الحساس فقط أثناء الجمع (collect). */
class HorizonSensor(context: Context) {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    fun tilt(): Flow<DeviceTilt> = callbackFlow {
        val s = sensor
        if (s == null) { close(); return@callbackFlow }

        var fx = 0f; var fy = 0f; var fz = 0f
        var first = true
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val (x, y, z) = Triple(e.values[0], e.values[1], e.values[2])
                if (first) { fx = x; fy = y; fz = z; first = false }
                else {                              // low-pass لتنعيم الاهتزاز
                    fx += ALPHA * (x - fx); fy += ALPHA * (y - fy); fz += ALPHA * (z - fz)
                }
                trySend(compute(fx, fy, fz))
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensorManager.registerListener(listener, s, SensorManager.SENSOR_DELAY_GAME)
        awaitClose { sensorManager.unregisterListener(listener) }
    }.distinctUntilChanged().conflate()

    private fun compute(x: Float, y: Float, z: Float): DeviceTilt {
        val g = sqrt(x * x + y * y + z * z).coerceAtLeast(0.001f)
        // المتجه يشير لـ"فوق" بإحداثيات الجهاز: قائم => y=+g. دوران مع عقارب الساعة => x سالب.
        val roll = Math.toDegrees(atan2(-x, y).toDouble()).toFloat()
        val flat = Math.toDegrees(acos((z / g).coerceIn(-1f, 1f).toDouble())).toFloat()
        return DeviceTilt(q(roll, 4f), q(flat, 4f), q(x / g, 100f), q(y / g, 100f))
    }

    private fun q(v: Float, steps: Float) = (v * steps).roundToInt() / steps  // تقريب لتقليل الإرسال

    private companion object { const val ALPHA = 0.15f }
}
