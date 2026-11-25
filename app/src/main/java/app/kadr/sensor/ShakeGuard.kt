package app.kadr.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.sqrt

/** حارس الثبات: يقرأ الجيروسكوب لحظة الالتقاط وينتظر (حتى maxWait) هدوء اهتزاز اليد. */
class ShakeGuard(context: Context) {
    private val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gyro: Sensor? = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    /** true = اليد ثابتة (أو لا يوجد جيروسكوب)، false = ما زال هناك اهتزاز بعد انتهاء المهلة. يُستدعى من الخيط الرئيسي. */
    suspend fun awaitSteady(maxWaitMs: Long = 400L): Boolean = suspendCancellableCoroutine { cont ->
        val s = gyro
        if (s == null) { cont.resume(true); return@suspendCancellableCoroutine }
        val handler = Handler(Looper.getMainLooper())
        val t0 = SystemClock.elapsedRealtime()
        var calmSince = -1L
        var smooth = 0f
        var first = true
        var done = false
        lateinit var listener: SensorEventListener
        fun finish(r: Boolean) {
            if (done) return
            done = true
            sm.unregisterListener(listener)
            handler.removeCallbacksAndMessages(null)
            if (cont.isActive) cont.resume(r)
        }
        listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val w = sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2])
                smooth = if (first) w else smooth + 0.5f * (w - smooth)
                first = false
                val now = SystemClock.elapsedRealtime()
                if (smooth < THRESH) {
                    if (calmSince < 0) calmSince = now
                    if (now - calmSince >= CALM_MS) finish(true)
                } else calmSince = -1L
                if (now - t0 >= maxWaitMs) finish(smooth < THRESH)
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        cont.invokeOnCancellation { done = true; sm.unregisterListener(listener); handler.removeCallbacksAndMessages(null) }
        handler.postDelayed({ finish(true) }, maxWaitMs + 60)   // لو الحساس لم يرسل أي حدث
        sm.registerListener(listener, s, SensorManager.SENSOR_DELAY_GAME)
    }

    private companion object {
        const val THRESH = 0.15f   // rad/s
        const val CALM_MS = 70L
    }
}
