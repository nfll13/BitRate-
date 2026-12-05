package app.s0me1.bitrate

import android.app.Application
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Faktor smoothing EMA khusus titik grafik live (tidak memengaruhi skor akhir). */
private const val CHART_EMA_ALPHA = 0.35f

data class UiState(
    val selected: Set<TestType> = defaultSelectedTests,
    val running: Boolean = false,
    val stopping: Boolean = false,
    val currentTest: TestType? = null,
    val results: Map<TestType, Stat> = emptyMap(),
    val lastVolumeKind: VolKind = VolKind.INTERNAL,
    val lastVolumeLabel: String = "",
    val message: String? = null,
)

data class LiveBenchState(
    val phase: Phase = Phase.IDLE,
    val progress: Float = 0f,
    val liveBytesPerSec: Double = 0.0,
    val liveIops: Double = 0.0,
    val chart: List<Float> = emptyList(),
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val settingsStore = SettingsStore(app)
    private val historyStore = HistoryStore(app)

    private val _settings = MutableStateFlow(AppSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _history = MutableStateFlow<List<TestResult>>(emptyList())
    val history: StateFlow<List<TestResult>> = _history.asStateFlow()

    private val _volumes = MutableStateFlow<List<Vol>>(listOf(Vol(VolKind.INTERNAL, app.filesDir)))
    val volumes: StateFlow<List<Vol>> = _volumes.asStateFlow()

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    private val _live = MutableStateFlow(LiveBenchState())
    val live: StateFlow<LiveBenchState> = _live.asStateFlow()

    private var job: Job? = null

    val deviceName: String
        get() = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"

    private fun strings(): AppStrings = resolveStrings(_settings.value.language)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val loadedSettings = settingsStore.load()
            val loadedHistory = historyStore.load()
            val detectedVols = listVolumes(getApplication())
            _settings.value = loadedSettings
            _history.value = loadedHistory
            if (detectedVols.isNotEmpty()) {
                _volumes.value = detectedVols
            }
            if (!BenchmarkEngine.isBusy) {
                cleanupOrphanTempFiles(getApplication(), _volumes.value.map { it.dir })
            }
        }
    }

    fun refreshVolumes() {
        viewModelScope.launch(Dispatchers.IO) {
            val detected = listVolumes(getApplication())
            if (detected.isNotEmpty()) {
                _volumes.value = detected
            }
        }
    }

    fun currentVolume(
        vols: List<Vol> = _volumes.value,
        selectedPath: String? = _settings.value.volumePath,
    ): Vol {
        if (vols.isEmpty()) return Vol(VolKind.INTERNAL, getApplication<Application>().filesDir)
        return vols.firstOrNull { it.matchesPath(selectedPath) } ?: vols.first()
    }

    fun selectVolume(vol: Vol) {
        if (_ui.value.running) return
        val path = vol.dir.absolutePath
        updateSettings { it.copy(volumePath = path) }
    }

    fun updateSettings(block: (AppSettings) -> AppSettings) {
        val n = block(_settings.value)
        _settings.value = n
        viewModelScope.launch(Dispatchers.IO) {
            settingsStore.save(n)
        }
    }

    fun applyPreset(preset: BenchPreset) {
        if (_ui.value.running) return
        updateSettings {
            it.copy(
                seqSizeMb = preset.seqMb,
                randFileMb = preset.randMb,
                randSeconds = preset.randSec,
                sustainedSeconds = preset.sustainedSec,
                threads = preset.threads,
                ramCache = preset.ramCache,
            )
        }
    }

    fun toggleTest(t: TestType) {
        _ui.update {
            if (it.running) it
            else it.copy(selected = if (t in it.selected) it.selected - t else it.selected + t)
        }
    }

    fun showMessage(msg: String) {
        _ui.update { it.copy(message = msg) }
    }

    fun clearMessage() {
        _ui.update { it.copy(message = null) }
    }

    fun stop() {
        if (!_ui.value.running) return
        _ui.update { it.copy(stopping = true) }
        BenchmarkEngine.cancelNow()
        job?.cancel()
    }

    fun start() {
        val cur = _ui.value
        val str = strings()
        if (cur.running) return
        if (cur.selected.isEmpty()) {
            _ui.update { it.copy(message = str.msgSelectOne) }
            return
        }
        val s = _settings.value
        val vol = currentVolume(_volumes.value, s.volumePath)
        val volLabel = vol.label(str)
        val tests = TestType.entries.filter { it in cur.selected }
        val cfg = BenchConfig(
            dir = vol.dir,
            tests = tests.toSet(),
            seqSizeMb = s.seqSizeMb,
            randFileMb = s.randFileMb,
            randSeconds = s.randSeconds,
            sustainedSeconds = s.sustainedSeconds,
            threads = s.threads,
            ramCache = s.ramCache,
        )
        _live.value = LiveBenchState(
            phase = Phase.PREPARING,
            progress = 0f,
            liveBytesPerSec = 0.0,
            liveIops = 0.0,
            chart = emptyList(),
        )
        _ui.update {
            it.copy(
                running = true,
                stopping = false,
                currentTest = tests.first(),
                results = emptyMap(),
                lastVolumeKind = vol.kind,
                lastVolumeLabel = volLabel,
                message = null,
            )
        }
        job = viewModelScope.launch {
            try {
                // Jika tes sebelumnya masih membersihkan file setelah Stop, tunggu sampai selesai
                while (BenchmarkEngine.isBusy) delay(30)
                val res = BenchmarkEngine.run(cfg) { ev -> onEvent(ev, tests) }
                val latestStr = strings()
                val latestVolLabel = vol.label(latestStr)
                _live.value = LiveBenchState(phase = Phase.IDLE, progress = 1f)
                _ui.update {
                    it.copy(
                        running = false,
                        stopping = false,
                        results = res,
                        lastVolumeLabel = latestVolLabel,
                        message = latestStr.msgTestSaved,
                    )
                }
                saveHistory(res, latestVolLabel, s)
            } catch (e: CancellationException) {
                _live.value = LiveBenchState(phase = Phase.IDLE, progress = 0f)
                _ui.update {
                    it.copy(
                        running = false,
                        stopping = false,
                        message = strings().msgTestStopped,
                    )
                }
                throw e
            } catch (e: LowSpaceException) {
                _live.value = LiveBenchState(phase = Phase.IDLE, progress = 0f)
                _ui.update {
                    it.copy(
                        running = false,
                        stopping = false,
                        message = strings().msgLowSpace(e.neededMb),
                    )
                }
            } catch (e: Throwable) {
                _live.value = LiveBenchState(phase = Phase.IDLE, progress = 0f)
                _ui.update {
                    it.copy(
                        running = false,
                        stopping = false,
                        message = e.message ?: strings().msgTestError,
                    )
                }
            }
        }
    }

    private fun onEvent(ev: BenchEvent, tests: List<TestType>) {
        // Abaikan event susulan dari tes yang sudah dihentikan
        if (!_ui.value.running) return
        when (ev) {
            is BenchEvent.Stage -> {
                val changed = _ui.value.currentTest != ev.test
                if (changed) {
                    _ui.update { it.copy(currentTest = ev.test) }
                }
                _live.update { lv ->
                    lv.copy(
                        phase = ev.phase,
                        chart = if (changed) emptyList() else lv.chart,
                        liveBytesPerSec = if (changed) 0.0 else lv.liveBytesPerSec,
                        liveIops = if (changed) 0.0 else lv.liveIops,
                    )
                }
            }
            is BenchEvent.Tick -> {
                val idx = tests.indexOf(ev.test).coerceAtLeast(0)
                _live.update { lv ->
                    val raw = ev.bytesPerSec.toFloat()
                    val prev = lv.chart.lastOrNull()
                    val smooth = if (prev == null) raw else prev + CHART_EMA_ALPHA * (raw - prev)
                    val nextChart = if (lv.chart.size >= 90) lv.chart.drop(1) + smooth else lv.chart + smooth
                    lv.copy(
                        phase = Phase.RUNNING,
                        progress = (idx + ev.fraction.coerceIn(0f, 1f)) / tests.size,
                        liveBytesPerSec = ev.bytesPerSec,
                        liveIops = ev.iops,
                        chart = nextChart,
                    )
                }
            }
            is BenchEvent.Done -> {
                val idx = tests.indexOf(ev.test).coerceAtLeast(0)
                _ui.update { st ->
                    st.copy(results = st.results + (ev.test to ev.stat))
                }
                _live.update { lv ->
                    lv.copy(
                        progress = (idx + 1f) / tests.size,
                        liveBytesPerSec = ev.stat.bytesPerSec,
                        liveIops = ev.stat.iops,
                    )
                }
            }
        }
    }

    private fun saveHistory(res: Map<TestType, Stat>, volumeLabel: String, s: AppSettings) {
        if (res.isEmpty()) return
        val now = System.currentTimeMillis()
        val r = TestResult(
            id = now,
            timestamp = now,
            device = deviceName,
            volume = volumeLabel,
            seqSizeMb = s.seqSizeMb,
            randFileMb = s.randFileMb,
            randSeconds = s.randSeconds,
            sustainedSeconds = s.sustainedSeconds,
            threads = s.threads,
            ramCache = s.ramCache,
            stats = res,
        )
        val list = (listOf(r) + _history.value).take(100)
        _history.value = list
        viewModelScope.launch(Dispatchers.IO) {
            historyStore.save(list)
        }
    }

    fun deleteHistory(id: Long) {
        val list = _history.value.filterNot { it.id == id }
        _history.value = list
        viewModelScope.launch(Dispatchers.IO) {
            historyStore.save(list)
        }
    }

    fun clearHistory() {
        _history.value = emptyList()
        viewModelScope.launch(Dispatchers.IO) {
            historyStore.save(emptyList())
        }
    }

    fun exportHistoryJson(): String = HistoryStore.exportJson(_history.value, pretty = true)

    fun exportHistoryCsv(): String = HistoryStore.exportCsv(_history.value)

    suspend fun importHistoryJson(raw: String): Int = withContext(Dispatchers.IO) {
        val parsed = HistoryStore.parseJsonArray(raw)
        if (parsed.isEmpty()) return@withContext 0
        val existingIds = _history.value.mapTo(HashSet()) { it.id }
        val added = parsed.filter { it.id !in existingIds && it.stats.isNotEmpty() }
        if (added.isEmpty()) return@withContext 0
        val merged = (added + _history.value)
            .sortedByDescending { it.timestamp }
            .take(100)
        _history.value = merged
        historyStore.save(merged)
        added.size
    }
}
