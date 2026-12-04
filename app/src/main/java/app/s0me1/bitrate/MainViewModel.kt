package app.s0me1.bitrate

import android.app.Application
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class UiState(
    val selected: Set<TestType> = defaultSelectedTests,
    val running: Boolean = false,
    val currentTest: TestType? = null,
    val phase: Phase = Phase.IDLE,
    val progress: Float = 0f,
    val liveBytesPerSec: Double = 0.0,
    val liveIops: Double = 0.0,
    val chart: List<Float> = emptyList(),
    val results: Map<TestType, Stat> = emptyMap(),
    val lastVolumeKind: VolKind = VolKind.INTERNAL,
    val lastVolumeLabel: String = "",
    val message: String? = null,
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
            cleanupOrphanTempFiles(getApplication())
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

    fun currentVolume(vols: List<Vol> = _volumes.value): Vol {
        val path = _settings.value.volumePath
        return vols.firstOrNull { it.dir.absolutePath == path } ?: vols.first()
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
        val vol = currentVolume()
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
        _ui.update {
            it.copy(
                running = true,
                currentTest = tests.first(),
                phase = Phase.PREPARING,
                progress = 0f,
                liveBytesPerSec = 0.0,
                liveIops = 0.0,
                chart = emptyList(),
                results = emptyMap(),
                lastVolumeKind = vol.kind,
                lastVolumeLabel = volLabel,
                message = null,
            )
        }
        job = viewModelScope.launch {
            try {
                val res = BenchmarkEngine.run(cfg) { ev -> onEvent(ev, tests) }
                val latestStr = strings()
                val latestVolLabel = vol.label(latestStr)
                _ui.update {
                    it.copy(
                        running = false,
                        phase = Phase.IDLE,
                        progress = 1f,
                        results = res,
                        lastVolumeLabel = latestVolLabel,
                        message = latestStr.msgTestSaved,
                    )
                }
                saveHistory(res, latestVolLabel, s)
            } catch (e: CancellationException) {
                _ui.update {
                    it.copy(running = false, phase = Phase.IDLE, progress = 0f, message = strings().msgTestStopped)
                }
                throw e
            } catch (e: LowSpaceException) {
                _ui.update {
                    it.copy(
                        running = false,
                        phase = Phase.IDLE,
                        message = strings().msgLowSpace(e.neededMb),
                    )
                }
            } catch (e: Throwable) {
                _ui.update {
                    it.copy(
                        running = false,
                        phase = Phase.IDLE,
                        message = e.message ?: strings().msgTestError,
                    )
                }
            }
        }
    }

    private fun onEvent(ev: BenchEvent, tests: List<TestType>) {
        _ui.update { st ->
            when (ev) {
                is BenchEvent.Stage -> {
                    val changed = st.currentTest != ev.test
                    st.copy(
                        currentTest = ev.test,
                        phase = ev.phase,
                        chart = if (changed) emptyList() else st.chart,
                        liveBytesPerSec = if (changed) 0.0 else st.liveBytesPerSec,
                        liveIops = if (changed) 0.0 else st.liveIops,
                    )
                }
                is BenchEvent.Tick -> {
                    val idx = tests.indexOf(ev.test).coerceAtLeast(0)
                    val nextChart = if (st.chart.size >= 120) {
                        st.chart.drop(1) + ev.bytesPerSec.toFloat()
                    } else {
                        st.chart + ev.bytesPerSec.toFloat()
                    }
                    st.copy(
                        currentTest = ev.test,
                        phase = Phase.RUNNING,
                        progress = (idx + ev.fraction.coerceIn(0f, 1f)) / tests.size,
                        liveBytesPerSec = ev.bytesPerSec,
                        liveIops = ev.iops,
                        chart = nextChart,
                    )
                }
                is BenchEvent.Done -> {
                    val idx = tests.indexOf(ev.test).coerceAtLeast(0)
                    st.copy(
                        results = st.results + (ev.test to ev.stat),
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
