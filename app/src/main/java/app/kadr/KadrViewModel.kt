package app.kadr

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.appcompat.app.AppCompatDelegate
import androidx.camera.core.CameraSelector
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.kadr.ai.AiPhotoCoachRepository
import app.kadr.data.GalleryRepository
import app.kadr.guidance.CoachTracker
import app.kadr.guidance.GuidanceEngine
import app.kadr.guidance.GuidanceThrottler
import app.kadr.guidance.GuideCtx
import app.kadr.guidance.LevelDetector
import app.kadr.imaging.OutFormat
import app.kadr.imaging.PhotoPostProcessor
import app.kadr.imaging.ProCore
import app.kadr.imaging.ProEnhancer
import app.kadr.imaging.QualityLevel
import app.kadr.model.AiCritiqueState
import app.kadr.model.AppLang
import app.kadr.model.AppTheme
import app.kadr.model.AspectMode
import app.kadr.model.CameraOptions
import app.kadr.model.CoachState
import app.kadr.model.DeviceTilt
import app.kadr.model.DocQuad
import app.kadr.model.FlashMode
import app.kadr.model.FrameAnalysis
import app.kadr.model.GalleryItem
import app.kadr.model.GuidanceKey
import app.kadr.model.LevelState
import app.kadr.model.Principle
import app.kadr.model.ProState
import app.kadr.model.ShootMode
import app.kadr.model.StudioRecipeSuggestion
import app.kadr.model.VolumeAction
import app.kadr.model.WatermarkStyle
import app.kadr.sensor.HorizonSensor
import app.kadr.sensor.ShakeGuard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class KadrViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("kadr_prefs", Context.MODE_PRIVATE)
    private val sensor = HorizonSensor(app)
    private val levelDetector = LevelDetector()
    private val shake = ShakeGuard(app)
    private val processLock = Mutex()
    private val throttler = GuidanceThrottler()
    private val coachTracker = CoachTracker()
    private val aiCoach = AiPhotoCoachRepository()
    private val _epoch = MutableStateFlow(0)

    private val _mode = MutableStateFlow(ShootMode.AUTO)
    private val _lens = MutableStateFlow(CameraSelector.LENS_FACING_BACK)
    private val _guidanceOn = MutableStateFlow(true)
    private val _lastPhoto = MutableStateFlow<Uri?>(null)
    private val _analysis = MutableStateFlow(FrameAnalysis.EMPTY)
    private val _ghostUri = MutableStateFlow<Uri?>(null)
    private val _ghostAlpha = MutableStateFlow(0.4f)
    private val _toasts = MutableSharedFlow<Int>(extraBufferCapacity = 4)
    private val _shutter = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val _options = MutableStateFlow(loadOptions())

    // معرض مدمج
    private val _galleryItems = MutableStateFlow<List<GalleryItem>>(emptyList())
    private val _galleryLoading = MutableStateFlow(false)

    // حالة الناقد الذكي
    private val _aiState = MutableStateFlow<AiCritiqueState>(AiCritiqueState.Idle)
    private val _pendingRecipe = MutableStateFlow<StudioRecipeSuggestion?>(null)

    // حالة معالجة الاستوديو المستقرة في الـ ViewModel
    private val _studioBusy = MutableStateFlow(false)
    private val _studioProgress = MutableStateFlow(0f)
    private val _studioStatus = MutableStateFlow<Int?>(null)
    private val _studioLastSaved = MutableStateFlow<Uri?>(null)

    val mode: StateFlow<ShootMode> = _mode.asStateFlow()
    val lens: StateFlow<Int> = _lens.asStateFlow()
    val guidanceOn: StateFlow<Boolean> = _guidanceOn.asStateFlow()
    val lastPhoto: StateFlow<Uri?> = _lastPhoto.asStateFlow()
    val options: StateFlow<CameraOptions> = _options.asStateFlow()
    val analysis: StateFlow<FrameAnalysis> = _analysis.asStateFlow()
    val ghostUri: StateFlow<Uri?> = _ghostUri.asStateFlow()
    val ghostAlpha: StateFlow<Float> = _ghostAlpha.asStateFlow()
    val toasts: SharedFlow<Int> = _toasts.asSharedFlow()
    val shutterRequests: SharedFlow<Unit> = _shutter.asSharedFlow()

    val galleryItems: StateFlow<List<GalleryItem>> = _galleryItems.asStateFlow()
    val galleryLoading: StateFlow<Boolean> = _galleryLoading.asStateFlow()
    val aiState: StateFlow<AiCritiqueState> = _aiState.asStateFlow()
    val pendingRecipe: StateFlow<StudioRecipeSuggestion?> = _pendingRecipe.asStateFlow()

    val studioBusy: StateFlow<Boolean> = _studioBusy.asStateFlow()
    val studioProgress: StateFlow<Float> = _studioProgress.asStateFlow()
    val studioStatus: StateFlow<Int?> = _studioStatus.asStateFlow()
    val studioLastSaved: StateFlow<Uri?> = _studioLastSaved.asStateFlow()

    private val whileUi = SharingStarted.WhileSubscribed(5_000)

    init {
        applyAppLocale(_options.value.lang)
        refreshGallery()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val tilt: StateFlow<DeviceTilt> = _guidanceOn
        .flatMapLatest { on -> if (on) sensor.tilt() else emptyFlow() }
        .stateIn(viewModelScope, whileUi, DeviceTilt.Upright)

    val level: StateFlow<LevelState> = combine(tilt, _mode) { t, m -> levelDetector.evaluate(t, m) }
        .stateIn(viewModelScope, whileUi, LevelState())

    private var coachEpochSeen = 0

    private data class CoachCfg(
        val mode: ShootMode, val front: Boolean, val opts: CameraOptions, val on: Boolean, val epoch: Int
    )

    @OptIn(FlowPreview::class)
    val coach: StateFlow<CoachState> = combine(
        combine(_mode, _lens, _options, _guidanceOn, _epoch) { m, l, o, on, e ->
            CoachCfg(m, l == CameraSelector.LENS_FACING_FRONT, o, on, e)
        },
        level, _analysis
    ) { cfg, l, a -> Triple(cfg, l, a) }
        .sample(80)
        .map { (cfg, l, a) ->
            if (!cfg.on) {
                coachTracker.reset(); CoachState()
            } else {
                if (cfg.epoch != coachEpochSeen) { coachTracker.reset(); coachEpochSeen = cfg.epoch }
                val c = GuideCtx(cfg.opts.principles, cfg.opts.scan && cfg.mode == ShootMode.FLAT, cfg.front)
                coachTracker.update(cfg.mode, l, a, c, SystemClock.elapsedRealtime())
            }
        }
        .stateIn(viewModelScope, whileUi, CoachState())
    private val autoLock = coach.map { it.autoLock }.distinctUntilChanged()

    private val ctx: StateFlow<GuideCtx> = combine(_options, _lens, _mode, autoLock) { o, l, m, lock ->
        GuideCtx(o.principles, o.scan && m == ShootMode.FLAT, l == CameraSelector.LENS_FACING_FRONT, lock)
    }.distinctUntilChanged().stateIn(viewModelScope, whileUi, GuideCtx())

    private val ticker = flow { while (true) { emit(Unit); delay(100) } }

    val rawGuidance: StateFlow<GuidanceKey?> =
        combine(_mode, level, _analysis, _guidanceOn, ctx) { m, l, a, on, c ->
            if (on) GuidanceEngine.evaluate(m, l, a, c) else null
        }
            .distinctUntilChanged()
            .stateIn(viewModelScope, whileUi, null)

    val guidance: StateFlow<GuidanceKey?> =
        combine(rawGuidance, ticker) { r, _ -> r }
            .map { throttler.update(it, SystemClock.elapsedRealtime()) }
            .distinctUntilChanged()
            .stateIn(viewModelScope, whileUi, null)

    val docQuad: StateFlow<DocQuad?> = _analysis.map { it.doc }.distinctUntilChanged()
        .stateIn(viewModelScope, whileUi, null)

    fun onAnalysis(a: FrameAnalysis) { _analysis.value = a }
    fun setMode(m: ShootMode) { _mode.value = m; _epoch.value++ }
    fun togglePrinciple(p: Principle) = updateOptions { it.copy(principles = Principle.toggle(it.principles, p)) }
    fun setGhost(uri: Uri?) { _ghostUri.value = uri }
    fun setGhostAlpha(a: Float) { _ghostAlpha.value = a.coerceIn(0.1f, 0.8f) }

    fun setLanguage(lang: AppLang) {
        updateOptions { it.copy(lang = lang) }
        applyAppLocale(lang)
    }

    fun setTheme(theme: AppTheme) {
        updateOptions { it.copy(theme = theme) }
    }

    fun checkDirectUpdate(context: Context, onStatus: (String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                withContext(Dispatchers.Main) { onStatus(context.getString(R.string.update_checking)) }
                val db = com.google.firebase.firestore.FirebaseFirestore.getInstance()
                db.collection("config").document("app_update").get()
                    .addOnSuccessListener { doc ->
                        val remoteCode = doc.getLong("versionCode") ?: BuildConfig.VERSION_CODE.toLong()
                        val apkUrl = doc.getString("apkUrl")
                        if (remoteCode > BuildConfig.VERSION_CODE.toLong() && !apkUrl.isNullOrBlank()) {
                            onStatus(context.getString(R.string.update_downloading))
                            val request = android.app.DownloadManager.Request(Uri.parse(apkUrl))
                                .setTitle("Kadr Update")
                                .setDescription("Downloading latest Kadr APK")
                                .setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                .setDestinationInExternalFilesDir(context, android.os.Environment.DIRECTORY_DOWNLOADS, "kadr_update.apk")
                            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as android.app.DownloadManager
                            dm.enqueue(request)
                            onStatus(context.getString(R.string.update_ready))
                        } else {
                            onStatus(context.getString(R.string.update_latest))
                        }
                    }
                    .addOnFailureListener {
                        onStatus(context.getString(R.string.update_latest))
                    }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) { onStatus(context.getString(R.string.update_latest)) }
            }
        }
    }

    private fun applyAppLocale(lang: AppLang) {
        val locales = when (lang) {
            AppLang.AR -> LocaleListCompat.forLanguageTags("ar")
            AppLang.EN -> LocaleListCompat.forLanguageTags("en")
            AppLang.AUTO -> LocaleListCompat.getEmptyLocaleList()
        }
        if (AppCompatDelegate.getApplicationLocales() != locales) {
            AppCompatDelegate.setApplicationLocales(locales)
        }
    }

    fun updateOptions(f: (CameraOptions) -> CameraOptions) {
        val n = f(_options.value)
        _options.value = n
        prefs.edit()
            .putBoolean(K_HAPTIC, n.haptic)
            .putBoolean(K_DIR, n.dirHaptic)
            .putLong(K_DELAY, n.autoDelayMs)
            .putBoolean(K_WM, n.watermark)
            .putString(K_WM_STYLE, n.wmStyle.name)
            .putString(K_VOL, n.volume.name)
            .putBoolean(K_ENH, n.enhance)
            .putBoolean(K_HDR, n.hdr)
            .putBoolean(K_BEST, n.bestShot)
            .putBoolean(K_HIST, n.histogram)
            .putBoolean(K_ZEBRA, n.zebra)
            .putBoolean(K_GOLDEN, n.golden)
            .putString(K_ASPECT, n.aspect.name)
            .putString(K_LANG, n.lang.name)
            .putString(K_THEME, n.theme.name)
            .putBoolean(K_FPS60, n.videoFps60)
            .putBoolean(K_STAB, n.videoStabilization)
            .apply()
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
        _epoch.value++
        updateOptions { it.copy(macro = false) }
    }

    fun onPhotoSaved(uri: Uri) {
        val o = _options.value
        val m = _mode.value
        val scan = if (m == ShootMode.FLAT && o.scan) o.scanFilter else null
        val wm = watermarkText(o, m)
        val enh = o.enhance && scan == null
        if (scan == null && wm == null && !enh) {
            _lastPhoto.value = uri
            refreshGallery()
            return
        }
        if (scan == null) _lastPhoto.value = uri
        viewModelScope.launch(Dispatchers.Default) {
            processLock.withLock {
                val out = PhotoPostProcessor.process(getApplication<Application>(), uri, wm, scan, enh, o.hdr)
                if (scan != null) {
                    _lastPhoto.value = out
                    _toasts.tryEmit(if (out != uri) R.string.scan_saved else R.string.scan_failed)
                }
                refreshGallery()
            }
        }
    }

    fun refreshGallery() {
        viewModelScope.launch {
            _galleryLoading.value = true
            val list = GalleryRepository.loadKadrMedia(getApplication())
            _galleryItems.value = list
            if (_lastPhoto.value == null && list.isNotEmpty()) {
                _lastPhoto.value = list.first().uri
            }
            _galleryLoading.value = false
        }
    }

    fun deleteGalleryItem(uri: Uri, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = GalleryRepository.deleteItem(getApplication(), uri)
            if (ok) {
                if (_lastPhoto.value == uri) _lastPhoto.value = null
                refreshGallery()
            }
            onDone(ok)
        }
    }

    fun runStudioProcess(
        uris: List<Uri>,
        level: QualityLevel,
        fmt: OutFormat,
        opts: ProCore.Opts,
        merge: Boolean
    ) {
        if (_studioBusy.value || uris.isEmpty()) return
        viewModelScope.launch {
            _studioBusy.value = true
            _studioProgress.value = 0f
            _studioStatus.value = null
            var lastUri: Uri? = null
            val okCount = withContext(Dispatchers.Default) {
                runCatching {
                    val groups = if (merge || uris.size == 1) listOf(uris) else uris.map { listOf(it) }
                    var done = 0
                    groups.forEachIndexed { gi, g ->
                        val u = ProEnhancer.run(getApplication(), g, level, fmt, opts) { p ->
                            _studioProgress.value = (gi + p) / groups.size
                        }
                        if (u != null) {
                            done++
                            lastUri = u
                        }
                    }
                    done
                }.getOrDefault(0)
            }
            _studioBusy.value = false
            _studioStatus.value = if (okCount > 0) R.string.studio_done else R.string.studio_failed
            if (lastUri != null) {
                _studioLastSaved.value = lastUri
                _lastPhoto.value = lastUri
                refreshGallery()
            }
        }
    }

    fun clearStudioStatus() {
        _studioStatus.value = null
    }

    fun analyzeWithAi(uri: Uri, isEnglish: Boolean) {
        viewModelScope.launch {
            _aiState.value = AiCritiqueState.Loading
            try {
                val critique = aiCoach.analyzePhoto(getApplication(), uri, isEnglish) { partial ->
                    _aiState.value = AiCritiqueState.Streaming(partial)
                }
                _aiState.value = AiCritiqueState.Success(critique)
            } catch (e: TimeoutCancellationException) {
                Log.e("KadrViewModel", "AI analysis timed out", e)
                _aiState.value = AiCritiqueState.Error(getApplication<Application>().getString(R.string.ai_timeout_err))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("KadrViewModel", "AI analysis failed", e)
                val appCtx = getApplication<Application>()
                val rawLower = e.message.orEmpty().lowercase()
                val msg = when {
                    e.message == "EMPTY_RESPONSE" -> appCtx.getString(R.string.ai_empty_err)
                    "app check" in rawLower || "attestation" in rawLower -> appCtx.getString(R.string.ai_app_check_err)
                    "unable to resolve" in rawLower || "network" in rawLower || "connect" in rawLower -> appCtx.getString(R.string.ai_network_err)
                    else -> e.localizedMessage ?: appCtx.getString(R.string.ai_empty_err)
                }
                _aiState.value = AiCritiqueState.Error(msg)
            }
        }
    }

    fun resetAiState() {
        _aiState.value = AiCritiqueState.Idle
    }

    fun queueStudioRecipe(recipe: StudioRecipeSuggestion) {
        _pendingRecipe.value = recipe
    }

    fun consumePendingRecipe(): StudioRecipeSuggestion? {
        val r = _pendingRecipe.value
        _pendingRecipe.value = null
        return r
    }

    suspend fun awaitSteady(): Boolean = shake.awaitSteady(400L)

    fun volumeActive(): Boolean = _options.value.volume != VolumeAction.OFF

    fun onVolumeKey(repeat: Int): Boolean {
        when (_options.value.volume) {
            VolumeAction.OFF -> return false
            VolumeAction.SHUTTER -> if (repeat == 0) _shutter.tryEmit(Unit)
            VolumeAction.AUTO_TOGGLE -> if (repeat == 0) updateOptions { it.copy(autoCapture = !it.autoCapture) }
        }
        return true
    }

    private fun watermarkText(o: CameraOptions, mode: ShootMode): String? {
        if (!o.watermark) return null
        val ctxApp = getApplication<Application>()
        val date = SimpleDateFormat("yyyy/MM/dd  HH:mm", Locale.getDefault()).format(Date())
        val parts = when (o.wmStyle) {
            WatermarkStyle.KADR -> listOf("Kadr")
            WatermarkStyle.DATE -> listOf(date)
            WatermarkStyle.MODE -> listOf(ctxApp.getString(mode.labelRes))
            WatermarkStyle.ALL -> listOf("Kadr", ctxApp.getString(mode.labelRes), date)
        }
        return parts.joinToString("  •  ")
    }

    private fun loadOptions() = CameraOptions(
        haptic = prefs.getBoolean(K_HAPTIC, true),
        dirHaptic = prefs.getBoolean(K_DIR, false),
        autoDelayMs = prefs.getLong(K_DELAY, 1000L),
        watermark = prefs.getBoolean(K_WM, false),
        wmStyle = runCatching { WatermarkStyle.valueOf(prefs.getString(K_WM_STYLE, "") ?: "") }
            .getOrDefault(WatermarkStyle.KADR),
        volume = runCatching { VolumeAction.valueOf(prefs.getString(K_VOL, "") ?: "") }
            .getOrDefault(VolumeAction.OFF),
        enhance = prefs.getBoolean(K_ENH, true),
        hdr = prefs.getBoolean(K_HDR, false),
        bestShot = prefs.getBoolean(K_BEST, false),
        histogram = prefs.getBoolean(K_HIST, false),
        zebra = prefs.getBoolean(K_ZEBRA, false),
        golden = prefs.getBoolean(K_GOLDEN, false),
        aspect = runCatching { AspectMode.valueOf(prefs.getString(K_ASPECT, "") ?: "") }
            .getOrDefault(AspectMode.RATIO_4_3),
        lang = runCatching { AppLang.valueOf(prefs.getString(K_LANG, "") ?: "") }
            .getOrDefault(AppLang.AR),
        theme = runCatching { AppTheme.valueOf(prefs.getString(K_THEME, "") ?: "") }
            .getOrDefault(AppTheme.NIGHT),
        videoFps60 = prefs.getBoolean(K_FPS60, false),
        videoStabilization = prefs.getBoolean(K_STAB, true),
        flash = FlashMode.AUTO
    )

    private companion object {
        const val K_HAPTIC = "haptic"
        const val K_DIR = "dir_haptic"
        const val K_DELAY = "auto_delay_ms"
        const val K_WM = "watermark"
        const val K_WM_STYLE = "wm_style"
        const val K_VOL = "volume_action"
        const val K_ENH = "enhance"
        const val K_HDR = "hdr"
        const val K_BEST = "best_shot"
        const val K_HIST = "histogram"
        const val K_ZEBRA = "zebra"
        const val K_GOLDEN = "golden"
        const val K_ASPECT = "aspect"
        const val K_LANG = "lang"
        const val K_THEME = "app_theme"
        const val K_FPS60 = "video_fps_60"
        const val K_STAB = "video_stab"
    }
}
