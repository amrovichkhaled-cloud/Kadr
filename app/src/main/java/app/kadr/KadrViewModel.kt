package app.kadr

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.camera.core.CameraSelector
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.kadr.guidance.GuidanceEngine
import app.kadr.guidance.GuidanceThrottler
import app.kadr.guidance.LevelDetector
import app.kadr.model.DeviceTilt
import app.kadr.model.FrameAnalysis
import app.kadr.model.GuidanceKey
import app.kadr.model.LevelState
import app.kadr.model.ShootMode
import app.kadr.sensor.HorizonSensor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** يمسك حالة الشاشة ويجمع (الحساسات + تحليل الإطار + الوضع) في رسالة توجيه واحدة مُنظَّمة زمنياً. */
class KadrViewModel(app: Application) : AndroidViewModel(app) {

    private val sensor = HorizonSensor(app)
    private val levelDetector = LevelDetector()
    private val throttler = GuidanceThrottler()

    private val _mode = MutableStateFlow(ShootMode.AUTO)
    private val _lens = MutableStateFlow(CameraSelector.LENS_FACING_BACK)
    private val _guidanceOn = MutableStateFlow(true)
    private val _hapticOn = MutableStateFlow(true)
    private val _lastPhoto = MutableStateFlow<Uri?>(null)
    private val _analysis = MutableStateFlow(FrameAnalysis.EMPTY)

    val mode: StateFlow<ShootMode> = _mode.asStateFlow()
    val lens: StateFlow<Int> = _lens.asStateFlow()
    val guidanceOn: StateFlow<Boolean> = _guidanceOn.asStateFlow()
    val hapticOn: StateFlow<Boolean> = _hapticOn.asStateFlow()
    val lastPhoto: StateFlow<Uri?> = _lastPhoto.asStateFlow()

    private val whileUi = SharingStarted.WhileSubscribed(5_000)

    /** الحساس يشتغل فقط والتوجيه مفعّل والشاشة ظاهرة. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val tilt: StateFlow<DeviceTilt> = _guidanceOn
        .flatMapLatest { on -> if (on) sensor.tilt() else emptyFlow() }
        .stateIn(viewModelScope, whileUi, DeviceTilt.Upright)

    val level: StateFlow<LevelState> = combine(tilt, _mode) { t, m -> levelDetector.evaluate(t, m) }
        .stateIn(viewModelScope, whileUi, LevelState())

    /** منفصل عن level عشان الاهتزاز اللمسي وغيره ما يعيدوش التركيب مع كل قراءة حساس. */
    val isLevel: StateFlow<Boolean> = level.map { it.isLevel }.distinctUntilChanged()
        .stateIn(viewModelScope, whileUi, false)

    // نبضة كل 100ms: الـ throttler يعتمد على الزمن حتى لو الحساسات والتحليل ثابتين (موبايل على حامل).
    private val ticker = flow { while (true) { emit(Unit); delay(100) } }

    /** null = الكادر تمام (أو التوجيه مقفول). */
    val guidance: StateFlow<GuidanceKey?> =
        combine(_mode, level, _analysis, _guidanceOn, ticker) { m, l, a, on, _ ->
            if (on) GuidanceEngine.evaluate(m, l, a) else null
        }
            .map { throttler.update(it, SystemClock.elapsedRealtime()) }
            .distinctUntilChanged()
            .stateIn(viewModelScope, whileUi, null)

    fun onAnalysis(a: FrameAnalysis) { _analysis.value = a }          // يُستدعى من خيط التحليل
    fun setMode(m: ShootMode) { _mode.value = m }
    fun setHaptic(on: Boolean) { _hapticOn.value = on }
    fun onPhotoSaved(uri: Uri) { _lastPhoto.value = uri }

    fun toggleGuidance() {
        val on = !_guidanceOn.value
        _guidanceOn.value = on
        if (!on) _analysis.value = FrameAnalysis.EMPTY
    }

    fun flipCamera() {
        _lens.value = if (_lens.value == CameraSelector.LENS_FACING_BACK)
            CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
        _analysis.value = FrameAnalysis.EMPTY
    }
}
