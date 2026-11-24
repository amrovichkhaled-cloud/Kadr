package app.kadr

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.camera.core.CameraSelector
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.kadr.guidance.GuidanceEngine
import app.kadr.guidance.GuidanceThrottler
import app.kadr.guidance.LevelDetector
import app.kadr.model.CameraOptions
import app.kadr.model.DeviceTilt
import app.kadr.model.FlashMode
import app.kadr.model.FrameAnalysis
import app.kadr.model.GuidanceKey
import app.kadr.model.LevelState
import app.kadr.model.ProState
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

class KadrViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("kadr_prefs", Context.MODE_PRIVATE)
    private val sensor = HorizonSensor(app)
    private val levelDetector = LevelDetector()
    private val throttler = GuidanceThrottler()

    private val _mode = MutableStateFlow(ShootMode.AUTO)
    private val _lens = MutableStateFlow(CameraSelector.LENS_FACING_BACK)
    private val _guidanceOn = MutableStateFlow(true)
    private val _lastPhoto = MutableStateFlow<Uri?>(null)
    private val _analysis = MutableStateFlow(FrameAnalysis.EMPTY)

    // الاهتزاز ومدة الالتقاط التلقائي محفوظان؛ الالتقاط التلقائي نفسه يبدأ مطفأ دائماً (أمان).
    private val _options = MutableStateFlow(
        CameraOptions(
            haptic = prefs.getBoolean(K_HAPTIC, true),
            autoDelayMs = prefs.getLong(K_DELAY, 1000L)
        )
    )

    val mode: StateFlow<ShootMode> = _mode.asStateFlow()
    val lens: StateFlow<Int> = _lens.asStateFlow()
    val guidanceOn: StateFlow<Boolean> = _guidanceOn.asStateFlow()
    val lastPhoto: StateFlow<Uri?> = _lastPhoto.asStateFlow()
    val options: StateFlow<CameraOptions> = _options.asStateFlow()
    val analysis: StateFlow<FrameAnalysis> = _analysis.asStateFlow()

    private val whileUi = SharingStarted.WhileSubscribed(5_000)

    @OptIn(ExperimentalCoroutinesApi::class)
    val tilt: StateFlow<DeviceTilt> = _guidanceOn
        .flatMapLatest { on -> if (on) sensor.tilt() else emptyFlow() }
        .stateIn(viewModelScope, whileUi, DeviceTilt.Upright)

    val level: StateFlow<LevelState> = combine(tilt, _mode) { t, m -> levelDetector.evaluate(t, m) }
        .stateIn(viewModelScope, whileUi, LevelState())

    private val ticker = flow { while (true) { emit(Unit); delay(100) } }

    /** التقييم الفوري بدون تأخير: يُستخدم لإلغاء عدّاد الالتقاط التلقائي فور فقدان الحالة الخضراء. */
    val rawGuidance: StateFlow<GuidanceKey?> =
        combine(_mode, level, _analysis, _guidanceOn) { m, l, a, on ->
            if (on) GuidanceEngine.evaluate(m, l, a) else null
        }
            .distinctUntilChanged()
            .stateIn(viewModelScope, whileUi, null)

    /** الرسالة المعروضة (مُنظَّمة زمنياً). GOOD = أخضر، null = لا رسالة. */
    val guidance: StateFlow<GuidanceKey?> =
        combine(rawGuidance, ticker) { r, _ -> r }
            .map { throttler.update(it, SystemClock.elapsedRealtime()) }
            .distinctUntilChanged()
            .stateIn(viewModelScope, whileUi, null)

    fun onAnalysis(a: FrameAnalysis) { _analysis.value = a }          // من خيط التحليل
    fun setMode(m: ShootMode) { _mode.value = m }
    fun onPhotoSaved(uri: Uri) { _lastPhoto.value = uri }

    fun updateOptions(f: (CameraOptions) -> CameraOptions) {
        val n = f(_options.value)
        _options.value = n
        prefs.edit().putBoolean(K_HAPTIC, n.haptic).putLong(K_DELAY, n.autoDelayMs).apply()
    }

    fun updatePro(f: (ProState) -> ProState) = updateOptions { it.copy(pro = f(it.pro)) }

    fun toggleGuidance() {
        val on = !_guidanceOn.value
        _guidanceOn.value = on
        if (!on) _analysis.value = FrameAnalysis.EMPTY
    }

    fun flipCamera() {
        _lens.value = if (_lens.value == CameraSelector.LENS_FACING_BACK)
            CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
        _analysis.value = FrameAnalysis.EMPTY
        updateOptions { it.copy(macro = false, flash = FlashMode.OFF) }
    }

    private companion object {
        const val K_HAPTIC = "haptic"
        const val K_DELAY = "auto_delay_ms"
    }
}
