@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package app.s0me1.bitrate

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class CustomField(val minVal: Int, val maxVal: Int, val isMb: Boolean) {
    SEQ_SIZE(16, 16384, true),
    RAND_SIZE(16, 8192, true),
    RAND_DURATION(1, 300, false),
    SUSTAINED_DURATION(5, 600, false),
}

@Composable
fun SettingsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val s by vm.settings.collectAsState()
    val ui by vm.ui.collectAsState()
    val vols by vm.volumes.collectAsState()
    val strings = LocalStrings.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var confirmClear by remember { mutableStateOf(false) }
    var activeCustomField by remember { mutableStateOf<CustomField?>(null) }

    LaunchedEffect(Unit) {
        vm.refreshVolumes()
    }

    val currentVol = remember(vols, s.volumePath) {
        vm.currentVolume(vols, s.volumePath)
    }

    val currentVolSpace by produceState(initialValue = SpaceInfo(0L, 0L), key1 = currentVol.dir.absolutePath) {
        value = withContext(Dispatchers.IO) { spaceOf(currentVol.dir) }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    val data = vm.exportHistoryJson()
                    ctx.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(data.toByteArray(Charsets.UTF_8))
                    }
                    vm.showMessage(strings.exportSuccessToast)
                } catch (e: Throwable) {
                    vm.showMessage(e.message ?: strings.msgTestError)
                }
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    val data = vm.exportHistoryCsv()
                    ctx.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(data.toByteArray(Charsets.UTF_8))
                    }
                    vm.showMessage(strings.exportSuccessToast)
                } catch (e: Throwable) {
                    vm.showMessage(e.message ?: strings.msgTestError)
                }
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val raw = withContext(Dispatchers.IO) {
                        ctx.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    }
                    if (!raw.isNullOrBlank()) {
                        val imported = vm.importHistoryJson(raw)
                        vm.showMessage(
                            if (imported > 0) strings.importSuccessToast(imported) else strings.importEmptyToast
                        )
                    }
                } catch (e: Throwable) {
                    vm.showMessage(e.message ?: strings.msgTestError)
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.titleSettings, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.back)
                    }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SectionCard(strings.seqTestSection, Icons.Rounded.Speed) {
                FieldLabel(strings.testFileSize)
                val seqPresets = listOf(128, 256, 512, 1024, 2048, 4096)
                ChipRowWithCustom(
                    options = seqPresets,
                    selected = s.seqSizeMb,
                    label = { fmtMb(it) },
                    customLabel = if (s.seqSizeMb !in seqPresets) "${strings.customOption} (${fmtMb(s.seqSizeMb)})" else strings.customOption,
                    enabled = !ui.running,
                    onSelect = { v -> vm.updateSettings { it.copy(seqSizeMb = v) } },
                    onCustomClick = { activeCustomField = CustomField.SEQ_SIZE },
                )
                Text(
                    strings.seqSizeHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SectionCard(strings.randTestSection, Icons.Rounded.Memory) {
                FieldLabel(strings.testFileSize)
                val randPresets = listOf(64, 128, 256, 512, 1024, 2048)
                ChipRowWithCustom(
                    options = randPresets,
                    selected = s.randFileMb,
                    label = { fmtMb(it) },
                    customLabel = if (s.randFileMb !in randPresets) "${strings.customOption} (${fmtMb(s.randFileMb)})" else strings.customOption,
                    enabled = !ui.running,
                    onSelect = { v -> vm.updateSettings { it.copy(randFileMb = v) } },
                    onCustomClick = { activeCustomField = CustomField.RAND_SIZE },
                )

                FieldLabel(strings.durationPerTest)
                val durPresets = listOf(3, 5, 10, 15)
                ChipRowWithCustom(
                    options = durPresets,
                    selected = s.randSeconds,
                    label = { strings.secondsUnit(it) },
                    customLabel = if (s.randSeconds !in durPresets) "${strings.customOption} (${strings.secondsUnit(s.randSeconds)})" else strings.customOption,
                    enabled = !ui.running,
                    onSelect = { v -> vm.updateSettings { it.copy(randSeconds = v) } },
                    onCustomClick = { activeCustomField = CustomField.RAND_DURATION },
                )

                FieldLabel(strings.threadCountLabel)
                ChipRow(listOf(1, 2, 4, 8), s.threads, { "$it" }, !ui.running) { v ->
                    vm.updateSettings { it.copy(threads = v) }
                }

                SwitchRow(
                    title = strings.ramCacheTitle,
                    subtitle = if (s.ramCache) strings.ramCacheOnSub else strings.ramCacheOffSub,
                    checked = s.ramCache,
                    enabled = !ui.running,
                ) { v -> vm.updateSettings { it.copy(ramCache = v) } }
            }

            SectionCard(strings.sustainedTestSection, Icons.Rounded.Whatshot) {
                FieldLabel(strings.sustainedDurationLabel)
                val susPresets = listOf(15, 30, 60, 120)
                ChipRowWithCustom(
                    options = susPresets,
                    selected = s.sustainedSeconds,
                    label = { strings.secondsUnit(it) },
                    customLabel = if (s.sustainedSeconds !in susPresets) "${strings.customOption} (${strings.secondsUnit(s.sustainedSeconds)})" else strings.customOption,
                    enabled = !ui.running,
                    onSelect = { v -> vm.updateSettings { it.copy(sustainedSeconds = v) } },
                    onCustomClick = { activeCustomField = CustomField.SUSTAINED_DURATION },
                )
                Text(
                    strings.sustainedHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SectionCard(strings.testLocationSection, Icons.Rounded.Settings) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    vols.forEach { v ->
                        val isSel = v.id == currentVol.id
                        FilterChip(
                            selected = isSel,
                            onClick = { vm.selectVolume(v) },
                            enabled = !ui.running && v.writable,
                            label = { Text(v.label(strings)) },
                            leadingIcon = if (isSel) {
                                {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(FilterChipDefaults.IconSize),
                                    )
                                }
                            } else null,
                        )
                    }
                }
                Text(
                    currentVol.dir.absolutePath,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (currentVolSpace.total > 0L) {
                    Text(
                        "${strings.available}: ${fmtBytes(currentVolSpace.free)} / ${strings.total}: ${fmtBytes(currentVolSpace.total)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Text(
                    strings.locationHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SectionCard(strings.appearanceSection, Icons.Rounded.Language) {
                FieldLabel(strings.languageLabel)
                ChipRow(
                    options = AppLanguage.entries.toList(),
                    selected = s.language,
                    label = { strings.languageOptionLabel(it) },
                ) { v -> vm.updateSettings { it.copy(language = v) } }

                FieldLabel(strings.themeLabel)
                SegmentedRow(ThemeMode.entries.toList(), s.theme, { strings.themeLabel(it) }) { v ->
                    vm.updateSettings { it.copy(theme = v) }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SwitchRow(
                        title = strings.dynamicColorTitle,
                        subtitle = strings.dynamicColorSub,
                        checked = s.dynamicColor,
                    ) { v -> vm.updateSettings { it.copy(dynamicColor = v) } }
                }
                FieldLabel(strings.speedUnitLabel)
                SegmentedRow(SpeedUnit.entries.toList(), s.unit, { strings.unitLabel(it) }) { v ->
                    vm.updateSettings { it.copy(unit = v) }
                }
                SwitchRow(
                    title = strings.keepScreenTitle,
                    subtitle = strings.keepScreenSub,
                    checked = s.keepScreenOn,
                ) { v -> vm.updateSettings { it.copy(keepScreenOn = v) } }
            }

            SectionCard(strings.dataSection, Icons.Rounded.Delete) {
                Text(
                    strings.dataHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                            exportJsonLauncher.launch("MaterialDisk_Backup_$stamp.json")
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(strings.exportJsonBtn)
                    }
                    OutlinedButton(
                        onClick = {
                            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                            exportCsvLauncher.launch("MaterialDisk_Results_$stamp.csv")
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(strings.exportCsvBtn)
                    }
                }
                OutlinedButton(
                    onClick = { importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.FileUpload, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(strings.importJsonBtn)
                }
                FilledTonalButton(
                    onClick = { confirmClear = true },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(strings.clearAllHistoryBtn) }
            }

            Spacer(Modifier.height(8.dp))
        }
    }

    activeCustomField?.let { field ->
        val currentValue = when (field) {
            CustomField.SEQ_SIZE -> s.seqSizeMb
            CustomField.RAND_SIZE -> s.randFileMb
            CustomField.RAND_DURATION -> s.randSeconds
            CustomField.SUSTAINED_DURATION -> s.sustainedSeconds
        }
        CustomNumberDialog(
            initial = currentValue,
            min = field.minVal,
            max = field.maxVal,
            unit = if (field.isMb) "MB" else strings.secShort,
            strings = strings,
            onDismiss = { activeCustomField = null },
            onConfirm = { newVal ->
                vm.updateSettings {
                    when (field) {
                        CustomField.SEQ_SIZE -> it.copy(seqSizeMb = newVal)
                        CustomField.RAND_SIZE -> it.copy(randFileMb = newVal)
                        CustomField.RAND_DURATION -> it.copy(randSeconds = newVal)
                        CustomField.SUSTAINED_DURATION -> it.copy(sustainedSeconds = newVal)
                    }
                }
                activeCustomField = null
            },
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(strings.clearDialogTitle) },
            text = { Text(strings.clearDialogBody) },
            confirmButton = {
                TextButton(onClick = {
                    vm.clearHistory()
                    confirmClear = false
                }) { Text(strings.delete) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(strings.cancel) } },
        )
    }
}

@Composable
private fun ChipRowWithCustom(
    options: List<Int>,
    selected: Int,
    label: (Int) -> String,
    customLabel: String,
    enabled: Boolean,
    onSelect: (Int) -> Unit,
    onCustomClick: () -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { o ->
            FilterChip(
                selected = o == selected,
                onClick = { onSelect(o) },
                enabled = enabled,
                label = { Text(label(o)) },
            )
        }
        FilterChip(
            selected = selected !in options,
            onClick = onCustomClick,
            enabled = enabled,
            label = { Text(customLabel) },
        )
    }
}

@Composable
private fun CustomNumberDialog(
    initial: Int,
    min: Int,
    max: Int,
    unit: String,
    strings: AppStrings,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var text by remember { mutableStateOf(initial.toString()) }
    val parsed = text.trim().toIntOrNull()
    val valid = parsed != null && parsed in min..max

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.customValueTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { raw -> text = raw.filter { it.isDigit() }.take(6) },
                    singleLine = true,
                    isError = !valid,
                    suffix = { Text(unit) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    strings.customRangeHint(min, max, unit),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (valid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = { if (parsed != null) onConfirm(parsed) },
            ) { Text(strings.applyBtn) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        },
    )
}
